package com.bynge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthStateValidationTest {

    @Test
    fun classifyCallbackAcceptsExpectedSchemesForSimklAndTrakt() {
        val schemes = listOf("Euthopiar", "euthopiar", "bynge", "eight")
        for (scheme in schemes) {
            assertEquals(
                "Expected SIMKL for $scheme",
                OAuthCallbackValidator.OAuthProvider.SIMKL,
                OAuthCallbackValidator.classifyCallback(scheme, "auth", "/simkl"),
            )
            assertEquals(
                "Expected TRAKT for $scheme",
                OAuthCallbackValidator.OAuthProvider.TRAKT,
                OAuthCallbackValidator.classifyCallback(scheme, "auth", "/trakt"),
            )
        }
    }

    @Test
    fun classifyCallbackScopesLoopbackToAuthPathOrPendingTraktFlow() {
        assertEquals(
            OAuthCallbackValidator.OAuthProvider.TRAKT,
            OAuthCallbackValidator.classifyCallback("http", "localhost", "/auth/trakt"),
        )
        assertEquals(
            OAuthCallbackValidator.OAuthProvider.TRAKT,
            OAuthCallbackValidator.classifyCallback("http", "127.0.0.1", "/auth/trakt"),
        )
        assertNull(
            OAuthCallbackValidator.classifyCallback("http", "localhost", "/", hasPendingTraktFlow = false),
        )
        assertEquals(
            OAuthCallbackValidator.OAuthProvider.TRAKT,
            OAuthCallbackValidator.classifyCallback("http", "localhost", "/", hasPendingTraktFlow = true),
        )
        assertNull(
            OAuthCallbackValidator.classifyCallback("http", "localhost", "/other", hasPendingTraktFlow = true),
        )
        assertNull(
            OAuthCallbackValidator.classifyCallback("http", "127.0.0.1", "/metrics", hasPendingTraktFlow = true),
        )
    }

    @Test
    fun classifyCallbackRejectsUnknownSchemesAndHosts() {
        assertNull(OAuthCallbackValidator.classifyCallback("https", "evil.example", "/auth/trakt"))
        assertNull(OAuthCallbackValidator.classifyCallback("eight", "evil", "/simkl"))
        assertNull(OAuthCallbackValidator.classifyCallback("eight", "auth", "/unknown"))
        assertNull(OAuthCallbackValidator.classifyCallback("bynge-tv", "pair", "/"))
    }

    @Test
    fun isStateValidRejectsMissingBlankOrMismatchedState() {
        assertTrue(OAuthCallbackValidator.isStateValid("abc123XYZ", "abc123XYZ"))
        assertFalse(OAuthCallbackValidator.isStateValid(null, "abc123XYZ"))
        assertFalse(OAuthCallbackValidator.isStateValid("", "abc123XYZ"))
        assertFalse(OAuthCallbackValidator.isStateValid("abc123XYZ", null))
        assertFalse(OAuthCallbackValidator.isStateValid("abc123XYZ", ""))
        assertFalse(OAuthCallbackValidator.isStateValid("abc123XYZ", "   "))
        assertFalse(OAuthCallbackValidator.isStateValid("abc123XYZ", "abc123xyz"))
        assertFalse(OAuthCallbackValidator.isStateValid("abc123XYZ", "different"))
    }
}
