package com.bynge.core.util

import com.bynge.core.model.EpisodeItem
import com.bynge.core.model.MediaDetail
import com.bynge.core.model.MediaType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

class TmdbBridgeOngoingAndCompatTest {

    private val compatJson = Json { ignoreUnknownKeys = true; isLenient = true }

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
    }

    @Test
    fun isOngoingSeriesStatusDistinguishesEndedFromReturning() {
        assertTrue(TmdbBridge.isOngoingSeriesStatus(null))
        assertTrue(TmdbBridge.isOngoingSeriesStatus(""))
        assertTrue(TmdbBridge.isOngoingSeriesStatus("Returning Series"))
        assertTrue(TmdbBridge.isOngoingSeriesStatus("In Production"))
        assertFalse(TmdbBridge.isOngoingSeriesStatus("Ended"))
        assertFalse(TmdbBridge.isOngoingSeriesStatus("ended"))
        assertFalse(TmdbBridge.isOngoingSeriesStatus("Canceled"))
    }

    @Test
    fun legacySerializedSnapshotsWithoutNewFieldsDeserializeCleanly() {
        val legacyEpisodeDetailJson = """
            {"episodeNumber":1,"name":"Pilot","overview":"Intro","stillUrl":null,"duration":"45m"}
        """.trimIndent()
        val epDetail = compatJson.decodeFromString(TmdbBridge.EpisodeDetail.serializer(), legacyEpisodeDetailJson)
        assertEquals("Pilot", epDetail.name)
        assertNull(epDetail.airDate)

        val legacyEpisodeItemJson = """
            {"id":"1:1:1","title":"Pilot","seasonNumber":1,"episodeNumber":1,"data":"1:1:1"}
        """.trimIndent()
        val epItem = compatJson.decodeFromString(EpisodeItem.serializer(), legacyEpisodeItemJson)
        assertEquals("Pilot", epItem.title)
        assertNull(epItem.airDate)

        val legacyMediaDetailJson = """
            {"id":"999","title":"Show","url":"","posterUrl":null,"backdropUrl":null,"type":"TV_SERIES","year":2025,"synopsis":"Bio"}
        """.trimIndent()
        val detail = compatJson.decodeFromString(MediaDetail.serializer(), legacyMediaDetailJson)
        assertEquals(MediaType.TV_SERIES, detail.type)
        assertNull(detail.status)
    }

    @Test
    fun revalidateSkipsEndedShowsAndRespectsCooldown() = runBlocking {
        val networkCalls = AtomicInteger(0)
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                networkCalls.incrementAndGet()
                val url = chain.request().url.encodedPath
                val body = when {
                    url.endsWith("/3/tv/77777") -> """
                        {
                          "id": 77777,
                          "name": "Completed Classic",
                          "status": "Ended",
                          "first_air_date": "2018-01-01",
                          "last_air_date": "2022-05-01",
                          "seasons": [{"season_number": 1, "episode_count": 2, "air_date": "2018-01-01"}],
                          "external_ids": {},
                          "credits": {"cast": [], "crew": []},
                          "videos": {"results": []},
                          "recommendations": {"results": []},
                          "images": {"logos": []}
                        }
                    """.trimIndent()
                    url.endsWith("/3/tv/88888") -> """
                        {
                          "id": 88888,
                          "name": "Ongoing Hit",
                          "status": "Returning Series",
                          "first_air_date": "2025-01-01",
                          "next_episode_to_air": {"air_date": "2025-02-01"},
                          "seasons": [{"season_number": 1, "episode_count": 2, "air_date": "2025-01-01"}],
                          "external_ids": {},
                          "credits": {"cast": [], "crew": []},
                          "videos": {"results": []},
                          "recommendations": {"results": []},
                          "images": {"logos": []}
                        }
                    """.trimIndent()
                    url.endsWith("/3/tv/88888/season/1") -> """
                        {
                          "episodes": [
                            {"episode_number": 1, "name": "Ep 1", "air_date": "2025-01-01"},
                            {"episode_number": 2, "name": "Ep 2", "air_date": "2025-02-01"}
                          ]
                        }
                    """.trimIndent()
                    else -> "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        // 1. Ended series fetched once -> subsequent revalidateOngoingDetailsAndSeasonIfStale makes 0 network calls
        val endedMeta = TmdbBridge.fetchEnrichedDetails(mockClient, "77777", isTv = true, providerName = "tmdb", apiKey = "")
        assertNotNull(endedMeta)
        assertEquals("Ended", endedMeta?.tmdbStatus)
        val callsAfterInitial = networkCalls.get()

        val endedReval = TmdbBridge.revalidateOngoingDetailsAndSeasonIfStale(mockClient, "77777", seasonNumber = 1, apiKey = "")
        assertNull(endedReval.first)
        assertNull(endedReval.second)
        assertEquals("Ended show must not trigger network revalidation", callsAfterInitial, networkCalls.get())

        // 2. Ongoing series just fetched -> 15-min cooldown prevents immediate hammering even if next_episode_to_air <= today
        val ongoingMeta = TmdbBridge.fetchEnrichedDetails(mockClient, "88888", isTv = true, providerName = "tmdb", apiKey = "")
        val ongoingSeason = TmdbBridge.fetchTmdbSeasons(mockClient, "88888", listOf(1), apiKey = "")
        assertEquals("Returning Series", ongoingMeta?.tmdbStatus)
        assertEquals("2025-02-01", ongoingSeason[1]?.get(2)?.airDate)
        val callsAfterOngoingWarm = networkCalls.get()

        val immediateReval = TmdbBridge.revalidateOngoingDetailsAndSeasonIfStale(mockClient, "88888", seasonNumber = 1, apiKey = "")
        assertNull(immediateReval.first)
        assertNull(immediateReval.second)
        assertEquals("15-min cooldown must prevent back-to-back TMDB calls", callsAfterOngoingWarm, networkCalls.get())
    }
}
