package com.bynge.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.bynge.ui.theme.AccentPrimary
import com.bynge.ui.theme.AccentPrimaryAmoled
import com.bynge.ui.theme.ByngeSemanticTokens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.TextSecondary
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.ui.icons.LucideIcons
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.ItemRemovalVisualState
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalByngeAccentColor
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.LocalUiBlurEnabled
import com.bynge.ui.theme.QuietRecedeMotionTokens
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.isLowEndHardware
import com.bynge.ui.theme.performQuietRemovalHaptic
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.quietRecedeArtworkEffect
import com.bynge.ui.theme.rememberAdaptiveHorizontalPadding
import com.bynge.ui.theme.rememberQuietRecedeFrame
import com.bynge.ui.theme.rememberWindowDimensions

/**
 * Continue Watching Row matching the EIGHT mobile reference mockup:
 * Crisp Poppins heading, 2:3 vertical posters (`RoundedCornerShape(10.dp)`),
 * bottom dark `S1:E4` pill, and solid `#F4F6FA` thin progress bar along the bottom edge.
 */
@Composable
fun ContinueWatchingRow(
    items: List<PlaybackHistoryEntity>,
    onItemClick: (PlaybackHistoryEntity) -> Unit,
    onDeleteItem: ((PlaybackHistoryEntity) -> Unit)? = null,
    onClearAll: (() -> Unit)? = null,
    sectionLabelStyle: com.bynge.data.preferences.SectionLabelStyle = com.bynge.data.preferences.SectionLabelStyle.AccentBar,
    removalStates: Map<String, ItemRemovalVisualState> = emptyMap(),
    isClearingAll: Boolean = false,
    onClearAllWithVisibleIds: ((List<String>) -> Unit)? = null,
    newEpisodeBadges: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    var itemToDelete by remember { mutableStateOf<PlaybackHistoryEntity?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    val windowDimensions = rememberWindowDimensions()
    val scaleMode = LocalCardScaleMode.current
    val horizontalGap = CardDimensions.horizontalCardGap(scaleMode)
    val bottomPadding = CardDimensions.railBottomSpacing(scaleMode)
    val reduceMotion = LocalReduceMotion.current
    val view = LocalView.current

    val continueWatchingState = androidx.compose.runtime.saveable.rememberSaveable(
        "continue_watching_row",
        saver = androidx.compose.foundation.lazy.LazyListState.Saver
    ) {
        androidx.compose.foundation.lazy.LazyListState()
    }

    val headerAlpha by animateFloatAsState(
        targetValue = if (isClearingAll) 0f else 1f,
        animationSpec = if (reduceMotion) {
            tween(durationMillis = QuietRecedeMotionTokens.ReduceMotionFadeMs, easing = LinearOutSlowInEasing)
        } else {
            tween(
                durationMillis = QuietRecedeMotionTokens.ShelfHeaderFadeDurationMs,
                delayMillis = (QuietRecedeMotionTokens.DialogHandoffMs + QuietRecedeMotionTokens.ShelfHeaderFadeStartDelayMs).toInt(),
                easing = QuietRecedeMotionTokens.AlphaFadeEasing
            )
        },
        label = "continueWatchingHeaderAlpha"
    )

    val hasClearAction = onClearAll != null || onClearAllWithVisibleIds != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .adaptiveHorizontalSafePadding(
                    baseStart = windowDimensions.horizontalMargin,
                    baseEnd = windowDimensions.horizontalMargin
                )
                .padding(
                    top = CardDimensions.railTopSpacing(scaleMode),
                    bottom = CardDimensions.headerToCardsSpacing(scaleMode)
                )
                .then(
                    if (isClearingAll || headerAlpha < 0.999f) {
                        Modifier.graphicsLayer { alpha = headerAlpha }
                    } else {
                        Modifier
                    }
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Continue Watching",
                style = TextStyle(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = CardDimensions.sectionTitleFontSize(scaleMode),
                    letterSpacing = (-0.015).em,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (hasClearAction) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .tvFocusable(shape = RoundedCornerShape(6.dp))
                        .pressable(
                            role = Role.Button,
                            onClickLabel = "Clear Continue Watching",
                            onClick = { showClearAllDialog = true }
                        )
                        .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = "Clear",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = TextSecondary
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        LazyRow(
            state = continueWatchingState,
            contentPadding = rememberAdaptiveHorizontalPadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            ),
            horizontalArrangement = Arrangement.spacedBy(horizontalGap),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = items,
                key = { it.id }
            ) { item ->
                val visualState = removalStates[item.id] ?: ItemRemovalVisualState.Idle
                ContinueWatchingCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongClick = { itemToDelete = item },
                    visualState = visualState,
                    newEpisodeLabel = newEpisodeBadges[item.id],
                    modifier = Modifier.animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = when {
                            isClearingAll -> null
                            reduceMotion -> QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                            else -> QuietRecedeMotionTokens.RowPlacementSpring
                        }
                    )
                )
            }
        }
    }

    itemToDelete?.let { item ->
        val metadata = if (item.seasonNumber != null && item.episodeNumber != null) {
            "Season ${item.seasonNumber}, Episode ${item.episodeNumber}"
        } else {
            item.mediaType?.replaceFirstChar { it.uppercase() } ?: "Movie"
        }
        EuthopiarGlassDialog(
            onDismissRequest = { itemToDelete = null },
            title = "Remove from Continue Watching?",
            message = "This removes ${item.title} from your continue watching list.",
            confirmText = "Remove",
            dismissText = "Cancel",
            icon = LucideIcons.EyeOff,
            isDestructive = true,
            itemPreview = {
                EuthopiarDialogSingleItemRow(
                    title = item.title,
                    metadata = metadata,
                    posterUrl = item.posterUrl
                )
            },
            onConfirm = {
                performQuietRemovalHaptic(view)
                onDeleteItem?.invoke(item)
                itemToDelete = null
            },
            onDismiss = { itemToDelete = null }
        )
    }

    if (showClearAllDialog) {
        EuthopiarGlassDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = "Clear Continue Watching?",
            message = "This will remove all items from your continue watching list.",
            confirmText = "Clear All",
            dismissText = "Cancel",
            icon = LucideIcons.EyeOff,
            isDestructive = true,
            onConfirm = {
                performQuietRemovalHaptic(view)
                val visibleIds = continueWatchingState.layoutInfo.visibleItemsInfo
                    .mapNotNull { it.key as? String }
                if (onClearAllWithVisibleIds != null) {
                    onClearAllWithVisibleIds(visibleIds)
                } else {
                    onClearAll?.invoke()
                }
                showClearAllDialog = false
            },
            onDismiss = { showClearAllDialog = false }
        )
    }
}

@Composable
fun ContinueWatchingCard(
    item: PlaybackHistoryEntity,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    visualState: ItemRemovalVisualState = ItemRemovalVisualState.Idle,
    newEpisodeLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val scaleMode = LocalCardScaleMode.current
    val isAmoled = LocalAmoledMode.current
    val accentColor = LocalByngeAccentColor.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val recedeFrame = rememberQuietRecedeFrame(visualState = visualState)
    val cardWidth = CardDimensions.verticalWidth(scaleMode)
    val titleTopGap = CardDimensions.titleTopSpacing(scaleMode)
    val titleFontSize = CardDimensions.titleFontSize(scaleMode)
    val titleLineHeight = CardDimensions.titleLineHeight(scaleMode)

    val progress = if (item.durationMs > 0) {
        (item.currentPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val isAnime = item.mediaType?.contains("anime", ignoreCase = true) == true
    val isTv = item.seasonNumber != null || item.episodeNumber != null ||
        item.mediaType?.contains("tv", ignoreCase = true) == true ||
        item.mediaType?.contains("series", ignoreCase = true) == true ||
        isAnime
    val isSeries = isTv && (item.seasonNumber != null || item.episodeNumber != null || !item.mediaType.equals("movie", ignoreCase = true))

    val isNewEpisode = !newEpisodeLabel.isNullOrBlank()
    val tagText = when {
        isNewEpisode -> newEpisodeLabel!!
        item.seasonNumber != null && item.episodeNumber != null -> "S${item.seasonNumber}:E${item.episodeNumber}"
        item.seasonNumber != null -> "S${item.seasonNumber}"
        item.episodeNumber != null -> "E${item.episodeNumber}"
        isAnime -> "Anime"
        isSeries -> "Series"
        else -> "Movie"
    }
    val progressColor = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val pillShape = RoundedCornerShape(6.dp)
    val pillFillColor = if (isNewEpisode) {
        accentColor.copy(alpha = 0.94f)
    } else {
        Color(0xD107080C)
    }
    val pillBorderColor = if (isNewEpisode) accentColor else Outline
    val pillContentColor = if (isNewEpisode) ByngeSemanticTokens.accentContentContrast(accentColor) else Color(0xFFF4F6FA)

    Column(
        modifier = modifier
            .width(cardWidth)
            .pressable(
                enabled = visualState is ItemRemovalVisualState.Idle,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = ShapeS)
    ) {
        // 2:3 Vertical Poster (EIGHT spec, 10dp radius)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(Dimens.posterAspectRatio)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .quietRecedeArtworkEffect(
                        frame = recedeFrame,
                        blurEnabled = uiBlurEnabled,
                        isLowEnd = isLowEnd
                    )
                    .clip(ShapeS)
                    .background(SurfaceLow)
            ) {
                AppAsyncImage(
                    model = item.posterUrl ?: item.backdropUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    titleForFallback = item.title,
                    modifier = Modifier.fillMaxSize()
                )
                // Subtle bottom scrim so S1:E4 pill & progress bar stay sharp over bright posters
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.68f)
                            )
                        )
                )
            }

            // Crisp 0.5dp hairline border decoupled from artwork blur/scale
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer { alpha = recedeFrame.hairlineAlpha }
                        } else {
                            Modifier
                        }
                    )
                    .border(Dimens.HairlineWidth, Outline, ShapeS)
            )

            // Bottom dark S1:E4 pill above the progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = Dimens.spacing8, bottom = if (progress > 0f) 10.dp else Dimens.spacing8)
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer { alpha = recedeFrame.badgeAlpha }
                        } else {
                            Modifier
                        }
                    )
                    .clip(pillShape)
                    .background(pillFillColor)
                    .border(Dimens.HairlineWidth, pillBorderColor, pillShape)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = tagText,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        letterSpacing = 0.02.em,
                        fontFeatureSettings = "tnum",
                        color = pillContentColor,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Solid #F4F6FA thin progress bar along bottom edge
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(ShapeS)
                        .then(
                            if (recedeFrame.isActive) {
                                Modifier.graphicsLayer { alpha = recedeFrame.badgeAlpha }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    ProgressBarThin(
                        progress = progress,
                        color = progressColor,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(titleTopGap))

        // Dynamic single clean text line below: Title
        Text(
            text = item.title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleFontSize,
                lineHeight = titleLineHeight,
                letterSpacing = (-0.01).em,
                color = TextPrimary,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (recedeFrame.isActive) {
                val driftPx = with(density) { recedeFrame.metadataOffsetYDpx.dp.toPx() }
                Modifier.graphicsLayer {
                    alpha = recedeFrame.metadataAlpha
                    translationY = driftPx
                }
            } else {
                Modifier
            }
        )
    }
}
