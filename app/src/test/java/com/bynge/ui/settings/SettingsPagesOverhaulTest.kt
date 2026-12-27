package com.bynge.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bynge.ui.settings.components.SettingsTokens
import com.bynge.ui.settings.models.SettingsCategory
import com.bynge.ui.settings.models.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPagesOverhaulTest {

    @Test
    fun testSettingsTokensMonochromeIntegrity() {
        // LCD and AMOLED backgrounds
        assertEquals(Color(0xFF09090D), SettingsTokens.LcdBackground)
        assertEquals(Color(0xFF000000), SettingsTokens.AmoledBackground)

        // TextDark for white pills must be #07080C (EIGHT Obsidian Ink)
        assertEquals(Color(0xFF07080C), SettingsTokens.TextDark)

        // Hairline divider and border widths must be 0.5dp
        assertEquals(0.5.dp, SettingsTokens.HairlineWidth)

        // Glass radii tokens (aligned with EuthopiarRadii)
        assertEquals(10.dp, SettingsTokens.RadiusChip)
        assertEquals(16.dp, SettingsTokens.RadiusControl)
        assertEquals(13.dp, SettingsTokens.RadiusTile)
        assertEquals(15.dp, SettingsTokens.RadiusTileEmblem)
        assertEquals(18.dp, SettingsTokens.RadiusPopover)
        assertEquals(24.dp, SettingsTokens.RadiusPreviewCard)
        assertEquals(28.dp, SettingsTokens.RadiusDialog)
        assertEquals(999.dp, SettingsTokens.RadiusPill)
    }

    @Test
    fun testSettingsPageTitlesReflectConciseRedesign() {
        assertEquals("Playback & Captions", SettingsPage.Playback.title)
        assertEquals("Look & Discovery", SettingsPage.Appearance.title)
        assertEquals("Sync & Debrid", SettingsPage.Integrations.title)
        assertEquals("Storage & Downloads", SettingsPage.Storage.title)
        assertEquals("About EIGHT", SettingsPage.About.title)
    }

    @Test
    fun testSettingsPageCategories() {
        assertEquals(SettingsCategory.General, SettingsPage.Playback.category)
        assertEquals(SettingsCategory.General, SettingsPage.Appearance.category)
        assertEquals(SettingsCategory.Ecosystem, SettingsPage.Integrations.category)
        assertEquals(SettingsCategory.Advanced, SettingsPage.Storage.category)
        assertEquals(SettingsCategory.About, SettingsPage.About.category)
    }

    @Test
    fun testSettingsTokensColorTransparencies() {
        // High-contrast white opacities
        assertEquals(0.96f, SettingsTokens.TextWhite96.alpha, 0.01f)
        assertEquals(0.88f, SettingsTokens.TextWhite88.alpha, 0.01f)
        assertEquals(0.82f, SettingsTokens.TextWhite82.alpha, 0.01f)
        assertEquals(0.72f, SettingsTokens.TextWhite72.alpha, 0.01f)
        assertEquals(0.54f, SettingsTokens.TextWhite54.alpha, 0.01f)
        assertEquals(0.45f, SettingsTokens.TextWhite45.alpha, 0.01f)
        assertEquals(0.42f, SettingsTokens.TextWhite42.alpha, 0.01f)
        assertEquals(0.40f, SettingsTokens.TextWhite40.alpha, 0.01f)
        assertEquals(0.30f, SettingsTokens.TextWhite30.alpha, 0.01f)

        // Borders & hairlines
        assertEquals(0.16f, SettingsTokens.HairlineBorder.alpha, 0.01f)
        assertEquals(0.32f, SettingsTokens.HairlineBorderBright.alpha, 0.01f)
        assertEquals(0.14f, SettingsTokens.HairlineDivider.alpha, 0.01f)
    }

    @Test
    fun testTraktAndSimklClientEndpoints() {
        assertEquals("https://api.trakt.tv", com.bynge.core.sync.trakt.TraktClient.BASE_URL)
        assertEquals("https://api.simkl.com", com.bynge.core.sync.simkl.SimklClient.BASE_URL)
    }

    @Test
    fun testIntegrationDialogTokensAndGeometry() {
        assertEquals(28.dp, com.bynge.ui.theme.EuthopiarGlassTokens.RadiusDialog)
        assertEquals(24.dp, com.bynge.ui.theme.EuthopiarGlassTokens.BlurRadius)
        assertEquals(0.5.dp, com.bynge.ui.theme.EuthopiarGlassTokens.HairlineWidth)
        assertEquals(0.65f, com.bynge.ui.theme.EuthopiarGlassTokens.ScrimAlpha, 0.001f)
        assertEquals(Color(0xFF0E1117), com.bynge.ui.theme.EuthopiarGlassTokens.BaseDark)
        assertEquals(Color(0xFF07080C), com.bynge.ui.theme.EuthopiarGlassTokens.TextDark)
    }
}
