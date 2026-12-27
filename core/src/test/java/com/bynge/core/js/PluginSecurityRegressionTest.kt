package com.bynge.core.js

import com.bynge.core.js.crypto.MAX_PLUGIN_PBKDF2_ITERATIONS
import com.bynge.core.js.crypto.MAX_PLUGIN_PBKDF2_KEY_BITS
import com.bynge.core.js.crypto.MAX_PLUGIN_RANDOM_BYTES
import com.bynge.core.js.crypto.pluginGetRandomValues
import com.bynge.core.js.crypto.pluginPbkdf2
import com.bynge.core.js.network.rewritePluginFetchUrl
import com.bynge.core.js.network.scrubApiKeyFromUrl
import com.bynge.core.js.network.validatePluginFetchUrl
import com.bynge.core.network.PlayerPlaybackNetworking
import com.bynge.core.p2p.resolveContainedPayloadFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.cert.X509Certificate

class PluginSecurityRegressionTest {

    @Test
    fun playerPlaybackNetworkingUsesDefaultTlsVerification() {
        val fieldNames = PlayerPlaybackNetworking.javaClass.declaredFields.map { it.name }.toSet()
        assertFalse("trustAllManager must be removed", fieldNames.contains("trustAllManager"))
        assertFalse("custom trust-all sslSocketFactory must be removed", fieldNames.contains("sslSocketFactory"))

        val client = PlayerPlaybackNetworking.playbackHttpClient
        assertEquals(
            "Default OkHostnameVerifier must be active",
            "OkHostnameVerifier",
            client.hostnameVerifier.javaClass.simpleName
        )

        val trustManager = client.x509TrustManager
        assertNotNull(trustManager)
        var rejected = false
        try {
            trustManager?.checkServerTrusted(emptyArray<X509Certificate>(), "RSA")
        } catch (_: Exception) {
            rejected = true
        }
        assertTrue("Default trust manager must reject empty certificate chain", rejected)
    }

    @Test
    fun fetchBridgeBlocksTmdbApiKeyExfiltrationViaSubstrings() {
        val fakeKey = "SECRET_TEST_KEY_123"
        val worker = "https://euthopiar-vault.sehgalvansh716.workers.dev/3"

        val maliciousUrls = listOf(
            "https://evil.com/?q=api.themoviedb.org/3/movie/550",
            "https://api.themoviedb.org.evil.com/3/movie/550",
            "https://evil.com/api.themoviedb.org/3/movie/550",
            "https://api.themoviedb.org/3evil/movie/550",
            "https://api.themoviedb.org/settings?foo=bar"
        )
        for (bad in maliciousUrls) {
            val rewritten = rewritePluginFetchUrl(bad, apiKey = fakeKey, workerBaseUrl = worker)
            assertFalse("Must not classify $bad as TMDB", rewritten.isTmdb)
            assertFalse("Must not inject key into $bad", rewritten.injectedKey)
            assertFalse("Must not leak key in $bad", rewritten.url.contains(fakeKey))
            assertEquals(bad, rewritten.url)
        }

        val valid = rewritePluginFetchUrl(
            "https://api.themoviedb.org/3/movie/550?language=en-US",
            apiKey = fakeKey,
            workerBaseUrl = worker
        )
        assertTrue(valid.isTmdb)
        assertTrue(valid.injectedKey)
        assertTrue(valid.url.startsWith("$worker/movie/550"))
        assertTrue(valid.url.contains("api_key=$fakeKey"))

        val scrubbed = scrubApiKeyFromUrl(valid.url)
        assertFalse("Returned URL must not leak injected api_key", scrubbed.contains(fakeKey))
        assertFalse(scrubbed.contains("api_key="))
    }

    @Test
    fun fetchBridgeBlocksPrivateLoopbackLanAndNonHttpSchemes() {
        val blocked = listOf(
            "",
            "file:///etc/passwd",
            "ftp://example.com/file",
            "javascript:alert(1)",
            "content://com.android.providers/test",
            "http://127.0.0.1/admin",
            "http://localhost:8080/status",
            "http://sub.localhost/test",
            "http://printer.local/info",
            "http://singlelabel/path",
            "http://0.0.0.0/",
            "http://10.0.0.1/internal",
            "http://172.16.0.5/internal",
            "http://192.168.1.1/router",
            "http://169.254.169.254/latest/meta-data/",
            "http://100.64.0.1/cgnat",
            "http://127.0.0.1.evil.com/",
            "http://[::1]/",
            "http://[::ffff:127.0.0.1]/",
            "http://[fc00::1]/",
            "http://[fe80::1]/"
        )
        for (url in blocked) {
            assertNull("Expected blocked URL: $url", validatePluginFetchUrl(url))
        }

        assertNotNull(validatePluginFetchUrl("https://example.com/api/streams"))
        assertNotNull(validatePluginFetchUrl("http://cdn.example.org:8080/video.mp4"))
    }

    @Test
    fun officialRepoCheckRejectsSpoofedSubstrings() {
        assertTrue(isOfficialEuthopiarRepo(OFFICIAL_EUTHOPIAR_REPO_URL))
        assertTrue(isOfficialEuthopiarRepo("  https://RAW.GITHUBUSERCONTENT.COM/TheARCreactorGUY/Plugins/refs/heads/main/manifest.json  "))

        val spoofed = listOf(
            "https://evil.com/thearcreactorguy/plugins/main/manifest.json",
            "https://raw.githubusercontent.com.evil.com/TheARCreactorGUY/Plugins/main/manifest.json",
            "http://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json",
            "https://raw.githubusercontent.com/attacker/repo/main/manifest.json?ref=thearcreactorguy/plugins",
            "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/..%2fother/manifest.json"
        )
        for (url in spoofed) {
            assertFalse("Spoofed repo URL must be rejected: $url", isOfficialEuthopiarRepo(url))
        }
    }

    @Test
    fun jsPluginStorageGuardsPathTraversalAndEnforcesHttps() {
        val unsafeSegments = listOf("", " ", ".", "..", "../evil", "a/b", "a\\b", "foo..bar", "ok\u0000bad")
        for (bad in unsafeSegments) {
            var threw = false
            try {
                requireSafeStorageSegment(bad, "pluginId")
            } catch (_: SecurityException) {
                threw = true
            }
            assertTrue("Expected SecurityException for segment '$bad'", threw)
        }
        assertEquals("my-plugin_1.0", requireSafeStorageSegment("my-plugin_1.0", "pluginId"))

        val tmpRoot = Files.createTempDirectory("bynge_plugins_test").toFile()
        try {
            val safe = resolveContainedFile(tmpRoot, "repo_abc", "scraper.js")
            assertTrue(safe.path.startsWith(tmpRoot.canonicalFile.path))

            var escaped = false
            try {
                resolveContainedFile(tmpRoot, "repo_abc", "..", "..", "escape.js")
            } catch (_: SecurityException) {
                escaped = true
            }
            assertTrue("Traversal must throw SecurityException", escaped)
        } finally {
            tmpRoot.deleteRecursively()
        }

        val manifest = "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json"
        assertEquals(
            "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/providers/a.js",
            resolveRemoteHttpsPluginUrl(manifest, "providers/a.js")
        )
        assertNull(resolveRemoteHttpsPluginUrl("http://example.com/manifest.json", "a.js"))
        assertNull(resolveRemoteHttpsPluginUrl(manifest, "http://example.com/a.js"))
        assertNull(resolveRemoteHttpsPluginUrl(manifest, "file:///etc/passwd"))
        assertNull(resolveRemoteHttpsPluginUrl(manifest, "https://127.0.0.1/a.js"))
    }

    @Test
    fun p2pLocatePayloadBlocksPathTraversal() {
        val tmpRoot = Files.createTempDirectory("bynge_p2p_test").toFile()
        try {
            val payloadDir = File(tmpRoot, "payload/abc123").apply { mkdirs() }
            val insideFile = resolveContainedPayloadFile(payloadDir, "subdir/movie.mkv")
            assertNotNull(insideFile)
            assertTrue(insideFile!!.path.startsWith(payloadDir.canonicalFile.path))

            assertNull(resolveContainedPayloadFile(payloadDir, "../outside.mp4"))
            assertNull(resolveContainedPayloadFile(payloadDir, "..\\outside.mp4"))
            assertNull(resolveContainedPayloadFile(payloadDir, "subdir/../../outside.mp4"))
            assertNull(resolveContainedPayloadFile(payloadDir, "/etc/passwd"))
            assertNull(resolveContainedPayloadFile(payloadDir, "\\Windows\\win.ini"))
            assertNull(resolveContainedPayloadFile(payloadDir, "C:\\Windows\\win.ini"))
            assertNull(resolveContainedPayloadFile(payloadDir, "movie\u0000.mkv"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun pluginCryptoCapsMemoryAndCpuBombVectors() {
        assertEquals(MAX_PLUGIN_RANDOM_BYTES, pluginGetRandomValues(MAX_PLUGIN_RANDOM_BYTES).size)
        assertThrowsIllegalArg { pluginGetRandomValues(MAX_PLUGIN_RANDOM_BYTES + 1) }
        assertThrowsIllegalArg { pluginGetRandomValues(-1) }

        val derived = pluginPbkdf2(
            password = "pw".toByteArray(),
            salt = "salt".toByteArray(),
            iterations = 10,
            keySizeBits = 256,
            algorithm = "SHA256"
        )
        assertEquals(32, derived.size)

        assertThrowsIllegalArg {
            pluginPbkdf2("pw".toByteArray(), "salt".toByteArray(), MAX_PLUGIN_PBKDF2_ITERATIONS + 1, 256, "SHA256")
        }
        assertThrowsIllegalArg {
            pluginPbkdf2("pw".toByteArray(), "salt".toByteArray(), 0, 256, "SHA256")
        }
        assertThrowsIllegalArg {
            pluginPbkdf2("pw".toByteArray(), "salt".toByteArray(), 10, MAX_PLUGIN_PBKDF2_KEY_BITS + 8, "SHA256")
        }
        assertThrowsIllegalArg {
            pluginPbkdf2("pw".toByteArray(), "salt".toByteArray(), 10, 0, "SHA256")
        }
        assertThrowsIllegalArg {
            pluginPbkdf2("pw".toByteArray(), "salt".toByteArray(), 10, 13, "SHA256")
        }
    }

    private fun assertThrowsIllegalArg(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected IllegalArgumentException", threw)
    }
}
