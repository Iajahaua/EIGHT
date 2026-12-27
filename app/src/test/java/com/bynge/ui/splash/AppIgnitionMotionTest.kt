package com.bynge.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIgnitionMotionTest {

    @Test
    fun `AppIgnitionTokens enforce safe optical hold ceiling and calm reveal bounds`() {
        assertTrue(AppIgnitionTokens.OpticalHoldSafetyCeilingMs in 1500L..5000L)
        assertTrue(AppIgnitionTokens.HomeRevealInitialScale in 0.95f..0.985f)
        assertTrue(AppIgnitionTokens.HomeRevealMaxBlurDp in 0f..12f)
    }

    @Test
    fun `AppLaunchCoordinator snapshot reveal fractions stay synchronized without stale state`() {
        AppLaunchCoordinator.reset()
        assertTrue(AppLaunchCoordinator.isIgnitionActive.value)
        assertFalse(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(0f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(0f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)
        assertEquals(0f, AppLaunchCoordinator.headerRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.updateHomeRevealProgress(0.55f)
        assertEquals(0.55f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(0.55f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.notifyHeaderRevealReady()
        assertTrue(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(1f, AppLaunchCoordinator.headerRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.notifyIgnitionFinished()
        assertFalse(AppLaunchCoordinator.isIgnitionActive.value)
        assertTrue(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(1f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(1f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)
        assertTrue(AppLaunchCoordinator.hasCompletedInitialLaunch)
    }
}
