package com.bynge.core.js

import android.content.Context
import com.bynge.core.js.network.RawHttpResponse
import com.bynge.core.js.network.httpRequestRaw
import com.bynge.core.js.network.validatePluginFetchUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

internal const val MAX_PLUGIN_MANIFEST_BYTES = 2 * 1024 * 1024
internal const val MAX_PLUGIN_SCRIPT_BYTES = 5 * 1024 * 1024
private const val MAX_PLUGIN_DOWNLOAD_REDIRECTS = 5

internal fun requireSafeStorageSegment(raw: String, label: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() ||
        trimmed == "." ||
        trimmed == ".." ||
        trimmed.contains('/') ||
        trimmed.contains('\\') ||
        trimmed.contains("..") ||
        trimmed.contains('\u0000')
    ) {
        throw SecurityException("Unsafe $label: path traversal or separator rejected")
    }
    return trimmed
}

internal fun resolveContainedFile(baseDir: File, vararg segments: String): File {
    val canonicalBase = baseDir.canonicalFile
    var current = canonicalBase
    for (seg in segments) {
        current = File(current, seg)
    }
    val canonicalTarget = current.canonicalFile
    val basePrefix = canonicalBase.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
    if (!canonicalTarget.path.startsWith(basePrefix)) {
        throw SecurityException("Path escapes plugins directory")
    }
    return canonicalTarget
}

internal fun resolveRemoteHttpsPluginUrl(manifestUrl: String, filename: String): String? {
    val trimmedManifest = manifestUrl.trim()
    val manifestParsed = validatePluginFetchUrl(trimmedManifest) ?: return null
    if (manifestParsed.scheme != "https") return null
    val trimmedFile = filename.trim()
    if (trimmedFile.isEmpty()) return null
    val resolved = if (trimmedFile.contains("://")) {
        trimmedFile.toHttpUrlOrNull() ?: return null
    } else {
        manifestParsed.resolve(trimmedFile) ?: return null
    }
    val validated = validatePluginFetchUrl(resolved.toString()) ?: return null
    if (validated.scheme != "https") return null
    return validated.toString()
}

private suspend fun fetchHttpsPluginResource(
    url: String,
    headers: Map<String, String>,
    maxBytes: Int
): RawHttpResponse? {
    var current = validatePluginFetchUrl(url) ?: return null
    if (current.scheme != "https") return null
    for (hop in 0..MAX_PLUGIN_DOWNLOAD_REDIRECTS) {
        val resp = httpRequestRaw(
            method = "GET",
            url = current.toString(),
            headers = headers,
            body = "",
            followRedirects = false,
            maxResponseBodyBytes = maxBytes
        )
        if (resp.status in setOf(301, 302, 303, 307, 308)) {
            if (hop == MAX_PLUGIN_DOWNLOAD_REDIRECTS) return null
            val location = resp.headers["location"] ?: return null
            val next = current.resolve(location) ?: return null
            val validated = validatePluginFetchUrl(next.toString()) ?: return null
            if (validated.scheme != "https") return null
            current = validated
            continue
        }
        return resp
    }
    return null
}

class JsPluginStorage(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val mutex = Mutex()
    private val noCacheHeaders = mapOf("Cache-Control" to "no-cache, no-store, must-revalidate", "Pragma" to "no-cache")

    private fun writeTextAtomically(targetFile: File, content: String) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        tempFile.writeText(content)
        if (!tempFile.renameTo(targetFile)) {
            targetFile.writeText(content)
            tempFile.delete()
        }
    }

    private val pluginsRootDir: File
        get() = File(context.filesDir, "plugins").apply { if (!exists()) mkdirs() }

    private val legacyPluginsDir: File
        get() = File(context.filesDir, "js_plugins")

    private val scrapersMetadataFile: File
        get() = File(pluginsRootDir, "scrapers.json")

    private val reposFile: File
        get() = File(pluginsRootDir, "repositories.json")

    fun getRepoDir(repoId: String): File {
        val safeRepoId = requireSafeStorageSegment(repoId, "repoId")
        val dir = resolveContainedFile(pluginsRootDir, safeRepoId)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPluginScriptFile(repoId: String, pluginId: String): File {
        val safeRepoId = requireSafeStorageSegment(repoId, "repoId")
        val cleanPluginId = requireSafeStorageSegment(pluginId.substringAfter(":"), "pluginId")
        val namespacedFile = resolveContainedFile(getRepoDir(safeRepoId), "$cleanPluginId.js")
        if (namespacedFile.exists()) return namespacedFile
        val legacyFile = resolveContainedFile(legacyPluginsDir, "$cleanPluginId.js")
        if (legacyFile.exists()) return legacyFile
        return namespacedFile
    }

    fun getStorageKey(repoId: String, scraperId: String): String {
        val cleanRepo = repoId.ifBlank { "local" }
        val cleanId = scraperId.substringAfter(":")
        return "$cleanRepo:$cleanId"
    }

    private val _scrapersFlow = MutableStateFlow<List<PluginScraper>>(emptyList())
    val scrapersFlow: StateFlow<List<PluginScraper>> = _scrapersFlow.asStateFlow()

    private val _repositoriesFlow = MutableStateFlow<List<String>>(emptyList())
    val repositoriesFlow: StateFlow<List<String>> = _repositoriesFlow.asStateFlow()

    suspend fun initialize() = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadInitialData()
        }
    }

    private fun loadInitialData() {
        // Migration from legacy directory if needed
        val legacyMeta = File(legacyPluginsDir, "scrapers.json")
        if (!scrapersMetadataFile.exists() && legacyMeta.exists()) {
            try {
                scrapersMetadataFile.writeText(legacyMeta.readText())
            } catch (_: Exception) {}
        }
        val legacyRepos = File(legacyPluginsDir, "repositories.json")
        if (!reposFile.exists() && legacyRepos.exists()) {
            try {
                reposFile.writeText(legacyRepos.readText())
            } catch (_: Exception) {}
        }

        val scrapers = if (scrapersMetadataFile.exists()) {
            runCatching {
                json.decodeFromString<List<PluginScraper>>(scrapersMetadataFile.readText())
            }.getOrElse { emptyList() }
        } else emptyList()

        val populated = scrapers.mapNotNull { scraper ->
            runCatching {
                val rId = requireSafeStorageSegment(scraper.canonicalRepoId, "repoId")
                val cleanId = requireSafeStorageSegment(scraper.id.substringAfter(":"), "pluginId")
                val namespacedId = if (scraper.id.contains(":")) scraper.id else getStorageKey(rId, cleanId)
                val namespacedFile = getPluginScriptFile(rId, cleanId)
                val legacyFile = resolveContainedFile(legacyPluginsDir, "$cleanId.js")
                val code = when {
                    namespacedFile.exists() -> namespacedFile.readText()
                    legacyFile.exists() -> {
                        val content = legacyFile.readText()
                        try { namespacedFile.writeText(content) } catch (_: Exception) {}
                        content
                    }
                    else -> scraper.code
                }
                val supported = if (scraper.supportedTypes.isEmpty()) listOf("movie", "tv") else scraper.supportedTypes
                scraper.copy(id = namespacedId, code = code, supportedTypes = supported, repoId = rId)
            }.getOrNull()
        }.distinctBy { it.id }

        if (populated.size != scrapers.size) {
            try { writeTextAtomically(scrapersMetadataFile, json.encodeToString(populated)) } catch (_: Exception) {}
        }
        _scrapersFlow.value = populated

        for (scraper in populated) {
            com.bynge.core.registry.PluginRegistry.Default.registerPlugin(JsUniversalPlugin(scraper))
            com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(scraper.name, scraper.enabled)
        }

        val repos = if (reposFile.exists()) {
            runCatching {
                json.decodeFromString<List<String>>(reposFile.readText())
            }.getOrElse { emptyList() }
        } else emptyList()
        _repositoriesFlow.value = repos
    }

    suspend fun fetchRepositoryManifest(manifestUrl: String): Result<JsRepoManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val validated = validatePluginFetchUrl(manifestUrl)
                ?: error("Disallowed repository URL")
            if (validated.scheme != "https") {
                error("Repository manifest URL must use https://")
            }
            val response = fetchHttpsPluginResource(validated.toString(), noCacheHeaders, MAX_PLUGIN_MANIFEST_BYTES)
                ?: error("Failed to load manifest: unsafe URL or redirect")
            if (response.status !in 200..299 || response.body.isBlank()) {
                error("Failed to load manifest: HTTP ${response.status}")
            }
            json.decodeFromString<JsRepoManifest>(response.body)
        }
    }

    suspend fun addRepository(manifestUrl: String): Result<JsRepoManifest> = withContext(Dispatchers.IO) {
        val manifestResult = fetchRepositoryManifest(manifestUrl)
        if (manifestResult.isFailure) return@withContext manifestResult

        val manifest = manifestResult.getOrThrow()
        val repoId = computeCanonicalRepoId(manifestUrl)

        val distinctScrapers = manifest.scrapers.distinctBy { it.id.lowercase().trim() }
        val downloadedScrapers = coroutineScope {
            distinctScrapers.map { scraperMeta ->
                async(Dispatchers.IO) {
                    val scriptUrl = resolveRemoteHttpsPluginUrl(manifestUrl, scraperMeta.filename)
                        ?: return@async null

                    try {
                        val scriptResponse = fetchHttpsPluginResource(scriptUrl, noCacheHeaders, MAX_PLUGIN_SCRIPT_BYTES)
                        if (scriptResponse != null && scriptResponse.status in 200..299 && scriptResponse.body.isNotBlank() && isValidJsPluginCode(scriptResponse.body)) {
                            Pair(scraperMeta, scriptResponse.body)
                        } else null
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        mutex.withLock {
            val currentRepos = _repositoriesFlow.value.toMutableList()
            if (!currentRepos.contains(manifestUrl)) {
                currentRepos.add(manifestUrl)
                writeTextAtomically(reposFile, json.encodeToString(currentRepos))
                _repositoriesFlow.value = currentRepos
            }

            // Install / update each scraper in the manifest under namespaced repo folder
            val updatedScrapers = _scrapersFlow.value.toMutableList()

            for ((scraperMeta, code) in downloadedScrapers) {
                val cleanScraperId = runCatching {
                    requireSafeStorageSegment(scraperMeta.id.substringAfter(":"), "pluginId")
                }.getOrNull() ?: continue
                val namespacedId = getStorageKey(repoId, cleanScraperId)
                val codeFile = getPluginScriptFile(repoId, cleanScraperId)
                writeTextAtomically(codeFile, code)

                val existingIndex = updatedScrapers.indexOfFirst {
                    it.id == namespacedId || (it.canonicalRepoId == repoId && (it.id == cleanScraperId || it.id.substringAfter(":") == cleanScraperId))
                }
                val existingScraper = if (existingIndex >= 0) updatedScrapers[existingIndex] else null
                val initialEnabled = existingScraper?.enabled ?: shouldAutoEnableScraper(
                    scraperId = cleanScraperId,
                    supportedContentLangs = scraperMeta.contentLanguage,
                    code = code,
                    repoUrl = manifestUrl,
                    manifestEnabled = scraperMeta.enabled
                )
                val item = PluginScraper(
                    id = namespacedId,
                    repositoryUrl = manifestUrl,
                    repoId = repoId,
                    name = scraperMeta.name,
                    description = scraperMeta.description ?: "",
                    version = scraperMeta.version,
                    filename = scraperMeta.filename,
                    supportedTypes = scraperMeta.supportedTypes,
                    enabled = initialEnabled,
                    hasSettings = scraperMeta.hasSettings,
                    logo = scraperMeta.logo,
                    formats = scraperMeta.formats,
                    code = code,
                    contentLanguage = scraperMeta.contentLanguage ?: emptyList()
                )

                if (existingIndex >= 0) {
                    updatedScrapers[existingIndex] = item
                } else {
                    updatedScrapers.add(item)
                }
            }

            val distinctUpdated = updatedScrapers.distinctBy { it.id }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(distinctUpdated))
            _scrapersFlow.value = distinctUpdated

            for (scraper in updatedScrapers) {
                com.bynge.core.registry.PluginRegistry.Default.registerPlugin(JsUniversalPlugin(scraper))
                com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(scraper.name, scraper.enabled)
            }
        }
        manifestResult
    }

    suspend fun removeRepository(manifestUrl: String) = withContext(Dispatchers.IO) {
        val targetRepoId = if (manifestUrl.startsWith("repo_")) manifestUrl else computeCanonicalRepoId(manifestUrl)
        PluginRuntime.cancelJobsForRepo(targetRepoId)

        mutex.withLock {
            val currentRepos = _repositoriesFlow.value.filter {
                computeCanonicalRepoId(it) != targetRepoId && it.trim() != manifestUrl.trim()
            }
            writeTextAtomically(reposFile, json.encodeToString(currentRepos))
            _repositoriesFlow.value = currentRepos

            val currentScrapers = _scrapersFlow.value.filter { scraper ->
                val matches = scraper.canonicalRepoId == targetRepoId ||
                        scraper.repoId == targetRepoId ||
                        computeCanonicalRepoId(scraper.repositoryUrl) == targetRepoId ||
                        scraper.repositoryUrl.trim().equals(manifestUrl.trim(), ignoreCase = true)
                if (matches) {
                    com.bynge.core.registry.PluginRegistry.Default.unregisterPlugin(scraper.name)
                    false
                } else true
            }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(currentScrapers))
            _scrapersFlow.value = currentScrapers

            // Cleanly delete the partitioned directory for this repo
            try {
                val safeRepoId = requireSafeStorageSegment(targetRepoId, "repoId")
                val repoDir = resolveContainedFile(pluginsRootDir, safeRepoId)
                if (repoDir.exists()) {
                    repoDir.deleteRecursively()
                }
            } catch (_: Exception) {}
        }
    }

    suspend fun installScraper(
        id: String,
        name: String,
        version: String,
        repositoryUrl: String,
        description: String,
        filename: String,
        supportedTypes: List<String>,
        logo: String?,
        code: String
    ): PluginScraper = withContext(Dispatchers.IO) {
        if (!isValidJsPluginCode(code)) {
            throw IllegalArgumentException("Invalid JavaScript plugin code for $name")
        }
        val repoId = if (repositoryUrl.isNotBlank()) computeCanonicalRepoId(repositoryUrl) else "local"
        mutex.withLock {
            val cleanId = id.substringAfter(":")
            val namespacedId = getStorageKey(repoId, cleanId)
            val codeFile = getPluginScriptFile(repoId, cleanId)
            writeTextAtomically(codeFile, code)

            val existingScraper = _scrapersFlow.value.firstOrNull {
                it.id == namespacedId || (it.canonicalRepoId == repoId && (it.id == id || it.id.substringAfter(":") == cleanId))
            }
            val preservedEnabled = existingScraper?.enabled ?: true

            val item = PluginScraper(
                id = namespacedId,
                repositoryUrl = repositoryUrl,
                repoId = repoId,
                name = name,
                description = description,
                version = version,
                filename = filename,
                supportedTypes = supportedTypes,
                enabled = preservedEnabled,
                hasSettings = false,
                logo = logo,
                code = code
            )

            val updated = (_scrapersFlow.value.filterNot {
                it.id == namespacedId || (it.canonicalRepoId == repoId && (it.id == id || it.id.substringAfter(":") == cleanId))
            } + item).distinctBy { it.id }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(updated))
            _scrapersFlow.value = updated
            com.bynge.core.registry.PluginRegistry.Default.registerPlugin(JsUniversalPlugin(item))
            com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(item.name, preservedEnabled)
            item
        }
    }

    suspend fun installLocalScript(id: String, name: String, code: String): PluginScraper = withContext(Dispatchers.IO) {
        val repoId = "local"
        mutex.withLock {
            val cleanId = id.substringAfter(":")
            val canonicalKey = getStorageKey(repoId, cleanId)
            val codeFile = getPluginScriptFile(repoId, cleanId)
            writeTextAtomically(codeFile, code)

            val item = PluginScraper(
                id = canonicalKey,
                repositoryUrl = "local",
                repoId = repoId,
                name = name,
                description = "Local provider script",
                version = "1.0.0",
                filename = "$cleanId.js",
                supportedTypes = listOf("movie", "tv"),
                enabled = true,
                hasSettings = false,
                logo = null,
                code = code
            )

            val updated = (_scrapersFlow.value.filterNot {
                it.id == canonicalKey || (it.canonicalRepoId == repoId && (it.id == id || it.id.substringAfter(":") == cleanId))
            } + item).distinctBy { it.id }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(updated))
            _scrapersFlow.value = updated
            com.bynge.core.registry.PluginRegistry.Default.registerPlugin(JsUniversalPlugin(item))
            com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(item.name, true)
            item
        }
    }

    suspend fun toggleScraper(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val isNamespaced = id.contains(":")
            val updated = _scrapersFlow.value.map {
                val matches = if (isNamespaced) {
                    it.id == id
                } else {
                    it.id == id || it.id.substringAfter(":") == id
                }
                if (matches) {
                    com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(it.name, enabled)
                    it.copy(enabled = enabled)
                } else it
            }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(updated))
            _scrapersFlow.value = updated
        }
    }

    suspend fun deleteScraper(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val isNamespaced = id.contains(":")
            val target = _scrapersFlow.value.find {
                if (isNamespaced) {
                    it.id == id
                } else {
                    it.id == id || it.id.substringAfter(":") == id
                }
            }
            val targetId = target?.id ?: id
            val cleanId = targetId.substringAfter(":")
            if (target != null) {
                com.bynge.core.registry.PluginRegistry.Default.unregisterPlugin(target.name)
                val rId = target.canonicalRepoId
                runCatching { getPluginScriptFile(rId, target.id).delete() }
                runCatching { getPluginScriptFile(rId, cleanId).delete() }
            }
            runCatching {
                val safeTarget = requireSafeStorageSegment(targetId, "pluginId")
                resolveContainedFile(legacyPluginsDir, "$safeTarget.js").delete()
            }
            runCatching {
                val safeClean = requireSafeStorageSegment(cleanId, "pluginId")
                resolveContainedFile(legacyPluginsDir, "$safeClean.js").delete()
            }
            val updated = _scrapersFlow.value.filterNot {
                it.id == targetId || it.id == id
            }
            writeTextAtomically(scrapersMetadataFile, json.encodeToString(updated))
            _scrapersFlow.value = updated
        }
    }

    private val noisyNonGlobalOrP2pIds = setOf(
        "torrentio", "tamilmv", "tamilblasters", "gramcinema", "vixsrc",
        "peachify", "anime-sama", "movix", "nakios", "purstream",
        "persianstremio", "mycima", "animezey", "onlykdrama", "kisskh"
    )

    private fun shouldAutoEnableScraper(
        scraperId: String,
        supportedContentLangs: List<String>?,
        code: String,
        repoUrl: String,
        manifestEnabled: Boolean
    ): Boolean {
        if (!manifestEnabled) return false
        if (isOfficialEuthopiarRepo(repoUrl)) return true
        // Skip huge single-file bundles (>350KB) from 3rd-party repos that choke QuickJS startup
        if (code.length > 350_000) return false
        val cleanId = scraperId.substringAfter(":").lowercase().trim()
        if (cleanId !in noisyNonGlobalOrP2pIds) return true

        val userPrefLangs = com.bynge.core.model.ContentRegionPreset.preferredAudioLanguages(
            com.bynge.core.util.TmdbBridge.activeRegionPresets
        ).filter { it != "en" }.toSet()
        if (cleanId in setOf("anime-sama", "movix", "nakios", "purstream") && "fr" in userPrefLangs) return true
        if (cleanId in setOf("persianstremio") && "fa" in userPrefLangs) return true
        if (cleanId in setOf("mycima") && "ar" in userPrefLangs) return true
        if (cleanId in setOf("onlykdrama", "kisskh") && "ko" in userPrefLangs) return true
        return false
    }

    /**
     * One-time upgrade pass for v1.0.25: disables broken/oversized/foreign-only 3rd-party scrapers
     * and duplicate 3rd-party mirrors already covered by Official providers.
     */
    suspend fun pruneNoisyScrapersForCuratedUpgrade() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val officialIds = _scrapersFlow.value
                .filter { it.isOfficialEuthopiar }
                .map { it.id.substringAfter(":").lowercase().trim() }
                .toSet()
            var changed = false
            val updated = _scrapersFlow.value.map { scraper ->
                if (scraper.isOfficialEuthopiar || !scraper.enabled) {
                    scraper
                } else {
                    val cleanId = scraper.id.substringAfter(":").lowercase().trim()
                    val shouldDisable = scraper.code.length > 350_000 ||
                        cleanId in officialIds ||
                        (cleanId in noisyNonGlobalOrP2pIds && !shouldAutoEnableScraper(
                            scraperId = cleanId,
                            supportedContentLangs = scraper.contentLanguage,
                            code = scraper.code,
                            repoUrl = scraper.repositoryUrl,
                            manifestEnabled = true
                        ))
                    if (shouldDisable) {
                        changed = true
                        com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(scraper.name, false)
                        scraper.copy(enabled = false)
                    } else {
                        scraper
                    }
                }
            }
            if (changed) {
                writeTextAtomically(scrapersMetadataFile, json.encodeToString(updated))
                _scrapersFlow.value = updated
            }
        }
    }

    private val nonAlnumRegex = Regex("[^a-z0-9]")

    private fun deduplicateScrapers(scrapers: List<PluginScraper>): List<PluginScraper> {
        if (scrapers.size <= 1) return scrapers
        val dedupedByNormalized = LinkedHashMap<String, PluginScraper>()
        for (scraper in scrapers) {
            val baseName = scraper.name
                .substringBefore("(")
                .lowercase()
                .replace(nonAlnumRegex, "")
            val cleanId = scraper.id.substringAfter(":").lowercase().replace(nonAlnumRegex, "")
            val dedupKey = baseName.ifBlank { cleanId.ifBlank { scraper.id } }

            val existing = dedupedByNormalized[dedupKey]
            if (existing == null || shouldPreferScraper(candidate = scraper, existing = existing)) {
                dedupedByNormalized[dedupKey] = scraper
            }
        }
        return dedupedByNormalized.values.toList()
    }

    /**
     * Returns enabled scrapers deduplicated across multiple repositories so overlapping
     * providers (e.g. 4KHDHub, UHDMovies, NetMirror) execute once using the highest priority/version.
     */
    fun getEnabledScrapers(): List<PluginScraper> {
        val enabled = _scrapersFlow.value.filter { it.enabled && it.code.isNotBlank() }
        return deduplicateScrapers(enabled)
    }

    private fun shouldPreferScraper(candidate: PluginScraper, existing: PluginScraper): Boolean {
        if (candidate.isOfficialEuthopiar != existing.isOfficialEuthopiar) {
            return candidate.isOfficialEuthopiar
        }
        return isPluginVersionNewer(existing.version, candidate.version)
    }

    fun getEnabledScrapersForType(type: String): List<PluginScraper> {
        val normType = normalizePluginType(type)
        val filtered = _scrapersFlow.value.filter { scraper ->
            scraper.enabled && scraper.code.isNotBlank() && scraper.supportsType(normType)
        }
        return deduplicateScrapers(filtered)
    }

    /**
     * Checks all configured repositories for updated scraper versions, downloads only newer
     * or missing scripts concurrently, writes them atomically, and preserves the user's enabled preferences.
     */
    suspend fun checkAndAutoUpdatePlugins(
        extraRepoUrls: Set<String> = emptySet(),
        installNewFromRepos: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val repoUrls = (_repositoriesFlow.value + extraRepoUrls + _scrapersFlow.value.map { it.repositoryUrl })
            .filter { it.startsWith("https://", ignoreCase = true) }
            .distinct()

        if (repoUrls.isEmpty()) return@withContext 0

        val fetchedManifests = coroutineScope {
            repoUrls.map { url ->
                async(Dispatchers.IO) {
                    url to fetchRepositoryManifest(url).getOrNull()
                }
            }.awaitAll()
        }

        var totalUpdatedCount = 0

        for ((manifestUrl, manifest) in fetchedManifests) {
            if (manifest == null) continue
            val repoId = computeCanonicalRepoId(manifestUrl)
            val currentInstalled = _scrapersFlow.value

            val distinctScrapers = manifest.scrapers.distinctBy { it.id.lowercase().trim() }

            val toDownload = distinctScrapers.mapNotNull { meta ->
                val cleanMetaId = meta.id.substringAfter(":")
                val namespacedId = getStorageKey(repoId, cleanMetaId)
                val existing = currentInstalled.firstOrNull {
                    it.id == namespacedId || (it.canonicalRepoId == repoId && (it.id == cleanMetaId || it.id.substringAfter(":") == cleanMetaId))
                }
                val needsUpdate = (existing != null && (isPluginVersionNewer(existing.version, meta.version) || existing.code.isBlank())) ||
                        (existing == null && installNewFromRepos)
                if (needsUpdate) {
                    Triple(meta, existing, namespacedId)
                } else null
            }

            if (toDownload.isEmpty()) continue

            val downloaded = coroutineScope {
                toDownload.map { (meta, existing, _) ->
                    async(Dispatchers.IO) {
                        val scriptUrl = resolveRemoteHttpsPluginUrl(manifestUrl, meta.filename)
                            ?: return@async null
                        try {
                            val scriptResponse = fetchHttpsPluginResource(scriptUrl, noCacheHeaders, MAX_PLUGIN_SCRIPT_BYTES)
                            if (scriptResponse != null && scriptResponse.status in 200..299 && scriptResponse.body.isNotBlank() && isValidJsPluginCode(scriptResponse.body)) {
                                Triple(meta, existing, scriptResponse.body)
                            } else null
                        } catch (e: Exception) {
                            android.util.Log.w("JsPluginStorage", "Failed to download update for ${meta.name} ($scriptUrl): ${e.message}")
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (downloaded.isEmpty()) continue

            mutex.withLock {
                val updatedScrapers = _scrapersFlow.value.toMutableList()
                var updatedInRepo = 0

                for ((meta, existing, code) in downloaded) {
                    val cleanScraperId = runCatching {
                        requireSafeStorageSegment(meta.id.substringAfter(":"), "pluginId")
                    }.getOrNull() ?: continue
                    val namespacedId = getStorageKey(repoId, cleanScraperId)
                    val codeFile = getPluginScriptFile(repoId, cleanScraperId)
                    writeTextAtomically(codeFile, code)

                    val existingIndex = updatedScrapers.indexOfFirst {
                        it.id == namespacedId || (it.canonicalRepoId == repoId && (it.id == cleanScraperId || it.id.substringAfter(":") == cleanScraperId))
                    }
                    val preservedEnabled = existing?.enabled ?: (
                        if (existingIndex >= 0) updatedScrapers[existingIndex].enabled
                        else shouldAutoEnableScraper(cleanScraperId, meta.contentLanguage, code, manifestUrl, meta.enabled)
                    )
                    val item = PluginScraper(
                        id = namespacedId,
                        repositoryUrl = manifestUrl,
                        repoId = repoId,
                        name = meta.name,
                        description = meta.description ?: "",
                        version = meta.version,
                        filename = meta.filename,
                        supportedTypes = meta.supportedTypes,
                        enabled = preservedEnabled,
                        hasSettings = meta.hasSettings,
                        logo = meta.logo,
                        formats = meta.formats,
                        code = code,
                        contentLanguage = meta.contentLanguage ?: emptyList()
                    )

                    if (existingIndex >= 0) {
                        updatedScrapers[existingIndex] = item
                    } else {
                        updatedScrapers.add(item)
                    }

                    com.bynge.core.registry.PluginRegistry.Default.registerPlugin(JsUniversalPlugin(item))
                    com.bynge.core.registry.PluginRegistry.Default.setPluginEnabled(item.name, preservedEnabled)
                    android.util.Log.i("JsPluginStorage", "Auto-updated plugin ${meta.name}: ${existing?.version ?: "none"} -> ${meta.version}")
                    updatedInRepo++
                }

                if (updatedInRepo > 0) {
                    val distinctUpdated = updatedScrapers.distinctBy { it.id }
                    writeTextAtomically(scrapersMetadataFile, json.encodeToString(distinctUpdated))
                    _scrapersFlow.value = distinctUpdated
                    totalUpdatedCount += updatedInRepo
                }
            }
        }

        totalUpdatedCount
    }

    companion object {
        @Volatile
        private var instance: JsPluginStorage? = null

        fun getInstance(context: Context): JsPluginStorage {
            return instance ?: synchronized(this) {
                instance ?: JsPluginStorage(context.applicationContext).also { instance = it }
            }
        }

        fun getInstanceOrNull(): JsPluginStorage? = instance

        fun getStorageKey(repoId: String, scraperId: String): String {
            val cleanRepo = repoId.ifBlank { "local" }
            val cleanId = scraperId.substringAfter(":")
            return "$cleanRepo:$cleanId"
        }
    }
}
