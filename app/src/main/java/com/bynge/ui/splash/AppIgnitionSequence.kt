package com.bynge.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bynge.ui.components.ByngeBrandMark
import com.bynge.ui.components.ByngeWordmark
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalByngeAccentColor
import com.bynge.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

object AppIgnitionTokens {
    const val OpticalHoldSafetyCeilingMs: Long = 3500L
    const val HomeRevealInitialScale: Float = 0.962f
    const val HomeRevealMaxBlurDp: Float = 7f
}

/**
 * BYNGE Obsidian Silver & Optical Glass launch intro.
 * Replaces the upstream Euthopiar fluted-glass sequence with BYNGE's brand mark,
 * platinum wordmark, and tagline while keeping AppLaunchCoordinator handoff intact.
 */
@Composable
fun AppIgnitionSequence(
    onIgnitionFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val accentColor = LocalByngeAccentColor.current
    val baseBg = if (isAmoled) EuthopiarColors.AmoledBackground else Color(0xFF05070B)

    val containerAlpha = remember { Animatable(1f) }
    val markScale = remember { Animatable(if (reduceMotion) 1f else 0.84f) }
    val markAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val haloRadiusFraction = remember { Animatable(if (reduceMotion) 1f else 0.25f) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            val ease = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
            launch { markAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
            launch { markScale.animateTo(1f, tween(520, easing = ease)) }
            launch { haloRadiusFraction.animateTo(1f, tween(680, easing = ease)) }
            delay(140L)
            textAlpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        }

        val minHoldJob = launch { delay(if (reduceMotion) 320L else 850L) }
        withTimeoutOrNull(if (reduceMotion) 1000L else 2200L) {
            combine(
                AppLaunchCoordinator.isHomeDataReady,
                AppLaunchCoordinator.destinationMode
            ) { homeReady, mode ->
                homeReady || mode == LaunchDestinationMode.ONBOARDING || mode == LaunchDestinationMode.PIN_LOCK
            }.first { it }
        }
        minHoldJob.join()

        AppLaunchCoordinator.notifyHeaderRevealReady()
        AppLaunchCoordinator.updateHomeRevealProgress(1f)

        if (!reduceMotion) {
            launch { markScale.animateTo(1.06f, tween(260, easing = FastOutSlowInEasing)) }
        }
        containerAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = if (reduceMotion) 140 else 280, easing = LinearEasing)
        )
        AppLaunchCoordinator.notifyIgnitionFinished()
        onIgnitionFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = containerAlpha.value }
            .background(baseBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = (size.minDimension * 0.62f * haloRadiusFraction.value).coerceAtLeast(16f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to accentColor.copy(alpha = 0.14f),
                    0.45f to Color(0xFF8DA2C4).copy(alpha = 0.06f),
                    1.0f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.46f),
                    radius = r
                ),
                radius = r,
                center = Offset(size.width * 0.5f, size.height * 0.46f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = markAlpha.value
                    scaleX = markScale.value
                    scaleY = markScale.value
                }
            ) {
                ByngeBrandMark(size = 86.dp)
            }

            Spacer(modifier = Modifier.height(22.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = (1f - textAlpha.value) * 10f
                }
            ) {
                ByngeWordmark(fontSize = 30.sp)

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "DISCOVER · EXPLORE · EXPERIENCE",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 0.28.em,
                        color = Color(0xFF9DA5B4)
                    )
                )
            }
        }
    }
}
