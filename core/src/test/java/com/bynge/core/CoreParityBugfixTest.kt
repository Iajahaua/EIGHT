package com.bynge.core

import com.bynge.core.addons.AddonManifestParser
import com.bynge.core.debrid.DebridManager
import com.bynge.core.debrid.RealDebridClient
import com.bynge.core.debrid.RealDebridTorrentFile
import com.bynge.core.model.ContentRegionPreset
import com.bynge.core.model.MediaType
import com.bynge.core.streams.StreamsRepository
import com.bynge.core.util.TmdbBridge
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CoreParityBugfixTest {

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPresets = listOf(ContentRegionPreset.GLOBAL)
        StreamsRepository.clear()
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPresets = listOf(ContentRegionPreset.GLOBAL)
        StreamsRepository.clear()
    }

    @Test
    fun testStreamsRepositoryTreatsAnimeAsEpisodicAndClearResetsLastLoadedKey() {
        assertTrue(StreamsRepository.isEpisodic("anime"))
        assertTrue(StreamsRepository.isEpisodic("ANIME"))
        assertTrue(StreamsRepository.isEpisodic("series"))
        assertTrue(StreamsRepository.isEpisodic("tv"))
        assertFalse(StreamsRepository.isEpisodic("movie"))
        assertFalse(StreamsRepository.isEpisodic("live"))

        val lastLoadedField = StreamsRepository::class.java.getDeclaredField("lastLoadedKey").apply {
            isAccessible = true
        }
        lastLoadedField.set(StreamsRepository, "stale::key")
        StreamsRepository.clear()
        assertNull("clear() must reset lastLoadedKey", lastLoadedField.get(StreamsRepository))
    }

    @Test
    fun testTmdbBridge404FlipUsesResolvedEndpointForAllFieldsAndIdCache() = runBlocking {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("omdbapi.com") -> 404 to "{}"
                    url.contains("/3/movie/12345") -> 404 to """{"status_code":34,"status_message":"Not found"}"""
                    url.contains("/3/tv/12345") -> 200 to """
                        {
                          "id": 12345,
                          "name": "Flipped Series",
                          "first_air_date": "2020-05-01",
                          "vote_average": 8.5,
                          "vote_count": 500,
                          "genres": [{"id": 18, "name": "Drama"}],
                          "external_ids": {"imdb_id": "tt9991234"},
                          "content_ratings": {
                            "results": [{"iso_3166_1": "US", "rating": "TV-MA"}]
                          },
                          "release_dates": {
                            "results": [{"iso_3166_1": "US", "release_dates": [{"certification": "WRONG-MOVIE-CERT"}]}]
                          },
                          "credits": {"cast": [], "crew": []},
                          "created_by": [{"name": "Series Creator"}],
                          "seasons": [
                            {"season_number": 1, "episode_count": 10, "name": "Season 1", "air_date": "2020-05-01"},
                            {"season_number": 2, "episode_count": 8, "name": "Season 2", "air_date": "2022-05-01"}
                          ],
                          "videos": {"results": []},
                          "recommendations": {
                            "results": [
                              {"id": 67890, "name": "Recommended Show", "first_air_date": "2021-01-01", "vote_average": 7.9, "vote_count": 100}
                            ]
                          },
                          "images": {"logos": []}
                        }
                    """.trimIndent()
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Not Found")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val meta = TmdbBridge.fetchEnrichedDetails(
            client = mockClient,
            tmdbId = "12345",
            isTv = false,
            providerName = "tmdb",
            apiKey = ""
        )
        assertNotNull(meta)
        assertEquals("TV-MA", meta!!.contentRating)
        assertEquals(listOf("Series Creator"), meta.directors)
        assertEquals(listOf(1, 2), meta.seasonNumbers)
        assertEquals(1, meta.recommendations.size)
        assertEquals(MediaType.TV_SERIES, meta.recommendations.first().type)

        val imdbCacheField = TmdbBridge::class.java.getDeclaredField("imdbIdCache").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val imdbCache = imdbCacheField.get(TmdbBridge) as Map<String, String>
        assertEquals("tt9991234", imdbCache["tv:12345"])
        assertNull("404 flip must not poison movie:12345 imdb cache", imdbCache["movie:12345"])
    }

    @Test
    fun testTmdbBridgeProgressiveRailsRespectsMultiRegionAndClearAllDiskCache() = runBlocking {
        TmdbBridge.activeRegionPresets = listOf(ContentRegionPreset.GLOBAL, ContentRegionPreset.SOUTH_KOREA)
        val failClient = OkHttpClient.Builder()
            .addInterceptor {
                throw AssertionError("Network must not be called for non-global multi-region preset list")
            }
            .build()

        val rows = TmdbBridge.fetchProgressiveRails(client = failClient, offset = 0, limit = 4, apiKey = "")
        assertTrue(rows.isEmpty())

        TmdbBridge.indianTvSerialsCache.add("99999")
        TmdbBridge.clearAllDiskCache()
        assertTrue(TmdbBridge.indianTvSerialsCache.isEmpty())
    }

    @Test
    fun testDebridManagerNormalizeTorrentSchemeAndV2Hash() {
        assertEquals("magnet:?xt=urn:btih:abc", DebridManager.normalizeToMagnetUri("torrent://abc"))
        assertEquals("magnet:?xt=urn:btih:abc", DebridManager.normalizeToMagnetUri("torrent://abc/1"))
        val v2Hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        assertEquals("magnet:?xt=urn:btmh:1220:$v2Hash", DebridManager.normalizeToMagnetUri("torrent://$v2Hash"))
        assertEquals("https://example.com/file.mkv", DebridManager.normalizeToMagnetUri("https://example.com/file.mkv"))
    }

    @Test
    fun testRealDebridSelectTargetFileIdUsesExactOneBasedMatch() {
        val client = RealDebridClient(pollDelayMs = 0L, maxInfoPolls = 1)
        val files = listOf(
            RealDebridTorrentFile(id = 1, path = "/ep1.mkv", bytes = 100L),
            RealDebridTorrentFile(id = 2, path = "/ep2.mkv", bytes = 100L),
            RealDebridTorrentFile(id = 3, path = "/ep3.mkv", bytes = 100L)
        )
        assertEquals(1, client.selectTargetFileId(files, fileIdx = 0, season = null, episode = null))
        assertEquals(2, client.selectTargetFileId(files, fileIdx = 1, season = null, episode = null))
        assertEquals(3, client.selectTargetFileId(files, fileIdx = 2, season = null, episode = null))
    }

    @Test
    fun testRealDebridUnrestrictMagnetChecksSelectFilesAndPollsEmptyLinks() = runBlocking {
        // 1. selectFiles HTTP 500 must fail
        val failSelectClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("/torrents/addMagnet") -> 200 to """{"id":"tid1","uri":"u"}"""
                    url.contains("/torrents/info/tid1") -> 200 to """{"id":"tid1","status":"waiting_files_selection","files":[{"id":1,"path":"/m.mkv","bytes":1000}],"links":[]}"""
                    url.contains("/torrents/selectFiles/tid1") -> 500 to """{"error":"boom"}"""
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("msg")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val failResult = RealDebridClient(httpClient = failSelectClient, pollDelayMs = 0L, maxInfoPolls = 2)
            .unrestrictMagnet("test_key", "magnet:?xt=urn:btih:abc", fileIdx = 0)
        assertTrue("selectFiles HTTP 500 must return failure", failResult.isFailure)

        // 2. Empty links on first post-select info call polls until link appears
        val infoCalls = AtomicInteger(0)
        val pollingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("/torrents/addMagnet") -> 200 to """{"id":"tid2","uri":"u"}"""
                    url.contains("/torrents/selectFiles/tid2") -> 204 to ""
                    url.contains("/torrents/info/tid2") -> {
                        val call = infoCalls.incrementAndGet()
                        when (call) {
                            1 -> 200 to """{"id":"tid2","status":"waiting_files_selection","files":[{"id":1,"path":"/m.mkv","bytes":1000}],"links":[]}"""
                            2 -> 200 to """{"id":"tid2","status":"downloading","files":[{"id":1,"path":"/m.mkv","bytes":1000}],"links":[]}"""
                            else -> 200 to """{"id":"tid2","status":"downloaded","files":[{"id":1,"path":"/m.mkv","bytes":1000}],"links":["https://real-debrid.com/d/link1"]}"""
                        }
                    }
                    url.contains("/unrestrict/link") -> 200 to """{"id":"u1","filename":"m.mkv","link":"https://real-debrid.com/d/link1","host":"rd","download":"https://cdn.rd.test/m.mkv"}"""
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("msg")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val okResult = RealDebridClient(httpClient = pollingClient, pollDelayMs = 0L, maxInfoPolls = 3)
            .unrestrictMagnet("test_key", "magnet:?xt=urn:btih:abc", fileIdx = 0)
        assertTrue("Expected polling to succeed once links appear: ${okResult.exceptionOrNull()}", okResult.isSuccess)
        assertEquals("https://cdn.rd.test/m.mkv", okResult.getOrNull()!!.download)
        assertEquals(3, infoCalls.get())
    }

    @Test
    fun testAddonManifestParserResolvesRootRelativeLogoToOrigin() {
        val payload = """
            {
              "id": "org.root.logo",
              "name": "Root Logo Addon",
              "version": "1.0.0",
              "logo": "/logo.png",
              "resources": ["stream"],
              "types": ["movie"]
            }
        """.trimIndent()

        val httpsManifest = AddonManifestParser.parse("https://example.com/addon/sub/manifest.json", payload)
        assertEquals("https://example.com/logo.png", httpsManifest.logoUrl)

        val portManifest = AddonManifestParser.parse("http://127.0.0.1:7000/stremio/manifest.json", payload)
        assertEquals("http://127.0.0.1:7000/logo.png", portManifest.logoUrl)
    }

    @Test
    fun testContentRegionPresetLanguageNormalizationFixes() {
        assertEquals("ba", ContentRegionPreset.normalizeLanguageCode("ba"))
        assertEquals("ch", ContentRegionPreset.normalizeLanguageCode("ch"))
        assertEquals("pe", ContentRegionPreset.normalizeLanguageCode("pe"))
        assertEquals("bn", ContentRegionPreset.normalizeLanguageCode("ben"))
        assertEquals("bn", ContentRegionPreset.normalizeLanguageCode("bengali"))
        assertEquals("zh", ContentRegionPreset.normalizeLanguageCode("chi"))
        assertEquals("zh", ContentRegionPreset.normalizeLanguageCode("cn"))
        assertEquals("fa", ContentRegionPreset.normalizeLanguageCode("per"))
        assertEquals("fa", ContentRegionPreset.normalizeLanguageCode("fas"))
    }
}
