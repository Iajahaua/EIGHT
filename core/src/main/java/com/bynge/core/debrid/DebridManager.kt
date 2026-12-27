package com.bynge.core.debrid

import com.bynge.core.model.StreamSource

/**
 * High-level broker managing Debrid services across Euthopiar.
 */
class DebridManager(
    private val realDebridClient: RealDebridClient = RealDebridClient(),
    private val allDebridClient: AllDebridClient = AllDebridClient(),
    private val torBoxClient: TorBoxClient = TorBoxClient()
) {

    suspend fun verifyAccount(providerType: DebridProviderType, apiKey: String): Result<DebridAccountInfo> {
        if (apiKey.isBlank()) return Result.failure(IllegalArgumentException("API key cannot be empty"))
        return when (providerType) {
            DebridProviderType.REAL_DEBRID -> {
                realDebridClient.getUserInfo(apiKey).map { user ->
                    DebridAccountInfo(
                        provider = "Real-Debrid",
                        username = user.username,
                        isPremium = user.isPremium,
                        expirationDate = user.expiration,
                        points = user.points
                    )
                }
            }
            DebridProviderType.ALL_DEBRID -> {
                allDebridClient.getUserInfo(apiKey).map { user ->
                    DebridAccountInfo(
                        provider = "AllDebrid",
                        username = user.username,
                        isPremium = user.isPremium,
                        expirationDate = null
                    )
                }
            }
            DebridProviderType.TORBOX -> {
                torBoxClient.getUserInfo(apiKey).map { user ->
                    DebridAccountInfo(
                        provider = "TorBox",
                        username = user.email,
                        isPremium = user.plan > 0,
                        expirationDate = null
                    )
                }
            }
            DebridProviderType.NONE -> Result.failure(IllegalArgumentException("Debrid is disabled"))
        }
    }

    suspend fun resolveStream(
        providerType: DebridProviderType,
        apiKey: String,
        linkOrMagnet: String,
        fileIdx: Int? = null,
        season: Int? = null,
        episode: Int? = null,
        originalResolutionLabel: String? = null,
        originalQuality: String? = null
    ): Result<StreamSource> {
        if (apiKey.isBlank()) return Result.failure(IllegalArgumentException("API key is blank"))
        return when (providerType) {
            DebridProviderType.REAL_DEBRID -> {
                val trimmed = linkOrMagnet.trim()
                val isMagnetScheme = trimmed.startsWith("magnet:", ignoreCase = true)
                val isTorrentScheme = trimmed.startsWith("torrent://", ignoreCase = true) ||
                        trimmed.startsWith("torrent:", ignoreCase = true)
                val isBareHash = ((trimmed.length == 40 || trimmed.length == 64) && trimmed.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) ||
                        (trimmed.length == 32 && trimmed.all { it.uppercaseChar() in 'A'..'Z' || it in '2'..'7' })
                val isMagnet = isMagnetScheme || isTorrentScheme || isBareHash

                val effectiveMagnet = normalizeToMagnetUri(trimmed)
                val effectiveFileIdx = fileIdx ?: if (isTorrentScheme) {
                    val path = if (trimmed.startsWith("torrent://", ignoreCase = true)) {
                        trimmed.substring("torrent://".length).substringBefore('?')
                    } else {
                        trimmed.substring("torrent:".length).substringBefore('?')
                    }
                    if ('/' in path) path.substringAfter('/').trim().toIntOrNull() else null
                } else null

                val unrestrictResult = if (isMagnet) {
                    realDebridClient.unrestrictMagnet(apiKey, effectiveMagnet, effectiveFileIdx, season, episode)
                } else {
                    realDebridClient.unrestrictLink(apiKey, trimmed)
                }

                unrestrictResult.map { resp ->
                    val resolvedLabel = originalResolutionLabel?.takeIf { it.isNotBlank() && !it.equals("Auto", ignoreCase = true) } ?: "1080p FHD"
                    val resolvedQuality = originalQuality?.takeIf { it.isNotBlank() && !it.equals("Auto", ignoreCase = true) }
                        ?: originalResolutionLabel?.takeIf { it.isNotBlank() && !it.equals("Auto", ignoreCase = true) }
                        ?: "1080p"
                    StreamSource(
                        url = resp.download.ifBlank { resp.link },
                        serverName = "Real-Debrid (${resp.host.ifBlank { "High-Speed CDN" }})",
                        resolutionLabel = resolvedLabel,
                        quality = resolvedQuality,
                        isM3u8 = resp.download.contains(".m3u8"),
                        headers = mapOf("User-Agent" to "BYNGE/1.0")
                    )
                }
            }
            else -> Result.failure(UnsupportedOperationException("Stream resolving for $providerType not yet available"))
        }
    }

    data class ActiveDebridProvider(
        val type: DebridProviderType,
        val enabled: Boolean = true
    )

    private val activeProviders = mutableListOf<ActiveDebridProvider>()

    fun getActiveProviders(): List<ActiveDebridProvider> = synchronized(this) { activeProviders.toList() }

    fun setActiveProviders(providers: List<ActiveDebridProvider>) = synchronized(this) {
        activeProviders.clear()
        activeProviders.addAll(providers)
    }

    fun hasActiveDebrid(): Boolean = synchronized(this) {
        activeProviders.any { it.enabled }
    }

    companion object {
        @Volatile
        private var instance: DebridManager? = null

        fun getInstance(): DebridManager {
            return instance ?: synchronized(this) {
                instance ?: DebridManager().also { instance = it }
            }
        }

        internal fun normalizeToMagnetUri(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.startsWith("magnet:", ignoreCase = true)) return trimmed
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                return trimmed
            }
            val stripped = when {
                trimmed.startsWith("torrent://", ignoreCase = true) -> trimmed.substring("torrent://".length)
                trimmed.startsWith("torrent:", ignoreCase = true) -> trimmed.substring("torrent:".length)
                else -> trimmed
            }.substringBefore('/').substringBefore('?').trim()
            if (stripped.isEmpty()) return trimmed
            val isV2Hex = stripped.length == 64 && stripped.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }
            val xt = if (isV2Hex) "urn:btmh:1220:$stripped" else "urn:btih:$stripped"
            return "magnet:?xt=$xt"
        }

        fun getActiveProviders(): List<ActiveDebridProvider> = getInstance().getActiveProviders()
        fun hasActiveDebrid(): Boolean = getInstance().hasActiveDebrid()
    }
}
