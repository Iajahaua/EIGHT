package com.bynge.ui.home
import com.bynge.ui.icons.ByngeIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bynge.ui.theme.AccentInk
import com.bynge.ui.theme.AccentInkAmoled
import com.bynge.ui.theme.AccentPrimary
import com.bynge.ui.theme.AccentPrimaryAmoled
import com.bynge.ui.theme.AmoledSurfaceLow
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.SurfaceLow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.bynge.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import com.bynge.ui.theme.rememberWindowDimensions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import com.bynge.ui.longpress.LocalLongPressHazeState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bynge.core.model.CatalogRow
import com.bynge.core.model.MediaItem
import com.bynge.core.model.MediaType
import com.bynge.core.registry.PluginRegistry
import androidx.compose.material.icons.Icons
import com.bynge.ui.components.EmptyState
import com.bynge.ui.components.SnapWheelSelector
import com.bynge.ui.components.CompactErrorState
import com.bynge.ui.components.ContentRow
import com.bynge.ui.components.ContinueWatchingRow
import com.bynge.ui.components.ErrorState
import com.bynge.ui.components.HeroCarousel
import com.bynge.ui.details.sheets.MediaDetailsActionSheet
import com.bynge.ui.details.sheets.SheetScreen
import com.bynge.ui.components.rememberHeroStretchState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.bynge.ui.components.LocalSnackbarController
import com.bynge.ui.components.OfflineBanner
import com.bynge.ui.library.components.AddToPlaylistSheet
import com.bynge.ui.longpress.LongPressHost
import com.bynge.ui.longpress.SheetActions
import com.bynge.ui.longpress.UserReaction
import com.bynge.ui.longpress.toSheetItem
import com.bynge.ui.components.TopHeaderBar
import com.bynge.ui.components.TopTenRow
import com.bynge.ui.components.HomeUpdateBanner
import com.bynge.ui.components.UpdateInfoDialog
import com.bynge.data.preferences.PreferencesRepository
import com.bynge.data.update.AppUpdateManager
import com.bynge.data.update.UpdateCheckState
import kotlinx.coroutines.flow.first
import com.bynge.ui.navigation.ObserveScrollForNavbar
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.gpuStaggeredEntrance
import com.bynge.ui.theme.headerMotionGraphics
import com.bynge.ui.theme.LiquidBackdropController
import com.bynge.ui.theme.QuietRecedeMotionTokens
import com.bynge.ui.theme.liquidBackdropSource
import com.bynge.ui.theme.SkeletonBase
import com.bynge.ui.settings.plugins.pluginsShimmer
import androidx.compose.ui.draw.drawWithContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onMediaClick: (MediaItem) -> Unit,
    onContinueWatchingClick: ((com.bynge.data.local.PlaybackHistoryEntity) -> Unit)? = null,
    onPlayHero: ((MediaItem, com.bynge.data.local.PlaybackHistoryEntity?) -> Unit)? = null,
    onNavigateToPluginManager: (() -> Unit)? = null,
    onOpenUniverses: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    viewModel: HomeViewModel = viewModel(),
    registry: PluginRegistry = PluginRegistry.Default,
    liquidBackdropController: LiquidBackdropController? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val newEpisodeBadges by viewModel.newEpisodeBadges.collectAsState()
    val continueWatchingRemovalStates by viewModel.continueWatchingRemovalStates.collectAsState()
    val isContinueWatchingClearing by viewModel.isContinueWatchingClearing.collectAsState()
    val isContinueWatchingShelfCollapsed by viewModel.isContinueWatchingShelfCollapsed.collectAsState()
    val keepContinueWatchingShelfAlive by viewModel.keepContinueWatchingShelfAlive.collectAsState()
    val universalTopTen by viewModel.universalTopTen.collectAsState()
    val playbackHistoryMap by viewModel.playbackHistoryMap.collectAsState()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsState()
    val watchlistItems by viewModel.watchlistItems.collectAsState()
    val watchlistStatusMap by viewModel.watchlistStatusMap.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    var selectedChipName by rememberSaveable { mutableStateOf(HomeChipFilter.ALL.name) }
    val selectedChip = remember(selectedChipName) {
        HomeChipFilter.entries.firstOrNull { it.name == selectedChipName } ?: HomeChipFilter.ALL
    }
    LaunchedEffect(selectedTab) {
        if (selectedChip != HomeChipFilter.IMAX) {
            selectedChipName = when (selectedTab) {
                HomeFilterTab.ALL -> HomeChipFilter.ALL.name
                HomeFilterTab.MOVIES -> HomeChipFilter.MOVIES.name
                HomeFilterTab.TV_SHOWS -> HomeChipFilter.SERIES.name
                HomeFilterTab.ANIME -> HomeChipFilter.ANIME.name
                HomeFilterTab.TRENDING -> HomeChipFilter.ALL.name
            }
        } else if (selectedTab != HomeFilterTab.ALL) {
            selectedChipName = when (selectedTab) {
                HomeFilterTab.MOVIES -> HomeChipFilter.MOVIES.name
                HomeFilterTab.TV_SHOWS -> HomeChipFilter.SERIES.name
                HomeFilterTab.ANIME -> HomeChipFilter.ANIME.name
                else -> HomeChipFilter.IMAX.name
            }
        }
    }
    val top10Style by viewModel.top10Style.collectAsState()
    val sectionLabelStyle by viewModel.sectionLabelStyle.collectAsState()
    val longPressStyle by viewModel.longPressStyle.collectAsState()
    val mediaReactions by viewModel.mediaReactions.collectAsState()
    val remindedIds by viewModel.remindedIds.collectAsState()
    val snackbarController = LocalSnackbarController.current
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isProgressiveLoading by viewModel.isProgressiveLoading.collectAsState()
    val isAnimeLoading by viewModel.isAnimeLoading.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var quickActionItem by remember { mutableStateOf<MediaItem?>(null) }
    var addToPlaylistMedia by remember { mutableStateOf<MediaItem?>(null) }
    var watchlistSheetMedia by remember { mutableStateOf<MediaItem?>(null) }

    // GitHub Release Update Management
    val updateManager = remember(context) { AppUpdateManager.getInstance(context) }
    val updateState by updateManager.updateState.collectAsState()
    val downloadState by updateManager.downloadState.collectAsState()
    val autoPopupShown by updateManager.autoPopupShownForSession.collectAsState()
    val preferencesRepository = remember(context) { PreferencesRepository.getInstance(context) }
    val autoCheckUpdates by preferencesRepository.autoCheckUpdates.collectAsState(initial = true)
    val skippedUpdateVersion by preferencesRepository.skippedUpdateVersion.collectAsState(initial = "")
    var showUpdateDialog by remember { mutableStateOf(false) }

    // Notify AppLaunchCoordinator when Home catalog data is ready for dynamic early release
    LaunchedEffect(uiState) {
        if (uiState is HomeUiState.Success) {
            com.bynge.ui.splash.AppLaunchCoordinator.notifyHomeDataReady()
        } else if (uiState is HomeUiState.Error) {
            com.bynge.ui.splash.AppLaunchCoordinator.notifyHomeDataReady()
        }
    }

    // Automatic update check on app launch (deferred until ignition curtain clears)
    LaunchedEffect(autoCheckUpdates) {
        if (autoCheckUpdates && updateState is UpdateCheckState.Idle) {
            var waitedMs = 0L
            while (com.bynge.ui.splash.AppLaunchCoordinator.isIgnitionActive.value && waitedMs < 6_000L) {
                kotlinx.coroutines.delay(50L)
                waitedMs += 50L
            }
            updateManager.checkForUpdates(forceManual = false)
        }
    }

    // Auto-popup update dialog once per app session when update is available and not skipped
    LaunchedEffect(updateState, skippedUpdateVersion, autoPopupShown) {
        val available = updateState as? UpdateCheckState.UpdateAvailable
        if (available != null && !autoPopupShown && available.release.versionName != skippedUpdateVersion) {
            showUpdateDialog = true
            updateManager.markAutoPopupShownForSession()
        }
    }

    val lazyListState = rememberLazyListState()
    val navbarVisible = com.bynge.ui.navigation.LocalNavbarVisible.current
    val shouldHideHomeNavbar = showUpdateDialog ||
        quickActionItem != null ||
        addToPlaylistMedia != null ||
        watchlistSheetMedia != null

    androidx.compose.runtime.DisposableEffect(shouldHideHomeNavbar) {
        navbarVisible.value = !shouldHideHomeNavbar
        onDispose {
            navbarVisible.value = true
        }
    }
    val windowDimensions = rememberWindowDimensions()
    val heroPlayFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = lazyListState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMoreRails()
        }
    }

    LaunchedEffect(windowDimensions.isTV, uiState) {
        if (windowDimensions.isTV && uiState is HomeUiState.Success) {
            kotlinx.coroutines.delay(120)
            try {
                heroPlayFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val tabReselectionEvents = com.bynge.ui.navigation.LocalTabReselection.current
    LaunchedEffect(tabReselectionEvents) {
        tabReselectionEvents.collect { tab ->
            if (tab == com.bynge.ui.navigation.NavTab.HOME) {
                if (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0) {
                    lazyListState.animateScrollToItem(0)
                }
            }
        }
    }

    val isHeroOffScreen by remember {
        derivedStateOf {
            val visible = lazyListState.layoutInfo.visibleItemsInfo
            visible.isNotEmpty() && visible.none { it.key == "hero_carousel" }
        }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val heroScrollOffsetPx by remember {
        derivedStateOf {
            val visible = lazyListState.layoutInfo.visibleItemsInfo
            val heroInfo = visible.firstOrNull { it.key == "hero_carousel" }
            when {
                lazyListState.firstVisibleItemIndex == 0 -> lazyListState.firstVisibleItemScrollOffset.toFloat()
                heroInfo != null -> (-heroInfo.offset).coerceAtLeast(0).toFloat()
                else -> 1000f
            }
        }
    }
    val headerScrollFraction by remember {
        derivedStateOf {
            com.bynge.ui.theme.EuthopiarHeaderTokens.scrollRevealFraction(
                scrollOffsetPx = heroScrollOffsetPx,
                distancePx = with(density) {
                    com.bynge.ui.theme.EuthopiarHeaderTokens.ScrollTransitionDistance.toPx()
                }
            )
        }
    }

    val homeHazeState = rememberHazeState()

    val isAmoled = LocalAmoledMode.current
    val isReducedMotion = LocalReduceMotion.current
    val screenBg = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background
    val navLayout = LocalNavigationLayout.current
    val isIgnitionActive by com.bynge.ui.splash.AppLaunchCoordinator.isIgnitionActive.collectAsState()
    val revealedRowKeys = remember { mutableSetOf<Any>() }

    CompositionLocalProvider(LocalLongPressHazeState provides homeHazeState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(screenBg)
        ) {
            // Screen content behind the sheet & sticky header (single shared Haze + GPU backdrop source).
            // Place background INSIDE hazeSource/liquidBackdropSource so captured layers stay opaque (alpha = 1).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isIgnitionActive && !isReducedMotion) {
                            Modifier
                                .graphicsLayer {
                                    val p = com.bynge.ui.splash.AppLaunchCoordinator.homeRevealFraction.floatValue
                                    if (p >= 0.999f) {
                                        scaleX = 1f
                                        scaleY = 1f
                                        alpha = 1f
                                        return@graphicsLayer
                                    }
                                    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                                    val s = com.bynge.ui.splash.AppIgnitionTokens.HomeRevealInitialScale +
                                        (1f - com.bynge.ui.splash.AppIgnitionTokens.HomeRevealInitialScale) * eased
                                    scaleX = s
                                    scaleY = s
                                    alpha = (p * 1.45f).coerceIn(0f, 1f)
                                }
                                .drawWithContent {
                                    drawContent()
                                    val p = com.bynge.ui.splash.AppLaunchCoordinator.homeRevealFraction.floatValue
                                    if (p < 0.999f) {
                                        drawRect(Color.Black, alpha = (1f - p) * (1f - p) * 0.55f)
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .hazeSource(state = homeHazeState)
                    .liquidBackdropSource(
                        controller = liquidBackdropController,
                        active = liquidBackdropController != null
                    )
                    .background(screenBg)
            ) {
        Crossfade(
            targetState = uiState,
            animationSpec = if (isReducedMotion || isIgnitionActive) {
                snap()
            } else {
                tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
            },
            label = "HomeScreenTransition"
        ) { state ->
            when (state) {
                is HomeUiState.Loading -> {
                    if (!isIgnitionActive) {
                        HomeSkeletonFeed(
                            backgroundColor = screenBg,
                            topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + Dimens.spacing64,
                            bottomPadding = navLayout.recommendedBottomContentPadding
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(screenBg)
                        )
                    }
                }

                is HomeUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .adaptiveHorizontalSafePadding()
                            .padding(bottom = navLayout.recommendedBottomContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.error is com.bynge.ui.util.UserError.NoSources) {
                            EmptyState(
                                icon = ByngeIcons.Extension,
                                title = "No sources yet",
                                message = "Add a source to start watching.",
                                actionLabel = if (onNavigateToPluginManager != null) "Browse Sources" else null,
                                onActionClick = onNavigateToPluginManager
                            )
                        } else {
                            ErrorState(
                                error = state.error,
                                onRetry = { viewModel.loadCatalog() }
                            )
                        }
                    }
                }

                is HomeUiState.Success -> {
                    if (state.catalogRows.isEmpty() && state.heroItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .adaptiveHorizontalSafePadding()
                                .padding(bottom = navLayout.recommendedBottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = ByngeIcons.Extension,
                                title = "No sources yet",
                                message = "Add a source to start watching.",
                                actionLabel = if (onNavigateToPluginManager != null) "Browse Sources" else null,
                                onActionClick = onNavigateToPluginManager
                            )
                        }
                    } else {
                        val rawRowsForTab = remember(selectedChip, selectedTab, state.catalogRows, state.rowsByTab, state.filteredRows) {
                            when (selectedChip) {
                                HomeChipFilter.IMAX -> filterImaxRows(state.catalogRows)
                                HomeChipFilter.ALL -> state.rowsByTab[HomeFilterTab.ALL] ?: state.catalogRows
                                HomeChipFilter.MOVIES -> state.rowsByTab[HomeFilterTab.MOVIES] ?: state.filteredRows
                                HomeChipFilter.SERIES -> state.rowsByTab[HomeFilterTab.TV_SHOWS] ?: state.filteredRows
                                HomeChipFilter.ANIME -> state.rowsByTab[HomeFilterTab.ANIME] ?: state.filteredRows
                            }
                        }
                        val rankedTop10ForTab = remember(rawRowsForTab) {
                            rawRowsForTab.firstOrNull { row ->
                                val t = row.title.trim().lowercase()
                                (t == "top 10" || t.startsWith("top 10") || t.startsWith("top ten") || t == "top 10 today") &&
                                row.items.size >= 5
                            }
                        }
                        val topTenForTab = remember(selectedChip, universalTopTen, rankedTop10ForTab, rawRowsForTab) {
                            when (selectedChip) {
                                HomeChipFilter.MOVIES -> universalTopTen
                                    .filter { it.type == MediaType.MOVIE }
                                    .ifEmpty { rankedTop10ForTab?.items.orEmpty() }
                                    .take(10)
                                HomeChipFilter.SERIES -> universalTopTen
                                    .filter { it.type == MediaType.TV_SERIES }
                                    .ifEmpty { rankedTop10ForTab?.items.orEmpty() }
                                    .take(10)
                                HomeChipFilter.ANIME -> (
                                    rankedTop10ForTab?.items?.takeIf { it.isNotEmpty() }
                                        ?: universalTopTen.filter {
                                            it.type == MediaType.ANIME || it.genres.any { g -> g.equals("Animation", true) }
                                        }
                                    ).take(10)
                                HomeChipFilter.IMAX -> {
                                    val imaxCandidates = rawRowsForTab
                                        .flatMap { it.items }
                                        .distinctBy { it.id }
                                        .filter { isImaxCandidateItem(it, "") || isLargeFormatFallbackItem(it) }
                                    imaxCandidates.take(10)
                                        .ifEmpty { universalTopTen.filter { it.type == MediaType.MOVIE }.take(10) }
                                }
                                HomeChipFilter.ALL -> if (universalTopTen.isNotEmpty()) {
                                    universalTopTen.take(10)
                                } else {
                                    rankedTop10ForTab?.items?.take(10) ?: emptyList()
                                }
                            }
                        }
                        val contentRowsForTab = remember(rawRowsForTab, rankedTop10ForTab, topTenForTab) {
                            val base = if (rankedTop10ForTab != null) {
                                rawRowsForTab.filter { it.title != rankedTop10ForTab.title }
                            } else {
                                rawRowsForTab
                            }
                            val distinctRows = base.distinctBy { "${it.title}_${it.subtitle.orEmpty()}_${it.eyebrow.orEmpty()}" }
                            deduplicateProminentRows(
                                topTenItems = topTenForTab,
                                rows = distinctRows,
                                maxRowsToFilter = 3
                            )
                        }
                        val heroItemsForTab = remember(selectedChip, state.heroItems, rawRowsForTab, topTenForTab) {
                            when (selectedChip) {
                                HomeChipFilter.ALL -> state.heroItems
                                HomeChipFilter.MOVIES -> (
                                    state.heroItems.filter { it.type == MediaType.MOVIE } +
                                        rawRowsForTab.flatMap { it.items }.filter { it.type == MediaType.MOVIE }
                                    ).distinctBy { it.id }.take(8).ifEmpty { state.heroItems }
                                HomeChipFilter.SERIES -> (
                                    state.heroItems.filter { it.type == MediaType.TV_SERIES } +
                                        rawRowsForTab.flatMap { it.items }.filter { it.type == MediaType.TV_SERIES }
                                    ).distinctBy { it.id }.take(8).ifEmpty { state.heroItems }
                                HomeChipFilter.ANIME -> (
                                    rawRowsForTab.flatMap { it.items }.filter {
                                        it.type == MediaType.ANIME || it.genres.any { g -> g.equals("Animation", true) }
                                    } + state.heroItems.filter { it.type == MediaType.ANIME }
                                    ).distinctBy { it.id }.take(8)
                                    .ifEmpty { rawRowsForTab.flatMap { it.items }.distinctBy { it.id }.take(8) }
                                    .ifEmpty { state.heroItems }
                                HomeChipFilter.IMAX -> (
                                    state.heroItems.filter { isImaxCandidateItem(it, "") } +
                                        rawRowsForTab.flatMap { it.items }.filter { isImaxCandidateItem(it, "") || isLargeFormatFallbackItem(it) } +
                                        topTenForTab
                                    ).distinctBy { it.id }.take(8).ifEmpty { state.heroItems }
                            }
                        }
                        val heroItemCount = heroItemsForTab.size
                        val pagerState = rememberPagerState(
                            initialPage = remember(heroItemCount) {
                                if (heroItemCount > 1) (1000 / 2) * heroItemCount else 0
                            },
                            pageCount = { if (heroItemCount > 1) heroItemCount * 1000 else heroItemCount.coerceAtLeast(1) }
                        )
                        LaunchedEffect(selectedTab, selectedChip, heroItemCount) {
                            val targetPage = if (heroItemCount > 1) {
                                ((1000 / 2) * heroItemCount).coerceIn(0, (pagerState.pageCount - 1).coerceAtLeast(0))
                            } else {
                                0
                            }
                            pagerState.scrollToPage(targetPage)
                        }

                        val onChipSelected: (HomeChipFilter) -> Unit = { chip ->
                            selectedChipName = chip.name
                            when (chip) {
                                HomeChipFilter.ALL -> viewModel.selectTab(HomeFilterTab.ALL)
                                HomeChipFilter.MOVIES -> viewModel.selectTab(HomeFilterTab.MOVIES)
                                HomeChipFilter.SERIES -> viewModel.selectTab(HomeFilterTab.TV_SHOWS)
                                HomeChipFilter.ANIME -> viewModel.selectTab(HomeFilterTab.ANIME)
                                HomeChipFilter.IMAX -> {
                                    if (selectedTab != HomeFilterTab.ALL) {
                                        viewModel.selectTab(HomeFilterTab.ALL)
                                    }
                                }
                            }
                        }

                    val heroStretchState = rememberHeroStretchState(
                        listState = lazyListState,
                        onRefresh = null
                    )
                    val isFeedScrolling by remember {
                        derivedStateOf {
                            lazyListState.isScrollInProgress || heroStretchState.stretchPx > 0f
                        }
                    }
                    val heroStretchModifier = if (heroItemsForTab.isNotEmpty()) {
                        Modifier.nestedScroll(heroStretchState.nestedScrollConnection)
                    } else {
                        Modifier
                    }

                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {

                        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        val headerHeight = com.bynge.ui.theme.EuthopiarHeaderTokens.barHeight(windowDimensions.isCompactHeight)
                        val lazyTopPadding = statusBarTop + headerHeight

                        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.foundation.LocalOverscrollConfiguration provides null
                        ) {
                            LazyColumn(
                                state = lazyListState,
                                contentPadding = PaddingValues(top = lazyTopPadding),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(heroStretchModifier)
                            ) {
                            // 1. Edge-to-edge full-bleed Hero Stage with rounded capsule filter strip directly under header
                            if (heroItemsForTab.isNotEmpty()) {
                                item(key = "hero_carousel", contentType = "hero") {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        HeroCarousel(
                                            items = heroItemsForTab,
                                            pagerState = pagerState,
                                            bookmarkedIds = bookmarkedIds,
                                            remindedIds = remindedIds,
                                            onToggleReminder = { viewModel.toggleReminder(it) },
                                            playbackMap = playbackHistoryMap,
                                            onPlayClick = { item, history ->
                                                if (onPlayHero != null) {
                                                    onPlayHero(item, history)
                                                } else if (history != null && onContinueWatchingClick != null) {
                                                    onContinueWatchingClick(history)
                                                } else {
                                                    onMediaClick(item)
                                                }
                                            },
                                            onDetailsClick = { onMediaClick(it) },
                                            onBookmarkClick = { watchlistSheetMedia = it },
                                            isOffScreen = isHeroOffScreen || isIgnitionActive,
                                            isFeedScrolling = { isFeedScrolling },
                                            playFocusRequester = heroPlayFocusRequester,
                                            stretchPx = { heroStretchState.stretchPx },
                                            scrollOffsetPx = { heroScrollOffsetPx }
                                        )
                                        HomeCategoryCapsuleStrip(
                                            selectedChip = selectedChip,
                                            onSelectChip = onChipSelected,
                                            isAmoled = isAmoled,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(top = Dimens.spacing4)
                                        )
                                    }
                                }
                            } else {
                                item(key = "category_tabs", contentType = "category_tabs") {
                                    HomeCategoryCapsuleStrip(
                                        selectedChip = selectedChip,
                                        onSelectChip = onChipSelected,
                                        isAmoled = isAmoled,
                                        modifier = Modifier.padding(vertical = Dimens.spacing8)
                                    )
                                }
                            }

                            // 3. Continue Watching Row
                            if (continueWatching.isNotEmpty() || keepContinueWatchingShelfAlive) {
                                item(key = "continue_watching", contentType = "continue_watching") {
                                    AnimatedVisibility(
                                        visible = !isContinueWatchingShelfCollapsed && continueWatching.isNotEmpty(),
                                        enter = expandVertically(
                                            animationSpec = if (isReducedMotion) {
                                                QuietRecedeMotionTokens.ReduceMotionShelfSpec
                                            } else {
                                                QuietRecedeMotionTokens.ShelfExpandSpring
                                            }
                                        ) + fadeIn(
                                            animationSpec = tween(durationMillis = if (isReducedMotion) 120 else 220)
                                        ),
                                        exit = shrinkVertically(
                                            animationSpec = if (isReducedMotion) {
                                                QuietRecedeMotionTokens.ReduceMotionShelfSpec
                                            } else {
                                                QuietRecedeMotionTokens.ShelfCollapseSpring
                                            }
                                        ) + fadeOut(
                                            animationSpec = tween(durationMillis = if (isReducedMotion) 120 else 180)
                                        )
                                    ) {
                                        ContinueWatchingRow(
                                            items = continueWatching,
                                            sectionLabelStyle = sectionLabelStyle,
                                            removalStates = continueWatchingRemovalStates,
                                            isClearingAll = isContinueWatchingClearing,
                                            newEpisodeBadges = newEpisodeBadges,
                                            onItemClick = { item ->
                                                if (onContinueWatchingClick != null) {
                                                    onContinueWatchingClick(item)
                                                } else {
                                                    val type = if (item.seasonNumber != null) {
                                                        com.bynge.core.model.MediaType.TV_SERIES
                                                    } else {
                                                        com.bynge.core.model.MediaType.MOVIE
                                                    }
                                                    onMediaClick(
                                                        MediaItem(
                                                            id = item.mediaId,
                                                            title = item.title,
                                                            url = "",
                                                            posterUrl = item.posterUrl,
                                                            backdropUrl = item.backdropUrl,
                                                            type = type
                                                        )
                                                    )
                                                }
                                            },
                                            onDeleteItem = { item ->
                                                viewModel.requestRemoveFromContinueWatchingWithUndo(
                                                    id = item.id,
                                                    reduceMotion = isReducedMotion
                                                ) { undo ->
                                                    snackbarController.show(
                                                        message = "Removed from Continue Watching",
                                                        actionLabel = "Undo",
                                                        durationMillis = 5000L
                                                    ) { undo() }
                                                }
                                            },
                                            onClearAllWithVisibleIds = { visibleIds ->
                                                viewModel.requestClearContinueWatchingWithUndo(
                                                    visibleIdsInOrder = visibleIds,
                                                    reduceMotion = isReducedMotion
                                                ) { undo ->
                                                    snackbarController.show(
                                                        message = "Cleared Continue Watching",
                                                        actionLabel = "Undo",
                                                        durationMillis = 5000L
                                                    ) { undo() }
                                                }
                                            },
                                            modifier = Modifier.gpuStaggeredEntrance(
                                                key = "persistent_continue_watching",
                                                index = 0,
                                                revealedKeys = revealedRowKeys
                                            )
                                        )
                                    }
                                }
                            }

                            // 3.5 My List / Watchlist Row
                            if (watchlistItems.isNotEmpty()) {
                                item(key = "watchlist_row", contentType = "watchlist") {
                                    ContentRow(
                                        row = com.bynge.core.model.CatalogRow(
                                            title = "My List",
                                            items = watchlistItems,
                                            subtitle = "Your saved movies & shows",
                                            eyebrow = "Watchlist"
                                        ),
                                        sectionLabelStyle = sectionLabelStyle,
                                        onItemClick = { onMediaClick(it) },
                                        onItemLongClick = { quickActionItem = it },
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = null,
                                                fadeOutSpec = null,
                                                placementSpec = if (isReducedMotion) {
                                                    QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                                                } else {
                                                    spring(dampingRatio = 1.0f, stiffness = 280f)
                                                }
                                            )
                                            .gpuStaggeredEntrance(
                                                key = "persistent_watchlist",
                                                index = 1,
                                                revealedKeys = revealedRowKeys
                                            )
                                    )
                                }
                            }

                            // 4. Universal TMDB Top 10 today Row
                            if (topTenForTab.isNotEmpty()) {
                                item(key = "universal_top_10", contentType = "top_10") {
                                    TopTenRow(
                                        title = when (selectedChip) {
                                            HomeChipFilter.ANIME -> "Top 10 Anime today"
                                            HomeChipFilter.IMAX -> "Large-Format Picks"
                                            else -> "Top 10 today"
                                        },
                                        items = topTenForTab,
                                        style = top10Style,
                                        sectionLabelStyle = sectionLabelStyle,
                                        subtitle = "Updated daily",
                                        eyebrow = "This week",
                                        onItemClick = { onMediaClick(it) },
                                        onItemLongClick = { quickActionItem = it },
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = null,
                                                fadeOutSpec = null,
                                                placementSpec = if (isReducedMotion) {
                                                    QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                                                } else {
                                                    spring(dampingRatio = 1.0f, stiffness = 280f)
                                                }
                                            )
                                            .gpuStaggeredEntrance(
                                                key = "top_10_$selectedChip",
                                                index = 2,
                                                revealedKeys = revealedRowKeys
                                            )
                                    )
                                }
                            }

                            if (selectedChip == HomeChipFilter.ANIME && contentRowsForTab.isEmpty() && isAnimeLoading) {
                                item(key = "anime_tab_loader", contentType = "loader") {
                                    HomeCatalogRowSkeleton()
                                }
                            } else if (selectedChip != HomeChipFilter.ALL && contentRowsForTab.isEmpty() && topTenForTab.isEmpty()) {
                                item(key = "empty_tab_state", contentType = "empty") {
                                    CompactErrorState(
                                        message = "No ${selectedChip.label} titles available yet",
                                        onRetry = { viewModel.refreshCatalog() }
                                    )
                                }
                            }

                            // 5. Multi-Category Content Rows (Progressively Loaded & Virtualized)
                            itemsIndexed(
                                items = contentRowsForTab,
                                key = { _, row -> "stremio_${selectedChip.name}_${row.title}_${row.subtitle.orEmpty()}_${row.eyebrow.orEmpty()}" },
                                contentType = { _, _ -> "catalog_row" }
                            ) { index, row ->
                                val rowKey = "${selectedChip}_${row.title}_${row.subtitle.orEmpty()}"
                                val stagger = index + 3
                                if (row.items.isEmpty()) {
                                    CompactErrorState(
                                        message = "Could not load ${row.title}",
                                        onRetry = { viewModel.refreshCatalog() },
                                        modifier = Modifier.gpuStaggeredEntrance(
                                            key = rowKey,
                                            index = stagger,
                                            revealedKeys = revealedRowKeys
                                        )
                                    )
                                } else {
                                    ContentRow(
                                        row = row,
                                        sectionLabelStyle = sectionLabelStyle,
                                        onItemClick = { onMediaClick(it) },
                                        onItemLongClick = { quickActionItem = it },
                                        modifier = Modifier.gpuStaggeredEntrance(
                                            key = rowKey,
                                            index = stagger,
                                            revealedKeys = revealedRowKeys
                                        )
                                    )
                                }
                            }

                            // Progressive rail loading indicator if more rails are fetching
                            if (isProgressiveLoading) {
                                item(key = "progressive_rail_loader", contentType = "loader") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(80.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = EuthopiarColors.TextWhite72,
                                            strokeWidth = Dimens.spacing2,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom Spacer for Navigation Bar clearance (from LocalNavigationLayout)
                            item(key = "home_bottom_spacer", contentType = "spacer") {
                                Spacer(modifier = Modifier.height(navLayout.recommendedBottomContentPadding))
                            }
                        }
                    }
                }
            }
        }
    }
    }
    } // Close Box(hazeSource)

        val isPreviewActive = quickActionItem != null
        val activeGlassStyle = com.bynge.ui.theme.LocalGlassStyle.current
        val headerVisibilityProgress = com.bynge.ui.theme.animateHeaderVisibilityProgress(
            visible = !isPreviewActive,
            glassStyle = activeGlassStyle,
            reduceMotion = isReducedMotion
        )

        // Pinned Top Header Bar, Offline Banner & Update Banner (outside hazeSource, samples homeHazeState)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .headerMotionGraphics(
                    progress = headerVisibilityProgress,
                    isAppearing = !isPreviewActive,
                    glassStyle = activeGlassStyle,
                    reduceMotion = isReducedMotion
                )
        ) {
            TopHeaderBar(
                registry = registry,
                scrollFraction = { headerScrollFraction },
                hazeState = if (isPreviewActive) null else homeHazeState,
                hasUpdateAvailable = updateState is UpdateCheckState.UpdateAvailable,
                onUpdateBadgeClick = { showUpdateDialog = true },
                onOpenUniverses = onOpenUniverses,
                onSearchClick = onSearchClick,
                liquidBackdropController = if (isPreviewActive) null else liquidBackdropController
            )
            Box(modifier = Modifier.adaptiveHorizontalSafePadding()) {
                OfflineBanner()
            }
            Box(modifier = Modifier.adaptiveHorizontalSafePadding()) {
                HomeUpdateBanner(
                    hazeState = if (isPreviewActive) null else homeHazeState,
                    onOpenUpdatePopup = { _, _ -> showUpdateDialog = true },
                    onDismiss = { updateManager.dismissBannerForSession() }
                )
            }
        }

    // Long-Press Quick Actions Host (sits on top of blurred hazeSource content)
    quickActionItem?.let { item ->
        val isBookmarked = item.id in bookmarkedIds
        val reactionStr = mediaReactions[item.id]
        val reaction = UserReaction.fromId(reactionStr)
        val history = playbackHistoryMap[item.id]
        val sheetItem = item.toSheetItem(
            history = history,
            inWatchlist = isBookmarked,
            reaction = reaction
        )

        val actions = SheetActions(
            onPlay = {
                quickActionItem = null
                if (onPlayHero != null) {
                    onPlayHero(item, history)
                } else if (history != null && onContinueWatchingClick != null) {
                    onContinueWatchingClick(history)
                } else {
                    onMediaClick(item)
                }
            },
            onResume = {
                quickActionItem = null
                if (onPlayHero != null) {
                    onPlayHero(item, history)
                } else if (history != null && onContinueWatchingClick != null) {
                    onContinueWatchingClick(history)
                } else {
                    onMediaClick(item)
                }
            },
            onToggleWatchlist = {
                viewModel.toggleBookmark(item)
                snackbarController.show(
                    message = if (isBookmarked) "Removed from watchlist" else "Added to watchlist",
                    actionLabel = "Undo",
                    durationMillis = 4000L
                ) {
                    viewModel.toggleBookmark(item)
                }
            },
            onReact = { nextReaction ->
                viewModel.setMediaReaction(item.id, nextReaction)
            },
            onShare = {
                quickActionItem = null
                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_SUBJECT, item.title)
                    putExtra(android.content.Intent.EXTRA_TEXT, "Watch ${item.title} on EIGHT")
                }
                context.startActivity(android.content.Intent.createChooser(shareIntent, "Share ${item.title}"))
            },
            onDownload = {
                quickActionItem = null
                onMediaClick(item)
            },
            onOpenDetails = {
                quickActionItem = null
                onMediaClick(item)
            },
            onNotInterested = {
                quickActionItem = null
                snackbarController.show("We'll show fewer recommendations like this")
            },
            onAddToPlaylist = {
                val target = item
                quickActionItem = null
                addToPlaylistMedia = target
            }
        )

        LongPressHost(
            item = sheetItem,
            style = longPressStyle,
            actions = actions,
            onDismiss = { quickActionItem = null }
        )
    }

    addToPlaylistMedia?.let { media ->
        AddToPlaylistSheet(
            mediaId = media.id,
            title = media.title,
            posterUrl = media.posterUrl ?: media.backdropUrl,
            backdropUrl = media.backdropUrl ?: media.posterUrl,
            isTvSeries = media.type == com.bynge.core.model.MediaType.TV_SERIES,
            year = media.year,
            provider = media.provider,
            hazeState = homeHazeState,
            onDismiss = { addToPlaylistMedia = null },
            onPlaylistAction = { msg -> snackbarController.show(msg) }
        )
    }

    watchlistSheetMedia?.let { media ->
        val currentStatus = watchlistStatusMap[media.id]
        MediaDetailsActionSheet(
            mediaId = media.id,
            title = media.title,
            posterUrl = media.posterUrl ?: media.backdropUrl,
            backdropUrl = media.backdropUrl ?: media.posterUrl,
            isTvSeries = media.type == com.bynge.core.model.MediaType.TV_SERIES || media.type == com.bynge.core.model.MediaType.ANIME,
            year = media.year,
            provider = media.provider,
            initialScreen = SheetScreen.WATCHLIST_CATEGORY,
            watchlistStatus = currentStatus,
            hazeState = homeHazeState,
            onSelectWatchlistCategory = { statusKey, label ->
                val isMove = !currentStatus.isNullOrBlank() && currentStatus != statusKey
                val toastMsg = if (isMove) "Moved to $label" else "Added to $label"
                viewModel.setWatchlistStatus(media, statusKey)
                snackbarController.show(toastMsg)
            },
            onRemoveFromWatchlist = {
                val previousStatus = currentStatus ?: "TO_BE_WATCHED"
                viewModel.removeFromWatchlist(media.id)
                snackbarController.show(
                    message = "Removed from watchlist",
                    actionLabel = "Undo",
                    durationMillis = 4000L
                ) {
                    viewModel.setWatchlistStatus(media, previousStatus)
                }
            },
            onPlaylistAction = { msg -> snackbarController.show(msg) },
            onDismiss = { watchlistSheetMedia = null }
        )
    }

    val homeOverlayHost = com.bynge.ui.components.rememberWindowSafeGlassOverlayHost()
    val availableUpdateRelease = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    val availableUpdateCurrentVersion = (updateState as? UpdateCheckState.UpdateAvailable)?.currentVersion.orEmpty()

    if (homeOverlayHost != null) {
        com.bynge.ui.components.RegisterInWindowGlassOverlay(
            host = homeOverlayHost,
            key = "home_update_info_dialog",
            visible = showUpdateDialog && availableUpdateRelease != null
        ) { hostHaze ->
            if (availableUpdateRelease != null) {
                UpdateInfoDialog(
                    release = availableUpdateRelease,
                    currentVersion = availableUpdateCurrentVersion,
                    downloadState = downloadState,
                    hazeState = hostHaze ?: homeHazeState,
                    onDismiss = { showUpdateDialog = false },
                    onDownloadAndInstall = { rel -> updateManager.downloadAndInstallUpdate(rel) },
                    onTriggerInstall = { file, fallbackUrl -> updateManager.triggerInstallApk(file, fallbackUrl) },
                    onSkipVersion = { version ->
                        updateManager.skipVersion(version)
                        showUpdateDialog = false
                    }
                )
            }
        }
    } else {
        // Application Update Information Popup
        if (showUpdateDialog && availableUpdateRelease != null) {
            UpdateInfoDialog(
                release = availableUpdateRelease,
                currentVersion = availableUpdateCurrentVersion,
                downloadState = downloadState,
                hazeState = homeHazeState,
                onDismiss = { showUpdateDialog = false },
                onDownloadAndInstall = { rel -> updateManager.downloadAndInstallUpdate(rel) },
                onTriggerInstall = { file, fallbackUrl -> updateManager.triggerInstallApk(file, fallbackUrl) },
                onSkipVersion = { version ->
                    updateManager.skipVersion(version)
                    showUpdateDialog = false
                }
            )
        }
    }
} // Close outer Box
} // Close CompositionLocalProvider
} // Close fun HomeScreen

private enum class HomeChipFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("Series"),
    ANIME("Anime"),
    IMAX("IMAX")
}

@Composable
private fun HomeCategoryCapsuleStrip(
    selectedChip: HomeChipFilter,
    onSelectChip: (HomeChipFilter) -> Unit,
    isAmoled: Boolean,
    modifier: Modifier = Modifier
) {
    val activeFill = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val activeInk = if (isAmoled) AccentInkAmoled else AccentInk
    val inactiveFill = if (isAmoled) AmoledSurfaceLow.copy(alpha = 0.88f) else SurfaceLow.copy(alpha = 0.88f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .adaptiveHorizontalSafePadding()
            .padding(vertical = Dimens.spacing4),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeChipFilter.entries.forEach { chip ->
            val selected = chip == selectedChip
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) activeFill else inactiveFill)
                    .then(
                        if (!selected) {
                            Modifier.border(width = 1.dp, color = Outline, shape = CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClickLabel = "Filter by ${chip.label}"
                    ) {
                        onSelectChip(chip)
                    }
                    .padding(horizontal = Dimens.spacing16),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chip.label,
                    style = com.bynge.ui.theme.AppTypography.labelMedium.copy(
                        fontFamily = if (selected) DisplayFontFamily else AppFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) activeInk else Color.White.copy(alpha = 0.82f)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun isImaxRow(row: CatalogRow): Boolean {
    val t = row.title.lowercase()
    return t.contains("imax") || t.contains("large format") || t.contains("big screen")
}

private fun isImaxCandidateItem(item: MediaItem, rowTitle: String): Boolean {
    val q = item.quality.orEmpty().lowercase()
    val r = rowTitle.lowercase()
    return q.contains("imax") ||
        r.contains("imax") ||
        r.contains("large format") ||
        q.contains("4k") ||
        q.contains("2160") ||
        q.contains("uhd")
}

private fun isLargeFormatFallbackItem(item: MediaItem): Boolean {
    return item.genres.any { g ->
        g.equals("Sci-Fi", ignoreCase = true) ||
            g.equals("Science Fiction", ignoreCase = true) ||
            g.equals("Adventure", ignoreCase = true) ||
            g.equals("Action", ignoreCase = true)
    }
}

private fun filterImaxRows(rows: List<CatalogRow>): List<CatalogRow> {
    val exactRows = rows.mapNotNull { row ->
        if (isImaxRow(row)) {
            row
        } else {
            val matching = row.items.filter { isImaxCandidateItem(it, row.title) }
            if (matching.isNotEmpty()) row.copy(items = matching) else null
        }
    }
    if (exactRows.isNotEmpty()) return exactRows

    val genreRows = rows.mapNotNull { row ->
        val matching = row.items.filter { isLargeFormatFallbackItem(it) }
        if (matching.size >= 3) row.copy(items = matching) else null
    }
    return if (genreRows.isNotEmpty()) {
        genreRows
    } else {
        rows.filter { row -> row.items.any { it.type == MediaType.MOVIE } }.ifEmpty { rows }
    }
}

@Composable
private fun HomeSkeletonFeed(
    backgroundColor: Color,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .padding(top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing20)
    ) {
        // Capsule filter strip placeholder
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            listOf(48.dp, 68.dp, 66.dp, 64.dp, 58.dp).forEach { w ->
                Box(
                    modifier = Modifier
                        .width(w)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(SkeletonBase)
                        .pluginsShimmer()
                )
            }
        }

        // Full-bleed cinema hero stage placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(SkeletonBase)
                .pluginsShimmer()
        )

        HomeCatalogRowSkeleton()
        HomeCatalogRowSkeleton()
    }
}

@Composable
private fun HomeCatalogRowSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacing4),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing20)
                .width(150.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(SkeletonBase)
                .pluginsShimmer()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(118.dp)
                        .height(177.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SkeletonBase)
                        .pluginsShimmer()
                )
            }
        }
    }
}

/**
 * Deduplicates content cards across the Top 10 row and the first [maxRowsToFilter] catalog rows.
 * Prevents prominent repetitive cards while leaving subsequent/genre rows untouched.
 */
private fun deduplicateProminentRows(
    topTenItems: List<MediaItem>,
    rows: List<CatalogRow>,
    maxRowsToFilter: Int = 3
): List<CatalogRow> {
    if (rows.isEmpty()) return rows

    val seenIds = HashSet<String>()
    val seenNormalizedTitles = HashSet<String>()

    fun normTitle(t: String): String = t.lowercase().filter { it.isLetterOrDigit() }
    fun normId(id: String): String = id.trim().removePrefix("movie_").removePrefix("tv_")

    for (item in topTenItems) {
        val cleanId = normId(item.id)
        if (cleanId.isNotEmpty()) seenIds.add(cleanId)
        val cleanTitle = normTitle(item.title)
        if (cleanTitle.isNotEmpty()) seenNormalizedTitles.add(cleanTitle)
    }

    return rows.mapIndexed { index, row ->
        if (index < maxRowsToFilter) {
            val uniqueItems = row.items.filter { item ->
                val cleanId = normId(item.id)
                val cleanTitle = normTitle(item.title)

                val isDuplicate = (cleanId.isNotEmpty() && cleanId in seenIds) ||
                        (cleanTitle.isNotEmpty() && cleanTitle in seenNormalizedTitles)

                if (!isDuplicate) {
                    if (cleanId.isNotEmpty()) seenIds.add(cleanId)
                    if (cleanTitle.isNotEmpty()) seenNormalizedTitles.add(cleanTitle)
                    true
                } else {
                    false
                }
            }
            if (uniqueItems.size >= 3) {
                row.copy(items = uniqueItems)
            } else {
                row
            }
        } else {
            row
        }
    }
}