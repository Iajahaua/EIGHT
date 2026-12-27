package com.bynge.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Unified semantic surface, scrim, and elevation tokens for EIGHT Monochrome Blade.
 * Delegates to canonical [Color.kt] tokens so overlays never rely on ad-hoc raw hex literals.
 */
@Immutable
object ByngeSemanticTokens {

    val ModalScrim: Color = Background.copy(alpha = 0.72f)
    val PillFillUnselected: Color = Color.White.copy(alpha = 0.08f)
    val PillBorderSubtle: Color = Outline

    fun borderFocus(isAmoled: Boolean): Color =
        if (isAmoled) BorderFocusAmoled else BorderFocus

    fun modalBacking(isAmoled: Boolean): Color =
        if (isAmoled) AmoledSurfaceLow.copy(alpha = 0.96f)
        else SurfaceLow.copy(alpha = 0.96f)

    fun playerDrawerBacking(isAmoled: Boolean): Color =
        if (isAmoled) AmoledSurfaceLow.copy(alpha = 0.80f)
        else SurfaceLow.copy(alpha = 0.76f)

    fun surfaceElevated(isAmoled: Boolean): Color =
        if (isAmoled) AmoledSurfaceMid.copy(alpha = 0.92f)
        else SurfaceMid.copy(alpha = 0.92f)

    fun lowEndGlassFallback(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.GlassFallbackAmoled else EuthopiarColors.GlassFallbackDark

    fun heroScrimBrush(isAmoled: Boolean): Brush {
        val base = if (isAmoled) AmoledBackground else Background
        return Brush.verticalGradient(
            0.00f to base.copy(alpha = 0.0f),
            0.72f to base.copy(alpha = 0.72f),
            1.00f to base
        )
    }

    fun headerGradientBrush(isAmoled: Boolean): Brush {
        val base = if (isAmoled) AmoledBackground else Background
        return Brush.verticalGradient(
            0.00f to base.copy(alpha = 0.94f),
            0.52f to base.copy(alpha = 0.72f),
            0.84f to base.copy(alpha = 0.24f),
            1.00f to Color.Transparent
        )
    }

    fun accentContentContrast(accentColor: Color): Color =
        if (accentColor.luminance() > 0.55f) AccentInk else Color.White
}
