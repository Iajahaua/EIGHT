package com.bynge.download

import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.bynge.data.preferences.PreferencesRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadExactMatchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var prefs: PreferencesRepository
    private lateinit var engine: DownloadEngine

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        if (activeNet != null) {
            val caps = ShadowNetworkCapabilities.newInstance()
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            Shadows.shadowOf(cm).setNetworkCapabilities(activeNet, caps)
        }
        DownloadIdAllocator.clearCacheForTest()
        prefs = PreferencesRepository.getInstance(context)
        engine = DownloadEngine(context)
        runBlocking { prefs.setCustomDownloadDir(null) }
    }

    @After
    fun tearDown() {
        runBlocking { prefs.setCustomDownloadDir(null) }
        DownloadIdAllocator.clearCacheForTest()
    }

    @Test
    fun testMatchesDownloadArtifactNameRejectsSubstringCollisions() {
        // Exact matches
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12.mp4", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12.mkv", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12.part", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12_part", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("12.mp4.idx", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("Movie-12.mp4", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("Movie-12.mkv.idx", "12", "12"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("tmdb_1399_s1e1", "tmdb:1399_s1e1", "tmdb_1399_s1e1"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("tmdb_1399_s1e1.part", "tmdb:1399_s1e1", "tmdb_1399_s1e1"))
        assertTrue(DownloadEngine.matchesDownloadArtifactName("tmdb:1399_s1e1.part", "tmdb:1399_s1e1", "tmdb_1399_s1e1"))

        // Substring collisions must NEVER match
        assertFalse(DownloadEngine.matchesDownloadArtifactName("120", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("120.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("212.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("12_s1_e1", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("12_s1e1.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("Movie-120.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("Movie-12_s1e1.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("Movie-212.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("show_12.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("12-extra.mp4", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("tmdb_1399_s1e10", "tmdb:1399_s1e1", "tmdb_1399_s1e1"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("tmdb_1399_s1e10.mp4", "tmdb:1399_s1e1", "tmdb_1399_s1e1"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("", "12", "12"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("12.mp4", "", ""))

        // Title-scoped matching prevents "Other-foo-12.mp4" from matching movie "Movie" id "12"
        assertTrue(DownloadEngine.matchesDownloadArtifactName("Movie-12.mp4", "12", "12", safeTitlePrefix = "Movie"))
        assertFalse(DownloadEngine.matchesDownloadArtifactName("Other-foo-12.mp4", "12", "12", safeTitlePrefix = "Movie"))
    }

    @Test
    fun testRemoveDownloadPreservesSiblingArtifacts() {
        val dir = engine.getDownloadDirectory()
        val target = File(dir, "12.mp4").apply { writeBytes(ByteArray(32)) }
        val siblingNumeric = File(dir, "120.mp4").apply { writeBytes(ByteArray(32)) }
        val siblingEpisode = File(dir, "12_s1_e1").apply {
            mkdirs()
            File(this, "index.m3u8").writeText("#EXTM3U\n")
        }

        try {
            engine.removeDownload("12")
            assertFalse("Target artifact must be deleted", target.exists())
            assertTrue("120.mp4 must NOT be deleted when removing 12", siblingNumeric.exists())
            assertTrue("12_s1_e1 directory must NOT be deleted when removing 12", siblingEpisode.exists())
        } finally {
            target.delete()
            siblingNumeric.delete()
            siblingEpisode.deleteRecursively()
        }
    }

    @Test
    fun testMatchesDownloadItemRejectsSubstringAndPrefixCollisions() {
        val show12Ep1 = DownloadItem(
            id = "12_s1e1",
            mediaId = "12",
            episodeId = "ep1",
            title = "Show 12 Ep 1",
            isTvSeries = true,
            seasonNumber = 1,
            episodeNumber = 1
        )
        val show120Ep1 = DownloadItem(
            id = "120_s1e1",
            mediaId = "120",
            episodeId = "ep10",
            title = "Show 120 Ep 10",
            isTvSeries = true,
            seasonNumber = 1,
            episodeNumber = 10
        )
        val movie12 = DownloadItem(
            id = "12",
            mediaId = "12",
            title = "Movie 12",
            isTvSeries = false
        )

        assertTrue(DownloadRepository.matchesDownloadItem(movie12, "12", null))
        assertFalse(DownloadRepository.matchesDownloadItem(movie12, "1", null))
        assertFalse(DownloadRepository.matchesDownloadItem(show120Ep1, "12", "ep1"))
        assertFalse(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "ep10"))
        assertFalse(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "12_s1e10"))
        assertFalse(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "s1e10"))
        assertTrue(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "ep1"))
        assertTrue(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "12:1:1"))
        assertTrue(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "s1e1"))
        assertTrue(DownloadRepository.matchesDownloadItem(show12Ep1, "12", "12_s1e1"))
    }

    @Test
    fun testReplaceHlsUriAttributeOnlyReplacesQuotedUriValue() {
        val keyLine = """#EXT-X-KEY:METHOD=AES-128,URI="key",KEYFORMAT="key-format",IV=0x01"""
        assertEquals(
            """#EXT-X-KEY:METHOD=AES-128,URI="key_0.bin",KEYFORMAT="key-format",IV=0x01""",
            DownloadEngine.replaceHlsUriAttribute(keyLine, "key_0.bin")
        )

        val mapLine = """#EXT-X-MAP:URI="init.mp4",BYTERANGE="100@0""""
        assertEquals(
            """#EXT-X-MAP:URI="init_1.mp4",BYTERANGE="100@0"""",
            DownloadEngine.replaceHlsUriAttribute(mapLine, "init_1.mp4")
        )

        val singleQuoted = """#EXT-X-KEY:METHOD=AES-128,URI='https://example.com/a?b=1'"""
        assertEquals(
            """#EXT-X-KEY:METHOD=AES-128,URI='key_2.bin'""",
            DownloadEngine.replaceHlsUriAttribute(singleQuoted, "key_2.bin")
        )
    }

    @Test
    fun testSelectHlsVariantUrlParsesExactDimensions() {
        val variants = listOf(
            DownloadEngine.Companion.HlsVariant("https://cdn/4k.m3u8", 12_000_000L, 3840, 2160),
            DownloadEngine.Companion.HlsVariant("https://cdn/1080_wide.m3u8", 5_000_000L, 1920, 800),
            DownloadEngine.Companion.HlsVariant("https://cdn/800x600.m3u8", 1_500_000L, 800, 600),
            DownloadEngine.Companion.HlsVariant("https://cdn/720_wide.m3u8", 2_500_000L, 1280, 534),
            DownloadEngine.Companion.HlsVariant("https://cdn/534x300.m3u8", 600_000L, 534, 300),
            DownloadEngine.Companion.HlsVariant("https://cdn/480.m3u8", 1_000_000L, 854, 480)
        )

        assertEquals(
            "https://cdn/1080_wide.m3u8",
            DownloadEngine.selectHlsVariantUrl(variants, "1080p")
        )
        assertEquals(
            "https://cdn/720_wide.m3u8",
            DownloadEngine.selectHlsVariantUrl(variants, "720p")
        )
        assertEquals(
            "https://cdn/480.m3u8",
            DownloadEngine.selectHlsVariantUrl(variants, "480p")
        )

        // Ensure 800x600 is never misclassified as 1080p and 534x300 is never misclassified as 720p,
        // even if they advertise higher bandwidth than genuine CinemaScope 1080p/720p streams.
        val mislabeledBandwidth1080 = listOf(
            DownloadEngine.Companion.HlsVariant("https://cdn/800x600_hi.m3u8", 9_000_000L, 800, 600),
            DownloadEngine.Companion.HlsVariant("https://cdn/1920x800_real.m3u8", 4_500_000L, 1920, 800)
        )
        assertEquals(
            "https://cdn/1920x800_real.m3u8",
            DownloadEngine.selectHlsVariantUrl(mislabeledBandwidth1080, "1080p")
        )

        val mislabeledBandwidth720 = listOf(
            DownloadEngine.Companion.HlsVariant("https://cdn/534x300_hi.m3u8", 9_000_000L, 534, 300),
            DownloadEngine.Companion.HlsVariant("https://cdn/1280x534_real.m3u8", 2_000_000L, 1280, 534)
        )
        assertEquals(
            "https://cdn/1280x534_real.m3u8",
            DownloadEngine.selectHlsVariantUrl(mislabeledBandwidth720, "720p")
        )

        assertEquals(1920 to 1080, DownloadEngine.parseHlsResolution("#EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080"))
        assertEquals(5_000_000L, DownloadEngine.parseHlsBandwidth("#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=3000000,BANDWIDTH=5000000"))
    }

    @Test
    fun testIsByteDownloadCompleteRequiresExactKnownTotal() {
        assertFalse(DownloadEngine.isByteDownloadComplete(95L, 100L))
        assertFalse(DownloadEngine.isByteDownloadComplete(98L, 100L))
        assertFalse(DownloadEngine.isByteDownloadComplete(101L, 100L))
        assertTrue(DownloadEngine.isByteDownloadComplete(100L, 100L))
        assertFalse(DownloadEngine.isByteDownloadComplete(200_000L, 0L))
        assertFalse(DownloadEngine.isByteDownloadComplete(0L, 0L))
    }

    @Test
    fun testCollisionFreeAllocatorHandlesIdenticalHashCodesAndSeparateNotifyIds() {
        // "Aa" and "BB" both have Java String.hashCode() == 2112
        assertEquals("Aa".hashCode(), "BB".hashCode())

        val pauseAa = EuthopiarDownloadService.pauseRequestCode(context, "Aa")
        val pauseBb = EuthopiarDownloadService.pauseRequestCode(context, "BB")
        val cancelAa = EuthopiarDownloadService.cancelRequestCode(context, "Aa")
        val cancelBb = EuthopiarDownloadService.cancelRequestCode(context, "BB")
        val notifAa = EuthopiarDownloadService.completeNotificationId(context, "Aa")
        val notifBb = EuthopiarDownloadService.completeNotificationId(context, "BB")
        val jobAa = EuthopiarDownloadJobService.jobIdFor(context, "Aa")
        val jobBb = EuthopiarDownloadJobService.jobIdFor(context, "BB")

        assertTrue(pauseAa > 0 && pauseBb > 0 && cancelAa > 0 && cancelBb > 0)
        assertTrue(notifAa > 0 && notifBb > 0 && jobAa >= EuthopiarDownloadJobService.JOB_ID_BASE && jobBb >= EuthopiarDownloadJobService.JOB_ID_BASE)

        assertEquals(4, setOf(pauseAa, pauseBb, cancelAa, cancelBb).size)
        assertNotEquals(notifAa, notifBb)
        assertNotEquals(EuthopiarDownloadService.NOTIFICATION_ID, notifAa)
        assertNotEquals(EuthopiarDownloadService.NOTIFICATION_ID, notifBb)
        assertNotEquals(jobAa, jobBb)

        // Simulate process restart: clearing in-memory cache must reload identical IDs from SharedPreferences
        DownloadIdAllocator.clearCacheForTest()
        assertEquals(pauseAa, EuthopiarDownloadService.pauseRequestCode(context, "Aa"))
        assertEquals(pauseBb, EuthopiarDownloadService.pauseRequestCode(context, "BB"))
        assertEquals(jobAa, EuthopiarDownloadJobService.jobIdFor(context, "Aa"))
        assertEquals(jobBb, EuthopiarDownloadJobService.jobIdFor(context, "BB"))

        // notifyComplete posts distinct notification IDs separate from foreground NOTIFICATION_ID
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        EuthopiarDownloadService.notifyComplete(context, "Movie A", downloadId = "Aa")
        EuthopiarDownloadService.notifyComplete(context, "Movie B", downloadId = "BB")
        assertNotNull(shadowNm.getNotification(notifAa))
        assertNotNull(shadowNm.getNotification(notifBb))
        assertNull(shadowNm.getNotification(EuthopiarDownloadService.NOTIFICATION_ID))
    }

    @Test
    fun testHlsDownloadsMultipleInitMapsAndPreservesKeyFormat() {
        val init0Bytes = "INIT_MAP_ZERO".toByteArray()
        val init1Bytes = "INIT_MAP_ONE".toByteArray()
        val segBytes = "SEGMENT_DATA".toByteArray()
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:4
            #EXT-X-MAP:URI="initA.mp4"
            #EXTINF:4.0,
            seg0.m4s
            #EXT-X-DISCONTINUITY
            #EXT-X-MAP:URI="initB.mp4"
            #EXTINF:4.0,
            seg1.m4s
            #EXT-X-ENDLIST
        """.trimIndent()

        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(isDaemon = true) {
            try {
                while (!server.isClosed) {
                    val sock = try { server.accept() } catch (_: Exception) { break }
                    sock.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val (contentType, body) = when {
                            path.endsWith("playlist.m3u8") -> "application/vnd.apple.mpegurl" to playlist.toByteArray()
                            path.endsWith("initA.mp4") -> "video/mp4" to init0Bytes
                            path.endsWith("initB.mp4") -> "video/mp4" to init1Bytes
                            else -> "video/iso.segment" to segBytes
                        }
                        val out = s.getOutputStream()
                        out.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(Charsets.US_ASCII)
                        )
                        out.write(body)
                        out.flush()
                    }
                }
            } catch (_: Exception) {}
        }

        try {
            val id = "hls_multi_map_test"
            val item = DownloadItem(
                id = id,
                mediaId = id,
                title = "Multi Map",
                streamUrl = "http://127.0.0.1:${server.localPort}/playlist.m3u8",
                isM3u8 = true,
                state = DownloadState.DOWNLOADING
            )
            val latch = CountDownLatch(1)
            var completedPath: String? = null
            var errorMsg: String? = null

            engine.startOrResumeDownload(
                item = item,
                onProgress = { _, _, _, _ -> },
                onCompleted = { path, _ ->
                    completedPath = path
                    latch.countDown()
                },
                onError = { err ->
                    errorMsg = err
                    latch.countDown()
                }
            )

            assertTrue("HLS download timed out", latch.await(15, TimeUnit.SECONDS))
            assertNull("Unexpected error: $errorMsg", errorMsg)
            val indexFile = File(completedPath!!)
            val itemDir = indexFile.parentFile!!
            assertTrue(File(itemDir, "init_0.mp4").exists())
            assertTrue(File(itemDir, "init_1.mp4").exists())
            assertEquals("INIT_MAP_ZERO", File(itemDir, "init_0.mp4").readText())
            assertEquals("INIT_MAP_ONE", File(itemDir, "init_1.mp4").readText())
            val offlinePlaylist = indexFile.readText()
            assertTrue(offlinePlaylist.contains("""URI="init_0.mp4""""))
            assertTrue(offlinePlaylist.contains("""URI="init_1.mp4""""))
            itemDir.deleteRecursively()
        } finally {
            server.close()
            serverThread.join(1000)
        }
    }

    @Test
    fun testHlsFailsCleanlyWhenKeyOrMapReturnsHttpError() {
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128,URI="missing.key",KEYFORMAT="identity"
            #EXTINF:4.0,
            seg0.m4s
            #EXT-X-ENDLIST
        """.trimIndent()

        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(isDaemon = true) {
            try {
                while (!server.isClosed) {
                    val sock = try { server.accept() } catch (_: Exception) { break }
                    sock.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val out = s.getOutputStream()
                        if (path.endsWith("playlist.m3u8")) {
                            val body = playlist.toByteArray()
                            out.write(
                                ("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                    .toByteArray(Charsets.US_ASCII)
                            )
                            out.write(body)
                        } else {
                            out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) {}
        }

        try {
            val id = "hls_missing_key_test"
            val item = DownloadItem(
                id = id,
                mediaId = id,
                title = "Missing Key",
                streamUrl = "http://127.0.0.1:${server.localPort}/playlist.m3u8",
                isM3u8 = true,
                state = DownloadState.DOWNLOADING
            )
            val latch = CountDownLatch(1)
            var completed = false
            var errorMsg: String? = null

            engine.startOrResumeDownload(
                item = item,
                onProgress = { _, _, _, _ -> },
                onCompleted = { _, _ ->
                    completed = true
                    latch.countDown()
                },
                onError = { err ->
                    errorMsg = err
                    latch.countDown()
                }
            )

            assertTrue("HLS error test timed out", latch.await(15, TimeUnit.SECONDS))
            assertFalse("HLS download must not complete when key returns 403", completed)
            assertNotNull("Expected HTTP error message", errorMsg)
            assertTrue("Expected 403 in error message, got: $errorMsg", errorMsg!!.contains("403"))
            File(engine.getDownloadDirectory(), id).deleteRecursively()
        } finally {
            server.close()
            serverThread.join(1000)
        }
    }

    @Test
    fun testHttp416WithTruncated95PercentFileDoesNotMarkComplete() {
        val dir = engine.getDownloadDirectory()
        val id = "partial_416_test"
        val partFile = File(dir, "$id.part").apply { writeBytes(ByteArray(190_000)) }

        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(isDaemon = true) {
            try {
                while (!server.isClosed) {
                    val sock = try { server.accept() } catch (_: Exception) { break }
                    sock.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val out = s.getOutputStream()
                        out.write(
                            ("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */200000\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                                .toByteArray(Charsets.US_ASCII)
                        )
                        out.flush()
                    }
                }
            } catch (_: Exception) {}
        }

        try {
            val item = DownloadItem(
                id = id,
                mediaId = id,
                title = "Truncated 416",
                streamUrl = "http://127.0.0.1:${server.localPort}/video.mp4",
                state = DownloadState.DOWNLOADING
            )
            val latch = CountDownLatch(1)
            var completed = false
            var errorMsg: String? = null

            engine.startOrResumeDownload(
                item = item,
                onProgress = { _, _, _, _ -> },
                onCompleted = { _, _ ->
                    completed = true
                    latch.countDown()
                },
                onError = { err ->
                    errorMsg = err
                    latch.countDown()
                }
            )

            assertTrue("416 test timed out", latch.await(25, TimeUnit.SECONDS))
            assertFalse("Truncated 95% file on HTTP 416 must NOT be marked complete", completed)
            assertNotNull("Expected resumable error on truncated 416", errorMsg)
            assertTrue("Expected resumable error message, got: $errorMsg", errorMsg!!.contains("Waiting for network"))
        } finally {
            partFile.delete()
            server.close()
            serverThread.join(1000)
        }
    }
}
