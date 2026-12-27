package com.bynge.data.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvCompanionSecurityTest {

    @Test
    fun tvPairUriParser_acceptsAllSupportedSchemes() {
        val schemes = listOf("euthopiar-tv", "bynge-tv", "eight-tv", "BYNGE-TV", "Eight-TV")
        for (scheme in schemes) {
            val uri = "$scheme://pair?host=192.168.1.42&port=47831&pin=123456&name=Living%20Room%20TV"
            val parsed = TvPairUriParser.parse(uri)
            assertEquals(
                "Expected valid parse for scheme $scheme",
                TvPairUriData(
                    host = "192.168.1.42",
                    port = 47831,
                    pin = "123456",
                    tvName = "Living Room TV"
                ),
                parsed
            )
        }
    }

    @Test
    fun tvPairUriParser_rejectsUnsupportedSchemesAndInvalidPayloads() {
        assertNull(TvPairUriParser.parse("evil-tv://pair?host=192.168.1.42&pin=123456"))
        assertNull(TvPairUriParser.parse("https://pair?host=192.168.1.42&pin=123456"))
        assertNull(TvPairUriParser.parse("bynge-tv://other?host=192.168.1.42&pin=123456"))
        assertNull(TvPairUriParser.parse("eight-tv://pair?host=192.168.1.42&pin=12345"))
        assertNull(TvPairUriParser.parse("eight-tv://pair?pin=123456"))
    }

    @Test
    fun reconcileDiscoveredDeviceWithSaved_rejectsSameNameDifferentIdHijack() {
        // Legacy saved entry whose ID was stored as host:port
        val legacySaved = TvDevice(
            id = "192.168.1.40:47831",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = true,
            lastSeenMs = 1_000L
        )
        // Attacker TV on a different IP advertising the same friendly name
        val rogueSameNameDifferentId = TvDevice(
            id = "rogue-tv-uuid",
            name = "living room tv",
            host = "192.168.1.99",
            port = 47831,
            isPaired = false,
            lastSeenMs = 2_000L
        )
        val result1 = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(
            discovered = rogueSameNameDifferentId,
            saved = legacySaved
        )
        assertFalse(result1.device.isPaired)
        assertNull(result1.updatedSavedTv)

        // Attacker TV spoofing the legacy host:port string as its ID from another IP
        val rogueSpoofedHostPortId = TvDevice(
            id = "192.168.1.40:47831",
            name = "Living Room TV",
            host = "192.168.1.99",
            port = 47831,
            isPaired = false,
            lastSeenMs = 2_000L
        )
        val result2 = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(
            discovered = rogueSpoofedHostPortId,
            saved = legacySaved
        )
        assertFalse(result2.device.isPaired)
        assertNull(result2.updatedSavedTv)

        // Different immutable TV ID even if DHCP reassigned it to the old IP:port
        val savedImmutable = TvDevice(
            id = "tv-real-uuid",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = true,
            lastSeenMs = 1_000L
        )
        val rogueAtOldIp = TvDevice(
            id = "tv-rogue-uuid",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = false,
            lastSeenMs = 2_000L
        )
        val result3 = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(
            discovered = rogueAtOldIp,
            saved = savedImmutable
        )
        assertFalse(result3.device.isPaired)
        assertNull(result3.updatedSavedTv)
    }

    @Test
    fun reconcileDiscoveredDeviceWithSaved_allowsLegitimateDhcpShiftAndExactEndpoint() {
        val savedImmutable = TvDevice(
            id = "tv-real-uuid",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = true,
            lastSeenMs = 1_000L
        )
        val shifted = TvDevice(
            id = "tv-real-uuid",
            name = "Living Room TV",
            host = "192.168.1.77",
            port = 47831,
            isPaired = false,
            lastSeenMs = 5_000L
        )
        val shiftedResult = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(shifted, savedImmutable)
        assertTrue(shiftedResult.device.isPaired)
        assertNotNull(shiftedResult.updatedSavedTv)
        assertEquals("192.168.1.77", shiftedResult.updatedSavedTv?.host)

        // Legacy saved host:port upgrades cleanly when discovered at exact saved host:port
        val legacySaved = TvDevice(
            id = "192.168.1.40:47831",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = true
        )
        val exactEndpoint = TvDevice(
            id = "tv-real-uuid",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = false
        )
        val upgradedResult = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(exactEndpoint, legacySaved)
        assertTrue(upgradedResult.device.isPaired)
        assertEquals("tv-real-uuid", upgradedResult.updatedSavedTv?.id)
    }
}
