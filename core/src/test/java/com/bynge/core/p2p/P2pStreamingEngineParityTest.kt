package com.bynge.core.p2p

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class P2pStreamingEngineParityTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun safeRelocateFileMovesAndVerifiesWithoutDeletingDestinationFirst() {
        val dir = tempFolder.newFolder("relocate")
        val src = File(dir, "payload.mkv")
        val dst = File(dir, "final.mkv")
        val content = ByteArray(4096) { (it % 251).toByte() }
        src.writeBytes(content)
        dst.writeBytes(byteArrayOf(1, 2, 3))

        safeRelocateFile(src, dst)

        assertTrue(dst.exists())
        assertEquals(content.size.toLong(), dst.length())
        assertTrue(content.contentEquals(dst.readBytes()))
        assertFalse(src.exists())
    }

    @Test
    fun safeRelocateFilePreservesExistingDestinationWhenSourceMissing() {
        val dir = tempFolder.newFolder("missing")
        val src = File(dir, "missing.mkv")
        val dst = File(dir, "existing.mkv")
        val original = "keep-me".toByteArray()
        dst.writeBytes(original)

        var threw = false
        try {
            safeRelocateFile(src, dst)
        } catch (_: IOException) {
            threw = true
        }

        assertTrue(threw)
        assertTrue(dst.exists())
        assertTrue(original.contentEquals(dst.readBytes()))
    }

    @Test
    fun uploadGateBlocksSeedingOnMeteredOrDisabledSetting() {
        assertTrue(isUploadAllowed(userUploadSetting = true, isUnmetered = true))
        assertFalse(isUploadAllowed(userUploadSetting = true, isUnmetered = false))
        assertFalse(isUploadAllowed(userUploadSetting = false, isUnmetered = true))
        assertFalse(isUploadAllowed(userUploadSetting = false, isUnmetered = false))
    }

    @Test
    fun acceptedLoopbackStatusAllows2xxAnd206Only() {
        assertTrue(isAcceptedLoopbackStatus(200, isSuccessful = true))
        assertTrue(isAcceptedLoopbackStatus(206, isSuccessful = false))
        assertFalse(isAcceptedLoopbackStatus(404, isSuccessful = false))
        assertFalse(isAcceptedLoopbackStatus(416, isSuccessful = false))
    }

    @Test
    fun resolveContainedPayloadFileRejectsTraversalAndWindowsDrive() {
        val payloadDir = tempFolder.newFolder("payload")
        assertNull(resolveContainedPayloadFile(payloadDir, "../../outside.mkv"))
        assertNull(resolveContainedPayloadFile(payloadDir, "/etc/passwd"))
        assertNull(resolveContainedPayloadFile(payloadDir, "C:\\Windows\\win.ini"))
        val ok = resolveContainedPayloadFile(payloadDir, "sub/movie.mkv")
        assertTrue(ok != null && ok.name == "movie.mkv")
    }

    @Test
    fun knownTorrentIdsHelpersStayThreadSafeAndConsistent() {
        P2pStreamingEngine.clearKnownTorrentIds()
        val threads = (1..8).map { idx ->
            Thread {
                repeat(25) { iter ->
                    P2pStreamingEngine.recordKnownTorrentId("hash_${idx}_$iter")
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertEquals(200, P2pStreamingEngine.knownTorrentIdsSnapshot().size)
        P2pStreamingEngine.clearKnownTorrentIds()
        assertTrue(P2pStreamingEngine.knownTorrentIdsSnapshot().isEmpty())
    }
}
