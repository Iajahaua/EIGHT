package com.bynge.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bynge.core.model.MediaType
import com.bynge.data.local.AppDatabase
import com.bynge.data.local.ReminderEntity
import com.bynge.data.repository.Playlist
import com.bynge.data.repository.PlaylistRepository
import com.bynge.download.DownloadItem
import com.bynge.download.DownloadState
import com.bynge.download.StorageStats
import com.bynge.ui.components.AppAsyncImage
import com.bynge.ui.components.EuthopiarDialogMultiItemRow
import com.bynge.ui.components.EuthopiarDialogSingleItemRow
import com.bynge.ui.components.EuthopiarGlassDialog
import com.bynge.ui.components.LocalSnackbarController
import com.bynge.ui.icons.ByngeIcons
import com.bynge.ui.icons.LucideIcons
import com.bynge.ui.library.components.CreatePlaylistDialog
import com.bynge.ui.library.components.LibraryGlassPill
import com.bynge.ui.library.components.LibraryHairlineDivider
import com.bynge.ui.library.components.libraryGlassSurface
import com.bynge.ui.library.tabs.DownloadsLedgerTab
import com.bynge.ui.library.tabs.PlaylistColorPickerDialog
import com.bynge.ui.library.tabs.PlaylistDetailView
import com.bynge.ui.library.tabs.PlaylistFolderGlyph
import com.bynge.ui.library.tabs.PlaylistFolderRow
import com.bynge.ui.library.tabs.RenamePlaylistDialog
import com.bynge.ui.library.tabs.SavedWallTab
import com.bynge.ui.theme.AmoledBackground
import com.bynge.ui.theme.AmoledSurfaceLow
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.Background
import com.bynge.ui.theme.BorderHairlineAmoled
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.LocalWindowDimensions
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.PlaylistFolderColors
import com.bynge.ui.theme.ShapeCard
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.TextSecondary
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.performQuietRemovalHaptic
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun mapInitialFilterToSubView(filter: LibraryFilter?): LibraryFilter? = when (filter) {
    LibraryFilter.DOWNLOADS -> LibraryFilter.DOWNLOADS
    LibraryFilter.HISTORY, LibraryFilter.WATCHING -> LibraryFilter.HISTORY
    LibraryFilter.FAVORITES -> LibraryFilter.FAVORITES
    LibraryFilter.WATCHLIST, LibraryFilter.TO_BE_WATCHED -> LibraryFilter.WATCHLIST
    LibraryFilter.COMPLETED -> LibraryFilter.COMPLETED
    LibraryFilter.ALL, null -> null
}

private fun formatUpcomingDate(releaseDateIso: String?, todayIso: String): String {
    val iso = releaseDateIso?.trim().orEmpty()
    if (iso.isEmpty()) return "TBA"
    if (iso == todayIso) return "Today"
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)
        if (parsed != null) SimpleDateFormat("MMM d", Locale.US).format(parsed) else iso
    } catch (_: Exception) {
        iso
    }
}

@Composable
fun LibraryScreen(
    onMediaClick: (mediaId: String, type: MediaType, provider: String?) -> Unit,
    onPlayMedia: (mediaId: String, title: String, epTitle: String?, season: Int?, episode: Int?, type: MediaType) -> Unit,
    onExploreClick: (() -> Unit)? = null,
    initialFilter: LibraryFilter? = null,
    viewModel: LibraryViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    LibraryScreen(
        onMediaClick = onMediaClick,
        onPlayMedia = { mId, title, epTitle, season, episode, type, _, _ ->
            onPlayMedia(mId, title, epTitle, season, episode, type)
        },
        onPlayDownload = null,
        onExploreClick = onExploreClick,
        initialFilter = initialFilter,
        viewModel = viewModel,
        modifier = modifier
    )
}

@Composable
fun LibraryScreen(
    onMediaClick: (mediaId: String, type: MediaType, provider: String?) -> Unit,
    onPlayMedia: (mediaId: String, title: String, epTitle: String?, season: Int?, episode: Int?, type: MediaType, provider: String?, episodeData: String?) -> Unit,
    onPlayDownload: ((DownloadItem) -> Unit)? = null,
    onExploreClick: (() -> Unit)? = null,
    initialFilter: LibraryFilter? = null,
    viewModel: LibraryViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    val view = LocalView.current
    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val snackbarController = LocalSnackbarController.current
    val navbarVisible = com.bynge.ui.navigation.LocalNavbarVisible.current

    val hazeState = remember { HazeState() }
    val bgColor = if (isAmoled) AmoledBackground else Background
    val cardBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val borderColor = if (isAmoled) BorderHairlineAmoled else Outline

    // State collections (all live, zero mock data)
    val downloads by viewModel.downloads.collectAsState()
    val downloadsMap by viewModel.downloadsMap.collectAsState()
    val items by viewModel.items.collectAsState()
    val filterCounts by viewModel.filterCounts.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val savedRemovalStates by viewModel.savedRemovalStates.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val historyMap by viewModel.historyMap.collectAsState()
    val continueWatchingList by viewModel.continueWatching.collectAsState(initial = emptyList())
    val isOfflineOnly by viewModel.isOfflineOnly.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedItemIds by viewModel.selectedItemIds.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()

    val storageStats by produceState<StorageStats?>(initialValue = null, downloads) {
        value = viewModel.getStorageStats()
    }

    // Active filtered sub-view (null = main EIGHT Library dashboard)
    var activeSubViewName by rememberSaveable {
        mutableStateOf(mapInitialFilterToSubView(initialFilter)?.name)
    }
    val activeSubView: LibraryFilter? = activeSubViewName?.let { name ->
        runCatching { LibraryFilter.valueOf(name) }.getOrNull()
    }

    // Sync deep-link initialFilter cleanly
    LaunchedEffect(initialFilter) {
        if (initialFilter != null) {
            val mapped = mapInitialFilterToSubView(initialFilter)
            activeSubViewName = mapped?.name
            if (mapped != null && mapped != LibraryFilter.DOWNLOADS) {
                viewModel.selectFilter(mapped)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshReminderAirDates()
    }

    // Keep ViewModel filter aligned when restoring a saved sub-view after rotation
    LaunchedEffect(activeSubView) {
        if (activeSubView != null && activeSubView != LibraryFilter.DOWNLOADS && selectedFilter != activeSubView) {
            viewModel.selectFilter(activeSubView)
        }
    }

    // Preserve scroll states
    val dashboardListState = rememberLazyListState()
    val downloadsListState = rememberLazyListState()
    val savedGridState = rememberLazyGridState()

    val hasActiveDownloads = remember(downloads) {
        downloads.any { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
    }

    // User playlists first, then smart system playlists so every playlist is rendered cleanly
    val orderedPlaylists = remember(playlists) {
        playlists.filter { !it.isSystem } + playlists.filter { it.isSystem }
    }

    // Live playlist detail lookup by ID so renames/colors/removals stay fresh
    var selectedPlaylistIdForDetail by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPlaylistForDetail = remember(selectedPlaylistIdForDetail, playlists) {
        selectedPlaylistIdForDetail?.let { id -> playlists.firstOrNull { it.id == id } }
    }

    // Dialog states
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showConfirmDeleteDialog by remember { mutableStateOf(false) }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingRecolor by remember { mutableStateOf<Playlist?>(null) }

    val shouldHideNavbar = isSelectionMode ||
        selectedPlaylistForDetail != null ||
        showCreatePlaylistDialog ||
        showConfirmDeleteDialog ||
        playlistPendingDelete != null ||
        playlistPendingRename != null ||
        playlistPendingRecolor != null

    DisposableEffect(shouldHideNavbar, windowDimensions.useSideNavigationRail) {
        navbarVisible.value = !shouldHideNavbar
        onDispose {
            navbarVisible.value = true
        }
    }

    val continueWatchingItem = remember(continueWatchingList) {
        continueWatchingList.firstOrNull { !it.isCompleted && it.currentPositionMs > 1000L }
    }

    val openSubView: (LibraryFilter) -> Unit = { filter ->
        viewModel.exitSelectionMode()
        if (filter != LibraryFilter.DOWNLOADS) {
            viewModel.selectFilter(filter)
        }
        activeSubViewName = filter.name
    }

    val playPlaylistFromStart: (Playlist) -> Unit = { pl ->
        val firstUnfinished = pl.items.firstOrNull { item ->
            val h = historyMap[item.mediaId]
            h == null || !h.isCompleted
        } ?: pl.items.firstOrNull()

        if (firstUnfinished != null) {
            val h = historyMap[firstUnfinished.mediaId]
            val s = h?.seasonNumber ?: (if (firstUnfinished.isTvSeries) 1 else null)
            val ep = h?.episodeNumber ?: (if (firstUnfinished.isTvSeries) 1 else null)
            val epTitle = h?.episodeTitle ?: firstUnfinished.episodeTitle
            val epData = h?.episodeData ?: firstUnfinished.episodeData
                ?: (if (firstUnfinished.isTvSeries) "${firstUnfinished.mediaId}:$s:$ep" else firstUnfinished.mediaId)
            val type = if (firstUnfinished.isTvSeries) MediaType.TV_SERIES else MediaType.MOVIE

            viewModel.updatePlaylistLastPlayed(pl.id)
            onPlayMedia(
                firstUnfinished.mediaId,
                firstUnfinished.title,
                epTitle,
                s,
                ep,
                type,
                firstUnfinished.provider,
                epData
            )
        }
    }

    BackHandler(enabled = selectedPlaylistForDetail != null || isSelectionMode || activeSubView != null) {
        when {
            selectedPlaylistForDetail != null -> selectedPlaylistIdForDetail = null
            isSelectionMode -> viewModel.exitSelectionMode()
            activeSubView != null -> {
                viewModel.exitSelectionMode()
                activeSubViewName = null
            }
        }
    }

    val todayIso = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    CompositionLocalProvider(
        com.bynge.ui.longpress.LocalLongPressHazeState provides hazeState
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgColor)
        ) {
            // Flat Obsidian content root captured for downstream glass/navbar blur
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
                    .background(bgColor)
            ) {
                AnimatedContent(
                    targetState = Triple(selectedPlaylistForDetail?.id, activeSubView, selectedPlaylistForDetail),
                    contentKey = { (plId, subView, _) ->
                        when {
                            plId != null -> "playlist_$plId"
                            subView != null -> "subview_${subView.name}"
                            else -> "dashboard"
                        }
                    },
                    transitionSpec = {
                        if (reduceMotion) {
                            EnterTransition.None.togetherWith(ExitTransition.None)
                        } else {
                            val enteringDetail = targetState.first != null ||
                                (initialState.second == null && targetState.second != null)
                            if (enteringDetail) {
                                (slideInHorizontally(
                                    animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                                    initialOffsetX = { it }
                                ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                                            targetOffsetX = { -it / 4 }
                                        ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                                    )
                            } else {
                                (slideInHorizontally(
                                    animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                                    initialOffsetX = { -it / 4 }
                                ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = tween(Motion.DurationEnter, easing = Motion.DrawerCurve),
                                            targetOffsetX = { it }
                                        ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                                    )
                            }
                        }
                    },
                    label = "libraryRouteTransition",
                    modifier = Modifier.fillMaxSize()
                ) { (_, currentSubView, currentPlaylist) ->
                    when {
                        // 1. Full-screen Playlist Detail View
                        currentPlaylist != null -> {
                            PlaylistDetailView(
                                playlist = currentPlaylist,
                                historyMap = historyMap,
                                onBack = { selectedPlaylistIdForDetail = null },
                                onResumeAll = { playPlaylistFromStart(currentPlaylist) },
                                onDownloadAll = {
                                    snackbarController.show("Downloading all available titles in ${sanitizeTitle(currentPlaylist.title)}")
                                },
                                onPlayItem = { item, history ->
                                    val s = history?.seasonNumber ?: (if (item.isTvSeries) 1 else null)
                                    val ep = history?.episodeNumber ?: (if (item.isTvSeries) 1 else null)
                                    val epTitle = history?.episodeTitle ?: item.episodeTitle
                                    val epData = history?.episodeData ?: item.episodeData
                                        ?: (if (item.isTvSeries) "${item.mediaId}:$s:$ep" else item.mediaId)
                                    val type = if (item.isTvSeries) MediaType.TV_SERIES else MediaType.MOVIE

                                    viewModel.updatePlaylistLastPlayed(currentPlaylist.id)
                                    onPlayMedia(item.mediaId, item.title, epTitle, s, ep, type, item.provider, epData)
                                },
                                onDeletePlaylist = { id ->
                                    viewModel.deletePlaylist(id)
                                    selectedPlaylistIdForDetail = null
                                },
                                onRemoveItem = { itemKey ->
                                    viewModel.removeItemFromPlaylist(currentPlaylist.id, itemKey)
                                },
                                hazeState = hazeState
                            )
                        }

                        // 2. Dedicated Filtered Sub-View (History / Favorites / Downloads / Watchlist)
                        currentSubView != null -> {
                            val isDownloadsView = currentSubView == LibraryFilter.DOWNLOADS
                            val selectableIds = remember(isDownloadsView, downloads, items, isOfflineOnly, downloadsMap) {
                                if (isDownloadsView) {
                                    downloads.map { it.id }.toSet()
                                } else if (isOfflineOnly) {
                                    items.filter { item ->
                                        val dl = downloadsMap[item.mediaId] ?: downloadsMap[item.id]
                                        dl?.state == DownloadState.COMPLETED
                                    }.map { it.id }.toSet()
                                } else {
                                    items.map { it.id }.toSet()
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                // Crisp `← Library` header + Selection controls
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .adaptiveHorizontalSafePadding(
                                            baseStart = windowDimensions.horizontalMargin,
                                            baseEnd = windowDimensions.horizontalMargin
                                        )
                                        .padding(top = 8.dp, bottom = 10.dp)
                                ) {
                                    Crossfade(
                                        targetState = isSelectionMode,
                                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                                        label = "subViewHeaderCrossfade"
                                    ) { selectionActive ->
                                        if (!selectionActive) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f, fill = false)
                                                        .defaultMinSize(minHeight = 44.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .pressable(
                                                            scaleDown = 0.97f,
                                                            role = Role.Button,
                                                            onClickLabel = "Back to Library",
                                                            onClick = {
                                                                viewModel.exitSelectionMode()
                                                                activeSubViewName = null
                                                            }
                                                        )
                                                        .padding(end = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                                        contentDescription = null,
                                                        tint = TextPrimary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = "Library",
                                                        style = TextStyle(
                                                            fontFamily = AppFontFamily,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 14.sp,
                                                            color = TextSecondary
                                                        ),
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "  /  ",
                                                        style = TextStyle(
                                                            fontFamily = AppFontFamily,
                                                            fontSize = 14.sp,
                                                            color = TextSecondary.copy(alpha = 0.45f)
                                                        )
                                                    )
                                                    Text(
                                                        text = currentSubView.label,
                                                        style = TextStyle(
                                                            fontFamily = DisplayFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 20.sp,
                                                            color = TextPrimary
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.semantics { heading() }
                                                    )
                                                }

                                                if (selectableIds.isNotEmpty()) {
                                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                                    LibraryGlassPill(
                                                        text = "Select",
                                                        onClick = {
                                                            if (!reduceMotion) {
                                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            }
                                                            viewModel.startSelectionMode()
                                                        },
                                                        hazeState = hazeState
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val count = selectedItemIds.size
                                                val allSelected = selectableIds.isNotEmpty() && selectedItemIds.containsAll(selectableIds)

                                                Text(
                                                    text = "$count selected",
                                                    style = TextStyle(
                                                        fontFamily = DisplayFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 20.sp,
                                                        color = TextPrimary
                                                    ).tabularNumbers(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )

                                                Spacer(modifier = Modifier.width(Dimens.spacing8))

                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (selectableIds.isNotEmpty()) {
                                                        LibraryGlassPill(
                                                            text = if (allSelected) "Deselect all" else "Select all",
                                                            onClick = {
                                                                if (!reduceMotion) {
                                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                                if (isDownloadsView || isOfflineOnly) {
                                                                    viewModel.selectAllIds(selectableIds)
                                                                } else {
                                                                    viewModel.selectAll(items)
                                                                }
                                                            },
                                                            hazeState = hazeState
                                                        )
                                                    }

                                                    LibraryGlassPill(
                                                        text = "Done",
                                                        onClick = { viewModel.exitSelectionMode() },
                                                        hazeState = hazeState
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                LibraryHairlineDivider()

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    if (isDownloadsView) {
                                        DownloadsLedgerTab(
                                            downloads = downloads,
                                            storageStats = storageStats,
                                            isSelectionMode = isSelectionMode,
                                            selectedIds = selectedItemIds,
                                            onToggleSelect = { id ->
                                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleSelection(id)
                                            },
                                            onStartSelect = { id ->
                                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.startSelectionMode(id)
                                            },
                                            onPlayDownload = { item ->
                                                if (onPlayDownload != null) {
                                                    onPlayDownload(item)
                                                } else {
                                                    val isTv = item.isTvSeries
                                                    val epData = item.episodeId ?: item.id
                                                    onPlayMedia(
                                                        item.mediaId,
                                                        item.title,
                                                        item.subtitle,
                                                        if (isTv) item.seasonNumber ?: 1 else null,
                                                        if (isTv) item.episodeNumber ?: 1 else null,
                                                        if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                                                        item.provider ?: "Offline",
                                                        epData
                                                    )
                                                }
                                            },
                                            onPauseDownload = { viewModel.pauseDownload(it) },
                                            onResumeDownload = { viewModel.resumeDownload(it) },
                                            onExploreClick = onExploreClick,
                                            listState = downloadsListState,
                                            onMediaClick = { mediaId, isTv, provider ->
                                                onMediaClick(mediaId, if (isTv) MediaType.TV_SERIES else MediaType.MOVIE, provider)
                                            },
                                            hazeState = hazeState
                                        )
                                    } else {
                                        SavedWallTab(
                                            items = items,
                                            downloadsMap = downloadsMap,
                                            continueWatchingItem = continueWatchingItem,
                                            isOfflineOnly = isOfflineOnly,
                                            onToggleOfflineOnly = { viewModel.toggleOfflineOnly() },
                                            sortOrder = sortOrder,
                                            onSelectSortOrder = { viewModel.setSortOrder(it) },
                                            selectedFilter = currentSubView,
                                            onSelectFilter = { filter -> openSubView(filter) },
                                            filterCounts = filterCounts,
                                            reminders = reminders,
                                            onRemoveReminder = { viewModel.removeReminder(it) },
                                            onReminderClick = { rem ->
                                                val remType = try {
                                                    MediaType.valueOf(rem.mediaType)
                                                } catch (_: Exception) {
                                                    MediaType.MOVIE
                                                }
                                                onMediaClick(rem.mediaId, remType, "tmdb")
                                            },
                                            onJumpToDownloads = { openSubView(LibraryFilter.DOWNLOADS) },
                                            isSelectionMode = isSelectionMode,
                                            selectedIds = selectedItemIds,
                                            onToggleSelect = { id ->
                                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.toggleSelection(id)
                                            },
                                            onStartSelect = { id ->
                                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.startSelectionMode(id)
                                            },
                                            onItemClick = { item ->
                                                onMediaClick(item.mediaId, item.mediaType, item.provider)
                                            },
                                            onPlayHistoryItem = { h ->
                                                val isTv = h.seasonNumber != null || h.episodeNumber != null ||
                                                    h.mediaType?.contains("tv", ignoreCase = true) == true
                                                val s = h.seasonNumber ?: (if (isTv) 1 else null)
                                                val ep = h.episodeNumber ?: (if (isTv) 1 else null)
                                                val epData = h.episodeData ?: (if (isTv) "${h.mediaId}:$s:$ep" else h.mediaId)
                                                val type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE

                                                onPlayMedia(h.mediaId, h.title, h.episodeTitle, s, ep, type, h.provider, epData)
                                            },
                                            onHistoryItemClick = { h ->
                                                val isTv = h.seasonNumber != null || h.episodeNumber != null ||
                                                    h.mediaType?.contains("tv", ignoreCase = true) == true
                                                val type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE
                                                onMediaClick(h.mediaId, type, h.provider)
                                            },
                                            onExploreClick = onExploreClick,
                                            gridState = savedGridState,
                                            removalStates = savedRemovalStates,
                                            hazeState = hazeState,
                                            showDashboardChrome = false
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Main EIGHT Library Dashboard (1:1 match to middle phone reference)
                        else -> {
                            val horizontalPad = windowDimensions.horizontalMargin
                            LazyColumn(
                                state = dashboardListState,
                                contentPadding = PaddingValues(
                                    bottom = navLayout.recommendedBottomContentPadding + 16.dp
                                ),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                            ) {
                                // Top display headline: "Library" (NO old tab bar!)
                                item(key = "library_headline") {
                                    Text(
                                        text = "Library",
                                        style = TextStyle(
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (windowDimensions.isCompactHeight) 26.sp else 28.sp,
                                            lineHeight = if (windowDimensions.isCompactHeight) 32.sp else 34.sp,
                                            letterSpacing = (-0.02).em,
                                            color = TextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .adaptiveHorizontalSafePadding(
                                                baseStart = horizontalPad,
                                                baseEnd = horizontalPad
                                            )
                                            .padding(top = 12.dp, bottom = 16.dp)
                                            .semantics { heading() }
                                    )
                                }

                                // 2x2 Obsidian Bento Stat Card Grid (History, Favorites, Downloads, Watchlist)
                                item(key = "library_bento_stats") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .adaptiveHorizontalSafePadding(
                                                baseStart = horizontalPad,
                                                baseEnd = horizontalPad
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            LibraryBentoStatCard(
                                                label = "History",
                                                count = filterCounts[LibraryFilter.HISTORY] ?: 0,
                                                icon = ByngeIcons.History,
                                                cardBg = cardBg,
                                                borderColor = borderColor,
                                                onClick = { openSubView(LibraryFilter.HISTORY) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            LibraryBentoStatCard(
                                                label = "Favorites",
                                                count = filterCounts[LibraryFilter.FAVORITES] ?: 0,
                                                icon = Icons.Outlined.FavoriteBorder,
                                                cardBg = cardBg,
                                                borderColor = borderColor,
                                                onClick = { openSubView(LibraryFilter.FAVORITES) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            LibraryBentoStatCard(
                                                label = "Downloads",
                                                count = filterCounts[LibraryFilter.DOWNLOADS] ?: downloads.size,
                                                icon = ByngeIcons.Download,
                                                cardBg = cardBg,
                                                borderColor = borderColor,
                                                showLiveDot = hasActiveDownloads,
                                                onClick = { openSubView(LibraryFilter.DOWNLOADS) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            LibraryBentoStatCard(
                                                label = "Watchlist",
                                                count = filterCounts[LibraryFilter.WATCHLIST] ?: 0,
                                                icon = LucideIcons.Bookmark,
                                                cardBg = cardBg,
                                                borderColor = borderColor,
                                                onClick = { openSubView(LibraryFilter.WATCHLIST) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                // Playlists section header: "Playlists" left + "+ New" right
                                item(key = "library_playlists_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .adaptiveHorizontalSafePadding(
                                                baseStart = horizontalPad,
                                                baseEnd = horizontalPad
                                            )
                                            .padding(top = 24.dp, bottom = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Playlists",
                                            style = TextStyle(
                                                fontFamily = DisplayFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 17.sp,
                                                lineHeight = 22.sp,
                                                color = TextPrimary
                                            ),
                                            modifier = Modifier.semantics { heading() }
                                        )

                                        Row(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .pressable(
                                                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                                    role = Role.Button,
                                                    onClickLabel = "Create new playlist",
                                                    onClick = { showCreatePlaylistDialog = true }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                tint = TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "New",
                                                style = TextStyle(
                                                    fontFamily = AppFontFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 13.5.sp,
                                                    color = TextSecondary
                                                )
                                            )
                                        }
                                    }
                                }

                                // Playlists folder rows
                                if (orderedPlaylists.isEmpty()) {
                                    item(key = "library_playlists_empty") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .adaptiveHorizontalSafePadding(
                                                    baseStart = horizontalPad,
                                                    baseEnd = horizontalPad
                                                )
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(cardBg)
                                                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                                                .pressable(
                                                    scaleDown = 0.985f,
                                                    role = Role.Button,
                                                    onClick = { showCreatePlaylistDialog = true }
                                                )
                                                .padding(horizontal = 16.dp, vertical = 18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            PlaylistFolderGlyph(color = PlaylistFolderColors.Slate)
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "No playlists yet",
                                                    style = TextStyle(
                                                        fontFamily = AppFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 14.5.sp,
                                                        color = TextPrimary
                                                    )
                                                )
                                                Text(
                                                    text = "Tap + New to create a folder",
                                                    style = TextStyle(
                                                        fontFamily = AppFontFamily,
                                                        fontSize = 12.sp,
                                                        color = TextSecondary
                                                    )
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    items(
                                        items = orderedPlaylists,
                                        key = { "dash_pl_${it.id}" }
                                    ) { playlist ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .adaptiveHorizontalSafePadding(
                                                    baseStart = horizontalPad,
                                                    baseEnd = horizontalPad
                                                )
                                                .padding(bottom = 10.dp)
                                        ) {
                                            PlaylistFolderRow(
                                                playlist = playlist,
                                                onClick = { selectedPlaylistIdForDetail = playlist.id },
                                                onOpen = { selectedPlaylistIdForDetail = playlist.id },
                                                onPlayAll = if (playlist.items.isNotEmpty()) {
                                                    { playPlaylistFromStart(playlist) }
                                                } else null,
                                                onRename = if (!playlist.isSystem) {
                                                    { playlistPendingRename = playlist }
                                                } else null,
                                                onEditColor = if (!playlist.isSystem) {
                                                    { playlistPendingRecolor = playlist }
                                                } else null,
                                                onDelete = if (!playlist.isSystem) {
                                                    { playlistPendingDelete = playlist }
                                                } else null
                                            )
                                        }
                                    }
                                }

                                // Upcoming section header
                                item(key = "library_upcoming_header") {
                                    Text(
                                        text = "Upcoming",
                                        style = TextStyle(
                                            fontFamily = DisplayFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 17.sp,
                                            lineHeight = 22.sp,
                                            color = TextPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .adaptiveHorizontalSafePadding(
                                                baseStart = horizontalPad,
                                                baseEnd = horizontalPad
                                            )
                                            .padding(top = 18.dp, bottom = 12.dp)
                                            .semantics { heading() }
                                    )
                                }

                                // Upcoming horizontal poster strip backed by real ReminderDao
                                item(key = "library_upcoming_strip") {
                                    if (reminders.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .adaptiveHorizontalSafePadding(
                                                    baseStart = horizontalPad,
                                                    baseEnd = horizontalPad
                                                )
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(cardBg)
                                                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                                                .padding(horizontal = 16.dp, vertical = 16.dp)
                                        ) {
                                            Text(
                                                text = "Tap Remind Me on upcoming titles to track releases here",
                                                style = TextStyle(
                                                    fontFamily = AppFontFamily,
                                                    fontWeight = FontWeight.Normal,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp,
                                                    color = TextSecondary
                                                )
                                            )
                                        }
                                    } else {
                                        LazyRow(
                                            contentPadding = PaddingValues(
                                                start = horizontalPad + navLayout.sideRailStartClearance,
                                                end = horizontalPad
                                            ),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            items(
                                                items = reminders,
                                                key = { "upcoming_rem_${it.id}" }
                                            ) { rem ->
                                                UpcomingReminderPosterCard(
                                                    reminder = rem,
                                                    todayIso = todayIso,
                                                    cardBg = cardBg,
                                                    borderColor = borderColor,
                                                    onCardClick = {
                                                        val remType = try {
                                                            MediaType.valueOf(rem.mediaType)
                                                        } catch (_: Exception) {
                                                            MediaType.MOVIE
                                                        }
                                                        onMediaClick(rem.mediaId, remType, "tmdb")
                                                    },
                                                    onToggleReminder = {
                                                        val snapshot = rem
                                                        viewModel.removeReminder(snapshot.id)
                                                        snackbarController.show(
                                                            message = "Removed reminder for \"${sanitizeTitle(snapshot.title)}\"",
                                                            actionLabel = "Undo",
                                                            durationMillis = 4000L
                                                        ) {
                                                            coroutineScope.launch(Dispatchers.IO) {
                                                                runCatching {
                                                                    AppDatabase.getInstance(context).reminderDao().upsert(snapshot)
                                                                }
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Glass Action Bar in Selection Mode (only inside sub-views)
            AnimatedVisibility(
                visible = isSelectionMode && activeSubView != null,
                enter = if (reduceMotion) {
                    fadeIn(snap())
                } else {
                    slideInVertically(
                        animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                        initialOffsetY = { it }
                    ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
                },
                exit = if (reduceMotion) {
                    fadeOut(snap())
                } else {
                    slideOutVertically(
                        animationSpec = tween(Motion.DurationExit, easing = Motion.DrawerCurve),
                        targetOffsetY = { it }
                    ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16)
                    .navigationBarsPadding()
                    .padding(bottom = Dimens.spacing20)
                    .widthIn(max = 460.dp)
            ) {
                val count = selectedItemIds.size
                val isDownloadsView = activeSubView == LibraryFilter.DOWNLOADS
                val actionLabel = if (isDownloadsView) {
                    if (count == 0) "Delete downloads" else "Delete $count download${if (count != 1) "s" else ""}"
                } else {
                    if (count == 0) "Remove from saved" else "Remove $count title${if (count != 1) "s" else ""}"
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                        .libraryGlassSurface(
                            shape = ShapeCard,
                            hazeState = hazeState,
                            isActive = true
                        )
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            enabled = count > 0,
                            onClick = {
                                if (count > 0) {
                                    showConfirmDeleteDialog = true
                                }
                            }
                        )
                        .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = ByngeIcons.DeleteOutline,
                            contentDescription = null,
                            tint = if (count > 0) Color.White else EuthopiarColors.TextWhite42,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Text(
                            text = actionLabel,
                            style = LibraryTypography.title14.tabularNumbers(),
                            color = if (count > 0) Color.White else EuthopiarColors.TextWhite42,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Destructive Action Confirmation Dialog (for selection mode inside sub-views)
            if (showConfirmDeleteDialog) {
                val isDownloadsView = activeSubView == LibraryFilter.DOWNLOADS
                val count = selectedItemIds.size
                val previewItems: List<Triple<String, String, String?>> = if (isDownloadsView) {
                    downloads.filter { it.id in selectedItemIds }.map { dl ->
                        val meta = if (!dl.subtitle.isNullOrBlank()) {
                            dl.subtitle
                        } else if (dl.seasonNumber != null && dl.episodeNumber != null) {
                            "Season ${dl.seasonNumber}, Episode ${dl.episodeNumber}"
                        } else if (dl.isTvSeries) {
                            "TV Series"
                        } else {
                            "Movie"
                        }
                        Triple(dl.title, meta, dl.posterUrl)
                    }
                } else {
                    items.filter { it.id in selectedItemIds }.map { item ->
                        val meta = if (item.seasonNumber != null && item.episodeNumber != null) {
                            "Season ${item.seasonNumber}, Episode ${item.episodeNumber}"
                        } else if (item.mediaType == MediaType.TV_SERIES) {
                            "TV Series"
                        } else {
                            "Movie"
                        }
                        Triple(item.title, meta, item.posterUrl)
                    }
                }

                EuthopiarGlassDialog(
                    onDismissRequest = { showConfirmDeleteDialog = false },
                    title = if (isDownloadsView) "Delete Selected Downloads?" else "Remove from ${activeSubView?.label ?: "Saved"}?",
                    message = if (isDownloadsView) {
                        "Are you sure you want to permanently delete $count downloaded item${if (count != 1) "s" else ""} from local device storage?"
                    } else {
                        "Are you sure you want to remove $count selected title${if (count != 1) "s" else ""} from your ${(activeSubView?.label ?: "saved").lowercase()}?"
                    },
                    confirmText = if (isDownloadsView) "Delete" else "Remove",
                    dismissText = "Cancel",
                    icon = ByngeIcons.DeleteOutline,
                    isDestructive = true,
                    hazeState = hazeState,
                    itemPreview = if (previewItems.isNotEmpty()) {
                        {
                            if (previewItems.size == 1) {
                                val (itemTitle, itemMeta, itemPoster) = previewItems.first()
                                EuthopiarDialogSingleItemRow(
                                    title = itemTitle,
                                    metadata = itemMeta,
                                    posterUrl = itemPoster
                                )
                            } else {
                                val posters = previewItems.mapNotNull { it.third }
                                val label = "${previewItems.first().first}, +${previewItems.size - 1} more"
                                EuthopiarDialogMultiItemRow(
                                    posterUrls = posters,
                                    label = label
                                )
                            }
                        }
                    } else null,
                    onConfirm = {
                        showConfirmDeleteDialog = false
                        if (isDownloadsView) {
                            viewModel.deleteSelectedDownloads()
                            snackbarController.show("Deleted $count download${if (count != 1) "s" else ""}")
                        } else {
                            performQuietRemovalHaptic(view)
                            val toRemove = items.filter { it.id in selectedItemIds }
                            val visibleIdsInOrder = savedGridState.layoutInfo.visibleItemsInfo
                                .mapNotNull { it.key as? String }
                            viewModel.exitSelectionMode()
                            viewModel.requestRemoveFromCurrentFilterWithUndo(
                                itemsToRemove = toRemove,
                                visibleIdsInOrder = visibleIdsInOrder,
                                reduceMotion = reduceMotion
                            ) { undoAction ->
                                snackbarController.show(
                                    message = "Removed $count title${if (count != 1) "s" else ""}",
                                    actionLabel = "Undo",
                                    durationMillis = 4500L
                                ) {
                                    undoAction()
                                }
                            }
                        }
                    },
                    onDismiss = { showConfirmDeleteDialog = false }
                )
            }

            // Playlist Overflow Dialogs (Delete, Rename, Folder Color)
            playlistPendingDelete?.let { target ->
                EuthopiarGlassDialog(
                    onDismissRequest = { playlistPendingDelete = null },
                    title = "Delete Playlist?",
                    message = "Are you sure you want to delete \"${sanitizeTitle(target.title)}\"? This collection cannot be recovered.",
                    confirmText = "Delete",
                    dismissText = "Cancel",
                    icon = ByngeIcons.DeleteOutline,
                    isDestructive = true,
                    hazeState = hazeState,
                    onConfirm = {
                        val id = target.id
                        val label = sanitizeTitle(target.title)
                        playlistPendingDelete = null
                        viewModel.deletePlaylist(id)
                        snackbarController.show("Deleted \"$label\"")
                    },
                    onDismiss = { playlistPendingDelete = null }
                )
            }

            playlistPendingRename?.let { target ->
                RenamePlaylistDialog(
                    playlist = target,
                    existingPlaylists = playlists,
                    onDismiss = { playlistPendingRename = null },
                    onConfirm = { newTitle ->
                        val updated = target.copy(
                            title = newTitle,
                            clientUpdatedAtMs = maxOf(System.currentTimeMillis(), target.clientUpdatedAtMs + 1L)
                        )
                        coroutineScope.launch(Dispatchers.IO) {
                            runCatching {
                                PlaylistRepository.getInstance(context).restorePlaylists(listOf(updated))
                            }
                        }
                        snackbarController.show("Renamed to \"$newTitle\"")
                    }
                )
            }

            playlistPendingRecolor?.let { target ->
                PlaylistColorPickerDialog(
                    playlist = target,
                    onDismiss = { playlistPendingRecolor = null },
                    onSelectColor = { colorToken ->
                        viewModel.updatePlaylistColor(target.id, colorToken)
                    }
                )
            }

            // Create Playlist Dialog
            if (showCreatePlaylistDialog) {
                CreatePlaylistDialog(
                    onDismiss = { showCreatePlaylistDialog = false },
                    onConfirm = { name ->
                        viewModel.createPlaylist(name)
                        snackbarController.show("Created playlist \"$name\"")
                    },
                    onConfirmWithColor = { name, colorToken ->
                        viewModel.createPlaylist(name, colorToken)
                        snackbarController.show("Created playlist \"$name\"")
                    },
                    existingPlaylists = playlists,
                    hazeState = hazeState
                )
            }
        }
    }
}

/**
 * Obsidian 2x2 Bento Stat Card matching the approved EIGHT Library mockup:
 * - SurfaceLow (#0E1117), RoundedCornerShape(14.dp), 1.dp hairline Outline border
 * - Top row: subtle icon + label in TextSecondary
 * - Bottom: HUGE bold tabular live count in TextPrimary
 */
@Composable
private fun LibraryBentoStatCard(
    label: String,
    count: Int,
    icon: ImageVector,
    cardBg: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLiveDot: Boolean = false
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .pressable(
                scaleDown = 0.97f,
                role = Role.Button,
                onClickLabel = "$label, $count",
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    color = TextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (showLiveDot) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(TextPrimary)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "$count",
            style = TextStyle(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.02).em,
                color = TextPrimary
            ).tabularNumbers(),
            maxLines = 1
        )
    }
}

/**
 * Upcoming reminder poster card matching the approved EIGHT Library mockup:
 * - Portrait 2:3 poster, RoundedCornerShape(12.dp), 1.dp Outline hairline border
 * - Top crisp "Reminded" pill (tap removes reminder with Undo snackbar)
 * - Subtle bottom scrim with title + release date / episode label
 */
@Composable
private fun UpcomingReminderPosterCard(
    reminder: ReminderEntity,
    todayIso: String,
    cardBg: Color,
    borderColor: Color,
    onCardClick: () -> Unit,
    onToggleReminder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(reminder.releaseDateIso, todayIso) {
        formatUpcomingDate(reminder.releaseDateIso, todayIso)
    }
    val subLabel = remember(reminder.nextEpisodeLabel, dateLabel) {
        listOfNotNull(reminder.nextEpisodeLabel?.takeIf { it.isNotBlank() }, dateLabel).joinToString(" · ")
    }

    Box(
        modifier = modifier
            .width(114.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .pressable(
                scaleDown = 0.97f,
                role = Role.Button,
                onClickLabel = sanitizeTitle(reminder.title),
                onClick = onCardClick
            )
    ) {
        AppAsyncImage(
            model = reminder.posterUrl ?: reminder.backdropUrl,
            contentDescription = sanitizeTitle(reminder.title),
            contentScale = ContentScale.Crop,
            titleForFallback = sanitizeTitle(reminder.title),
            modifier = Modifier.fillMaxSize()
        )

        // Subtle bottom scrim for readable title + date
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                )
        )

        // Crisp top pill: "Reminded" (tap toggles off with Undo snackbar)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 7.dp, start = 6.dp, end = 6.dp)
                .clip(CircleShape)
                .background(Color(0xD90E1117))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Remove reminder for ${sanitizeTitle(reminder.title)}",
                    onClick = onToggleReminder
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Reminded",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = TextPrimary
                ),
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = sanitizeTitle(reminder.title),
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = TextSecondary
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
