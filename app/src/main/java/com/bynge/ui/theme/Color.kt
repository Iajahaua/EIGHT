package com.bynge.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AppSurfaces(
    val scrim: Color,
    val glassTint: Color,
    val outline: Color,
    val isAmoled: Boolean,
)

val LocalAppSurfaces = staticCompositionLocalOf<AppSurfaces> {
    AppSurfaces(
        scrim = Color(0x99000000),
        glassTint = Color(0xEB0E1117),
        outline = Color(0x14FFFFFF),
        isAmoled = false
    )
}

// ============================================================================
// Semantic Color Tokens (EIGHT Monochrome Blade Design System — v1)
// ============================================================================

// Obsidian (Default) Canvas & Surfaces
val Background = Color(0xFF07080C)
val SurfaceLow = Color(0xFF0E1117)     // Cards, folder rows, settings bento groups, modals
val SurfaceMid = Color(0xFF161A24)     // Hover states, inactive chips, episode cards, inputs
val SurfaceHigh = Color(0xFF1F2432)    // Pressed states, skeleton shimmer highlight

// AMOLED Canvas & Surfaces
val AmoledBackground = Color(0xFF000000)
val AmoledSurfaceLow = Color(0xFF0A0B0E)
val AmoledSurfaceMid = Color(0xFF12141A)
val AmoledSurfaceHigh = Color(0xFF1A1D26)

val OverlayScrim = Color(0x99000000)   // 60% black scrim
val Outline = Color(0x14FFFFFF)        // rgba(255,255,255,0.08) Obsidian hairline
val BorderSubtle = Outline
val BorderHairline = Outline
val BorderHairlineAmoled = Color(0x1AFFFFFF) // rgba(255,255,255,0.10) AMOLED hairline
val BorderFocus = Color(0x73F4F6FA)          // rgba(244,246,250,0.45) Obsidian focus ring
val BorderFocusAmoled = Color(0x8CF4F6FA)    // rgba(244,246,250,0.55) AMOLED focus ring

// Text Hierarchy
val TextPrimary = Color(0xFFEDF0F5)
val TextSecondary = Color(0xFF9CA3B2)
val TextTertiary = Color(0xFF666E80)
val TextPrimaryAmoled = Color(0xFFF2F4F8)
val TextSecondaryAmoled = Color(0xFF9EA6B6)
val TextTertiaryAmoled = Color(0xFF6E7789)
val TextWhite96 = Color.White.copy(alpha = 0.96f)
val TextWhite72 = Color.White.copy(alpha = 0.72f)
val TextWhite54 = Color.White.copy(alpha = 0.54f)

// Accents (Logo-matched Optical White monochrome default; optional secondary accents off by default)
val AccentPrimary = Color(0xFFF4F6FA)
val AccentPrimaryAmoled = Color(0xFFFFFFFF)
val AccentInk = Color(0xFF07080C)
val AccentInkAmoled = Color(0xFF000000)
val ByngeSilver = AccentPrimary
val ByngeGold = Color(0xFFE0B451)
val ByngeCyan = Color(0xFF38D9FF)
val AccentBlue = Color(0xFF3B82F6)
val AccentEmerald = Color(0xFF10B981)
val Accent = ByngeSilver               // EIGHT default Optical White accent

// Semantic Status
val Success = Color(0xFF22C55E)        // semanticReady
val Warning = Color(0xFFEAB308)        // semanticWarn (IMDb badge, degraded provider)
val Error = Color(0xFFEF4444)          // semanticDanger
val SemanticReady = Success
val SemanticWarn = Warning
val SemanticDanger = Error

// Signal Health & Player Modernization Tokens
val SignalGood = Color(0xFF3DDC97)
val SignalFair = Color(0xFFF5B83D)
val SignalPoor = Color(0xFFFF5A5F)
val GoldAccent = Color(0xFFD4AF37)

/**
 * 8 muted playlist folder tints from contracts/design_tokens.json.
 * Used strictly on folder icon glyphs and 12% chip backgrounds.
 */
object PlaylistFolderColors {
    const val ChipBackgroundAlpha: Float = 0.12f

    val Slate = Color(0xFF94A3B8)
    val Indigo = Color(0xFF818CF8)
    val Violet = Color(0xFFA78BFA)
    val Rose = Color(0xFFFB7185)
    val Amber = Color(0xFFFBBF24)
    val Emerald = Color(0xFF34D399)
    val Sky = Color(0xFF38BDF8)
    val Teal = Color(0xFF2DD4BF)

    fun chipBackground(color: Color): Color = color.copy(alpha = ChipBackgroundAlpha)

    fun byId(id: String?): Color = when (id?.lowercase()) {
        "slate" -> Slate
        "indigo" -> Indigo
        "violet" -> Violet
        "rose" -> Rose
        "amber" -> Amber
        "emerald" -> Emerald
        "sky" -> Sky
        "teal" -> Teal
        else -> Slate
    }
}

/**
 * Canonical centralized color palette across all Euthopiar/EIGHT surfaces, glass overlays, and sheets.
 * Per-feature token files should delegate here rather than declaring duplicate raw hex values.
 */
object EuthopiarColors {
    val Background = com.bynge.ui.theme.Background
    val AmoledBackground = com.bynge.ui.theme.AmoledBackground
    val LcdBackground = Color(0xFF09090D)

    val SurfaceLow = com.bynge.ui.theme.SurfaceLow
    val SurfaceMid = com.bynge.ui.theme.SurfaceMid
    val SurfaceHigh = com.bynge.ui.theme.SurfaceHigh
    val AmoledSurfaceLow = com.bynge.ui.theme.AmoledSurfaceLow
    val AmoledSurfaceMid = com.bynge.ui.theme.AmoledSurfaceMid
    val AmoledSurfaceHigh = com.bynge.ui.theme.AmoledSurfaceHigh
    val SurfaceSubtle = Color.White.copy(alpha = 0.06f)
    val SurfaceElevated = Color.White.copy(alpha = 0.10f)
    val SurfacePressed = Color.White.copy(alpha = 0.12f)
    val SurfaceSelected = Color.White.copy(alpha = 0.14f)
    val SurfaceDisabled = Color.White.copy(alpha = 0.04f)

    // Calibrated frosted glass fills & opaque non-blur/low-end fallbacks
    val GlassBaseDark = Color(0xFF0E1117)
    val GlassAmoledBase = Color(0xFF0A0B0E)
    val GlassFallbackDark = Color(0xEB0E1117)      // rgba(14,17,23,0.92)
    val GlassFallbackAmoled = Color(0xEB0A0B0E)    // rgba(10,11,14,0.92)

    // Hairline borders, dividers & focus rings
    val HairlineDividerSubtle = Color.White.copy(alpha = 0.08f)
    val HairlineDivider = Color.White.copy(alpha = 0.10f)
    val HairlineBorder = Color.White.copy(alpha = 0.16f)
    val HairlineBorderActive = Color.White.copy(alpha = 0.28f)
    val HairlineBorderBright = HairlineBorderActive
    val HairlineBorderStrong = HairlineBorderActive
    val BorderFocus = com.bynge.ui.theme.BorderFocus
    val BorderFocusAmoled = com.bynge.ui.theme.BorderFocusAmoled

    // Text contrast hierarchy
    val TextWhite96 = Color.White.copy(alpha = 0.96f)
    val TextWhite88 = Color.White.copy(alpha = 0.88f)
    val TextWhite82 = Color.White.copy(alpha = 0.82f)
    val TextWhite72 = Color.White.copy(alpha = 0.72f)
    val TextWhite54 = Color.White.copy(alpha = 0.54f)
    val TextWhite45 = Color.White.copy(alpha = 0.45f)
    val TextWhite42 = Color.White.copy(alpha = 0.42f)
    val TextWhite38 = Color.White.copy(alpha = 0.38f)
    val TextMuted = com.bynge.ui.theme.TextTertiary
    val TextDark = com.bynge.ui.theme.AccentInk

    // Semantic status & subtle pill backgrounds
    val Success = com.bynge.ui.theme.Success
    val Warning = com.bynge.ui.theme.Warning
    val Error = com.bynge.ui.theme.Error
    val DestructiveText = Color(0xFFFF6B6B)
    val DestructiveSurface = Error.copy(alpha = 0.14f)
    val SuccessSurface = Success.copy(alpha = 0.14f)
    val WarningSurface = Warning.copy(alpha = 0.14f)

    // Ambient backdrop washes (low-saturation atmospheric tint, <=14% max alpha in composables)
    val AmbientIndigo = Color(0xFF1E243B)
    val AmbientViolet = Color(0xFF28213D)
    val AmbientTeal = Color(0xFF162C33)
    val AmbientRose = Color(0xFF331B26)
}

val SpecularBorderBrush = androidx.compose.ui.graphics.Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.22f),
        Color.White.copy(alpha = 0.04f)
    )
)

// Skeleton Loading Tokens
val SkeletonBase = SurfaceLow
val SkeletonHighlight = SurfaceHigh

// Brand Rating Tokens
val ImdbGold = Warning
val RottenTomatoesFresh = Color(0xFFFA320A)
val RottenTomatoesRotten = Color(0xFF00B020)


// Overlays (Glass/blur reserved only for floating navigation, player HUD, drawers, modal scrims)
val GlassSurfaceNavbar = Color(0xD90E1117)
val GlassBorder = Outline
val RefractiveGlassBorder = Outline

// ============================================================================
// Deprecated Legacy Aliases (Supported during incremental screen migrations)
// ============================================================================
@Deprecated("Use Background instead", ReplaceWith("Background"))
val VelvetBlack = Background

@Deprecated("Use SurfaceLow instead", ReplaceWith("SurfaceLow"))
val ObsidianDark = SurfaceLow

@Deprecated("Use SurfaceLow instead", ReplaceWith("SurfaceLow"))
val GlassSurface = SurfaceLow

@Deprecated("Use SurfaceHigh instead", ReplaceWith("SurfaceHigh"))
val GlassSurfacePill = SurfaceHigh

@Deprecated("Use TextPrimary instead", ReplaceWith("TextPrimary"))
val PureWhite = TextPrimary

@Deprecated("Use Background instead", ReplaceWith("Background"))
val PureBlack = Color(0xFF000000)

@Deprecated("Use TextTertiary instead", ReplaceWith("TextTertiary"))
val TextMuted = TextTertiary

@Deprecated("Use Warning or TextPrimary instead", ReplaceWith("Warning"))
val StarGold = Color(0xFFFFD700)

@Deprecated("Use Background instead", ReplaceWith("Background"))
val BackgroundDark = Background

@Deprecated("Use SurfaceLow instead", ReplaceWith("SurfaceLow"))
val SurfaceDark = SurfaceLow

@Deprecated("Use SurfaceMid instead", ReplaceWith("SurfaceMid"))
val SurfaceGlass = SurfaceMid

@Deprecated("Use Outline instead", ReplaceWith("Outline"))
val SurfaceGlassBorder = Outline

@Deprecated("Use Error instead", ReplaceWith("Error"))
val CrimsonAlert = Error

@Deprecated("Use Success instead", ReplaceWith("Success"))
val EmeraldGreen = Success
