package com.bynge.ui.navigation

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bynge.data.preferences.GlassStyle
import com.bynge.data.preferences.NavbarStyle
import com.bynge.ui.components.LocalActiveHazeState
import com.bynge.ui.components.registerAsOverlayHazeSource
import com.bynge.ui.components.tvFocusable
import com.bynge.ui.icons.EuthopiarIcons
import com.bynge.ui.icons.NavIconSet
import com.bynge.ui.theme.AccentPrimary
import com.bynge.ui.theme.AccentPrimaryAmoled
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarLiquidGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.EuthopiarRadii
import com.bynge.ui.theme.GlassDefaults
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.LiquidGlassBackdropLayer
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalGlassStyle
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.LocalUiBlurEnabled
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.appleFrostedEdgeIllumination
import com.bynge.ui.theme.glassElevationShadow
import com.bynge.ui.theme.isLowEndHardware
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NavTab(
    val route: String,
    val title: String,
    val iconSet: NavIconSet
) {
    HOME("home", "Home", EuthopiarIcons.Home),
    SEARCH("search", "Search", EuthopiarIcons.Search),
    LIBRARY("library", "Library", EuthopiarIcons.Library),
    PROFILE("profile", "Profile", EuthopiarIcons.Profile);

    val selectedIcon: ImageVector get() = iconSet.filled
    val unselectedIcon: ImageVector get() = iconSet.outlined
}

/**
 * Normalizes a navigation route for matching against [NavTab] items.
 * Strips query parameters from '?' onward, trims path slashes, and resolves route aliases & subpaths.
 */
fun normalizeNavTabRoute(route: String?): String {
    if (route.isNullOrBlank()) return NavTab.HOME.route
    val base = route.substringBefore('?').trim().trim('/')
    return when {
        base == "settings" || base.startsWith("settings/") || base == "profile" || base.startsWith("profile/") -> NavTab.PROFILE.route
        base == "downloads" || base.startsWith("downloads/") || base == "library" || base.startsWith("library/") -> NavTab.LIBRARY.route
        base == "search" || base.startsWith("search/") -> NavTab.SEARCH.route
        base == "home" || base.startsWith("home/") -> NavTab.HOME.route
        else -> base
    }
}

val LocalNavbarHazeState = compositionLocalOf<HazeState?> { null }

@androidx.annotation.VisibleForTesting
internal var navbarPillPositionObserverForTest: ((Float) -> Unit)? = null

/**
 * Apple Liquid Glass Bottom Navigation Bar.
 * Features:
 * - 5-layer optical glass simulation (tint, diffuse ambient reflection, inner bevel, specular rim)
 * - Fluid sliding liquid lens selection indicator with asymmetric spring morphing
 * - Micro-compression touch scale (0.94x) + tactile haptic feedback
 * - Supports both Floating Pill and Edge-to-Edge Docked styles
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FloatingNavbar(
    currentRoute: String,
    onTabSelected: (NavTab) -> Unit,
    onTabReselected: ((NavTab) -> Unit)? = null,
    style: NavbarStyle = NavbarStyle.FLOATING,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true
) {
    val hazeState = LocalNavbarHazeState.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.isImeVisible
    val effectivelyVisible = isVisible && !isImeVisible

    val isLiquidChrome = LocalGlassStyle.current == GlassStyle.LIQUID && style == NavbarStyle.FLOATING
    val barHeightForHide = if (isLiquidChrome) Dimens.spacing64 else Dimens.spacing72
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hideDistancePx = with(density) {
        val clearance = when (style) {
            NavbarStyle.FLOATING -> barHeightForHide + Dimens.spacing12 + navBarBottomInset * 0.55f
            NavbarStyle.DOCKED -> barHeightForHide + Dimens.spacing12 + navBarBottomInset * 0.65f
        }
        clearance.toPx()
    }

    val visibilityProgress by animateFloatAsState(
        targetValue = if (effectivelyVisible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            effectivelyVisible -> EuthopiarMotionTokens.SpringNavbarEnter
            else -> EuthopiarMotionTokens.SpringNavbarExit
        },
        label = "navbarVisibilityProgress"
    )

    val tabs = NavTab.entries
    val normalizedRoute = normalizeNavTabRoute(currentRoute)
    val selectedIndex = tabs.indexOfFirst { it.route == normalizedRoute }.coerceAtLeast(0)

    val shape = when (style) {
        NavbarStyle.FLOATING -> RoundedCornerShape(EuthopiarRadii.pill)
        NavbarStyle.DOCKED -> RoundedCornerShape(topStart = EuthopiarRadii.card, topEnd = EuthopiarRadii.card)
    }
    val outerCornerRadius = when (style) {
        NavbarStyle.FLOATING -> EuthopiarRadii.pill
        NavbarStyle.DOCKED -> EuthopiarRadii.card
    }
    val glassStyle = LocalGlassStyle.current
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canUseLiquidBackdrop = isLiquidGlass &&
        uiBlurEnabled &&
        !isLowEnd &&
        !reduceMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pillAnim = remember { Animatable(selectedIndex.toFloat()) }
    var isScrubbing by remember { mutableStateOf(false) }
    var pendingSlideTargetIdx by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(selectedIndex, reduceMotion, isLiquidGlass) {
        if (pendingSlideTargetIdx == selectedIndex) {
            pendingSlideTargetIdx = null
        }
        val lockedTarget = pendingSlideTargetIdx
        if (!isScrubbing && lockedTarget == null && abs(pillAnim.targetValue - selectedIndex.toFloat()) > 0.001f) {
            if (reduceMotion) {
                pillAnim.snapTo(selectedIndex.toFloat())
            } else {
                pillAnim.animateTo(
                    targetValue = selectedIndex.toFloat(),
                    animationSpec = if (isLiquidGlass) {
                        EuthopiarMotionTokens.SpringNavbarLiquidSlide
                    } else {
                        spring(dampingRatio = 0.76f, stiffness = 420f)
                    }
                )
            }
        }
    }

    LaunchedEffect(pendingSlideTargetIdx) {
        val target = pendingSlideTargetIdx ?: return@LaunchedEffect
        kotlinx.coroutines.delay(450L)
        if (pendingSlideTargetIdx == target) {
            pendingSlideTargetIdx = null
        }
    }

    var navAnyTabPressed by remember { mutableStateOf(false) }
    var rippleCenterX by remember {
        mutableFloatStateOf(
            ((selectedIndex + 0.5f) / tabs.size.coerceAtLeast(1)).coerceIn(0.08f, 0.92f).let {
                if (rtl) 1f - it else it
            }
        )
    }
    val rippleProgressAnim = remember { Animatable(0f) }
    val rippleScope = rememberCoroutineScope()
    val triggerTabRipple: (Int) -> Unit = remember(tabs.size, rtl, canUseLiquidBackdrop, reduceMotion) {
        { idx: Int ->
            if (canUseLiquidBackdrop && !reduceMotion && tabs.isNotEmpty()) {
                val rawX = ((idx + 0.5f) / tabs.size).coerceIn(0.08f, 0.92f)
                rippleCenterX = if (rtl) 1f - rawX else rawX
                rippleScope.launch {
                    rippleProgressAnim.snapTo(0.002f)
                    rippleProgressAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = EuthopiarLiquidGlassTokens.TapRippleDurationMs,
                            easing = Motion.EaseOutQuint
                        )
                    )
                    rippleProgressAnim.snapTo(0f)
                }
            }
        }
    }
    var hasInitializedTabRipple by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex, canUseLiquidBackdrop, reduceMotion) {
        if (!hasInitializedTabRipple) {
            hasInitializedTabRipple = true
        } else if (canUseLiquidBackdrop && !reduceMotion) {
            triggerTabRipple(selectedIndex)
        } else {
            rippleProgressAnim.snapTo(0f)
        }
    }
    val navPressProgress by animateFloatAsState(
        targetValue = if ((navAnyTabPressed || isScrubbing) && !reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringMicro,
        label = "navbarPressGlow"
    )
    val speedEnergy = if (canUseLiquidBackdrop && !reduceMotion) {
        (abs(pillAnim.velocity) / 4.2f).coerceIn(0f, 1f)
    } else {
        0f
    }
    val visualTargetIdx = pendingSlideTargetIdx ?: selectedIndex
    val flightEnergy = if (canUseLiquidBackdrop && !reduceMotion) {
        maxOf((abs(visualTargetIdx - pillAnim.value) * 1.25f).coerceIn(0f, 1f), speedEnergy)
    } else {
        0f
    }
    val effectiveBarHeight = if (style == NavbarStyle.FLOATING) 56.dp else 64.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val t = visibilityProgress.coerceIn(0f, 1f)
                val smoothT = t * t * (3f - 2f * t)
                translationY = (1f - t) * hideDistancePx
                alpha = if (reduceMotion) {
                    t
                } else {
                    val low = if (style == NavbarStyle.FLOATING) 0.20f else 0.14f
                    val span = if (style == NavbarStyle.FLOATING) 0.72f else 0.76f
                    ((t - low) / span).coerceIn(0f, 1f)
                }
                if (!reduceMotion && style == NavbarStyle.FLOATING) {
                    val s = 0.88f + 0.12f * smoothT
                    scaleX = s
                    scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.85f)
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        val placementModifier = when (style) {
            NavbarStyle.FLOATING -> {
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12)
                    .widthIn(min = 280.dp, max = 356.dp)
                    .fillMaxWidth()
            }
            NavbarStyle.DOCKED -> {
                Modifier.fillMaxWidth()
            }
        }
        val contentPaddingModifier = when (style) {
            NavbarStyle.FLOATING -> Modifier.padding(horizontal = Dimens.spacing8)
            NavbarStyle.DOCKED -> Modifier
                .navigationBarsPadding()
                .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8)
        }
        val shadowModifier = if (canUseLiquidBackdrop && style == NavbarStyle.FLOATING) {
            Modifier.glassElevationShadow(
                cornerRadius = outerCornerRadius,
                elevationAlpha = 0.22f,
                pressProgress = maxOf(navPressProgress, flightEnergy * 0.6f)
            )
        } else {
            Modifier
        }

        val overlayHaze = LocalActiveHazeState.current
        Box(
            modifier = placementModifier
                .registerAsOverlayHazeSource(
                    hazeState = overlayHaze,
                    zIndex = 2f,
                    active = visibilityProgress > 0.01f
                )
                .then(
                    if (canUseLiquidBackdrop) {
                        shadowModifier
                            .clip(shape)
                            .border(
                                width = Dimens.HairlineWidth,
                                color = Color.White.copy(alpha = if (isAmoled) 0.14f else 0.12f),
                                shape = shape
                            )
                    } else {
                        Modifier.frostedGlassSurface(shape = shape, hazeState = hazeState)
                    }
                )
        ) {
            if (canUseLiquidBackdrop && visibilityProgress > 0.01f) {
                val activeLensIdx = pillAnim.value
                val rawNormX = ((activeLensIdx + 0.5f) / tabs.size.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                val normX = if (rtl) 1f - rawNormX else rawNormX
                val lensVel = (pillAnim.velocity / 3.5f).coerceIn(-1f, 1f) * (if (rtl) -1f else 1f)
                LiquidGlassBackdropLayer(
                    shape = shape,
                    cornerRadius = outerCornerRadius,
                    hazeState = hazeState,
                    lensCenterNormalized = Offset(normX, 0.5f),
                    lensVelocity = lensVel,
                    pressProgress = maxOf(navPressProgress, flightEnergy * 0.45f),
                    rippleCenterNormalized = Offset(rippleCenterX, 0.5f),
                    rippleProgress = rippleProgressAnim.value,
                    modifier = Modifier.matchParentSize()
                )
            }
            Box(modifier = contentPaddingModifier) {
                NavbarRow(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    height = effectiveBarHeight,
                    reduceMotion = reduceMotion,
                    style = style,
                    glassStyle = glassStyle,
                    canUseLiquidEffects = canUseLiquidBackdrop,
                    isAmoled = isAmoled,
                    pillAnim = pillAnim,
                    isScrubbing = isScrubbing,
                    onScrubbingChanged = { isScrubbing = it },
                    onPendingSlideTargetChanged = { pendingSlideTargetIdx = it },
                    onAnyTabPressedChanged = { navAnyTabPressed = it },
                    onTabRipple = triggerTabRipple,
                    onTabSelected = onTabSelected,
                    onTabReselected = onTabReselected
                )
            }
        }
    }
}

@Composable
private fun NavbarRow(
    tabs: List<NavTab>,
    selectedIndex: Int,
    height: androidx.compose.ui.unit.Dp,
    reduceMotion: Boolean,
    style: NavbarStyle = NavbarStyle.FLOATING,
    glassStyle: GlassStyle = GlassStyle.LIQUID,
    canUseLiquidEffects: Boolean = false,
    isAmoled: Boolean = false,
    pillAnim: Animatable<Float, *>,
    isScrubbing: Boolean = false,
    onScrubbingChanged: (Boolean) -> Unit = {},
    onPendingSlideTargetChanged: (Int?) -> Unit = {},
    onAnyTabPressedChanged: (Boolean) -> Unit = {},
    onTabRipple: (Int) -> Unit = {},
    onTabSelected: (NavTab) -> Unit,
    onTabReselected: ((NavTab) -> Unit)?
) {
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val count = tabs.size
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID && canUseLiquidEffects
    val coroutineScope = rememberCoroutineScope()

    val pressedMap = remember { mutableStateMapOf<Int, Boolean>() }
    val tabCenterRootXMap = remember { mutableStateMapOf<Int, Float>() }
    val anyTabPressed = pressedMap.values.any { it }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var rowLeftInRootPx by remember { mutableFloatStateOf(0f) }

    val activeIndicatorPos = pillAnim.value
    navbarPillPositionObserverForTest?.invoke(activeIndicatorPos)
    val highlightedIndex = activeIndicatorPos.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))

    val scrubLensAlpha by animateFloatAsState(
        targetValue = if (isScrubbing && !reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationMicro),
        label = "scrubLensAlpha"
    )

    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentTabs by rememberUpdatedState(tabs)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    fun resolveFingerIndex(localX: Float, widthPx: Float): Float {
        if (count <= 1 || widthPx <= 0f) return 0f
        val maxIdx = (count - 1).toFloat()
        val centers = (0 until count).mapNotNull { idx ->
            tabCenterRootXMap[idx]?.let { rootX ->
                val localCenter = rootX - rowLeftInRootPx
                if (rtl) widthPx - localCenter else localCenter
            }
        }
        if (centers.size == count && (0 until count - 1).all { centers[it] < centers[it + 1] }) {
            val visualX = if (rtl) widthPx - localX else localX
            if (visualX <= centers.first()) {
                val span = (centers[1] - centers[0]).coerceAtLeast(1f)
                return ((visualX - centers[0]) / span).coerceIn(-0.5f, 0f)
            }
            if (visualX >= centers.last()) {
                val span = (centers.last() - centers[count - 2]).coerceAtLeast(1f)
                return (maxIdx + (visualX - centers.last()) / span).coerceIn(maxIdx, maxIdx + 0.5f)
            }
            for (i in 0 until count - 1) {
                val a = centers[i]
                val b = centers[i + 1]
                if (visualX in a..b) {
                    val span = (b - a).coerceAtLeast(1f)
                    return i + (visualX - a) / span
                }
            }
        }
        val tabW = widthPx / count
        return (((if (rtl) widthPx - localX else localX) / tabW) - 0.5f)
    }

    val scrubGestureModifier = if (count > 1 && !reduceMotion && glassStyle == GlassStyle.LIQUID) {
        Modifier.pointerInput(count, rtl) {
            val velocityTracker = VelocityTracker()
            var anchorPillPos = 0f
            var grabBias = 0f
            var localPos = 0f
            var lastDetentTab = currentSelectedIndex
            val maxIdx = (count - 1).toFloat()
            val liquidSpringSpec = EuthopiarMotionTokens.SpringNavbarLiquidSlide

            fun softClamp(raw: Float): Float = when {
                raw < 0f -> (raw * 0.28f).coerceAtLeast(-0.18f)
                raw > maxIdx -> maxIdx + ((raw - maxIdx) * 0.28f).coerceAtMost(0.18f)
                else -> raw
            }

            detectHorizontalDragGestures(
                onDragStart = { startOffset ->
                    velocityTracker.resetTracking()
                    onPendingSlideTargetChanged(null)
                    onScrubbingChanged(true)
                    onAnyTabPressedChanged(true)
                    val w = rowWidthPx.coerceAtLeast(size.width.toFloat()).coerceAtLeast(1f)
                    val fingerIdx = resolveFingerIndex(startOffset.x, w).coerceIn(0f, maxIdx)
                    anchorPillPos = pillAnim.value
                    val diff = fingerIdx - anchorPillPos
                    grabBias = if (abs(diff) <= 0.65f) diff else 0f
                    localPos = anchorPillPos
                    lastDetentTab = anchorPillPos.roundToInt().coerceIn(0, count - 1)
                },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val w = rowWidthPx.coerceAtLeast(size.width.toFloat()).coerceAtLeast(1f)
                    val fingerIdx = resolveFingerIndex(change.position.x, w)
                    val travelFromStart = abs(fingerIdx - (anchorPillPos + grabBias))
                    val biasScale = (1f - (travelFromStart / 0.45f)).coerceIn(0f, 1f)
                    val rawTarget = fingerIdx - grabBias * biasScale
                    val clamped = softClamp(rawTarget)
                    val smoothed = localPos + (clamped - localPos) * 0.62f
                    localPos = smoothed
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        pillAnim.snapTo(smoothed)
                    }
                    val nowTab = smoothed.roundToInt().coerceIn(0, count - 1)
                    if (nowTab != lastDetentTab) {
                        lastDetentTab = nowTab
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } catch (_: Exception) {}
                    }
                },
                onDragEnd = {
                    val w = rowWidthPx.coerceAtLeast(size.width.toFloat()).coerceAtLeast(1f)
                    val tabW = w / count
                    val rawVelX = try {
                        velocityTracker.calculateVelocity().x
                    } catch (_: Throwable) {
                        0f
                    }
                    val velTabsPerSec = ((rawVelX / tabW) * if (rtl) -1f else 1f).coerceIn(-6f, 6f)
                    val netMoved = localPos - anchorPillPos
                    val cleanVel = when {
                        netMoved > 0.25f && velTabsPerSec < 0f -> 0f
                        netMoved < -0.25f && velTabsPerSec > 0f -> 0f
                        else -> velTabsPerSec
                    }
                    val projected = localPos + cleanVel.coerceIn(-3f, 3f) * 0.08f
                    val targetIdx = projected.roundToInt().coerceIn(0, count - 1)
                    val selBefore = currentSelectedIndex
                    val approachDir = targetIdx.toFloat() - localPos
                    val releaseVel = if (approachDir * cleanVel > 0f) {
                        cleanVel.coerceIn(-3.2f, 3.2f)
                    } else {
                        0f
                    }

                    onAnyTabPressedChanged(false)
                    if (targetIdx != selBefore) {
                        onPendingSlideTargetChanged(targetIdx)
                    }
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        onScrubbingChanged(false)
                        if (targetIdx != selBefore) {
                            try {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            } catch (_: Exception) {}
                            val tab = currentTabs[targetIdx]
                            if (tab == NavTab.PROFILE) {
                                com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.onTargetTapped(
                                    com.bynge.ui.walkthrough.WalkthroughStep.STEP_1_PROFILE
                                )
                            }
                            currentOnTabSelected(tab)
                        }
                        pillAnim.animateTo(
                            targetValue = targetIdx.toFloat(),
                            animationSpec = liquidSpringSpec,
                            initialVelocity = releaseVel
                        )
                    }
                },
                onDragCancel = {
                    onAnyTabPressedChanged(false)
                    val resetTarget = currentSelectedIndex.toFloat()
                    onPendingSlideTargetChanged(null)
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        onScrubbingChanged(false)
                        pillAnim.animateTo(
                            targetValue = resetTarget,
                            animationSpec = liquidSpringSpec
                        )
                    }
                }
            )
        }
    } else {
        Modifier
    }

    val tabOuterRadius = when (style) {
        NavbarStyle.FLOATING -> EuthopiarRadii.pill
        NavbarStyle.DOCKED -> EuthopiarRadii.card
    }
    val tabInnerRadius = EuthopiarRadii.concentric(tabOuterRadius, Dimens.spacing4)
    val tabFocusShape = RoundedCornerShape(tabInnerRadius)
    val capsuleHeight = if (style == NavbarStyle.FLOATING) 42.dp else 44.dp
    val accentInk = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val unselectedInk = EuthopiarColors.TextWhite72
    val capsuleExpandSpring = if (reduceMotion) {
        snap()
    } else {
        spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.78f, stiffness = 420f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { coords ->
                rowWidthPx = coords.size.width.toFloat()
                rowLeftInRootPx = coords.boundsInRoot().left
            }
            .then(scrubGestureModifier)
    ) {
        // Subtle gliding monochrome lens rendered only during active horizontal scrub
        if (scrubLensAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        if (count == 0 || size.width <= 0f) return@drawBehind
                        val tabW = size.width / count
                        val indicatorPos = activeIndicatorPos.coerceIn(0f, (count - 1).toFloat())
                        val centerX = if (tabCenterRootXMap.size == count) {
                            val lo = indicatorPos.toInt().coerceIn(0, count - 1)
                            val hi = (lo + 1).coerceIn(0, count - 1)
                            val frac = indicatorPos - lo
                            val cLo = tabCenterRootXMap[lo]?.let { it - rowLeftInRootPx } ?: ((lo + 0.5f) * tabW)
                            val cHi = tabCenterRootXMap[hi]?.let { it - rowLeftInRootPx } ?: ((hi + 0.5f) * tabW)
                            cLo + (cHi - cLo) * frac
                        } else {
                            val logical = indicatorPos + 0.5f
                            if (rtl) size.width - logical * tabW else logical * tabW
                        }
                        val pillW = 54.dp.toPx()
                        val pillH = capsuleHeight.toPx()
                        val left = (centerX - pillW / 2f).coerceIn(0f, (size.width - pillW).coerceAtLeast(0f))
                        val top = (size.height - pillH) / 2f
                        val r = CornerRadius(pillH / 2f, pillH / 2f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.12f * scrubLensAlpha),
                            topLeft = Offset(left, top),
                            size = Size(pillW, pillH),
                            cornerRadius = r
                        )
                    }
            )
        }

        Row(
            modifier = Modifier.matchParentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val localDensity = LocalDensity.current
            val fontScale = localDensity.fontScale
            val effectiveLabelSize = if (fontScale > 1.15f) {
                (13f / fontScale.coerceAtMost(1.35f)).sp
            } else {
                13.sp
            }

            tabs.forEachIndexed { i, tab ->
                val isSelected = i == selectedIndex
                val isExpanded = isSelected
                val isHighlighted = i == highlightedIndex
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                LaunchedEffect(pressed) {
                    pressedMap[i] = pressed
                    onAnyTabPressedChanged(pressedMap.values.any { it })
                }

                val pressScaleValue by animateFloatAsState(
                    targetValue = when {
                        reduceMotion -> 1f
                        pressed -> EuthopiarMotionTokens.PressScaleCompact
                        isScrubbing && isHighlighted -> 1.08f
                        else -> 1f
                    },
                    animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                    label = "press_${tab.name}"
                )

                val activeTabInk = if (isAmoled) Color.Black else Color(0xFF07080C)
                val tint by animateColorAsState(
                    targetValue = when {
                        isExpanded -> activeTabInk
                        isHighlighted -> accentInk
                        else -> unselectedInk
                    },
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationMicro),
                    label = "tint_${tab.name}"
                )

                val capsuleFill by animateColorAsState(
                    targetValue = if (isExpanded) {
                        if (isAmoled) {
                            AccentPrimaryAmoled.copy(alpha = if (pressed) 0.90f else 1f)
                        } else {
                            AccentPrimary.copy(alpha = if (pressed) 0.90f else 1f)
                        }
                    } else {
                        Color.Transparent
                    },
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180, easing = Motion.EaseOutQuint),
                    label = "capsuleFill_${tab.name}"
                )

                val capsuleBorderColor by animateColorAsState(
                    targetValue = if (isExpanded) {
                        Color.Transparent
                    } else {
                        Color.Transparent
                    },
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180, easing = Motion.EaseOutQuint),
                    label = "capsuleBorder_${tab.name}"
                )

                var wasHighlighted by remember { mutableStateOf(isHighlighted) }
                val iconPopScale = remember { Animatable(1f) }
                val iconShineAlpha = remember { Animatable(0f) }
                LaunchedEffect(isHighlighted, isLiquidGlass, reduceMotion) {
                    if (isHighlighted && !wasHighlighted && !reduceMotion) {
                        launch {
                            iconPopScale.snapTo(if (isLiquidGlass) 1.18f else 1.10f)
                            iconPopScale.animateTo(1f, EuthopiarMotionTokens.SpringLiquidButtonRelease)
                        }
                        launch {
                            iconShineAlpha.snapTo(if (isLiquidGlass) 0.30f else 0.16f)
                            iconShineAlpha.animateTo(0f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
                        }
                    } else if (reduceMotion) {
                        iconPopScale.snapTo(1f)
                        iconShineAlpha.snapTo(0f)
                    }
                    wasHighlighted = isHighlighted
                }

                val isProfileTab = tab == NavTab.PROFILE
                val activateTab: () -> Unit = {
                    onTabRipple(i)
                    if (isSelected) {
                        onTabReselected?.invoke(tab)
                    } else {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        } catch (_: Exception) {}
                        if (isProfileTab) {
                            com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.onTargetTapped(
                                com.bynge.ui.walkthrough.WalkthroughStep.STEP_1_PROFILE
                            )
                        }
                        onTabSelected(tab)
                    }
                }

                val tabPositionModifier = Modifier.onGloballyPositioned { coordinates ->
                    val cellBounds = coordinates.boundsInRoot()
                    tabCenterRootXMap[i] = cellBounds.center.x
                    if (isProfileTab) {
                        val insetPx = with(localDensity) { Dimens.spacing4.toPx() }
                        val pillBounds = Rect(
                            left = cellBounds.left + insetPx,
                            top = cellBounds.top + insetPx,
                            right = cellBounds.right - insetPx,
                            bottom = cellBounds.bottom - insetPx
                        )
                        val cornerRadiusPx = with(localDensity) { tabInnerRadius.toPx() }
                        com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.reportTarget(
                            step = com.bynge.ui.walkthrough.WalkthroughStep.STEP_1_PROFILE,
                            bounds = pillBounds,
                            cornerRadiusPx = cornerRadiusPx,
                            isInteractive = false
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                        .fillMaxHeight()
                        .then(tabPositionModifier)
                        .graphicsLayer {
                            scaleX = pressScaleValue
                            scaleY = pressScaleValue
                        }
                        .semantics {
                            this.role = Role.Tab
                            this.selected = isSelected
                        }
                        .selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = activateTab
                        )
                        .tvFocusable(
                            shape = tabFocusShape,
                            focusedScale = 1.0f,
                            onClick = activateTab
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .height(capsuleHeight)
                            .widthIn(max = 144.dp)
                            .clip(tabFocusShape)
                            .background(capsuleFill, tabFocusShape)
                            .border(
                                width = Dimens.HairlineWidth,
                                color = capsuleBorderColor,
                                shape = tabFocusShape
                            )
                            .animateContentSize(animationSpec = capsuleExpandSpring)
                            .padding(horizontal = if (isExpanded) 14.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.spacing24)
                                .drawBehind {
                                    val sAlpha = iconShineAlpha.value
                                    if (sAlpha > 0.01f) {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                0.0f to accentInk.copy(alpha = sAlpha),
                                                0.55f to accentInk.copy(alpha = sAlpha * 0.30f),
                                                1.0f to Color.Transparent
                                            ),
                                            radius = size.maxDimension * 0.90f
                                        )
                                    }
                                }
                                .graphicsLayer {
                                    val pop = iconPopScale.value
                                    scaleX = pop
                                    scaleY = pop
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tab.iconSet.forState(isExpanded || isHighlighted),
                                contentDescription = if (isExpanded) null else tab.title,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = if (reduceMotion) {
                                fadeIn(snap())
                            } else {
                                fadeIn(tween(durationMillis = 160, delayMillis = 30, easing = Motion.EaseOutQuint))
                            },
                            exit = if (reduceMotion) {
                                fadeOut(snap())
                            } else {
                                fadeOut(tween(durationMillis = 90, easing = Motion.EaseOutQuint))
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.title,
                                    color = tint,
                                    style = AppTypography.labelLarge.copy(
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = effectiveLabelSize,
                                        letterSpacing = (-0.01).em
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws the active liquid glass lens capsule with specular streak, luminous gradient, and refraction pool.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLens(
    cell: Rect,
    style: NavbarStyle = NavbarStyle.FLOATING
) {
    drawGlassLens(cell.left, cell.top, cell.right, cell.bottom, style)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassLens(
    cellLeft: Float,
    cellTop: Float,
    cellRight: Float,
    cellBottom: Float,
    style: NavbarStyle = NavbarStyle.FLOATING
) {
    val insetX = 6.dp.toPx()
    val insetY = 6.dp.toPx()
    val hair = Dimens.StrokeWidth.toPx()
    val w = (cellRight - cellLeft) - insetX * 2
    if (w <= 0f) return
    val top = cellTop + insetY
    val h = (cellBottom - cellTop) - insetY * 2
    val left = cellLeft + insetX

    val outerRadiusDp = when (style) {
        NavbarStyle.FLOATING -> EuthopiarRadii.pill
        NavbarStyle.DOCKED -> EuthopiarRadii.card
    }
    val innerRadiusPx = EuthopiarRadii.concentric(outerRadiusDp, 6.dp).toPx()
    val radius = CornerRadius(innerRadiusPx, innerRadiusPx)
    val tl = Offset(left, top)
    val sz = Size(w, h)

    // 1. Crisp white-tinted monochrome capsule fill
    drawRoundRect(
        color = Color.White.copy(alpha = 0.16f),
        topLeft = tl,
        size = sz,
        cornerRadius = radius
    )

    // 2. Subtle hairline rim definition
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.12f)
            ),
            startY = top,
            endY = top + h
        ),
        topLeft = tl,
        size = sz,
        cornerRadius = radius,
        style = Stroke(hair)
    )
}

/**
 * Apple Liquid Glass active lens droplet capsule:
 * - Strict concentricity (`R_outer - 4.dp`)
 * - At rest: quiet, borderless translucent fill (`White 14%`) with zero glass-on-glass outlines.
 * - While pressed or sliding (`travelNormalized > 0` or `swell > 0`): swells subtly into a raised
 *   liquid droplet with a single-direction overhead specular catchlight and soft underside shadow.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiquidDropletLens(
    cellLeft: Float,
    cellTop: Float,
    cellRight: Float,
    cellBottom: Float,
    style: NavbarStyle = NavbarStyle.FLOATING,
    travelNormalized: Float = 0f,
    swell: Float = 0f,
    velocityNormalized: Float = 0f,
    shadowPaint: android.graphics.Paint? = null
) {
    val insetX = 6.dp.toPx()
    val insetY = 6.dp.toPx()
    val hair = Dimens.StrokeWidth.toPx()
    val w = (cellRight - cellLeft) - insetX * 2
    val h = (cellBottom - cellTop) - insetY * 2
    if (w <= 0f || h <= 0f) return
    val top = cellTop + insetY
    val left = cellLeft + insetX

    val outerRadiusDp = when (style) {
        NavbarStyle.FLOATING -> EuthopiarRadii.pill
        NavbarStyle.DOCKED -> EuthopiarRadii.card
    }
    val innerRadiusPx = EuthopiarRadii.concentric(outerRadiusDp, 6.dp).toPx()
    val radius = CornerRadius(innerRadiusPx, innerRadiusPx)
    val tl = Offset(left, top)
    val sz = Size(w, h)

    val dynamicEnergy = maxOf(travelNormalized, swell).coerceIn(0f, 1f)
    val velShift = velocityNormalized.coerceIn(-1f, 1f)

    // 1. Soft Gaussian lifted separation shadow when actively pressed/gliding
    if (dynamicEnergy > 0.02f) {
        if (shadowPaint != null) {
            val dropOffset = Dimens.spacing2.toPx()
            shadowPaint.color = Color.Black.copy(
                alpha = com.bynge.ui.theme.EuthopiarLiquidGlassTokens.DropletUndersideShadowAlpha * dynamicEnergy
            ).toArgb()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(
                    left,
                    top + dropOffset,
                    left + w,
                    top + h + dropOffset,
                    innerRadiusPx,
                    innerRadiusPx,
                    shadowPaint
                )
            }
        } else {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = com.bynge.ui.theme.EuthopiarLiquidGlassTokens.DropletUndersideShadowAlpha * dynamicEnergy)
                    ),
                    startY = top,
                    endY = top + h + Dimens.spacing2.toPx()
                ),
                topLeft = Offset(left, top + Dimens.HairlineWidth.toPx()),
                size = Size(w, h + Dimens.spacing2.toPx()),
                cornerRadius = radius
            )
        }
    }

    // 2. Balanced calm frosted-crystal capsule at rest -> bright lifted liquid droplet while sliding/pressed
    val restingAlpha = com.bynge.ui.theme.EuthopiarLiquidGlassTokens.DropletRestFillAlpha +
        com.bynge.ui.theme.EuthopiarLiquidGlassTokens.DropletActiveFillBoost * dynamicEnergy
    drawRoundRect(
        color = Color.White.copy(alpha = restingAlpha),
        topLeft = tl,
        size = sz,
        cornerRadius = radius
    )

    // Top specular meniscus arc across upper curved surface
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.14f + 0.16f * dynamicEnergy),
                Color.Transparent
            ),
            startY = top,
            endY = top + h * 0.48f
        ),
        topLeft = tl,
        size = sz,
        cornerRadius = radius
    )

    // Delicate 360° perimeter crystal definition at rest; surges into velocity-shifted dual-caustic halo in motion
    val leadingBoost = (0.12f * abs(velShift) * dynamicEnergy).coerceAtMost(0.16f)
    val restRim = (0.16f + 0.54f * dynamicEnergy + if (velShift <= 0f) leadingBoost else 0f).coerceAtMost(0.84f)
    val counterRim = (0.10f + 0.30f * dynamicEnergy + if (velShift > 0f) leadingBoost else 0f).coerceAtMost(0.56f)
    drawRoundRect(
        brush = Brush.linearGradient(
            0.0f to Color.White.copy(alpha = restRim),
            0.28f to Color.White.copy(alpha = (0.07f + 0.16f * dynamicEnergy)),
            0.62f to Color.White.copy(alpha = (0.06f + 0.14f * dynamicEnergy)),
            1.0f to Color.White.copy(alpha = counterRim),
            start = Offset(left, top),
            end = Offset(left + w, top + h)
        ),
        topLeft = tl,
        size = sz,
        cornerRadius = radius,
        style = Stroke(width = hair)
    )

    // 3. Fluid internal caustic light pool shifting smoothly with droplet velocity
    if (dynamicEnergy > 0.02f) {
        val focalX = left + w * (0.5f + 0.24f * velShift)
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f * dynamicEnergy),
                    Color.Transparent
                ),
                center = Offset(focalX, top + h * 0.42f),
                radius = maxOf(w, h) * 0.68f
            ),
            topLeft = tl,
            size = sz,
            cornerRadius = radius
        )
    }
}

/**
 * Frosted-glass backdrop surface for floating navigation chrome.
 * Honors [LocalUiBlurEnabled], [LocalAmoledMode], [Context.isLowEndHardware], and API >= 31,
 * with unified 0.5dp specular hairline border and zero artificial elevation shadow.
 */
private fun Modifier.frostedGlassSurface(
    shape: Shape,
    hazeState: HazeState?
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val fallbackColor = if (isAmoled) EuthopiarColors.GlassFallbackAmoled else EuthopiarColors.GlassFallbackDark
    val canBlur = uiBlurEnabled && !isLowEnd && !reduceMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = EuthopiarGlassTokens.AppleFrostBlurRadius
                    tints = GlassDefaults.appleNavbarTints(isAmoled)
                    noiseFactor = EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(fallbackColor)
                }
            } else {
                Modifier.background(fallbackColor, shape)
            }
        )
        .appleFrostedEdgeIllumination(
            shape = shape,
            isAmoled = isAmoled,
            borderWidth = 0.85.dp,
            showBodySheen = false,
            showInnerTopGlow = canBlur
        )
}

/**
 * Computes the horizontal start clearance needed by screen content when [FrostedNavigationRail]
 * is overlaid on the start edge, including system cutout/navigation bar insets on that edge.
 */
fun calculateSideRailStartClearance(
    style: NavbarStyle,
    isCompactHeight: Boolean,
    leftSysInset: androidx.compose.ui.unit.Dp
): androidx.compose.ui.unit.Dp {
    val railBodyWidth = when (style) {
        NavbarStyle.FLOATING -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailTabletFloatingWidth
        NavbarStyle.DOCKED -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailWidthTablet
    }
    val outerGap = if (style == NavbarStyle.FLOATING) Dimens.navRailOuterMargin else 0.dp
    return leftSysInset + outerGap + railBodyWidth
}

/**
 * Apple Liquid Glass Navigation Rail for Tablets, Foldables, Landscape Phones, and TV.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FrostedNavigationRail(
    currentRoute: String,
    onTabSelected: (NavTab) -> Unit,
    onTabReselected: ((NavTab) -> Unit)? = null,
    style: NavbarStyle = NavbarStyle.FLOATING,
    isCompactHeight: Boolean = false,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val hazeState = LocalNavbarHazeState.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val effectivelyVisible = style == NavbarStyle.DOCKED || isVisible

    val layoutDirection = LocalLayoutDirection.current
    val horizontalInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
    val leftSysInset = horizontalInsets.calculateLeftPadding(layoutDirection)
    val railBodyWidth = when (style) {
        NavbarStyle.FLOATING -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailTabletFloatingWidth
        NavbarStyle.DOCKED -> if (isCompactHeight) Dimens.navRailWidthCompact else Dimens.navRailWidthTablet
    }
    val hideDistancePx = with(density) { (leftSysInset + Dimens.navRailOuterMargin + railBodyWidth + Dimens.spacing12).toPx() }

    val visibilityProgress by animateFloatAsState(
        targetValue = if (effectivelyVisible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            effectivelyVisible -> EuthopiarMotionTokens.SpringNavbarEnter
            else -> EuthopiarMotionTokens.SpringNavbarExit
        },
        label = "railVisibilityProgress"
    )

    val tabs = NavTab.entries
    val normalizedRoute = normalizeNavTabRoute(currentRoute)
    val selectedIndex = tabs.indexOfFirst { it.route == normalizedRoute }.coerceAtLeast(0)

    val shape = when (style) {
        NavbarStyle.FLOATING -> RoundedCornerShape(EuthopiarRadii.pill)
        NavbarStyle.DOCKED -> RoundedCornerShape(topEnd = EuthopiarRadii.card, bottomEnd = EuthopiarRadii.card)
    }
    val outerCornerRadius = when (style) {
        NavbarStyle.FLOATING -> EuthopiarRadii.pill
        NavbarStyle.DOCKED -> EuthopiarRadii.card
    }
    val glassStyle = LocalGlassStyle.current
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canUseLiquidBackdrop = isLiquidGlass &&
        uiBlurEnabled &&
        !isLowEnd &&
        !reduceMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val railIndicatorIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = when {
            reduceMotion -> snap()
            canUseLiquidBackdrop -> EuthopiarMotionTokens.SpringNavbarLiquidSlide
            else -> spring(dampingRatio = 0.76f, stiffness = 420f)
        },
        label = "railLiquidLensIndex"
    )
    var railAnyTabPressed by remember { androidx.compose.runtime.mutableStateOf(false) }
    val railPressProgress by animateFloatAsState(
        targetValue = if (railAnyTabPressed && !reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringMicro,
        label = "railPressGlow"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                val t = visibilityProgress.coerceIn(0f, 1f)
                val smoothT = t * t * (3f - 2f * t)
                translationX = -(1f - t) * hideDistancePx
                alpha = if (reduceMotion) {
                    t
                } else {
                    ((t - 0.12f) / 0.78f).coerceIn(0f, 1f)
                }
                if (!reduceMotion && style == NavbarStyle.FLOATING) {
                    val s = 0.94f + 0.06f * smoothT
                    scaleX = s
                    scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.15f, 0.5f)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val placementModifier = when (style) {
            NavbarStyle.FLOATING -> {
                Modifier
                    .padding(start = leftSysInset + Dimens.navRailOuterMargin)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = Dimens.spacing12)
                    .width(railBodyWidth)
            }
            NavbarStyle.DOCKED -> {
                Modifier
                    .fillMaxHeight()
                    .width(leftSysInset + railBodyWidth)
            }
        }
        val innerContentPadding = when (style) {
            NavbarStyle.FLOATING -> Modifier
            NavbarStyle.DOCKED -> Modifier
                .padding(start = leftSysInset)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = Dimens.spacing12)
        }

        val railShadowModifier = if (canUseLiquidBackdrop && style == NavbarStyle.FLOATING) {
            Modifier.glassElevationShadow(
                cornerRadius = outerCornerRadius,
                elevationAlpha = 0.22f,
                pressProgress = railPressProgress
            )
        } else {
            Modifier
        }

        val overlayHaze = LocalActiveHazeState.current
        Box(
            modifier = placementModifier
                .registerAsOverlayHazeSource(
                    hazeState = overlayHaze,
                    zIndex = 2f,
                    active = visibilityProgress > 0.01f
                )
                .then(
                    if (canUseLiquidBackdrop) {
                        railShadowModifier
                            .clip(shape)
                            .border(
                                width = Dimens.HairlineWidth,
                                color = Color.White.copy(alpha = if (isAmoled) 0.14f else 0.12f),
                                shape = shape
                            )
                    } else {
                        Modifier.frostedGlassSurface(shape = shape, hazeState = hazeState)
                    }
                )
        ) {
            if (canUseLiquidBackdrop && visibilityProgress > 0.01f) {
                val normY = ((railIndicatorIndex + 0.5f) / tabs.size.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                LiquidGlassBackdropLayer(
                    shape = shape,
                    cornerRadius = outerCornerRadius,
                    hazeState = hazeState,
                    lensCenterNormalized = Offset(0.5f, normY),
                    pressProgress = railPressProgress,
                    preset = com.bynge.ui.theme.LiquidGlassPreset.RAIL,
                    modifier = Modifier.matchParentSize()
                )
            }

            Box(
                modifier = innerContentPadding.let { base ->
                    if (isCompactHeight) base.verticalScroll(rememberScrollState()) else base
                },
                contentAlignment = Alignment.Center
            ) {
                if (style == NavbarStyle.DOCKED && !isCompactHeight) {
                    Text(
                        text = "E",
                        style = AppTypography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = EuthopiarColors.TextWhite88,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = Dimens.spacing12)
                    )
                }

                NavbarRailColumn(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    tabSlotHeight = if (isCompactHeight) Dimens.spacing56 else Dimens.spacing64,
                    showLabels = !isCompactHeight,
                    reduceMotion = reduceMotion,
                    style = style,
                    glassStyle = if (canUseLiquidBackdrop) glassStyle else GlassStyle.FROSTED,
                    isAmoled = isAmoled,
                    indicatorIndex = railIndicatorIndex,
                    onAnyTabPressedChanged = { railAnyTabPressed = it },
                    onTabSelected = onTabSelected,
                    onTabReselected = onTabReselected,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NavbarRailColumn(
    tabs: List<NavTab>,
    selectedIndex: Int,
    tabSlotHeight: androidx.compose.ui.unit.Dp,
    showLabels: Boolean,
    reduceMotion: Boolean,
    style: NavbarStyle,
    glassStyle: GlassStyle = GlassStyle.LIQUID,
    isAmoled: Boolean = false,
    indicatorIndex: Float = selectedIndex.toFloat(),
    onAnyTabPressedChanged: (Boolean) -> Unit = {},
    onTabSelected: (NavTab) -> Unit,
    onTabReselected: ((NavTab) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val count = tabs.size
    val totalHeight = tabSlotHeight * count
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID

    var activePressed by remember { androidx.compose.runtime.mutableStateOf(false) }
    val dropletSwell by animateFloatAsState(
        targetValue = if (activePressed && !reduceMotion && isLiquidGlass) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "railDropletSwell"
    )

    Box(
        modifier = modifier.height(totalHeight)
    ) {
        // Vertical sliding Liquid Glass lens rendered in draw phase
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    if (count == 0 || size.height <= 0f) return@drawBehind
                    val tabH = size.height / count
                    val delta = abs(selectedIndex - indicatorIndex).coerceIn(0f, 1.5f)
                    val stretchFactor = if (reduceMotion) 0f else delta
                    val flightStretch = if (isLiquidGlass) {
                        stretchFactor * Dimens.spacing12.toPx()
                    } else {
                        stretchFactor.coerceAtMost(1f) * Dimens.spacing4.toPx()
                    }
                    val horizontalPinch = if (isLiquidGlass && !reduceMotion) {
                        (delta.coerceAtMost(1f) * Dimens.spacing4.toPx()) - (dropletSwell * Dimens.spacing2.toPx())
                    } else {
                        0f
                    }
                    val t = (indicatorIndex * tabH - flightStretch * 0.5f - dropletSwell * Dimens.spacing2.toPx()).coerceAtLeast(0f)
                    val b = (t + tabH + flightStretch + dropletSwell * Dimens.spacing4.toPx()).coerceAtMost(size.height)
                    val l = horizontalPinch.coerceAtLeast(0f)
                    val r = (size.width - horizontalPinch).coerceAtMost(size.width)
                    if (isLiquidGlass) {
                        drawLiquidDropletLens(
                            cellLeft = l,
                            cellTop = t,
                            cellRight = r,
                            cellBottom = b,
                            style = style,
                            travelNormalized = (delta / 1.5f).coerceIn(0f, 1f),
                            swell = dropletSwell
                        )
                    } else {
                        drawGlassLens(0f, t, size.width, b, style)
                    }
                }
        )

        Column(
            modifier = Modifier.matchParentSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tabs.forEachIndexed { i, tab ->
                val isSelected = i == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                androidx.compose.runtime.LaunchedEffect(pressed) {
                    if (pressed) {
                        activePressed = true
                        onAnyTabPressedChanged(true)
                    } else {
                        activePressed = false
                        onAnyTabPressedChanged(false)
                    }
                }
                val scale = animateFloatAsState(
                    targetValue = if (pressed && !reduceMotion) EuthopiarMotionTokens.PressScaleCompact else 1f,
                    animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                    label = "rail_press_${tab.name}"
                )
                val selectedInk = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
                val unselectedInk = EuthopiarColors.TextWhite72
                val tint by animateColorAsState(
                    targetValue = if (isSelected) selectedInk else unselectedInk,
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationMicro),
                    label = "rail_tint_${tab.name}"
                )

                val tabOuterRadius = when (style) {
                    NavbarStyle.FLOATING -> EuthopiarRadii.pill
                    NavbarStyle.DOCKED -> EuthopiarRadii.card
                }
                val tabInnerRadius = EuthopiarRadii.concentric(tabOuterRadius, Dimens.spacing4)
                val tabFocusShape = RoundedCornerShape(tabInnerRadius)

                val isProfileTab = tab == NavTab.PROFILE
                val localDensity = LocalDensity.current
                val profileWalkthroughModifier = if (isProfileTab) {
                    Modifier.onGloballyPositioned { coordinates ->
                        val cellBounds = coordinates.boundsInRoot()
                        val insetPx = with(localDensity) { Dimens.spacing4.toPx() }
                        val pillBounds = Rect(
                            left = cellBounds.left + insetPx,
                            top = cellBounds.top + insetPx,
                            right = cellBounds.right - insetPx,
                            bottom = cellBounds.bottom - insetPx
                        )
                        val cornerRadiusPx = with(localDensity) { tabInnerRadius.toPx() }
                        com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.reportTarget(
                            step = com.bynge.ui.walkthrough.WalkthroughStep.STEP_1_PROFILE,
                            bounds = pillBounds,
                            cornerRadiusPx = cornerRadiusPx,
                            isInteractive = false
                        )
                    }
                } else Modifier

                val activateTab: () -> Unit = {
                    if (isSelected) {
                        onTabReselected?.invoke(tab)
                    } else {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        } catch (_: Exception) {}
                        if (isProfileTab) {
                            com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.onTargetTapped(
                                com.bynge.ui.walkthrough.WalkthroughStep.STEP_1_PROFILE
                            )
                        }
                        onTabSelected(tab)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(tabSlotHeight)
                        .then(profileWalkthroughModifier)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        }
                        .semantics {
                            this.role = Role.Tab
                            this.selected = isSelected
                        }
                        .selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = activateTab
                        )
                        .padding(horizontal = Dimens.spacing4, vertical = Dimens.spacing4)
                        .tvFocusable(
                            shape = tabFocusShape,
                            focusedScale = 1.0f,
                            onClick = activateTab
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.size(Dimens.spacing24),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.iconSet.forState(isSelected),
                            contentDescription = if (showLabels) null else tab.title,
                            tint = tint,
                            modifier = Modifier.size(if (showLabels) Dimens.iconM else Dimens.iconL)
                        )
                    }

                    if (showLabels) {
                        Spacer(modifier = Modifier.height(Dimens.spacing2))
                        val fontScale = LocalDensity.current.fontScale
                        val effectiveFontSize = if (fontScale > 1.15f) {
                            (10.5f / fontScale.coerceAtMost(1.35f)).sp
                        } else {
                            10.5.sp
                        }
                        Text(
                            text = tab.title,
                            color = tint,
                            style = AppTypography.labelSmall,
                            fontSize = effectiveFontSize,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Legacy wrapper preserved for source compatibility; delegates directly to [FrostedNavigationRail].
 */
@Composable
fun AdaptiveNavigationRail(
    currentRoute: String,
    onTabSelected: (NavTab) -> Unit,
    onTabReselected: ((NavTab) -> Unit)? = null,
    style: NavbarStyle = NavbarStyle.FLOATING,
    isCompactHeight: Boolean = false,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    FrostedNavigationRail(
        currentRoute = currentRoute,
        onTabSelected = onTabSelected,
        onTabReselected = onTabReselected,
        style = style,
        isCompactHeight = isCompactHeight,
        isVisible = isVisible,
        modifier = modifier
    )
}
