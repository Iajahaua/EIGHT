package com.bynge.core.js.network

import android.util.Base64
import android.util.Log
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.bynge.core.js.host.HostModule
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale

private const val MAX_FETCH_HEADER_VALUE_CHARS = 8 * 1024
internal const val MAX_FETCH_BODY_BYTES = 10 * 1024 * 1024
private const val MAX_FETCH_REDIRECTS = 5
private val IPV6_CHARS_REGEX = Regex("""^[0-9a-f:.]+$""", RegexOption.IGNORE_CASE)
private val TMDB_WORKER_HOST = "euthopiar-vault.sehgalvansh716.workers.dev"

internal data class RewrittenFetchUrl(
    val url: String,
    val isTmdb: Boolean,
    val injectedKey: Boolean
)

private fun isForbiddenIpv4Octets(a: Int, b: Int, c: Int, d: Int): Boolean {
    return a == 0 ||
        a == 10 ||
        a == 127 ||
        (a == 169 && b == 254) ||
        (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) ||
        (a == 100 && b in 64..127) ||
        a in 224..239 ||
        (a == 255 && b == 255 && c == 255 && d == 255)
}

private fun isForbiddenIpv6Bytes(bytes: ByteArray): Boolean {
    if (bytes.size != 16) return true
    val b = IntArray(16) { bytes[it].toInt() and 0xFF }
    val allZero = b.all { it == 0 }
    if (allZero) return true
    // ::1 loopback
    if ((0..14).all { b[it] == 0 } && b[15] == 1) return true
    // ff00::/8 multicast
    if (b[0] == 0xFF) return true
    // fc00::/7 ULA
    if ((b[0] and 0xFE) == 0xFC) return true
    // fe80::/10 link-local
    if (b[0] == 0xFE && (b[1] and 0xC0) == 0x80) return true
    // ::ffff:0:0/96 IPv4-mapped or ::/96 IPv4-compatible
    val prefixZero = (0..9).all { b[it] == 0 }
    if (prefixZero && ((b[10] == 0xFF && b[11] == 0xFF) || (b[10] == 0 && b[11] == 0))) {
        return isForbiddenIpv4Octets(b[12], b[13], b[14], b[15])
    }
    // 64:ff9b::/96 NAT64 well-known prefix
    if (b[0] == 0x00 && b[1] == 0x64 && b[2] == 0xFF && b[3] == 0x9B && (4..11).all { b[it] == 0 }) {
        return isForbiddenIpv4Octets(b[12], b[13], b[14], b[15])
    }
    return false
}

private fun leadingIpv4Prefix(normalizedHost: String): IntArray? {
    val parts = normalizedHost.split('.')
    if (parts.size < 4) return null
    val octets = IntArray(4)
    for (i in 0..3) {
        val v = parts[i].toIntOrNull() ?: return null
        if (v !in 0..255) return null
        octets[i] = v
    }
    return octets
}

/**
 * Validates that [rawUrl] is a public HTTP/HTTPS URL safe for plugin network fetches.
 * Rejects non-HTTP(S) schemes, localhost/.local/single-label hosts, private/loopback/link-local/
 * CGNAT/ULA/multicast IPs, IPv4-mapped IPv6 variants, and domains with a non-public leading IPv4 quad.
 */
private fun normalizeKnownTmdbShorthand(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("//")) {
        return "https:$trimmed"
    }
    if (!trimmed.contains("://")) {
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("api.themoviedb.org/") ||
            lower.startsWith("$TMDB_WORKER_HOST/") ||
            lower == "api.themoviedb.org" ||
            lower == TMDB_WORKER_HOST
        ) {
            return "https://$trimmed"
        }
    }
    return trimmed
}

internal fun validatePluginFetchUrl(rawUrl: String): HttpUrl? {
    val trimmed = normalizeKnownTmdbShorthand(rawUrl)
    if (trimmed.isEmpty()) return null
    val parsed = trimmed.toHttpUrlOrNull() ?: return null
    if (parsed.scheme != "http" && parsed.scheme != "https") return null
    val host = parsed.host.trim().trimEnd('.').lowercase(Locale.US)
    if (host.isEmpty()) return null
    if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return null

    if (host.contains(':')) {
        if (!IPV6_CHARS_REGEX.matches(host)) return null
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return null
        return when (addr) {
            is Inet4Address -> {
                val b = addr.address
                if (isForbiddenIpv4Octets(b[0].toInt() and 0xFF, b[1].toInt() and 0xFF, b[2].toInt() and 0xFF, b[3].toInt() and 0xFF)) null else parsed
            }
            is Inet6Address -> if (isForbiddenIpv6Bytes(addr.address)) null else parsed
            else -> null
        }
    }

    if (!host.contains('.')) return null
    leadingIpv4Prefix(host)?.let { o ->
        if (isForbiddenIpv4Octets(o[0], o[1], o[2], o[3])) return null
    }
    return parsed
}

internal fun isTmdbApiUrl(parsed: HttpUrl): Boolean {
    if (parsed.scheme != "http" && parsed.scheme != "https") return false
    val host = parsed.host.lowercase(Locale.US)
    val path = parsed.encodedPath
    val isTmdbPath = path == "/3" || path.startsWith("/3/")
    return (host == "api.themoviedb.org" || host == TMDB_WORKER_HOST) && isTmdbPath
}

internal fun rewritePluginFetchUrl(
    rawUrl: String,
    apiKey: String = com.bynge.core.util.TmdbBridge.DEFAULT_API_KEY,
    workerBaseUrl: String = com.bynge.core.util.TmdbBridge.BASE_URL
): RewrittenFetchUrl {
    val trimmed = rawUrl.trim()
    val parsed = trimmed.toHttpUrlOrNull() ?: return RewrittenFetchUrl(trimmed, isTmdb = false, injectedKey = false)
    if (!isTmdbApiUrl(parsed)) {
        return RewrittenFetchUrl(trimmed, isTmdb = false, injectedKey = false)
    }

    val workerBase = workerBaseUrl.toHttpUrlOrNull()
    val builder = if (workerBase != null) {
        val suffix = parsed.encodedPath.removePrefix("/3")
        val targetPath = (workerBase.encodedPath.trimEnd('/') + suffix).ifEmpty { "/3" }
        workerBase.newBuilder()
            .encodedPath(targetPath)
            .encodedQuery(parsed.encodedQuery)
    } else {
        parsed.newBuilder()
    }

    val existingParams = parsed.queryParameterNames.toList()
    var hasValidKey = false
    for (name in existingParams) {
        if (name.equals("api_key", ignoreCase = true)) {
            val values = parsed.queryParameterValues(name)
            val allBad = values.all { v ->
                val lower = v?.trim()?.lowercase(Locale.US) ?: ""
                lower.isEmpty() || lower == "undefined" || lower == "null"
            }
            if (allBad) {
                builder.removeAllQueryParameters(name)
            } else {
                hasValidKey = true
            }
        }
    }

    var injectedKey = false
    val trimmedKey = apiKey.trim()
    if (!hasValidKey && trimmedKey.isNotEmpty()) {
        builder.setQueryParameter("api_key", trimmedKey)
        injectedKey = true
    }

    val built = builder.build()
    val cleanUrl = if (built.querySize == 0 || built.encodedQuery.isNullOrBlank()) {
        built.newBuilder().encodedQuery(null).build().toString()
    } else {
        built.toString()
    }

    return RewrittenFetchUrl(
        url = cleanUrl,
        isTmdb = true,
        injectedKey = injectedKey
    )
}

internal fun scrubApiKeyFromUrl(rawUrl: String): String {
    val parsed = rawUrl.toHttpUrlOrNull() ?: return rawUrl
    val keysToRemove = parsed.queryParameterNames.filter { it.equals("api_key", ignoreCase = true) }
    if (keysToRemove.isEmpty()) return rawUrl
    val builder = parsed.newBuilder()
    for (k in keysToRemove) {
        builder.removeAllQueryParameters(k)
    }
    val built = builder.build()
    return if (built.querySize == 0 || built.encodedQuery.isNullOrBlank()) {
        built.newBuilder().encodedQuery(null).build().toString()
    } else {
        built.toString()
    }
}

class FetchBridge : HostModule {
    private val json = Json { ignoreUnknownKeys = true }

    override fun register(runtime: QuickJs) {
        runtime.asyncFunction("__native_fetch") { args: Array<Any?> ->
            val url = args.getOrNull(0)?.toString() ?: ""
            val method = args.getOrNull(1)?.toString() ?: "GET"
            val headersJson = args.getOrNull(2)?.toString() ?: "{}"
            val bodyKind = args.getOrNull(3)?.toString() ?: "none"
            val body = args.getOrNull(4)?.toString() ?: ""
            val followRedirects = args.getOrNull(5) as? Boolean ?: true
            try {
                performNativeFetch(url, method, headersJson, bodyKind, body, followRedirects)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                Log.e("FetchBridge", "Fetch bridge error for $method $url", t)
                errorResponse(url, t.message ?: "Fetch failed")
            }
        }
    }

    private fun errorResponse(url: String, message: String): String =
        JsonObject(
            mapOf(
                "ok" to JsonPrimitive(false),
                "status" to JsonPrimitive(0),
                "statusText" to JsonPrimitive(message),
                "url" to JsonPrimitive(url),
                "body" to JsonPrimitive(""),
                "bodyBase64" to JsonPrimitive(""),
                "headers" to JsonObject(emptyMap())
            )
        ).toString()

    internal suspend fun performNativeFetch(
        url: String,
        method: String,
        headersJson: String,
        bodyKind: String,
        body: String,
        followRedirects: Boolean
    ): String {
        val validatedInitial = validatePluginFetchUrl(url)
            ?: return errorResponse(url, "Disallowed URL scheme or non-public host")

        val rewritten = rewritePluginFetchUrl(validatedInitial.toString())
        val isTmdb = rewritten.isTmdb
        val effectiveUrl = rewritten.url
        val validatedEffective = validatePluginFetchUrl(effectiveUrl)
            ?: return errorResponse(url, "Disallowed rewritten URL")

        val tmdbMatch = if (isTmdb && method.equals("GET", ignoreCase = true)) {
            Regex("""^/3/(movie|tv)/(\d+)(?:/(external_ids))?/?$""", RegexOption.IGNORE_CASE).find(validatedEffective.encodedPath)
        } else null

        val tmdbFindMatch = if (isTmdb && method.equals("GET", ignoreCase = true)) {
            Regex("""^/3/find/([^/?]+)/?$""", RegexOption.IGNORE_CASE).find(validatedEffective.encodedPath)
        } else null

        val isExternalIds = tmdbMatch?.groupValues?.getOrNull(3).equals("external_ids", ignoreCase = true)
        val hasAppendToResponse = validatedEffective.queryParameter("append_to_response") != null
        val publicReturnUrl = if (rewritten.injectedKey) scrubApiKeyFromUrl(effectiveUrl) else effectiveUrl

        if (tmdbMatch != null && (isExternalIds || !hasAppendToResponse)) {
            val endpointType = tmdbMatch.groupValues[1].lowercase(Locale.US)
            val tmdbId = tmdbMatch.groupValues[2]
            val isTv = endpointType == "tv"
            val cachedJson = if (isExternalIds) {
                com.bynge.core.util.TmdbBridge.getCachedTmdbExternalIdsJson(tmdbId, isTv)
            } else {
                com.bynge.core.util.TmdbBridge.getCachedTmdbDetailsJson(tmdbId, isTv)
            }
            if (cachedJson != null) {
                val responseHeaders = mapOf(
                    "content-type" to JsonPrimitive("application/json;charset=utf-8"),
                    "cache-control" to JsonPrimitive("public, max-age=86400")
                )
                return JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(true),
                        "status" to JsonPrimitive(200),
                        "url" to JsonPrimitive(publicReturnUrl),
                        "statusText" to JsonPrimitive("OK"),
                        "body" to JsonPrimitive(cachedJson),
                        "bodyBase64" to JsonPrimitive(encodeBase64(cachedJson.toByteArray(Charsets.UTF_8))),
                        "headers" to JsonObject(responseHeaders)
                    )
                ).toString()
            }
        }

        val currentHeaders = parseHeaders(headersJson).toMutableMap()
        if (currentHeaders.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            currentHeaders["User-Agent"] = com.bynge.core.util.TmdbBridge.DEFAULT_USER_AGENT
        }

        var currentUrl = validatedEffective
        var currentMethod = method.uppercase(Locale.US)
        var currentBodyText = if (bodyKind == "text") body else ""
        var currentBodyBytes = decodeBinaryBody(bodyKind, body)
        var response: RawHttpResponse? = null

        for (hop in 0..MAX_FETCH_REDIRECTS) {
            val resp = httpRequestRaw(
                method = currentMethod,
                url = currentUrl.toString(),
                headers = currentHeaders,
                body = currentBodyText,
                followRedirects = false,
                maxResponseBodyBytes = MAX_FETCH_BODY_BYTES,
                bodyBytes = currentBodyBytes
            )
            if (followRedirects && resp.status in setOf(301, 302, 303, 307, 308)) {
                val location = resp.headers["location"]
                if (location.isNullOrBlank()) {
                    response = resp
                    break
                }
                if (hop == MAX_FETCH_REDIRECTS) {
                    return errorResponse(publicReturnUrl, "Too many redirects")
                }
                val resolvedNext = currentUrl.resolve(location)
                    ?: return errorResponse(publicReturnUrl, "Invalid redirect URL")
                val validatedNext = validatePluginFetchUrl(resolvedNext.toString())
                    ?: return errorResponse(publicReturnUrl, "Redirect to disallowed URL blocked")
                if (!validatedNext.host.equals(currentUrl.host, ignoreCase = true)) {
                    currentHeaders.keys.removeAll {
                        it.equals("Authorization", ignoreCase = true) || it.equals("Cookie", ignoreCase = true)
                    }
                }
                if (resp.status == 303 || ((resp.status == 301 || resp.status == 302) && currentMethod !in setOf("GET", "HEAD"))) {
                    currentMethod = "GET"
                    currentBodyText = ""
                    currentBodyBytes = null
                }
                currentUrl = validatedNext
                continue
            }
            response = resp
            break
        }

        val finalResponse = response ?: return errorResponse(publicReturnUrl, "Fetch failed")

        if (isTmdb && finalResponse.status in 200..299 && finalResponse.body.isNotBlank()) {
            if (tmdbMatch != null) {
                val endpointType = tmdbMatch.groupValues[1].lowercase(Locale.US)
                val tmdbId = tmdbMatch.groupValues[2]
                val isTv = endpointType == "tv"
                if (isExternalIds) {
                    com.bynge.core.util.TmdbBridge.cacheTmdbExternalIdsJson(endpointType, tmdbId, finalResponse.body)
                } else {
                    com.bynge.core.util.TmdbBridge.cacheTmdbDetailsJson(endpointType, tmdbId, finalResponse.body)
                }
                try {
                    val root = org.json.JSONObject(finalResponse.body)
                    val imdbId = root.optString("imdb_id").takeIf { it.startsWith("tt") }
                        ?: root.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
                    if (imdbId != null) {
                        com.bynge.core.util.TmdbBridge.recordIdMapping(tmdbId, imdbId, isTv)
                    }
                    val extObj = root.optJSONObject("external_ids")
                    if (extObj != null) {
                        com.bynge.core.util.TmdbBridge.cacheTmdbExternalIdsJson(endpointType, tmdbId, extObj.toString())
                    }
                } catch (_: Exception) {}
            } else if (tmdbFindMatch != null) {
                try {
                    val findTarget = tmdbFindMatch.groupValues[1]
                    val root = org.json.JSONObject(finalResponse.body)
                    val movieResults = root.optJSONArray("movie_results")
                    val tvResults = root.optJSONArray("tv_results")
                    val firstMovieId = movieResults?.optJSONObject(0)?.optInt("id")?.toString()?.takeIf { it != "0" }
                    val firstTvId = tvResults?.optJSONObject(0)?.optInt("id")?.toString()?.takeIf { it != "0" }
                    if (firstMovieId != null && findTarget.startsWith("tt")) {
                        com.bynge.core.util.TmdbBridge.recordIdMapping(firstMovieId, findTarget, false)
                    }
                    if (firstTvId != null && findTarget.startsWith("tt")) {
                        com.bynge.core.util.TmdbBridge.recordIdMapping(firstTvId, findTarget, true)
                    }
                } catch (_: Exception) {}
            }
        }

        val responseHeaders = finalResponse.headers.mapKeys { (key, _) -> key.lowercase(Locale.US) }
            .mapValues { (_, value) -> truncateString(value, MAX_FETCH_HEADER_VALUE_CHARS) }
        val responseUrl = if (rewritten.injectedKey) scrubApiKeyFromUrl(finalResponse.url) else finalResponse.url
        val result = JsonObject(
            mapOf(
                "ok" to JsonPrimitive(finalResponse.status in 200..299),
                "status" to JsonPrimitive(finalResponse.status),
                "url" to JsonPrimitive(responseUrl),
                "statusText" to JsonPrimitive(finalResponse.statusText),
                "body" to JsonPrimitive(finalResponse.body),
                "bodyBase64" to JsonPrimitive(encodeBase64(finalResponse.bodyBytes)),
                "headers" to JsonObject(responseHeaders.mapValues { JsonPrimitive(it.value) })
            )
        )
        return result.toString()
    }

    private fun decodeBinaryBody(bodyKind: String, body: String): ByteArray? = when (bodyKind) {
        "base64" -> try {
            Base64.decode(body, Base64.DEFAULT)
        } catch (_: Throwable) {
            runCatching { java.util.Base64.getDecoder().decode(body) }.getOrNull()
        }
        "none", "text" -> null
        else -> null
    }

    private fun encodeBase64(bytes: ByteArray): String = try {
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        java.util.Base64.getEncoder().encodeToString(bytes)
    }

    private fun parseHeaders(headersJson: String): Map<String, String> {
        return runCatching {
            val element = json.parseToJsonElement(headersJson) as? JsonObject ?: return emptyMap()
            element.mapNotNull { (key, value) ->
                val str = value.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                key to str
            }.toMap()
        }.getOrElse { emptyMap() }
    }

    private fun truncateString(value: String, maxChars: Int): String {
        return if (value.length <= maxChars) value else value.take(maxChars) + "\n...[truncated]"
    }
}
