package com.bynge.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.bynge.core.network.DohDns
import com.bynge.data.preferences.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object AppUpdateConfig {
    const val GITHUB_OWNER = "Iajahaua"
    const val GITHUB_REPO = "EIGHT"
    const val GITHUB_REPO_FALLBACK = "BYNGE-Android"
    const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val GITHUB_RELEASES_URL = "$GITHUB_REPO_URL/releases"
    val STATIC_MANIFEST_URLS: List<String> = listOf(
        "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/updates/android.json",
        "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/main/updates/android.json"
    )
    val RELEASES_ATOM_URLS: List<Pair<String, String>> = listOf(
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases.atom" to "$GITHUB_OWNER/$GITHUB_REPO",
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases.atom" to "$GITHUB_OWNER/$GITHUB_REPO_FALLBACK"
    )
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val GITHUB_ALL_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases"
    const val GITHUB_LATEST_FALLBACK_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases/latest"
    const val GITHUB_ALL_FALLBACK_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases"

    fun isAndroidApkReleaseEligible(tagName: String, hasApkAsset: Boolean): Boolean {
        val cleanTag = tagName.trim()
        if (cleanTag.isEmpty() || cleanTag.startsWith("win-", ignoreCase = true)) return false
        return hasApkAsset
    }

    fun isTrustedReleaseDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/") ||
            trimmed.startsWith("https://github.com/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases/download/")
    }
}

@Immutable
data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkApiAssetUrl: String? = null,
    val apkSizeBytes: Long = 0L,
    val isPrerelease: Boolean = false
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckState
    data class UpToDate(val currentVersion: String, val latestRelease: ReleaseInfo? = null) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(val progressFraction: Float, val downloadedBytes: Long, val totalBytes: Long) : ApkDownloadState
    data class ReadyToInstall(val apkFile: File) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean {
    val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V")
    val cleanRemote = remoteTag.trim().removePrefix("v").removePrefix("V")

    val currentCore = cleanCurrent.substringBefore("-").substringBefore("+")
    val remoteCore = cleanRemote.substringBefore("-").substringBefore("+")

    val currentParts = currentCore.split(".").mapNotNull { it.toIntOrNull() }
    val remoteParts = remoteCore.split(".").mapNotNull { it.toIntOrNull() }

    val maxLen = maxOf(currentParts.size, remoteParts.size)
    for (i in 0 until maxLen) {
        val curr = currentParts.getOrElse(i) { 0 }
        val rem = remoteParts.getOrElse(i) { 0 }
        if (rem > curr) return true
        if (rem < curr) return false
    }

    val currentHasPreRelease = cleanCurrent.contains("-") && !cleanCurrent.contains("-stable", ignoreCase = true)
    val remoteHasPreRelease = cleanRemote.contains("-") && !cleanRemote.contains("-stable", ignoreCase = true)

    if (currentHasPreRelease && !remoteHasPreRelease) {
        return true
    }

    return false
}

class AppUpdateManager private constructor(private val context: Context) {

    private val preferencesRepository = PreferencesRepository.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _downloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    private val _bannerDismissedForSession = MutableStateFlow(false)
    val bannerDismissedForSession: StateFlow<Boolean> = _bannerDismissedForSession.asStateFlow()

    private val _autoPopupShownForSession = MutableStateFlow(false)
    val autoPopupShownForSession: StateFlow<Boolean> = _autoPopupShownForSession.asStateFlow()

    fun getCurrentVersionName(): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    suspend fun checkForUpdates(forceManual: Boolean = false) {
        _updateState.value = UpdateCheckState.Checking
        val currentVersion = getCurrentVersionName()

        withContext(Dispatchers.IO) {
            try {
                val includePrereleases = preferencesRepository.includePrereleases.first()
                val otaToken = preferencesRepository.githubOtaToken.first().trim()
                val client = DohDns.sharedBaseClient

                var resolvedRelease: ReleaseInfo? = null

                // 1. Primary: API-free static CDN manifest (no token, no 60/hr GitHub API rate limit)
                for (manifestUrl in AppUpdateConfig.STATIC_MANIFEST_URLS) {
                    val req = Request.Builder()
                        .url(manifestUrl)
                        .header("Accept", "application/json")
                        .header("User-Agent", "EIGHT-App")
                        .build()
                    val candidate = runCatching {
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use null
                            val body = resp.body?.string().orEmpty()
                            if (body.isBlank() || body.length > 1_048_576) return@use null
                            parseStaticAndroidManifest(body, includePrereleases)
                        }
                    }.getOrNull()
                    if (candidate != null) {
                        resolvedRelease = candidate
                        break
                    }
                }

                // 2. Fallback 1: API-free public GitHub Releases Atom feed
                if (resolvedRelease == null) {
                    for ((atomUrl, repoSlug) in AppUpdateConfig.RELEASES_ATOM_URLS) {
                        val req = Request.Builder()
                            .url(atomUrl)
                            .header("Accept", "application/atom+xml, application/xml")
                            .header("User-Agent", "EIGHT-App")
                            .build()
                        val candidate = runCatching {
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@use null
                                val body = resp.body?.string().orEmpty()
                                if (body.isBlank() || body.length > 1_048_576) return@use null
                                parseReleasesAtom(body, repoSlug, includePrereleases)
                            }
                        }.getOrNull()
                        if (candidate != null) {
                            resolvedRelease = candidate
                            break
                        }
                    }
                }

                // 3. Fallback 2: GitHub REST API (honors optional token for private forks)
                if (resolvedRelease == null) {
                    fun Request.Builder.withGitHubHeaders(): Request.Builder = this
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "EIGHT-App")
                        .apply {
                            if (otaToken.isNotBlank()) {
                                header("Authorization", "Bearer $otaToken")
                            }
                        }

                    val apiEndpoints = buildList {
                        if (!includePrereleases) {
                            add(AppUpdateConfig.GITHUB_LATEST_API_URL to true)
                        }
                        add(AppUpdateConfig.GITHUB_ALL_RELEASES_API_URL to false)
                        if (!includePrereleases) {
                            add(AppUpdateConfig.GITHUB_LATEST_FALLBACK_API_URL to true)
                        }
                        add(AppUpdateConfig.GITHUB_ALL_FALLBACK_API_URL to false)
                    }

                    for ((apiUrl, isSingleObject) in apiEndpoints) {
                        val req = Request.Builder().url(apiUrl).withGitHubHeaders().build()
                        val candidate = runCatching {
                            client.newCall(req).execute().use { response ->
                                if (!response.isSuccessful) return@use null
                                val body = response.body?.string().orEmpty()
                                if (body.isBlank()) return@use null
                                if (isSingleObject) {
                                    val obj = JSONObject(body)
                                    if (isJsonAndroidApkEligible(obj)) parseReleaseInfo(obj) else null
                                } else {
                                    val array = JSONArray(body)
                                    var found: ReleaseInfo? = null
                                    for (i in 0 until array.length()) {
                                        val obj = array.getJSONObject(i)
                                        if (obj.optBoolean("draft", false)) continue
                                        val isPre = obj.optBoolean("prerelease", false)
                                        if ((includePrereleases || !isPre) && isJsonAndroidApkEligible(obj)) {
                                            found = parseReleaseInfo(obj)
                                            break
                                        }
                                    }
                                    found
                                }
                            }
                        }.getOrNull()
                        if (candidate != null) {
                            resolvedRelease = candidate
                            break
                        }
                    }
                }

                preferencesRepository.setLastUpdateCheckTimestamp(System.currentTimeMillis())

                val release = resolvedRelease
                if (release == null) {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, null)
                    return@withContext
                }

                if (isRemoteVersionNewer(currentVersion, release.tagName)) {
                    _updateState.value = UpdateCheckState.UpdateAvailable(release, currentVersion)
                } else {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, release)
                }
            } catch (e: Exception) {
                if (forceManual) {
                    _updateState.value = UpdateCheckState.Error(e.message ?: "Failed to check for updates")
                } else {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, null)
                }
            }
        }
    }

    internal fun parseStaticAndroidManifest(rawJson: String, includePrereleases: Boolean): ReleaseInfo? {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val platform = obj.optString("platform", "")
        if (platform.isNotBlank() && !platform.equals("android", ignoreCase = true)) return null
        val isPre = obj.optBoolean("isPrerelease", false)
        if (isPre && !includePrereleases) return null
        val tag = obj.optString("tagName", "").trim()
        if (tag.isEmpty() || tag.startsWith("win-", ignoreCase = true)) return null
        val dlUrl = obj.optString("downloadUrl", "").trim()
        if (!AppUpdateConfig.isTrustedReleaseDownloadUrl(dlUrl)) return null
        val versionName = obj.optString("versionName", "").trim().ifBlank { tag.removePrefix("v").removePrefix("V") }
        val releaseTitle = obj.optString("releaseTitle", "").ifBlank { "EIGHT $tag" }
        val publishedAt = formatPublishedDate(obj.optString("publishedAt", ""))
        val sizeBytes = obj.optLong("sizeBytes", 0L)

        val parts = mutableListOf<String>()
        obj.optString("summary", "").trim().takeIf { it.isNotBlank() }?.let { parts.add(it) }
        val changes = obj.optJSONObject("changes")
        if (changes != null) {
            val sections = listOf(
                "added" to "### What's New",
                "improved" to "### Improved",
                "fixed" to "### Fixed",
                "security" to "### Security"
            )
            for ((key, heading) in sections) {
                val arr = changes.optJSONArray(key) ?: continue
                val bullets = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val line = arr.optString(i, "").trim()
                    if (line.isNotBlank()) bullets.add("- $line")
                }
                if (bullets.isNotEmpty()) {
                    parts.add("$heading\n${bullets.joinToString("\n")}")
                }
            }
        }
        val changelog = if (parts.isNotEmpty()) {
            parts.joinToString("\n\n")
        } else {
            obj.optString("changelog", "Performance improvements, stability enhancements, and security updates.")
        }

        return ReleaseInfo(
            tagName = tag,
            versionName = versionName,
            releaseTitle = releaseTitle,
            changelog = changelog,
            publishedAt = publishedAt,
            htmlUrl = "${AppUpdateConfig.GITHUB_RELEASES_URL}/tag/$tag",
            apkDownloadUrl = dlUrl,
            apkApiAssetUrl = null,
            apkSizeBytes = sizeBytes,
            isPrerelease = isPre
        )
    }

    internal fun parseReleasesAtom(rawXml: String, repoSlug: String, includePrereleases: Boolean): ReleaseInfo? {
        fun xmlUnescape(s: String): String = s
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")

        fun extractTag(block: String, tag: String): String? {
            val start = block.indexOf("<$tag")
            if (start < 0) return null
            val gt = block.indexOf('>', start)
            if (gt < 0) return null
            val close = block.indexOf("</$tag>", gt + 1)
            if (close < 0) return null
            return block.substring(gt + 1, close)
        }

        var rest = rawXml
        val candidates = mutableListOf<ReleaseInfo>()
        while (true) {
            val start = rest.indexOf("<entry>")
            if (start < 0) break
            val end = rest.indexOf("</entry>", start + 7)
            if (end < 0) break
            val entry = rest.substring(start + 7, end)
            rest = rest.substring(end + 8)

            val idText = extractTag(entry, "id").orEmpty()
            val tag = idText.substringAfterLast('/').trim()
            if (tag.isEmpty() || tag.startsWith("win-", ignoreCase = true) || !tag.startsWith("v", ignoreCase = true)) continue
            val versionName = tag.removePrefix("v").removePrefix("V")
            val isPre = versionName.contains("-")
            if (isPre && !includePrereleases) continue
            val dlUrl = "https://github.com/$repoSlug/releases/download/$tag/EIGHT-$tag.apk"
            if (!AppUpdateConfig.isTrustedReleaseDownloadUrl(dlUrl)) continue
            val title = extractTag(entry, "title")?.trim()?.let(::xmlUnescape).orEmpty().ifBlank { "EIGHT $tag" }
            val updated = extractTag(entry, "updated")?.trim()?.let(::formatPublishedDate) ?: "Recently"
            val rawContent = extractTag(entry, "content").orEmpty()
            val stripped = xmlUnescape(rawContent)
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { "Performance improvements, stability enhancements, and security updates." }
            candidates.add(
                ReleaseInfo(
                    tagName = tag,
                    versionName = versionName,
                    releaseTitle = title,
                    changelog = stripped,
                    publishedAt = updated,
                    htmlUrl = "https://github.com/$repoSlug/releases/tag/$tag",
                    apkDownloadUrl = dlUrl,
                    apkApiAssetUrl = null,
                    apkSizeBytes = 0L,
                    isPrerelease = isPre
                )
            )
        }

        return candidates.maxWithOrNull { a, b ->
            when {
                isRemoteVersionNewer(b.tagName, a.tagName) -> 1
                isRemoteVersionNewer(a.tagName, b.tagName) -> -1
                else -> 0
            }
        }
    }

    private fun isJsonAndroidApkEligible(json: JSONObject): Boolean {
        val tagName = json.optString("tag_name", "")
        val assets = json.optJSONArray("assets")
        var hasApk = false
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val assetName = assets.getJSONObject(i).optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    hasApk = true
                    break
                }
            }
        }
        return AppUpdateConfig.isAndroidApkReleaseEligible(tagName, hasApk)
    }

    private fun parseReleaseInfo(json: JSONObject): ReleaseInfo {
        val tagName = json.optString("tag_name", "").ifBlank { "v1.0.0" }
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseTitle = json.optString("name", "").ifBlank { tagName }
        val changelog = json.optString("body", "").ifBlank { "Bug fixes and performance improvements." }
        val rawPublishedAt = json.optString("published_at", "")
        val publishedAt = formatPublishedDate(rawPublishedAt)
        val htmlUrl = json.optString("html_url", AppUpdateConfig.GITHUB_RELEASES_URL)
        val isPrerelease = json.optBoolean("prerelease", false)

        var apkDownloadUrl: String? = null
        var apkApiAssetUrl: String? = null
        var apkSizeBytes = 0L

        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    apkDownloadUrl = asset.optString("browser_download_url", null)
                    apkApiAssetUrl = asset.optString("url", null)
                    apkSizeBytes = asset.optLong("size", 0L)
                    break
                }
            }
        }

        return ReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = releaseTitle,
            changelog = changelog,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkDownloadUrl,
            apkApiAssetUrl = apkApiAssetUrl,
            apkSizeBytes = apkSizeBytes,
            isPrerelease = isPrerelease
        )
    }

    private fun formatPublishedDate(isoStr: String): String {
        if (isoStr.isBlank()) return "Recently"
        return try {
            val instant = Instant.parse(isoStr)
            val zdt = instant.atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US).format(zdt)
        } catch (_: Exception) {
            isoStr.substringBefore("T")
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank() || !AppUpdateConfig.isTrustedReleaseDownloadUrl(downloadUrl)) {
            openInBrowser(release.htmlUrl)
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                _downloadState.value = ApkDownloadState.Downloading(0f, 0L, release.apkSizeBytes)
                val updatesDir = File(context.cacheDir, "updates")
                if (!updatesDir.exists()) {
                    updatesDir.mkdirs()
                }

                val apkFile = File(updatesDir, "EIGHT-${release.versionName}.apk")
                if (apkFile.exists()) {
                    apkFile.delete()
                }

                val otaToken = preferencesRepository.githubOtaToken.first().trim()
                val targetUrl = if (otaToken.isNotBlank() && !release.apkApiAssetUrl.isNullOrBlank()) {
                    release.apkApiAssetUrl
                } else {
                    downloadUrl
                }

                val client = DohDns.sharedBaseClient
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", "EIGHT-App")
                    .apply {
                        if (otaToken.isNotBlank() && !release.apkApiAssetUrl.isNullOrBlank()) {
                            header("Authorization", "Bearer $otaToken")
                            header("Accept", "application/octet-stream")
                        }
                    }
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _downloadState.value = ApkDownloadState.Error("HTTP download error: ${response.code}")
                        return@launch
                    }

                    val body = response.body ?: run {
                        _downloadState.value = ApkDownloadState.Error("Empty response body from GitHub")
                        return@launch
                    }

                    val totalBytes = if (body.contentLength() > 0) body.contentLength() else release.apkSizeBytes
                    var downloadedBytes = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(apkFile).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            var bytesRead: Int
                            var lastProgressUpdate = 0L

                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                downloadedBytes += bytesRead

                                val now = System.currentTimeMillis()
                                if (now - lastProgressUpdate > 100 || downloadedBytes == totalBytes) {
                                    lastProgressUpdate = now
                                    val fraction = if (totalBytes > 0) {
                                        (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _downloadState.value = ApkDownloadState.Downloading(fraction, downloadedBytes, totalBytes)
                                }
                            }
                            output.flush()
                        }
                    }
                }

                _downloadState.value = ApkDownloadState.ReadyToInstall(apkFile)
                withContext(Dispatchers.Main) {
                    triggerInstallApk(apkFile, release.htmlUrl)
                }
            } catch (e: Exception) {
                _downloadState.value = ApkDownloadState.Error(e.message ?: "Download failed")
            }
        }
    }

    fun triggerInstallApk(apkFile: File, fallbackUrl: String) {
        try {
            if (!apkFile.exists()) {
                openInBrowser(fallbackUrl)
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    return
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(installIntent)
        } catch (_: Exception) {
            openInBrowser(fallbackUrl)
        }
    }

    fun openInBrowser(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    fun dismissBannerForSession() {
        _bannerDismissedForSession.value = true
    }

    fun markAutoPopupShownForSession() {
        _autoPopupShownForSession.value = true
    }

    fun skipVersion(versionName: String) {
        scope.launch {
            preferencesRepository.setSkippedUpdateVersion(versionName)
        }
    }

    fun resetDownloadState() {
        _downloadState.value = ApkDownloadState.Idle
    }

    companion object {
        @Volatile
        private var instance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
