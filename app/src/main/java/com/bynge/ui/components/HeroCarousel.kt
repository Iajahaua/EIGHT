package com.bynge.ui.components

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.bynge.ui.theme.Accent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.zIndex
import com.bynge.ui.icons.LucideIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.bynge.R
import com.bynge.core.model.MediaItem
import com.bynge.core.model.MediaType
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.ui.details.PlaybackActionState
import com.bynge.ui.details.PlaybackTargetHelper
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.Background
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.HairlineWidth
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalUiBlurEnabled
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.isLowEndHardware
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.rememberReduceMotion
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.ShapeCard
import com.bynge.ui.theme.ShapeFull
import com.bynge.ui.theme.adaptiveGlassPressable
import com.bynge.ui.theme.adaptiveGlassSurface
import com.bynge.ui.theme.animateLiquidPressProgress
import com.bynge.ui.theme.glassElevationShadow
import com.bynge.ui.theme.liquidButtonIconMotion
import com.bynge.ui.theme.liquidButtonLabelMotion
import com.bynge.ui.theme.liquidGlassPressable
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.rememberLiquidPressState
import com.bynge.ui.theme.LiquidGlassVariant
import com.bynge.ui.theme.rememberWindowDimensions
import com.bynge.ui.theme.tabularNumbers
import com.bynge.ui.util.TrimTransparentTransformation
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HERO_BACKGROUND_PARALLAX = 0.06f
private const val HERO_BACKGROUND_BASE_SCALE = 1.08f
private const val HERO_CONTENT_PARALLAX = 0.18f
private const val HERO_SWIPE_THRESHOLD_FRACTION = 0.16f
private const val HERO_SWIPE_VELOCITY_THRESHOLD = 300f
private const val AUTO_ADVANCE_DURATION_MS = 10000L

/**
 * Flagship Cinematic Hero Carousel Overhaul matching Part 1 - Part 7 design specifications.
 *
 * Global Visual Language:
 * - Bold, minimal, modern, cinematic atmosphere.
 * - Deep artwork field with top safe legibility scrim & multi-stop bottom melt to near-black background.
 * - Soft color haze blob behind lower hero subtly derived from the slide's dominant color tone.
 * - Studio ClearLogo with text fallback in 28-30sp medium wide tracking.
 * - Wrapping row of small glass chips (24px tall, 8px radius, 11sp, 6px gaps, outline icons, no colors).
 * - White primary pill button (48px tall, weight 1f, 15sp medium dark text, dark play icon).
 * - Glass secondary pill button (48px tall, 20px padding, outline info icon, 14sp regular text).
 * - Thin 2px progress bar (white 18% track, white 90% fill, 11sp muted minutes-left label).
 * - Centered thin 2px pagination segments (28px active with auto-advance fill, 16px inactive).
 * - 60fps hardware-accelerated stagger motion on slide transitions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroCarousel(
    items: List<MediaItem>,
    onPlayClick: (MediaItem, PlaybackHistoryEntity?) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    playbackMap: Map<String, PlaybackHistoryEntity> = emptyMap(),
    bookmarkedIds: Set<String> = emptySet(),
    remindedIds: Set<String> = emptySet(),
    onToggleReminder: ((MediaItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
    pagerState: PagerState = rememberPagerState(
        initialPage = if (items.size > 1) (1000 / 2) * items.size else 0,
        pageCount = { if (items.size > 1) items.size * 1000 else items.size.coerceAtLeast(1) }
    ),
    isOffScreen: Boolean = false,
    isFeedScrolling: () -> Boolean = { false },
    playFocusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    stretchPx: () -> Float = { 0f },
    scrollOffsetPx: () -> Float = { 0f },
) {
    if (items.isEmpty()) return

    val configuration = LocalConfiguration.current
    val reduceMotion = rememberReduceMotion()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val windowDimensions = rememberWindowDimensions()
    val accent = com.bynge.ui.theme.LocalByngeAccentColor.current

    val carouselHeight = when {
        windowDimensions.isTV -> (configuration.screenHeightDp * 0.62f).coerceIn(440f, 540f).dp
        windowDimensions.isCompactHeight -> (configuration.screenHeightDp * 0.76f).coerceIn(270f, 340f).dp
        windowDimensions.isTablet -> (configuration.screenHeightDp * 0.56f).coerceIn(420f, 520f).dp
        else -> (configuration.screenHeightDp * 0.55f + 16f).coerceIn(420f, 500f).dp
    }
    val heroHazeState = remember { HazeState() }
    var hasFocus by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val autoAdvanceProgress = remember { Animatable(0f) }
    var isUserTouching by remember { mutableStateOf(false) }
    var lastPage by remember { mutableStateOf(pagerState.currentPage) }

    LaunchedEffect(items.size, reduceMotion, hasFocus, isOffScreen, pagerState.currentPage, isUserTouching) {
        if (pagerState.currentPage != lastPage) {
            lastPage = pagerState.currentPage
            autoAdvanceProgress.snapTo(0f)
        }
        if (!reduceMotion && items.size > 1 && !isOffScreen && !isUserTouching && !hasFocus) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() }.first { !it }
                val remainingFraction = (1f - autoAdvanceProgress.value).coerceIn(0f, 1f)
                val remainingDuration = (AUTO_ADVANCE_DURATION_MS * remainingFraction).roundToInt().coerceAtLeast(1)

                autoAdvanceProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = remainingDuration, easing = LinearEasing)
                )

                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() || hasFocus || isUserTouching }.first { !it }

                if (!hasFocus && !isOffScreen && !isUserTouching) {
                    val nextPage = pagerState.currentPage + 1
                    if (nextPage < pagerState.pageCount) {
                        try {
                            pagerState.animateScrollToPage(
                                nextPage,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                            )
                        } finally {
                            if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                                withContext(NonCancellable) {
                                    val settleTarget = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                        .coerceIn(0, pagerState.pageCount - 1)
                                    pagerState.scrollToPage(settleTarget)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(items.size) {
        if (items.size > 1 && pagerState.currentPage == 0 && pagerState.pageCount > items.size) {
            val middlePage = (pagerState.pageCount / (2 * items.size)) * items.size
            pagerState.scrollToPage(middlePage)
        }
    }

    val currentVirtualPage = pagerState.currentPage
    val visiblePages = listOf(
        currentVirtualPage - 2,
        currentVirtualPage - 1,
        currentVirtualPage,
        currentVirtualPage + 1,
        currentVirtualPage + 2,
    ).distinct()
        .mapNotNull { page ->
            if (page !in 0 until pagerState.pageCount) return@mapNotNull null
            val pageOffset = heroPageOffset(pagerState, page)
            val visibility = (1f - abs(pageOffset) * 0.48f).coerceIn(0f, 1f)
            if (abs(pageOffset) > 2.25f) {
                null
            } else {
                val actualIndex = if (items.isNotEmpty()) {
                    ((page % items.size) + items.size) % items.size
                } else 0
                HeroPageLayer(
                    page = page,
                    itemIndex = actualIndex,
                    visibility = visibility,
                    offset = pageOffset,
                )
            }
        }
        .sortedByDescending { abs(it.offset) }

    val currentActualIndex = if (items.isNotEmpty()) {
        ((currentVirtualPage % items.size) + items.size) % items.size
    } else 0
    val currentSlideItem = items.getOrNull(currentActualIndex)

    val targetHazeColor = if (currentSlideItem != null) {
        rememberPosterTint(
            itemId = currentSlideItem.id,
            imageUrl = currentSlideItem.posterUrl ?: currentSlideItem.backdropUrl,
            fallbackColor = EuthopiarColors.AmbientIndigo
        )
    } else EuthopiarColors.AmbientIndigo
    val animatedHazeColor by animateColorAsState(
        targetValue = targetHazeColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 600, easing = LinearOutSlowInEasing),
        label = "heroDeckAuraColor"
    )

    val isAmoled = LocalAmoledMode.current
    val baseBg = if (isAmoled) Color.Black else Background

    val cardWidth = when {
        windowDimensions.isCompactHeight -> 142.dp
        windowDimensions.isTablet || windowDimensions.isTV -> 206.dp
        else -> 186.dp
    }
    val cardHeight = cardWidth * 1.46f
    val cardOverlapStepPx = with(density) { (cardWidth * 0.72f).toPx() }
    val deckShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heroStretchHeight(carouselHeight, stretchPx)
            .background(baseBg)
            .onFocusChanged { hasFocus = it.hasFocus }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = heroHazeState)
                .drawBehind {
                    val auraColor = androidx.compose.ui.graphics.lerp(
                        animatedHazeColor,
                        accent,
                        0.18f
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to auraColor.copy(alpha = if (isAmoled) 0.24f else 0.56f),
                            0.46f to auraColor.copy(alpha = if (isAmoled) 0.09f else 0.24f),
                            0.88f to Color.Transparent,
                            center = Offset(size.width * 0.5f, size.height * 0.36f),
                            radius = size.maxDimension * 0.78f
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.0f to baseBg
                        )
                    )
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .heroPagerGesture(
                    pagerState = pagerState,
                    itemCount = items.size,
                    coroutineScope = coroutineScope,
                    reduceMotion = reduceMotion,
                    onUserTouchChange = { isUserTouching = it },
                )
                .padding(top = Dimens.spacing4, bottom = Dimens.spacing12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = false,
                modifier = Modifier
                    .size(1.dp)
                    .graphicsLayer { alpha = 0.001f },
            ) {
                Box(modifier = Modifier.fillMaxSize())
            }

            // 3D Stacked / Tilted Poster Deck
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true),
                contentAlignment = Alignment.Center
            ) {
                visiblePages.forEach { layer ->
                    key(layer.page) {
                        val item = items[layer.itemIndex]
                        val offsetFromCenter = -layer.offset
                        val absOff = abs(offsetFromCenter)
                        val isFrontCard = absOff < 0.35f
                        val scale = (1f - absOff * 0.16f).coerceIn(0.70f, 1f)
                        val tiltDeg = (offsetFromCenter * 8.5f).coerceIn(-16f, 16f)
                        val alphaVal = (1f - absOff * 0.42f).coerceIn(0.24f, 1f)
                        val artworkUrl = remember(item.posterUrl, item.backdropUrl) {
                            (item.posterUrl ?: item.backdropUrl)?.replace("/t/p/w500/", "/t/p/w780/")
                        }

                        Box(
                            modifier = Modifier
                                .size(width = cardWidth, height = cardHeight)
                                .zIndex(10f - absOff)
                                .graphicsLayer {
                                    translationX = offsetFromCenter * cardOverlapStepPx
                                    translationY = absOff * with(density) { 10.dp.toPx() }
                                    rotationZ = if (reduceMotion) 0f else tiltDeg
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = alphaVal
                                    shadowElevation = if (isFrontCard) 24f else 8f
                                }
                                .clip(deckShape)
                                .background(EuthopiarColors.SurfaceLow)
                                .border(
                                    width = if (isFrontCard) 1.dp else 0.75.dp,
                                    color = if (isFrontCard) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.16f),
                                    shape = deckShape
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (isFrontCard) {
                                        onDetailsClick(item)
                                    } else {
                                        coroutineScope.launch {
                                            if (reduceMotion) pagerState.scrollToPage(layer.page)
                                            else pagerState.animateScrollToPage(layer.page)
                                        }
                                    }
                                }
                        ) {
                            AppAsyncImage(
                                model = artworkUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                titleForFallback = item.title,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (isFrontCard) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to Color.White.copy(alpha = 0.10f),
                                                0.18f to Color.Transparent,
                                                0.82f to Color.Transparent,
                                                1.0f to Color.Black.copy(alpha = 0.28f)
                                            )
                                        )
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = (absOff * 0.24f).coerceIn(0f, 0.45f)))
                                )
                            }
                        }
                    }
                }
            }

            if (currentSlideItem != null) {
                val currentPlayback = playbackMap[currentSlideItem.id]
                val actionState = remember(currentSlideItem.id, currentPlayback) {
                    PlaybackTargetHelper.resolveActionState(currentPlayback, currentSlideItem.type)
                }
                val isCurrentBookmarked = bookmarkedIds.contains(currentSlideItem.id)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (currentSlideItem.year != null && currentSlideItem.year != 0) {
                        Text(
                            text = currentSlideItem.year.toString(),
                            style = AppTypography.labelMedium.tabularNumbers().copy(
                                color = EuthopiarColors.TextWhite54,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }

                    Text(
                        text = currentSlideItem.title,
                        style = AppTypography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = (-0.02).em
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val typeLabel = when (currentSlideItem.type) {
                            MediaType.MOVIE -> "Movie"
                            MediaType.TV_SERIES -> "Series"
                            MediaType.ANIME -> "Anime"
                            MediaType.LIVE_TV -> "Live"
                        }
                        DeckGlassChip(text = typeLabel, hazeState = heroHazeState, isAmoled = isAmoled)

                        currentSlideItem.quality
                            ?.takeIf { it.isNotBlank() && !it.equals("1080p", ignoreCase = true) }
                            ?.let { q ->
                                DeckGlassChip(text = q, hazeState = heroHazeState, isAmoled = isAmoled)
                            }
                        currentSlideItem.genres.firstOrNull()?.takeIf { it.isNotBlank() }?.let { g ->
                            DeckGlassChip(text = g, hazeState = heroHazeState, isAmoled = isAmoled)
                        }

                        val scoreFormatted = currentSlideItem.rating?.toDoubleOrNull()?.let {
                            if (it > 0.0) String.format(java.util.Locale.US, "%.1f", it) else null
                        }
                        if (scoreFormatted != null) {
                            DeckGlassChip(
                                text = scoreFormatted,
                                icon = Icons.Filled.Star,
                                iconTint = Color(0xFFF5C518),
                                hazeState = heroHazeState,
                                isAmoled = isAmoled
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                    ) {
                        val isUpcoming = currentSlideItem.releaseStatus == com.bynge.core.model.ReleaseStatus.UPCOMING && onToggleReminder != null
                        val isReminded = remindedIds.contains(currentSlideItem.id)
                        val playPressState = rememberLiquidPressState()
                        val playPressProgress = animateLiquidPressProgress(isPressed = playPressState.isPressed, enabled = true)
                        if (isUpcoming) {
                            Box(
                                modifier = Modifier
                                    .height(38.dp)
                                    .then(if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier)
                                    .adaptiveGlassPressable(
                                        pressState = playPressState,
                                        enabled = true,
                                        onClickLabel = if (isReminded) "Remove reminder for ${currentSlideItem.title}" else "Remind me about ${currentSlideItem.title}",
                                        onClick = { onToggleReminder?.invoke(currentSlideItem) }
                                    )
                                    .tvFocusable(shape = ShapeFull)
                                    .clip(ShapeFull)
                                    .background(if (isReminded) EuthopiarColors.SurfaceSubtle else Color(0xFFF4F6FA))
                                    .border(0.85.dp, if (isReminded) accent.copy(alpha = 0.55f) else Color(0xFFF4F6FA), ShapeFull)
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isReminded) LucideIcons.Check else LucideIcons.Clock,
                                        contentDescription = null,
                                        tint = if (isReminded) Color.White else Color(0xFF07080C),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isReminded) "Reminded" else "Remind Me",
                                        style = AppTypography.labelLarge.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isReminded) Color.White else Color(0xFF07080C)
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .then(if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier)
                                .adaptiveGlassPressable(
                                    pressState = playPressState,
                                    enabled = true,
                                    onClickLabel = "${actionState.label}, ${currentSlideItem.title}",
                                    onClick = { onPlayClick(currentSlideItem, currentPlayback) }
                                )
                                .tvFocusable(shape = ShapeFull)
                                .adaptiveGlassSurface(
                                    shape = ShapeFull,
                                    cornerRadius = 19.dp,
                                    hazeState = heroHazeState,
                                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                                    pressProgress = playPressProgress,
                                    isAmoled = isAmoled,
                                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                                    touchPointNormalized = playPressState.touchNormalized,
                                    pressState = playPressState
                                )
                                .border(0.85.dp, accent.copy(alpha = 0.50f), ShapeFull)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Play,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = actionState.label,
                                    style = AppTypography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        }

                        val savePressState = rememberLiquidPressState()
                        val savePressProgress = animateLiquidPressProgress(isPressed = savePressState.isPressed, enabled = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .adaptiveGlassPressable(
                                    pressState = savePressState,
                                    enabled = true,
                                    onClickLabel = if (isCurrentBookmarked) "Saved" else "Save",
                                    onClick = { onBookmarkClick(currentSlideItem) }
                                )
                                .tvFocusable(shape = ShapeFull)
                                .adaptiveGlassSurface(
                                    shape = ShapeFull,
                                    cornerRadius = 19.dp,
                                    hazeState = heroHazeState,
                                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                                    pressProgress = savePressProgress,
                                    isAmoled = isAmoled,
                                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                                    touchPointNormalized = savePressState.touchNormalized,
                                    pressState = savePressState
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) LucideIcons.Check else LucideIcons.Plus,
                                contentDescription = if (isCurrentBookmarked) "In watchlist" else "Save to watchlist",
                                tint = if (isCurrentBookmarked) accent else Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    if (items.size > 1) {
                        val maxDots = minOf(items.size, 6)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            for (idx in 0 until maxDots) {
                                val activeDotIdx = if (items.size <= maxDots) currentActualIndex else (currentActualIndex % maxDots)
                                val isActive = idx == activeDotIdx
                                val widthAnim by animateDpAsState(
                                    targetValue = if (isActive) 18.dp else 5.dp,
                                    animationSpec = if (reduceMotion) snap() else tween(220),
                                    label = "deckDotW_$idx"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = widthAnim, height = 5.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) accent else Color.White.copy(alpha = 0.28f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckGlassChip(
    text: String,
    hazeState: HazeState,
    isAmoled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color = Color.White
) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .adaptiveGlassSurface(
                shape = ShapeFull,
                cornerRadius = 13.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                pressProgress = 0f,
                isAmoled = isAmoled,
                variant = LiquidGlassVariant.DARK_CRYSTAL
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(12.dp))
            }
            Text(
                text = text,
                style = AppTypography.labelSmall.tabularNumbers().copy(
                    color = EuthopiarColors.TextWhite88,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Floating HUD Content block for a carousel slide with staggered element entrance.
 * Action buttons sit on a separate stationary foreground layer ([HeroStationaryActionRow]) so
 * slides transition cleanly beneath them without button clip/drag interference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.HeroHudContent(
    layer: HeroPageLayer,
    item: MediaItem,
    isCurrentItem: Boolean,
    playbackHistory: PlaybackHistoryEntity?,
    itemsCount: Int,
    heroHazeState: HazeState,
    heroWidthPx: Float,
    scrollOffsetPx: () -> Float,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
    reduceMotion: Boolean
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val tenDpPx = with(density) { 10.dp.toPx() }

    val absOffset = abs(layer.offset)
    val enterFraction = (1f - absOffset).coerceIn(0f, 1f)
    // Outgoing elements fade out quickly (~150ms equivalent in transition)
    val outgoingAlpha = (1f - absOffset * 2.5f).coerceIn(0f, 1f)

    // Stagger calculations for incoming elements: logo -> chips (+40ms) -> actions (+80ms) -> progress (+120ms)
    val logoStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.15f) / 0.65f).coerceIn(0f, 1f)
    val logoAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(logoStagger) else logoStagger
    val logoRise = if (reduceMotion) 0f else (1f - logoStagger) * tenDpPx

    val chipsStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.25f) / 0.65f).coerceIn(0f, 1f)
    val chipsAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(chipsStagger) else chipsStagger
    val chipsRise = if (reduceMotion) 0f else (1f - chipsStagger) * tenDpPx

    val progressStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val progressAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(progressStagger) else progressStagger
    val progressRise = if (reduceMotion) 0f else (1f - progressStagger) * tenDpPx

    val actionState = remember(item.id, playbackHistory) {
        PlaybackTargetHelper.resolveActionState(playbackHistory, item.type)
    }

    // Clearance above centered pagination: 20dp gap + 2dp segment height
    val hudBottomPadding = if (itemsCount > 1) contentBottomPadding + 22.dp else contentBottomPadding
    val windowDimensions = rememberWindowDimensions()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (windowDimensions.isWideViewport) {
                    Modifier.widthIn(max = 580.dp)
                } else Modifier
            )
            .align(Alignment.BottomStart)
            .adaptiveHorizontalSafePadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            )
            .padding(bottom = hudBottomPadding)
            .graphicsLayer {
                val scrollExitAlpha = (1f - (scrollOffsetPx() / 320.dp.toPx())).coerceIn(0f, 1f)
                alpha = scrollExitAlpha
                translationX = -layer.offset * heroWidthPx * HERO_CONTENT_PARALLAX
            },
        horizontalAlignment = Alignment.Start
    ) {
        // 1. Studio ClearLogo (or Text Fallback)
        var isLogoError by remember(item.logoUrl) { mutableStateOf(false) }
        val maxLogoWidth = if (windowDimensions.isWideViewport) {
            minOf((configuration.screenWidthDp * 0.45f).dp, 420.dp)
        } else {
            (configuration.screenWidthDp * 0.70f).dp
        }
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = logoAlpha
                    translationY = logoRise
                }
                .padding(bottom = if (windowDimensions.isCompactHeight) 8.dp else 12.dp)
        ) {
            if (!item.logoUrl.isNullOrBlank() && !isLogoError) {
                val context = LocalContext.current
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.logoUrl)
                        .crossfade(true)
                        .transformations(TrimTransparentTransformation())
                        .build(),
                    contentDescription = item.title,
                    modifier = Modifier
                        .heightIn(
                            min = if (windowDimensions.isCompactHeight) 32.dp else 40.dp,
                            max = if (windowDimensions.isCompactHeight) 48.dp else 64.dp
                        )
                        .widthIn(max = maxLogoWidth),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    onError = { isLogoError = true }
                )
            } else {
                Text(
                    text = item.title,
                    style = AppTypography.displayHero.copy(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        letterSpacing = (-0.01).em
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        contentDescription = item.title
                    }
                )
            }
        }

        // 2. Metadata Chips (wrapping row of small glass chips, missing fields hidden)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = chipsAlpha
                    translationY = chipsRise
                }
                .padding(bottom = Dimens.spacing16)
        ) {
            HeroMetadataChips(
                year = item.year,
                type = item.type,
                quality = item.quality,
                contentRating = item.contentRating,
                imdbRating = if (item.releaseStatus == com.bynge.core.model.ReleaseStatus.UPCOMING) null else item.rating,
                rottenTomatoesRating = if (item.releaseStatus == com.bynge.core.model.ReleaseStatus.UPCOMING) null else item.rottenTomatoesRating,
                hazeState = heroHazeState
            )
        }

        // 3. Fixed Spacer matching Stationary Foreground Action Row (delinked so buttons remain steady across slides)
        Spacer(modifier = Modifier.height(Dimens.buttonHeight))

        // 4. Progress Row Slot: Thin 2px Progress Bar + Muted Minutes Left (only for Resume items)
        Spacer(modifier = Modifier.height(Dimens.spacing12))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.spacing20),
            contentAlignment = Alignment.CenterStart
        ) {
            if (actionState is PlaybackActionState.Resume) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = progressAlpha
                            translationY = progressRise
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(Dimens.spacing2)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                    ) {
                        val clampedProgress = actionState.progress.coerceIn(0f, 1f)
                        if (clampedProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(clampedProgress)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(Color.White.copy(alpha = 0.90f))
                            )
                        }
                    }
                    Text(
                        text = "${actionState.minutesLeft} min left",
                        style = AppTypography.timeLabel.tabularNumbers().copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            color = EuthopiarColors.TextWhite72,
                            shadow = androidx.compose.ui.graphics.Shadow(
                                color = Color.Black.copy(alpha = 0.40f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f
                            )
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

/**
 * Stationary Foreground Action Row (Play + Details + Watchlist) delinked from horizontal slide swipes
 * to create crisp Z-depth over sliding logos/metadata and prevent zoom/slide clipping against siblings.
 */
@Composable
private fun HeroStationaryActionRow(
    item: MediaItem,
    playbackHistory: PlaybackHistoryEntity?,
    isBookmarked: Boolean,
    heroHazeState: HazeState,
    ambientGlowColor: Color,
    playFocusRequester: androidx.compose.ui.focus.FocusRequester?,
    reduceMotion: Boolean,
    onPlayClick: (MediaItem, PlaybackHistoryEntity?) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val buttonCornerRadius = Dimens.buttonHeight / 2
    val actionState = remember(item.id, playbackHistory) {
        PlaybackTargetHelper.resolveActionState(playbackHistory, item.type)
    }

    val detailsPressState = rememberLiquidPressState()
    val detailsPressProgress = animateLiquidPressProgress(
        isPressed = detailsPressState.isPressed,
        enabled = true
    )
    val bookmarkPressState = rememberLiquidPressState()
    val bookmarkPressProgress = animateLiquidPressProgress(
        isPressed = bookmarkPressState.isPressed,
        enabled = true
    )

    // Scroll fade sits on the full-bleed parent Box above so no post-padding graphicsLayer clips
    // swelling/stretching buttons or optical elevation shadows.
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        // Primary CTA: Dedicated Sculpted Luminous Porcelain Play Pill (distinct from translucent glass siblings)
        PrimaryButton(
            text = actionState.label,
            icon = LucideIcons.Play,
            iconSize = Dimens.iconL,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            ambientGlowColor = ambientGlowColor,
            animatedLabel = true,
            onClickLabel = "${actionState.label}, ${item.title}",
            onClick = { onPlayClick(item, playbackHistory) },
            modifier = Modifier
                .weight(1f)
                .then(
                    if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier
                )
        )

        // Secondary Button: Clear Liquid Glass / Apple Frosted Details Pill
        val detailsContentColor = Color.White
        Box(
            modifier = Modifier
                .heightIn(min = Dimens.buttonHeight)
                .adaptiveGlassPressable(
                    pressState = detailsPressState,
                    enabled = true,
                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScalePill,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    onClickLabel = "Details for ${item.title}",
                    onClick = { onDetailsClick(item) }
                )
                .tvFocusable(shape = ShapeFull)
                .glassElevationShadow(cornerRadius = buttonCornerRadius, elevationAlpha = 0.18f)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = buttonCornerRadius,
                    hazeState = heroHazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                    pressProgress = detailsPressProgress,
                    isAmoled = isAmoled,
                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                    touchPointNormalized = detailsPressState.touchNormalized,
                    pressState = detailsPressState
                )
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = LucideIcons.Info,
                    contentDescription = null,
                    tint = detailsContentColor,
                    modifier = Modifier
                        .size(Dimens.iconM)
                        .liquidButtonIconMotion(
                            pressProgress = detailsPressProgress,
                            rotationDeg = -10f,
                            scaleBoost = 0.16f,
                            reduceMotion = reduceMotion
                        )
                )
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Text(
                    text = "Details",
                    fontFamily = AppFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = detailsContentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.liquidButtonLabelMotion(
                        pressProgress = detailsPressProgress,
                        nudgeX = 1.5.dp,
                        scaleBoost = 0.03f,
                        reduceMotion = reduceMotion
                    )
                )
            }
        }

        // Watchlist Button: Spherical Liquid Glass / Apple Frosted Droplet
        Box(
            modifier = Modifier
                .size(Dimens.buttonHeight)
                .adaptiveGlassPressable(
                    pressState = bookmarkPressState,
                    enabled = true,
                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    onClickLabel = if (isBookmarked) "Watchlist options for ${item.title}" else "Add ${item.title} to watchlist",
                    onClick = { onBookmarkClick(item) }
                )
                .tvFocusable(shape = ShapeFull)
                .glassElevationShadow(cornerRadius = buttonCornerRadius, elevationAlpha = 0.18f)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = buttonCornerRadius,
                    hazeState = heroHazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                    pressProgress = bookmarkPressProgress,
                    isAmoled = isAmoled,
                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                    touchPointNormalized = bookmarkPressState.touchNormalized,
                    pressState = bookmarkPressState
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isBookmarked,
                transitionSpec = {
                    val transition = if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(tween(Motion.DurationPopoverEnter)) + scaleIn(initialScale = 0.92f, animationSpec = EuthopiarMotionTokens.SpringMicro))
                            .togetherWith(fadeOut(tween(Motion.DurationMicro)) + scaleOut(targetScale = 0.92f))
                    }
                    transition using SizeTransform(clip = false)
                },
                label = "heroWatchlistTransition"
            ) { bookmarked ->
                val restTint = if (bookmarked) Accent else Color.White
                val activeTint = if (bookmarked) lerp(restTint, Color.White, bookmarkPressProgress * 0.45f) else restTint
                Icon(
                    imageVector = if (bookmarked) LucideIcons.Check else LucideIcons.Plus,
                    contentDescription = if (bookmarked) "In watchlist" else "Add to watchlist",
                    tint = activeTint,
                    modifier = Modifier
                        .size(Dimens.iconM)
                        .liquidButtonIconMotion(
                            pressProgress = bookmarkPressProgress,
                            nudgeY = if (bookmarked) (-1.5).dp else 0.dp,
                            rotationDeg = if (bookmarked) -6f else 90f,
                            scaleBoost = 0.20f,
                            reduceMotion = reduceMotion
                        )
                )
            }
        }
    }
}

/**
 * Centered carousel pagination segments matching Part 3 & Part 7 specifications:
 * - 2px tall, fully rounded.
 * - Active segment is 28px and 90% white (fills left-to-right over auto-advance).
 * - Inactive segments are 16px and 35% white.
 * - 5px gap.
 * - Smooth 250ms ease-out width and alpha transitions.
 * - Compact sliding window for >8 slides.
 * - Accurate 1-based accessibility descriptions ("Slide X of Y").
 * - Zero layout re-measure passes: widths and fills are rendered on GPU Canvas via drawRoundRect.
 */
@Composable
private fun HeroPagination(
    itemsCount: Int,
    currentVirtualPage: Int,
    progressProvider: () -> Float,
    reduceMotion: Boolean,
    currentPageOffsetFractionProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    if (itemsCount <= 1) return

    val activeIndex = if (itemsCount > 0) {
        ((currentVirtualPage % itemsCount) + itemsCount) % itemsCount
    } else 0

    val density = LocalDensity.current
    val gapPx = with(density) { 5.dp.toPx() }
    val heightPx = with(density) { 2.dp.toPx() }
    val selectedWidthPx = with(density) { 28.dp.toPx() }
    val unselectedSizePx = with(density) { 16.dp.toPx() }
    val cornerRadius = CornerRadius(heightPx / 2f, heightPx / 2f)

    if (itemsCount <= 8) {
        val dotWidths = remember(itemsCount) { FloatArray(itemsCount) }
        val dotAlphas = remember(itemsCount) { FloatArray(itemsCount) }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .semantics {
                        contentDescription = "Slide ${activeIndex + 1} of $itemsCount"
                    }
            ) {
                val offsetFraction = currentPageOffsetFractionProvider().coerceIn(-1f, 1f)
                val continuousPage = ((activeIndex.toFloat() + offsetFraction) % itemsCount + itemsCount) % itemsCount
                var totalWidthPx = (itemsCount - 1) * gapPx





                for (index in 0 until itemsCount) {

                    val rawDiff = kotlin.math.abs(index.toFloat() - continuousPage)
                    val dist = minOf(rawDiff, itemsCount.toFloat() - rawDiff)
                    val sel = (1f - dist).coerceIn(0f, 1f)
                    val dotWidthPx = unselectedSizePx + (selectedWidthPx - unselectedSizePx) * sel
                    val dotAlpha = 0.22f + (0.90f - 0.22f) * sel
                    dotWidths[index] = dotWidthPx
                    dotAlphas[index] = dotAlpha
                    totalWidthPx += dotWidthPx
                }

                var startX = (size.width - totalWidthPx) / 2f

                for (index in 0 until itemsCount) {

                    val segWidthPx = dotWidths[index]
                    val dotAlpha = dotAlphas[index]
                    val isActive = index == activeIndex

                    // Background segment pill
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (isActive) 0.35f else dotAlpha.coerceAtMost(0.35f)),
                        topLeft = Offset(startX, 0f),
                        size = Size(segWidthPx, heightPx),
                        cornerRadius = cornerRadius
                    )

                    if (isActive) {
                        val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = dotAlpha),
                                topLeft = Offset(startX, 0f),
                                size = Size(segWidthPx * fraction, heightPx),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    startX += segWidthPx + gapPx
                }
            }
        }
    } else {
        // Compact sliding window for >8 slides
        val maxVisible = 7
        val windowStart = (activeIndex - maxVisible / 2).coerceIn(0, itemsCount - maxVisible)

        val slotData = (0 until maxVisible).map { slot ->
            val slideIndex = windowStart + slot
            val isActive = slideIndex == activeIndex
            val isEdge = (slot == 0 && windowStart > 0) || (slot == maxVisible - 1 && windowStart + maxVisible < itemsCount)
            val targetWidth = when {
                isActive -> 28.dp
                isEdge -> 8.dp
                else -> 16.dp
            }
            val targetAlpha = if (isActive) 0.90f else 0.35f
            val animWidth by animateDpAsState(
                targetValue = targetWidth,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationWidth_$slot"
            )
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationAlpha_$slot"
            )
            Triple(animWidth, animAlpha, isActive)
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .semantics {
                        contentDescription = "Slide ${activeIndex + 1} of $itemsCount"
                    }
            ) {
            val widthsPx = slotData.map { with(density) { it.first.toPx() } }
            val totalWidthPx = widthsPx.sum() + (maxVisible - 1) * gapPx
            var startX = (size.width - totalWidthPx) / 2f

            for (slot in 0 until maxVisible) {
                val segWidthPx = widthsPx[slot]
                val (_, alpha, isActive) = slotData[slot]

                drawRoundRect(
                    color = Color.White.copy(alpha = if (isActive) 0.35f else alpha),
                    topLeft = Offset(startX, 0f),
                    size = Size(segWidthPx, heightPx),
                    cornerRadius = cornerRadius
                )

                if (isActive) {
                    val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                    if (fraction > 0f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = alpha),
                            topLeft = Offset(startX, 0f),
                            size = Size(segWidthPx * fraction, heightPx),
                            cornerRadius = cornerRadius
                        )
                    }
                }

                startX += segWidthPx + gapPx
            }
        }
    }
}
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.HeroScrimsOverlay(
    baseBg: Color,
    animatedHazeColor: Color,
    isAmoled: Boolean,
    carouselHeight: androidx.compose.ui.unit.Dp
) {
    // 2. Multi-stop vertical melt scrim (Smootherstep 11 stops)
    // Sized to the full hero rectangle, extending 2dp past bottom edge to prevent fractional rounding seam
    val meltStops = remember(baseBg, animatedHazeColor, isAmoled) {
        calculateHeroMeltColorStops(
            baseBg = baseBg,
            dominantColor = animatedHazeColor,
            isAmoled = isAmoled
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = meltStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 3. HUD Contrast Scrim: Runs from 48dp above top of logo down to hero bottom edge
    // Alpha rises over first 60% with smootherstep from 0 to 0.40, then holds at 0.40
    val hudScrimStops = remember(baseBg) {
        calculateHudScrimColorStops(baseBg)
    }
    val hudScrimHeight = (carouselHeight * 0.58f).coerceAtLeast(300.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(hudScrimHeight)
            .align(Alignment.BottomCenter)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = hudScrimStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 4. Side vignette for left-aligned typography contrast
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to baseBg.copy(alpha = 0.80f),
                        0.45f to baseBg.copy(alpha = 0.30f),
                        0.80f to baseBg.copy(alpha = 0.00f),
                    )
                )
            )
    )

    // 5. Top status bar and header protection scrim (75% black down to transparent ~120dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.75f),
                    0.55f to Color.Black.copy(alpha = 0.35f),
                    1.0f to Color.Black.copy(alpha = 0.00f),
                )
            )
    )
}

@Composable
private fun HeroBackdropLayer(
    layer: HeroPageLayer,
    item: MediaItem,
    heroWidthPx: Float,
    isCurrentItem: Boolean,
    reduceMotion: Boolean,
    scrollOffsetPx: () -> Float,
) {
    val configuration = LocalConfiguration.current
    val windowDimensions = rememberWindowDimensions()
    val isLandscapeOrLarge = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        windowDimensions.isTablet || windowDimensions.isTV
    val isAmoled = LocalAmoledMode.current
    val screenBg = if (isAmoled) Color.Black else Background

    val rawArtworkUrl = if (isLandscapeOrLarge) {
        item.backdropUrl ?: item.posterUrl
    } else {
        item.posterUrl ?: item.backdropUrl
    }

    val artworkUrl = remember(rawArtworkUrl, isLandscapeOrLarge) {
        if (rawArtworkUrl == null) null
        else if (isLandscapeOrLarge) {
            rawArtworkUrl.replace("/t/p/w500/", "/t/p/w1280/")
        } else {
            rawArtworkUrl.replace("/t/p/w500/", "/t/p/w780/")
        }
    }

    // Settling scale on slide change: settles from 104% (1.04f) down to 100% (1.00f)
    val settleScaleAnim = remember(layer.page) { Animatable(if (reduceMotion) 1.0f else 1.04f) }
    LaunchedEffect(layer.page, isCurrentItem, reduceMotion) {
        if (isCurrentItem && !reduceMotion) {
            settleScaleAnim.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 500, easing = LinearOutSlowInEasing)
            )
        }
    }

    // Ken Burns subtle cinematic zoom in: starts at 1.0f and gently drifts forward
    val kenBurnsScale = remember(layer.page) { Animatable(1.0f) }
    LaunchedEffect(layer.page, isCurrentItem, reduceMotion) {
        if (isCurrentItem && !reduceMotion) {
            kenBurnsScale.animateTo(
                targetValue = 1.055f,
                animationSpec = tween(
                    durationMillis = 9600,
                    easing = LinearEasing
                )
            )
        }
    }

    var isImageError by remember(artworkUrl) { mutableStateOf(false) }

    if (artworkUrl == null || isImageError) {
        // Dark neutral block with soft glass icon tile when image is missing or fails to load (Part 5)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBg)
                .graphicsLayer {
                    val scrollY = scrollOffsetPx().coerceAtLeast(0f)
                    alpha = layer.visibility
                    translationX = -layer.offset * heroWidthPx * HERO_BACKGROUND_PARALLAX
                    translationY = scrollY * 0.5f
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Dimens.spacing64)
                    .clip(ShapeCard)
                    .background(EuthopiarColors.SurfaceSubtle)
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_type_movie_clapperboard),
                    contentDescription = item.title,
                    tint = Color.White.copy(alpha = 0.60f),
                    modifier = Modifier.size(Dimens.iconXL)
                )
            }
        }
    } else {
        val context = LocalContext.current
        val imageRequest = remember(artworkUrl, context) {
            ImageRequest.Builder(context)
                .data(artworkUrl)
                .crossfade(true)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            alignment = if (isLandscapeOrLarge) Alignment.Center else Alignment.TopCenter,
            onError = { isImageError = true },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scrollY = scrollOffsetPx().coerceAtLeast(0f)
                    alpha = layer.visibility
                    translationX = -layer.offset * heroWidthPx * HERO_BACKGROUND_PARALLAX
                    // 0.5x Parallax drift: backdrop scrolls slower than the feed for true depth
                    translationY = scrollY * 0.5f
                    // Parallax zoom: poster zooms subtly into background as user scrolls down the page
                    val scrollZoom = 1f + (scrollY * 0.0005f).coerceAtMost(0.12f)
                    val scale = HERO_BACKGROUND_BASE_SCALE * settleScaleAnim.value * kenBurnsScale.value * scrollZoom
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

private data class HeroPageLayer(
    val page: Int,
    val itemIndex: Int,
    val visibility: Float,
    val offset: Float,
)

private fun heroPageOffset(
    pagerState: PagerState,
    page: Int,
): Float = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction

private fun Modifier.heroPagerGesture(
    pagerState: PagerState,
    itemCount: Int,
    coroutineScope: CoroutineScope,
    reduceMotion: Boolean,
    onUserTouchChange: (Boolean) -> Unit = {},
): Modifier {
    if (itemCount <= 1) return this

    return pointerInput(pagerState, itemCount, reduceMotion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            onUserTouchChange(true)
            val widthPx = size.width.toFloat().takeIf { it > 0f } ?: run {
                onUserTouchChange(false)
                return@awaitEachGesture
            }
            val velocityTracker = VelocityTracker().apply {
                addPosition(down.uptimeMillis, down.position)
            }
            val startPage = pagerState.currentPage
            var totalDx = 0f
            var totalDy = 0f
            var dragging = false

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    onUserTouchChange(false)
                    break
                }
                velocityTracker.addPosition(change.uptimeMillis, change.position)

                if (!change.pressed) {
                    onUserTouchChange(false)
                    if (dragging) {
                        val targetPage = resolveHeroTargetPage(
                            startPage = startPage,
                            pageCount = pagerState.pageCount,
                            totalDx = totalDx,
                            velocityX = velocityTracker.calculateVelocity().x,
                            widthPx = widthPx,
                        )
                        coroutineScope.launch {
                            if (reduceMotion) {
                                pagerState.scrollToPage(targetPage)
                            } else {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    } else if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                        coroutineScope.launch {
                            val targetPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                .coerceIn(0, pagerState.pageCount - 1)
                            if (reduceMotion) {
                                pagerState.scrollToPage(targetPage)
                            } else {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    }
                    break
                }

                val delta = change.position - change.previousPosition
                totalDx += delta.x
                totalDy += delta.y

                if (!dragging) {
                    val horizontalDrag =
                        abs(totalDx) > viewConfiguration.touchSlop && abs(totalDx) > abs(totalDy)
                    val verticalDrag =
                        abs(totalDy) > viewConfiguration.touchSlop && abs(totalDy) > abs(totalDx)

                    when {
                        verticalDrag -> {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                            }
                            onUserTouchChange(false)
                            if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                                coroutineScope.launch {
                                    val targetPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                        .coerceIn(0, pagerState.pageCount - 1)
                                    if (reduceMotion) {
                                        pagerState.scrollToPage(targetPage)
                                    } else {
                                        pagerState.animateScrollToPage(
                                            targetPage,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            }
                            break
                        }
                        horizontalDrag -> dragging = true
                        else -> continue
                    }
                }

                pagerState.dispatchRawDelta(-delta.x)
                change.consume()
            }
        }
    }
}

private fun resolveHeroTargetPage(
    startPage: Int,
    pageCount: Int,
    totalDx: Float,
    velocityX: Float,
    widthPx: Float,
): Int {
    // Kowalski momentum projection: project where finger momentum naturally settles
    val projectedDx = totalDx + (velocityX * 0.18f)
    val pageDelta = -(projectedDx / widthPx).roundToInt()
    val rawTarget = if (pageDelta != 0) {
        startPage + pageDelta
    } else if (abs(totalDx) > widthPx * HERO_SWIPE_THRESHOLD_FRACTION || abs(velocityX) > HERO_SWIPE_VELOCITY_THRESHOLD) {
        if (totalDx > 0f || velocityX > 0f) startPage - 1 else startPage + 1
    } else {
        startPage
    }
    return rawTarget.coerceIn(0, pageCount - 1)
}

/**
 * Calculates 11-stop smootherstep vertical melt scrim color stops:
 * - Curve: a(t) = 6t^5 - 15t^4 + 10t^3 starting at 30% of hero height, reaching 1.000 at 95%
 * - Zero RGB gray-fringe: uses exact baseBg RGB at 0 alpha instead of Color.Transparent
 * - LCD mode: drifts toward dominant muted color in middle (k(t) = 0.25 * 4t(1-t)) and returns to pure baseBg
 * - AMOLED mode: pure #000000 with 0 tint for 100% 0-nit OLED shutoff
 */
internal fun calculateHeroMeltColorStops(
    baseBg: Color,
    dominantColor: Color,
    isAmoled: Boolean
): Array<Pair<Float, Color>> {
    val tValues = floatArrayOf(0.0f, 0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f)
    val fractions = floatArrayOf(0.300f, 0.365f, 0.430f, 0.495f, 0.560f, 0.625f, 0.690f, 0.755f, 0.820f, 0.885f, 0.950f)
    val alphas = floatArrayOf(0.000f, 0.009f, 0.058f, 0.163f, 0.317f, 0.500f, 0.683f, 0.837f, 0.942f, 0.991f, 1.000f)

    val stops = mutableListOf<Pair<Float, Color>>()
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    stops.add(0.0f to zeroAlphaBg)

    for (i in tValues.indices) {
        val t = tValues[i]
        val fraction = fractions[i]
        val alpha = alphas[i]

        val rgbColor = if (isAmoled) {
            baseBg
        } else {
            val k = (0.25f * 4f * t * (1f - t)).coerceIn(0f, 0.25f)
            androidx.compose.ui.graphics.lerp(baseBg, dominantColor, k)
        }
        stops.add(fraction to rgbColor.copy(alpha = alpha))
    }

    stops.add(1.0f to baseBg.copy(alpha = 1.0f))
    return stops.toTypedArray()
}

/**
 * Calculates HUD contrast scrim stops:
 * - Runs from 48dp above top of logo down to hero bottom edge
 * - Alpha rises over the first 60% of its height with smootherstep from 0 to 0.40, then holds at 0.40
 */
internal fun calculateHudScrimColorStops(
    baseBg: Color
): Array<Pair<Float, Color>> {
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    val maxHudAlpha = 0.40f

    return arrayOf(
        0.00f to zeroAlphaBg,
        0.12f to baseBg.copy(alpha = maxHudAlpha * 0.058f),
        0.24f to baseBg.copy(alpha = maxHudAlpha * 0.317f),
        0.36f to baseBg.copy(alpha = maxHudAlpha * 0.683f),
        0.48f to baseBg.copy(alpha = maxHudAlpha * 0.942f),
        0.60f to baseBg.copy(alpha = maxHudAlpha),
        1.00f to baseBg.copy(alpha = maxHudAlpha)
    )
}
