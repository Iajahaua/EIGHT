package com.bynge.ui.theme

import android.app.Activity
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.bynge.data.preferences.ByngeAccent
import com.bynge.data.preferences.GlassStyle
import com.bynge.data.preferences.PreferencesRepository
import kotlinx.coroutines.flow.flowOf

private val DarkColorScheme = darkColorScheme(
    primary = AccentPrimary,
    onPrimary = AccentInk,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = TextPrimary,
    secondary = TextPrimary,
    onSecondary = AccentInk,
    secondaryContainer = SurfaceLow,
    onSecondaryContainer = TextPrimary,
    tertiary = Accent,
    background = Background,
    onBackground = TextPrimary,
    surface = SurfaceLow,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceMid,
    onSurfaceVariant = TextSecondary,
    outline = Outline,
    error = Error
)

fun androidx.compose.material3.ColorScheme.toAmoled(): androidx.compose.material3.ColorScheme {
    return this.copy(
        primary = AccentPrimaryAmoled,
        onPrimary = AccentInkAmoled,
        primaryContainer = AmoledSurfaceHigh,
        onPrimaryContainer = TextPrimaryAmoled,
        secondary = TextPrimaryAmoled,
        onSecondary = AccentInkAmoled,
        secondaryContainer = AmoledSurfaceLow,
        onSecondaryContainer = TextPrimaryAmoled,
        background = AmoledBackground,
        onBackground = TextPrimaryAmoled,
        surface = AmoledSurfaceLow,
        onSurface = TextPrimaryAmoled,
        surfaceVariant = AmoledSurfaceMid,
        onSurfaceVariant = TextSecondaryAmoled,
        outline = BorderHairlineAmoled
    )
}

private fun readSystemReduceMotion(context: Context): Boolean = try {
    val durationScale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    )
    val transitionScale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        1f
    )
    durationScale == 0f || transitionScale == 0f
} catch (_: Exception) {
    false
}

val LocalByngeAccent = compositionLocalOf { ByngeAccent.SILVER }
val LocalByngeAccentColor = compositionLocalOf { AccentPrimary }

@Composable
fun rememberReduceMotion(): Boolean = LocalReduceMotion.current

@Composable
fun EuthopiarTheme(
    amoled: Boolean? = null,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current

    val userReduceMotion by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).reduceMotion
        } catch (_: Exception) {
            flowOf(false)
        }
    }.collectAsState(initial = false)

    var systemReduceMotion by remember(context) {
        mutableStateOf(readSystemReduceMotion(context))
    }

    DisposableEffect(context, view.isInEditMode) {
        if (view.isInEditMode) {
            return@DisposableEffect onDispose {}
        }
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemReduceMotion = readSystemReduceMotion(context)
            }
        }
        val durationUri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val transitionUri = Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE)
        try {
            if (durationUri != null) {
                resolver.registerContentObserver(durationUri, false, observer)
            }
            if (transitionUri != null) {
                resolver.registerContentObserver(transitionUri, false, observer)
            }
        } catch (_: Exception) {
            // Safe fallback when ContentObserver registration is unavailable (e.g. unit tests)
        }
        systemReduceMotion = readSystemReduceMotion(context)
        onDispose {
            try {
                resolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
                // Safe teardown
            }
        }
    }

    val reduceMotion = userReduceMotion || systemReduceMotion

    val preferenceAmoled by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).amoledMode
        } catch (_: Exception) {
            flowOf(true)
        }
    }.collectAsState(initial = true)

    val preferenceUiBlur by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).uiBlurEnabled
        } catch (_: Exception) {
            flowOf(true)
        }
    }.collectAsState(initial = true)

    val preferenceGlassStyle by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).glassStyle
        } catch (_: Exception) {
            flowOf(GlassStyle.LIQUID)
        }
    }.collectAsState(initial = GlassStyle.LIQUID)

    val preferenceByngeAccent by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).byngeAccent
        } catch (_: Exception) {
            flowOf(ByngeAccent.SILVER)
        }
    }.collectAsState(initial = ByngeAccent.SILVER)

    val isAmoled = amoled ?: preferenceAmoled
    val byngeAccentColor = remember(preferenceByngeAccent, isAmoled) {
        if (preferenceByngeAccent == ByngeAccent.SILVER) {
            if (isAmoled) AccentPrimaryAmoled else AccentPrimary
        } else {
            Color(preferenceByngeAccent.hex)
        }
    }

    val baseColorScheme = if (isAmoled) DarkColorScheme.toAmoled() else DarkColorScheme
    val colorScheme = remember(baseColorScheme, byngeAccentColor) {
        baseColorScheme.copy(tertiary = byngeAccentColor)
    }

    val useGlassBlur = preferenceUiBlur && !reduceMotion
    val surfaces = remember(isAmoled, useGlassBlur) {
        if (isAmoled) {
            AppSurfaces(
                scrim = Color(0xCC000000),
                glassTint = if (useGlassBlur) Color(0xA607080C) else EuthopiarColors.GlassFallbackAmoled,
                outline = BorderHairlineAmoled,
                isAmoled = true
            )
        } else {
            AppSurfaces(
                scrim = OverlayScrim,
                glassTint = if (useGlassBlur) GlassSurfaceNavbar else EuthopiarColors.GlassFallbackDark,
                outline = Outline,
                isAmoled = false
            )
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            }
        }
    }

    val windowDimensions = rememberWindowDimensions()

    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotion,
        LocalAmoledMode provides isAmoled,
        LocalUiBlurEnabled provides preferenceUiBlur,
        LocalGlassStyle provides preferenceGlassStyle,
        LocalByngeAccent provides preferenceByngeAccent,
        LocalByngeAccentColor provides byngeAccentColor,
        LocalAppSurfaces provides surfaces
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AdaptiveTypography.getTypography(windowDimensions.isTV),
            shapes = AppShapes,
            content = content
        )
    }
}
