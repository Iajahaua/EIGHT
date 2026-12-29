package com.bynge.ui.library.tabs
import com.bynge.ui.icons.ByngeIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bynge.core.model.MediaType
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.download.DownloadItem
import com.bynge.download.DownloadState
import com.bynge.ui.components.AppAsyncImage
import com.bynge.ui.icons.LucideIcons
import com.bynge.ui.library.LibraryColors
import com.bynge.ui.library.LibraryDimens
import com.bynge.ui.library.LibraryFilter
import com.bynge.ui.library.LibraryItem
import com.bynge.ui.library.LibrarySortOrder
import com.bynge.ui.library.LibraryTypography
import com.bynge.ui.library.components.ContinueWatchingCard
import com.bynge.ui.library.components.LibraryGlassDropdown
import com.bynge.ui.library.components.LibraryGlassIconTile
import com.bynge.ui.library.components.LibraryGlassPill
import com.bynge.ui.library.components.LibraryGlassToggle
import com.bynge.ui.library.components.LibraryProgressBar
import com.bynge.ui.library.components.OfflinePosterBadge
import com.bynge.ui.library.components.SelectionIndicator
import com.bynge.ui.library.sanitizeTitle
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.ItemRemovalVisualState
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.LocalUiBlurEnabled
import com.bynge.ui.theme.LocalWindowDimensions
import com.bynge.ui.theme.QuietRecedeMotionTokens
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.gpuStaggeredEntrance
import com.bynge.ui.theme.isLowEndHardware
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.quietRecedeArtworkEffect
import com.bynge.ui.theme.rememberAdaptiveHorizontalPadding
import com.bynge.ui.theme.rememberQuietRecedeFrame
import com.bynge.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@Composable
fun SavedWallTab(
    items: List<LibraryItem>,
    downloadsMap: Map<String, DownloadItem>,
    continueWatchingItem: PlaybackHistoryEntity?,
    isOfflineOnly: Boolean,
    onToggleOfflineOnly: () -> Unit,
    sortOrder: LibrarySortOrder,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    selectedFilter: LibraryFilter = LibraryFilter.ALL,
    onSelectFilter: (LibraryFilter) -> Unit = {},
    filterCounts: Map<LibraryFilter, Int> = emptyMap(),
    reminders: List<com.bynge.data.local.ReminderEntity> = emptyList(),
    onRemoveReminder: ((String) -> Unit)? = null,
    onReminderClick: ((com.bynge.data.local.ReminderEntity) -> Unit)? = null,
    onJumpToDownloads: (() -> Unit)? = null,
    isSelectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelect: (String) -> Unit,
    onStartSelect: (String) -> Unit,
    onItemClick: (LibraryItem) -> Unit,
    onPlayHistoryItem: (PlaybackHistoryEntity) -> Unit,
    onHistoryItemClick: ((PlaybackHistoryEntity) -> Unit)? = null,
    onExploreClick: (() -> Unit)?,
    gridState: LazyGridState,
    removalStates: Map<String, ItemRemovalVisualState> = emptyMap(),
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    showDashboardChrome: Boolean = true
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val revealedKeys = remember { mutableSetOf<Any>() }
    val reduceMotion = LocalReduceMotion.current

    // Filter by offline only if toggled
    val displayedItems = remember(items, isOfflineOnly, downloadsMap) {
        if (!isOfflineOnly) {
            items
        } else {
            items.filter { item ->
                val dl = downloadsMap[item.mediaId] ?: downloadsMap[item.id]
                dl?.state == DownloadState.COMPLETED
            }
        }
    }

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = 155.dp,
        gap = Dimens.spacing12,
        minCols = 2,
        maxCols = 6,
        reservedStartDp = navLayout.sideRailStartClearance
    )

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridColumns),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        contentPadding = rememberAdaptiveHorizontalPadding(
            baseStart = windowDimensions.horizontalMargin,
            baseEnd = windowDimensions.horizontalMargin,
            top = Dimens.spacing8,
            bottom = navLayout.recommendedBottomContentPadding
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // 0. 2x2 Live-Count Quick Tiles (only shown when embedded without parent dashboard)
        if (showDashboardChrome && filterCounts.isNotEmpty()) {
            item(
                key = "library_quick_tiles",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        LibraryQuickCountTile(
                            label = "History",
                            count = filterCounts[LibraryFilter.HISTORY] ?: 0,
                            icon = ByngeIcons.History,
                            selected = selectedFilter == LibraryFilter.HISTORY,
                            onClick = { onSelectFilter(LibraryFilter.HISTORY) },
                            modifier = Modifier.weight(1f)
                        )
                        LibraryQuickCountTile(
                            label = "Favorites",
                            count = filterCounts[LibraryFilter.FAVORITES] ?: 0,
                            icon = LucideIcons.Bookmark,
                            selected = selectedFilter == LibraryFilter.FAVORITES,
                            onClick = { onSelectFilter(LibraryFilter.FAVORITES) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        LibraryQuickCountTile(
                            label = "Downloads",
                            count = filterCounts[LibraryFilter.DOWNLOADS] ?: 0,
                            icon = ByngeIcons.Download,
                            selected = false,
                            onClick = { onJumpToDownloads?.invoke() },
                            modifier = Modifier.weight(1f)
                        )
                        LibraryQuickCountTile(
                            label = "Watchlist",
                            count = filterCounts[LibraryFilter.WATCHLIST] ?: 0,
                            icon = LucideIcons.Check,
                            selected = selectedFilter == LibraryFilter.WATCHLIST,
                            onClick = { onSelectFilter(LibraryFilter.WATCHLIST) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 0b. Real Upcoming & Reminders strip backed by Room ReminderDao
        if (showDashboardChrome && reminders.isNotEmpty()) {
            item(
                key = "library_reminders_strip",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                val todayIso = remember {
                    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = "Upcoming & Reminders",
                        style = LibraryTypography.title14,
                        color = LibraryColors.TextWhite
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        reminders.forEach { rem ->
                            val dateLabel = when {
                                rem.releaseDateIso.isNullOrBlank() -> "TBA"
                                rem.releaseDateIso == todayIso -> "Today"
                                else -> rem.releaseDateIso
                            }
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 190.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF0E1117))
                                    .border(
                                        EuthopiarGlassTokens.HairlineWidth,
                                        EuthopiarGlassTokens.HairlineBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onReminderClick?.invoke(rem) }
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Clock,
                                    contentDescription = null,
                                    tint = Color(0xFFF4F6FA),
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sanitizeTitle(rem.title),
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.5.sp,
                                            color = LibraryColors.TextWhite
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(rem.nextEpisodeLabel, dateLabel).joinToString(" · ")
                                    Text(
                                        text = sub,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 11.sp,
                                            color = EuthopiarColors.TextWhite54
                                        ).tabularNumbers(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (onRemoveReminder != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Remove reminder",
                                                onClick = { onRemoveReminder(rem.id) }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove reminder",
                                            tint = EuthopiarColors.TextWhite54,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. Filter Row: Sort dropdown left, Offline-only toggle right
        if (items.isNotEmpty() || continueWatchingItem != null || selectedFilter != LibraryFilter.ALL) {
            item(
                key = "filter_row",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing4),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LibraryGlassDropdown(
                        selectedLabel = sortOrder.label,
                        options = LibrarySortOrder.entries.map { it.label },
                        onSelect = { label ->
                            LibrarySortOrder.entries.firstOrNull { it.label == label }?.let(onSelectSortOrder)
                        },
                        isExpanded = showSortMenu,
                        onToggleExpand = { showSortMenu = !showSortMenu },
                        onDismiss = { showSortMenu = false },
                        hazeState = hazeState
                    )

                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Switch,
                                onClick = onToggleOfflineOnly
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Offline only",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.5.sp,
                                color = if (isOfflineOnly) LibraryColors.TextWhite else EuthopiarColors.TextWhite54
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing4))
                        LibraryGlassToggle(
                            checked = isOfflineOnly,
                            onCheckedChange = { onToggleOfflineOnly() }
                        )
                    }
                }
            }

            // 1b. Scrollable Category Filters Row (48dp touch height, non-wrapping chips)
            if (showDashboardChrome) {
            item(
                key = "category_filters_row",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                val filterCategories = listOf(
                    LibraryFilter.ALL to "All",
                    LibraryFilter.WATCHLIST to "Watchlist",
                    LibraryFilter.HISTORY to "History",
                    LibraryFilter.FAVORITES to "Favorites",
                    LibraryFilter.COMPLETED to "Completed"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    filterCategories.forEach { (filter, label) ->
                        val isSelected = selectedFilter == filter
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .pressable(
                                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                    role = Role.Tab,
                                    onClick = { onSelectFilter(filter) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(Color.White)
                                        } else {
                                            Modifier
                                                .background(EuthopiarColors.SurfaceSubtle)
                                                .border(
                                                    EuthopiarGlassTokens.HairlineWidth,
                                                    EuthopiarGlassTokens.HairlineBorder,
                                                    CircleShape
                                                )
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 12.5.sp,
                                        color = if (isSelected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        // 2. Continue Watching Card
        val shouldShowContinueCard = continueWatchingItem != null &&
            (!isOfflineOnly || downloadsMap[continueWatchingItem.mediaId]?.state == DownloadState.COMPLETED) &&
            (showDashboardChrome || selectedFilter == LibraryFilter.HISTORY || selectedFilter == LibraryFilter.ALL)
        if (shouldShowContinueCard && continueWatchingItem != null) {
            item(
                key = "continue_watching_card",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                val matchingDl = downloadsMap[continueWatchingItem.mediaId]
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (windowDimensions.isWideViewport) Alignment.Center else Alignment.CenterStart
                ) {
                    Box(modifier = Modifier.widthIn(max = 580.dp)) {
                        ContinueWatchingCard(
                            historyItem = continueWatchingItem,
                            downloadItem = matchingDl,
                            onPlay = { onPlayHistoryItem(continueWatchingItem) },
                            onCardClick = {
                                if (onHistoryItemClick != null) {
                                    onHistoryItemClick(continueWatchingItem)
                                } else {
                                    val matchingItem = items.firstOrNull { it.mediaId == continueWatchingItem.mediaId }
                                    if (matchingItem != null) {
                                        onItemClick(matchingItem)
                                    } else {
                                        onPlayHistoryItem(continueWatchingItem)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // 3. Offline-only, filter-specific, and default empty states
        if (isOfflineOnly && displayedItems.isEmpty()) {
            item(
                key = "empty_offline_state",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LibraryGlassIconTile(
                        icon = ByngeIcons.Download,
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                    Text(
                        text = "No saved titles are downloaded",
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Text(
                        text = "Turn off Offline only to view all saved titles.",
                        style = LibraryTypography.metadata11,
                        color = EuthopiarColors.TextWhite54,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (!isOfflineOnly && displayedItems.isEmpty()) {
            item(
                key = "empty_saved_state",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                val (emptyTitle, emptySubtitle) = when (selectedFilter) {
                    LibraryFilter.WATCHLIST -> "Nothing in your watchlist" to "Add movies and series to watch later."
                    LibraryFilter.HISTORY -> "No watch history yet" to "Movies and episodes you watch appear here."
                    LibraryFilter.FAVORITES -> "No favorites yet" to "Mark titles as favorites to find them quickly."
                    LibraryFilter.COMPLETED -> "No completed titles" to "Titles you finish watching appear here."
                    else -> "Your Library is empty" to "Save movies and series to build your collection."
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LibraryGlassIconTile(
                        icon = LucideIcons.Bookmark,
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                    Text(
                        text = emptyTitle,
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Text(
                        text = emptySubtitle,
                        style = LibraryTypography.metadata11,
                        color = EuthopiarColors.TextWhite54,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.spacing20)
                    )

                    if (onExploreClick != null && selectedFilter == LibraryFilter.ALL) {
                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                        LibraryGlassPill(
                            text = "Explore titles",
                            onClick = onExploreClick,
                            hazeState = hazeState
                        )
                    }
                }
            }
        }

        // 4. Poster Grid Items
        itemsIndexed(
            items = displayedItems,
            key = { _, item -> item.id }
        ) { index, item ->
            val matchingDownload = downloadsMap[item.mediaId] ?: downloadsMap[item.id]
            val visualState = removalStates[item.id] ?: ItemRemovalVisualState.Idle
            Box(
                modifier = Modifier.animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = if (reduceMotion) {
                        QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                    } else {
                        QuietRecedeMotionTokens.GridPlacementSpring
                    }
                )
            ) {
                StaggeredPosterItem(
                    index = index,
                    item = item,
                    downloadItem = matchingDownload,
                    isSelectionMode = isSelectionMode,
                    isSelected = item.id in selectedIds,
                    visualState = visualState,
                    revealedKeys = revealedKeys,
                    onToggleSelect = { onToggleSelect(item.id) },
                    onStartSelect = { onStartSelect(item.id) },
                    onItemClick = { onItemClick(item) }
                )
            }
        }
    }
}

/**
 * Editorial poster item for the Saved Wall grid:
 * - 2:3 poster with 8dp radius and 0.5dp hairline border
 * - Offline badge at top-right (8dp inset)
 * - GPU-animated multi-select indicator at top-left
 * - Title 14sp Medium under poster
 * - Sub-line 11.5sp tabular muted white
 * - Thin 2dp GPU-scaled white progress bar
 */
@Composable
private fun StaggeredPosterItem(
    index: Int,
    item: LibraryItem,
    downloadItem: DownloadItem?,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    visualState: ItemRemovalVisualState = ItemRemovalVisualState.Idle,
    revealedKeys: MutableSet<Any>,
    onToggleSelect: () -> Unit,
    onStartSelect: () -> Unit,
    onItemClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val recedeFrame = rememberQuietRecedeFrame(visualState = visualState)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "saved_${item.id}",
                index = index,
                revealedKeys = revealedKeys
            )
            .pressable(
                enabled = visualState is ItemRemovalVisualState.Idle,
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onItemClick()
                },
                onLongClick = {
                    if (!isSelectionMode) onStartSelect() else onToggleSelect()
                }
            )
    ) {
        // 2:3 Poster Box with 0.5dp hairline border decoupled from optical artwork recede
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
                    .background(LibraryColors.Surface)
            ) {
                val posterUrl = item.posterUrl ?: item.backdropUrl
                AppAsyncImage(
                    model = posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    titleForFallback = sanitizeTitle(item.title),
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Crisp 0.5dp hairline border releasing cleanly before artwork fades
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
                    .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeS)
            )

            // Top-right: Offline status badge (8dp inset)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacing8)
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer { alpha = recedeFrame.badgeAlpha }
                        } else {
                            Modifier
                        }
                    )
            ) {
                OfflinePosterBadge(downloadItem = downloadItem)
            }

            // Top-left: Selection circle (in select mode), sheds crisply in 0..85ms on removal
            androidx.compose.animation.AnimatedVisibility(
                visible = isSelectionMode,
                enter = if (reduceMotion) fadeIn(snap()) else (scaleIn(tween(160), initialScale = 0.85f) + fadeIn(tween(160))),
                exit = if (reduceMotion) fadeOut(snap()) else (scaleOut(tween(85), targetScale = 0.85f) + fadeOut(tween(85))),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Dimens.spacing8)
            ) {
                SelectionIndicator(isSelected = isSelected)
            }
        }

        Column(
            modifier = if (recedeFrame.isActive) {
                val driftPx = with(density) { recedeFrame.metadataOffsetYDpx.dp.toPx() }
                Modifier.graphicsLayer {
                    alpha = recedeFrame.metadataAlpha
                    translationY = driftPx
                }
            } else {
                Modifier
            }
        ) {
            Spacer(modifier = Modifier.height(Dimens.spacing8))

            Text(
                text = sanitizeTitle(item.title),
                style = LibraryTypography.title14,
                color = LibraryColors.TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(Dimens.spacing2))

            val subline = buildString {
                if (item.mediaType == MediaType.TV_SERIES) {
                    val s = item.seasonNumber ?: 1
                    val e = item.episodeNumber ?: 1
                    append("S$s:E$e")
                    if (item.progress > 0f) {
                        val pct = (item.progress * 100).toInt()
                        append(" · $pct%")
                    }
                } else {
                    append("Movie")
                    if (item.year != null) {
                        append(" · ${item.year}")
                    }
                }
                if (downloadItem != null && downloadItem.state == DownloadState.COMPLETED) {
                    val gb = downloadItem.bytesDownloaded / (1024.0 * 1024.0 * 1024.0)
                    if (gb >= 1.0) {
                        append(" · ${String.format(Locale.US, "%.1f GB", gb)}")
                    } else if (downloadItem.bytesDownloaded > 0) {
                        append(" · ${downloadItem.bytesDownloaded / (1024 * 1024)} MB")
                    }
                }
            }

            Text(
                text = subline,
                style = LibraryTypography.metadata11.tabularNumbers(),
                color = EuthopiarColors.TextWhite54,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(Dimens.spacing4))
            LibraryProgressBar(
                progress = item.progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun LibraryQuickCountTile(
    label: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) Color(0xFFF4F6FA) else Color(0xFF0E1117)
    val contentColor = if (selected) Color(0xFF07080C) else LibraryColors.TextWhite
    val mutedColor = if (selected) Color(0xFF07080C).copy(alpha = 0.72f) else EuthopiarColors.TextWhite54
    val borderColor = if (selected) Color(0xFFF4F6FA) else EuthopiarGlassTokens.HairlineBorder

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(EuthopiarGlassTokens.HairlineWidth, borderColor, RoundedCornerShape(16.dp))
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = "$label ($count)",
                onClick = onClick
            )
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    color = contentColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$count",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = mutedColor
            ).tabularNumbers(),
            maxLines = 1
        )
    }
}
