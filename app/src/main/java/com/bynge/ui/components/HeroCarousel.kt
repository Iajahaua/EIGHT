package com.bynge.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.bynge.R
import com.bynge.core.model.MediaItem
import com.bynge.core.model.MediaType
import com.bynge.core.model.ReleaseStatus
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.ui.details.PlaybackActionState
import com.bynge.ui.details.PlaybackTargetHelper
import com.bynge.ui.icons.LucideIcons
import com.bynge.ui.theme.AccentInk
import com.bynge.ui.theme.AccentInkAmoled
import com.bynge.ui.theme.AccentPrimary
import com.bynge.ui.theme.AccentPrimaryAmoled
import com.bynge.ui.theme.AmoledSurfaceLow
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.ShapeCard
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.rememberReduceMotion
import com.bynge.ui.theme.rememberWindowDimensions
import com.bynge.ui.theme.tabularNumbers
import com.bynge.ui.util.TrimTransparentTransformation
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AUTO_ADVANCE_DURATION_MS = 9000L

/**
 * Edge-to-edge full-bleed cinema hero stage matching the EIGHT mobile reference mockup:
 * - Full-bleed [HorizontalPager] spanning ~56-60% viewport height on phones (capped cleanly on landscape/tablet/TV).
 * - Multi-stop vertical melt gradient blending seamlessly into `#07080C` / background (or pure black in AMOLED).
 * - Bottom-left overlay: Studio ClearLogo or bold uppercase Poppins display title, crisp micro-meta line
 *   showing only real metadata (`2026 · IMDb 8.7 · IMAX` when present), solid `#F4F6FA` `[▶ Play]` /
 *   `[Remind Me]` button with `#07080C` ink, and dark hairline `[+]` Watchlist toggle button.
 * - Subtle bottom-right pagination dots aligned with the CTA row.
 */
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
    playFocusRequester: FocusRequester? = null,
    stretchPx: () -> Float = { 0f },
    scrollOffsetPx: () -> Float = { 0f },
) {
    if (items.isEmpty()) return

    val configuration = LocalConfiguration.current
    val reduceMotion = rememberReduceMotion()
    val windowDimensions = rememberWindowDimensions()
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current

    val baseBg = if (isAmoled) Color.Black else MaterialTheme.colorScheme.background
    val accentPrimary = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val accentInk = if (isAmoled) AccentInkAmoled else AccentInk
    val secondarySurface = if (isAmoled) AmoledSurfaceLow.copy(alpha = 0.86f) else SurfaceLow.copy(alpha = 0.86f)

    val carouselHeight = when {
        windowDimensions.isTV -> (configuration.screenHeightDp * 0.60f).coerceIn(420f, 540f).dp
        windowDimensions.isCompactHeight -> (configuration.screenHeightDp * 0.72f).coerceIn(260f, 350f).dp
        windowDimensions.isTablet -> (configuration.screenHeightDp * 0.56f).coerceIn(420f, 540f).dp
        else -> (configuration.screenHeightDp * 0.57f).coerceIn(420f, 560f).dp
    }

    var hasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(items.size) {
        if (items.size > 1 && pagerState.currentPage == 0 && pagerState.pageCount > items.size) {
            val middlePage = (pagerState.pageCount / (2 * items.size)) * items.size
            pagerState.scrollToPage(middlePage)
        }
    }

    LaunchedEffect(items.size, reduceMotion, hasFocus, isOffScreen, pagerState.currentPage) {
        if (!reduceMotion && items.size > 1 && !isOffScreen && !hasFocus) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() }.first { !it }
                delay(AUTO_ADVANCE_DURATION_MS)
                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() || hasFocus }.first { !it }
                if (!hasFocus && !isOffScreen) {
                    val nextPage = pagerState.currentPage + 1
                    if (nextPage < pagerState.pageCount) {
                        try {
                            pagerState.animateScrollToPage(
                                page = nextPage,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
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

    val currentActualIndex = ((pagerState.currentPage % items.size) + items.size) % items.size
    val currentSlideItem = items[currentActualIndex]

    val targetTintColor = rememberPosterTint(
        itemId = currentSlideItem.id,
        imageUrl = currentSlideItem.posterUrl ?: currentSlideItem.backdropUrl,
        fallbackColor = EuthopiarColors.AmbientIndigo
    )
    val animatedTintColor by animateColorAsState(
        targetValue = targetTintColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 550, easing = LinearOutSlowInEasing),
        label = "heroMeltTintColor"
    )

    val isLandscapeOrLarge = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        windowDimensions.isTablet || windowDimensions.isTV

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heroStretchHeight(carouselHeight, stretchPx)
            .background(baseBg)
            .clipToBounds()
            .onFocusChanged { hasFocus = it.hasFocus }
    ) {
        // 1. Full-bleed edge-to-edge cinema backdrop pager
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = items.size > 1,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { virtualPage ->
            val itemIndex = ((virtualPage % items.size) + items.size) % items.size
            val item = items[itemIndex]
            HeroStageArtwork(
                item = item,
                isLandscapeOrLarge = isLandscapeOrLarge,
                baseBg = baseBg,
                scrollOffsetPx = scrollOffsetPx,
                onClick = { onDetailsClick(item) }
            )
        }

        // 2. Smooth multi-stop bottom & top gradient scrims melting seamlessly into background
        HeroStageScrims(
            baseBg = baseBg,
            dominantColor = animatedTintColor,
            isAmoled = isAmoled,
            carouselHeight = carouselHeight
        )

        // 3. Bottom-left editorial overlay + subtle bottom-right page dots
        val currentPlayback = playbackMap[currentSlideItem.id]
        val actionState = remember(currentSlideItem.id, currentPlayback) {
            PlaybackTargetHelper.resolveActionState(currentPlayback, currentSlideItem.type)
        }
        val isCurrentBookmarked = bookmarkedIds.contains(currentSlideItem.id)
        val isUpcoming = currentSlideItem.releaseStatus == ReleaseStatus.UPCOMING && onToggleReminder != null
        val isReminded = remindedIds.contains(currentSlideItem.id)

        val metaLine = remember(currentSlideItem) {
            buildHeroMetaLine(currentSlideItem)
        }
        val maxLogoWidth = if (windowDimensions.isWideViewport) {
            minOf((configuration.screenWidthDp * 0.45f).dp, 380.dp)
        } else {
            (configuration.screenWidthDp * 0.68f).dp
        }
        val ctaShape = RoundedCornerShape(10.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .adaptiveHorizontalSafePadding(
                    baseStart = windowDimensions.horizontalMargin,
                    baseEnd = windowDimensions.horizontalMargin
                )
                .padding(bottom = Dimens.spacing16)
                .graphicsLayer {
                    val scrollExitAlpha = (1f - (scrollOffsetPx() / 360.dp.toPx())).coerceIn(0f, 1f)
                    alpha = scrollExitAlpha
                },
            horizontalAlignment = Alignment.Start
        ) {
            // Animated ClearLogo or uppercase Poppins display title + micro-meta line
            AnimatedContent(
                targetState = currentSlideItem,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(tween(durationMillis = 260, easing = LinearEasing)) togetherWith
                            fadeOut(tween(durationMillis = 160, easing = LinearEasing))
                    } using SizeTransform(clip = false)
                },
                label = "heroSlideOverlayText"
            ) { slideItem ->
                val slideMetaLine = remember(slideItem) { buildHeroMetaLine(slideItem) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (windowDimensions.isWideViewport) Modifier.widthIn(max = 520.dp) else Modifier),
                    horizontalAlignment = Alignment.Start
                ) {
                    var isLogoError by remember(slideItem.logoUrl) { mutableStateOf(false) }
                    if (!slideItem.logoUrl.isNullOrBlank() && !isLogoError) {
                        val context = LocalContext.current
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(slideItem.logoUrl)
                                .crossfade(true)
                                .transformations(TrimTransparentTransformation())
                                .build(),
                            contentDescription = slideItem.title,
                            modifier = Modifier
                                .heightIn(
                                    min = if (windowDimensions.isCompactHeight) 30.dp else 36.dp,
                                    max = if (windowDimensions.isCompactHeight) 44.dp else 56.dp
                                )
                                .widthIn(max = maxLogoWidth),
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            onError = { isLogoError = true }
                        )
                    } else {
                        Text(
                            text = slideItem.title.uppercase(Locale.getDefault()),
                            style = AppTypography.displayHero.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (windowDimensions.isCompactHeight) 24.sp else 29.sp,
                                lineHeight = if (windowDimensions.isCompactHeight) 28.sp else 33.sp,
                                letterSpacing = (-0.015).em,
                                color = Color(0xFFF4F6FA)
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics {
                                contentDescription = slideItem.title
                            }
                        )
                    }

                    if (slideMetaLine.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = slideMetaLine,
                            style = AppTypography.bodySmall.tabularNumbers().copy(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                color = Color.White.copy(alpha = 0.72f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12 + 2.dp))

            // Action row: left = solid Play / Remind Me + dark hairline [+], right = subtle pagination dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isUpcoming) {
                        val reminderBg = if (isReminded) secondarySurface else accentPrimary
                        val reminderInk = if (isReminded) Color.White else accentInk
                        val reminderBorder = if (isReminded) Color.White.copy(alpha = 0.16f) else accentPrimary

                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .then(if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier)
                                .clip(ctaShape)
                                .background(reminderBg)
                                .border(1.dp, reminderBorder, ctaShape)
                                .tvFocusable(shape = ctaShape)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = if (isReminded) {
                                        "Remove reminder for ${currentSlideItem.title}"
                                    } else {
                                        "Remind me about ${currentSlideItem.title}"
                                    },
                                    onClick = { onToggleReminder?.invoke(currentSlideItem) }
                                )
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = if (isReminded) LucideIcons.Check else LucideIcons.Clock,
                                contentDescription = null,
                                tint = reminderInk,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isReminded) "Reminded" else "Remind Me",
                                style = AppTypography.labelLarge.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = reminderInk
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .then(if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier)
                                .clip(ctaShape)
                                .background(accentPrimary)
                                .tvFocusable(shape = ctaShape)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = "${actionState.label}, ${currentSlideItem.title}",
                                    onClick = { onPlayClick(currentSlideItem, currentPlayback) }
                                )
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Play,
                                contentDescription = null,
                                tint = accentInk,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = actionState.label,
                                style = AppTypography.labelLarge.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentInk
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Dark hairline [+] Watchlist toggle button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(ctaShape)
                            .background(secondarySurface)
                            .border(
                                width = 1.dp,
                                color = if (isCurrentBookmarked) accentPrimary.copy(alpha = 0.45f) else Outline,
                                shape = ctaShape
                            )
                            .tvFocusable(shape = ctaShape)
                            .pressable(
                                role = Role.Button,
                                onClickLabel = if (isCurrentBookmarked) {
                                    "Watchlist options for ${currentSlideItem.title}"
                                } else {
                                    "Add ${currentSlideItem.title} to watchlist"
                                },
                                onClick = { onBookmarkClick(currentSlideItem) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isCurrentBookmarked,
                            transitionSpec = {
                                (if (reduceMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    (fadeIn(tween(Motion.DurationPopoverEnter)) + scaleIn(initialScale = 0.85f))
                                        .togetherWith(fadeOut(tween(Motion.DurationMicro)) + scaleOut(targetScale = 0.85f))
                                }) using SizeTransform(clip = false)
                            },
                            label = "heroWatchlistIcon"
                        ) { bookmarked ->
                            Icon(
                                imageVector = if (bookmarked) LucideIcons.Check else LucideIcons.Plus,
                                contentDescription = if (bookmarked) "In watchlist" else "Add to watchlist",
                                tint = if (bookmarked) accentPrimary else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Subtle bottom-right page dots
                if (items.size > 1) {
                    HeroStagePageDots(
                        itemsCount = items.size,
                        activeIndex = currentActualIndex,
                        activeColor = accentPrimary,
                        reduceMotion = reduceMotion,
                        onDotClick = { targetIdx ->
                            val currentPage = pagerState.currentPage
                            val delta = targetIdx - currentActualIndex
                            val targetPage = (currentPage + delta).coerceIn(0, pagerState.pageCount - 1)
                            coroutineScope.launch {
                                if (reduceMotion) pagerState.scrollToPage(targetPage)
                                else pagerState.animateScrollToPage(targetPage)
                            }
                        }
                    )
                }
            }

            // Optional thin progress indicator for in-progress resume slides
            if (actionState is PlaybackActionState.Resume) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.widthIn(max = 260.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                    ) {
                        val clamped = actionState.progress.coerceIn(0f, 1f)
                        if (clamped > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(clamped)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(accentPrimary)
                            )
                        }
                    }
                    Text(
                        text = "${actionState.minutesLeft}m left",
                        style = AppTypography.timeLabel.tabularNumbers().copy(
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else if (metaLine.isEmpty()) {
                // Keep comfortable visual breathing room below hero buttons
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun HeroStageArtwork(
    item: MediaItem,
    isLandscapeOrLarge: Boolean,
    baseBg: Color,
    scrollOffsetPx: () -> Float,
    onClick: () -> Unit
) {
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

    var isImageError by remember(artworkUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Details for ${item.title}",
                onClick = onClick
            )
    ) {
        if (artworkUrl == null || isImageError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.spacing64)
                        .clip(ShapeCard)
                        .background(EuthopiarColors.SurfaceSubtle)
                        .border(Dimens.HairlineWidth, Outline, ShapeCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_type_movie_clapperboard),
                        contentDescription = item.title,
                        tint = Color.White.copy(alpha = 0.56f),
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
                        translationY = scrollY * 0.35f
                        val scale = 1f + (scrollY * 0.0003f).coerceAtMost(0.08f)
                        scaleX = scale
                        scaleY = scale
                    }
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.HeroStageScrims(
    baseBg: Color,
    dominantColor: Color,
    isAmoled: Boolean,
    carouselHeight: androidx.compose.ui.unit.Dp
) {
    // Top legibility scrim behind header & floating filter pills
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0.00f to baseBg.copy(alpha = 0.88f),
                    0.45f to baseBg.copy(alpha = 0.42f),
                    1.00f to baseBg.copy(alpha = 0.00f)
                )
            )
    )

    // Multi-stop vertical melt scrim into background (with 2dp bottom overshoot to eliminate seams)
    val meltStops = remember(baseBg, dominantColor, isAmoled) {
        calculateHeroMeltColorStops(
            baseBg = baseBg,
            dominantColor = dominantColor,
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
                    size = Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // Bottom HUD contrast scrim
    val hudScrimStops = remember(baseBg) {
        calculateHudScrimColorStops(baseBg)
    }
    val hudScrimHeight = (carouselHeight * 0.54f).coerceAtLeast(240.dp)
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
                    size = Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // Gentle left-side vignette for crisp uppercase display title contrast
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.00f to baseBg.copy(alpha = 0.48f),
                    0.42f to baseBg.copy(alpha = 0.14f),
                    0.78f to baseBg.copy(alpha = 0.00f)
                )
            )
    )
}

@Composable
private fun HeroStagePageDots(
    itemsCount: Int,
    activeIndex: Int,
    activeColor: Color,
    reduceMotion: Boolean,
    onDotClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxDots = minOf(itemsCount, 6)
    val windowStart = if (itemsCount <= maxDots) 0 else {
        (activeIndex - maxDots / 2).coerceIn(0, itemsCount - maxDots)
    }

    Row(
        modifier = modifier.semantics {
            contentDescription = "Slide ${activeIndex + 1} of $itemsCount"
        },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (slot in 0 until maxDots) {
            val slideIndex = windowStart + slot
            val isActive = slideIndex == activeIndex
            val widthDp by animateDpAsState(
                targetValue = if (isActive) 16.dp else 5.dp,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = 220, easing = LinearOutSlowInEasing),
                label = "heroDotW_$slot"
            )
            Box(
                modifier = Modifier
                    .size(width = widthDp, height = 4.dp)
                    .clip(CircleShape)
                    .background(if (isActive) activeColor else Color.White.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onDotClick(slideIndex) }
                    )
            )
        }
    }
}

/**
 * Builds the hero micro-meta line using ONLY real non-empty metadata fields.
 * Never fabricates IMDb ratings or IMAX badges.
 */
internal fun buildHeroMetaLine(item: MediaItem): String {
    val parts = mutableListOf<String>()

    item.year?.takeIf { it > 0 }?.let { parts.add(it.toString()) }

    if (item.releaseStatus != ReleaseStatus.UPCOMING) {
        val score = item.rating?.toDoubleOrNull()?.takeIf { it > 0.0 }
        if (score != null) {
            parts.add("IMDb ${String.format(Locale.US, "%.1f", score)}")
        }
    }

    val quality = item.quality?.trim().orEmpty()
    if (quality.isNotEmpty()) {
        val qLower = quality.lowercase(Locale.US)
        when {
            qLower.contains("imax") -> parts.add("IMAX")
            qLower != "hd" && qLower != "sd" && qLower != "1080p" && qLower != "720p" -> parts.add(quality)
        }
    }

    if (parts.size < 2) {
        val fallbackGenre = item.genres.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        if (fallbackGenre != null) {
            parts.add(fallbackGenre)
        } else {
            val typeLabel = when (item.type) {
                MediaType.MOVIE -> "Movie"
                MediaType.TV_SERIES -> "Series"
                MediaType.ANIME -> "Anime"
                MediaType.LIVE_TV -> "Live"
            }
            if (parts.none { it.equals(typeLabel, ignoreCase = true) }) {
                parts.add(typeLabel)
            }
        }
    }

    return parts.joinToString(" · ")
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
