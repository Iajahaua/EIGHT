package com.bynge.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerFilterTest {

    @Test
    fun rejects_windows_tagged_or_apkless_releases() {
        assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("win-v1.0.0", hasApkAsset = false))
        assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("WIN-V1.0.2", hasApkAsset = true))
        assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("v1.0.27", hasApkAsset = false))
        assertTrue(AppUpdateConfig.isAndroidApkReleaseEligible("v1.0.27", hasApkAsset = true))
    }
}
