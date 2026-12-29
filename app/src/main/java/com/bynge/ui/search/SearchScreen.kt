package com.bynge.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bynge.core.model.MediaItem
import com.bynge.core.model.MediaType
import com.bynge.core.registry.PluginRegistry
import com.bynge.core.repository.ProviderRepository
import com.bynge.ui.components.OfflineBanner
import com.bynge.ui.components.PosterCard
import com.bynge.ui.components.tvFocusable
import com.bynge.ui.icons.ByngeIcons
import com.bynge.ui.longpress.LocalLongPressHazeState
import com.bynge.ui.navigation.LocalNavbarVisible
import com.bynge.ui.navigation.LocalTabReselection
import com.bynge.ui.navigation.NavTab
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Background
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.ShapeFull
import com.bynge.ui.theme.ShapeM
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.SkeletonBase
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.gpuStaggeredEntrance
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.rememberWindowDimensions
import com.bynge.ui.theme.tabularNumbers
import com.bynge.ui.util.UserError
import com.bynge.ui.util.toUserError
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ObsidianBg = Color(0xFF07080C)
private val ObsidianField = Color(0xFF0E1117)
private val ObsidianHairline = Color(0x14FFFFFF)
private val ObsidianFocusBorder = Color(0x66F4F6FA)
private val OpticalWhite = Color(0xFFF4F6FA)
private val OpticalInk = Color(0xFF07080C)

private enum class SearchBodyMode {
    BROWSE,
    RESULTS
}

@Composable
fun SearchScreen(
    onMediaClick: (MediaItem) -> Unit,
    onPlayMedia: ((MediaItem) -> Unit)? = null,
    onNavigateToPluginManager: (() -> Unit)? = null,
    viewModel: SearchViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.currentQuery.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val isResultsActive by viewModel.isResultsActive.collectAsState()
    val selectedType by viewModel.selectedTypeFilter.collectAsState()
    val selectedGenre by viewModel.selectedGenreFilter.collectAsState()
    val selectedYear by viewModel.selectedYearFilter.collectAsState()
    val selectedSort by viewModel.selectedSort.collectAsState()
    val localMatches by viewModel.localMatches.collectAsState()
    val isLiveSearching by viewModel.isLiveSearching.collectAsState()
    val submittedQuery by viewModel.submittedQuery.collectAsState()
    val isRefining by viewModel.isRefining.collectAsState()
    val activePlugin by PluginRegistry.Default.activePlugin.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val windowDimensions = rememberWindowDimensions()
    val navLayout = LocalNavigationLayout.current
    val isWideScreen = windowDimensions.isWideViewport
    val listBottomClearance = navLayout.recommendedBottomContentPadding
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = 108.dp,
        minCols = 3,
        maxCols = 6,
        reservedStartDp = 0.dp
    )

    val searchHazeState = rememberHazeState()
    val scope = rememberCoroutineScope()
    val revealedKeys = remember { mutableSetOf<Any>() }
    val navbarVisible = LocalNavbarVisible.current

    // Live plugin search toggle + isolated state with stale-result guard
    var isPluginSearchEnabled by rememberSaveable { mutableStateOf(false) }
    var pluginResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isPluginLoading by remember { mutableStateOf(false) }
    var pluginError by remember { mutableStateOf<UserError?>(null) }
    var pluginSearchNonce by remember { mutableIntStateOf(0) }
    var latestCompletedPluginQuery by remember { mutableStateOf("") }

    // Search input focus & cursor state
    var isSearchFocused by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }

    LaunchedEffect(query) {
        if (textFieldValue.text != query) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    // Toast state for undoing cleared recents
    var toastVisible by remember { mutableStateOf(false) }
    var previousRecentSearches by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        navbarVisible.value = true
    }

    LaunchedEffect(query) {
        if (query.isNotBlank() && toastVisible) {
            toastVisible = false
        }
    }

    // Run real live plugin search with debounce and stale-result guard when pill toggle is ON
    val trimmedQuery = query.trim()
    LaunchedEffect(isPluginSearchEnabled, trimmedQuery, activePlugin.name, pluginSearchNonce) {
        if (!isPluginSearchEnabled) {
            isPluginLoading = false
            pluginError = null
            return@LaunchedEffect
        }
        if (trimmedQuery.isBlank()) {
            pluginResults = emptyList()
            isPluginLoading = false
            pluginError = null
            latestCompletedPluginQuery = ""
            return@LaunchedEffect
        }
        val requestQuery = trimmedQuery
        isPluginLoading = true
        pluginError = null
        delay(320L)
        try {
            val hits = ProviderRepository.Default.search(requestQuery, isGlobal = false)
            if (isPluginSearchEnabled && query.trim() == requestQuery) {
                pluginResults = hits.distinctBy { "${it.type.name}_${it.provider ?: "p"}_${it.id}" }
                latestCompletedPluginQuery = requestQuery
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (isPluginSearchEnabled && query.trim() == requestQuery) {
                pluginResults = emptyList()
                pluginError = e.toUserError()
                latestCompletedPluginQuery = requestQuery
            }
        } finally {
            if (query.trim() == requestQuery || !isPluginSearchEnabled) {
                isPluginLoading = false
            }
        }
    }

    val isShowingResults = isResultsActive || trimmedQuery.isNotEmpty()
    val bodyMode = if (isShowingResults) SearchBodyMode.RESULTS else SearchBodyMode.BROWSE

    BackHandler(enabled = isResultsActive || trimmedQuery.isNotEmpty()) {
        if (isResultsActive) {
            viewModel.clearQueryAndBack()
        } else {
            viewModel.clearQuery()
        }
        textFieldValue = TextFieldValue("", TextRange.Zero)
        pluginResults = emptyList()
        pluginError = null
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val browseGridState = rememberLazyGridState()
    val resultsGridState = rememberLazyGridState()

    val tabReselectionEvents = LocalTabReselection.current
    LaunchedEffect(tabReselectionEvents) {
        tabReselectionEvents.collect { tab ->
            if (tab == NavTab.SEARCH) {
                if (isResultsActive || trimmedQuery.isNotEmpty()) {
                    viewModel.clearQueryAndBack()
                    textFieldValue = TextFieldValue("", TextRange.Zero)
                } else if (browseGridState.firstVisibleItemIndex > 0 || browseGridState.firstVisibleItemScrollOffset > 0) {
                    browseGridState.animateScrollToItem(0)
                } else {
                    textFieldValue = textFieldValue.copy(selection = TextRange(textFieldValue.text.length))
                    searchFocusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        }
    }

    val isBrowseScrolling by remember { derivedStateOf { browseGridState.isScrollInProgress } }
    val isResultsScrolling by remember { derivedStateOf { resultsGridState.isScrollInProgress } }
    LaunchedEffect(isBrowseScrolling || isResultsScrolling) {
        if (isBrowseScrolling || isResultsScrolling) {
            keyboardController?.hide()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    val baseBg = if (isAmoled) Color.Black else ObsidianBg

    // Derive displayed global results safely with stale-result guard
    val activeGlobalQuery = (uiState as? SearchUiState.Results)?.query?.takeIf { it.isNotBlank() }
        ?: (uiState as? SearchUiState.Empty)?.query?.takeIf { it.isNotBlank() }
        ?: submittedQuery.ifBlank { trimmedQuery }

    val displayedGlobalResults = remember(
        uiState,
        localMatches,
        trimmedQuery,
        isResultsActive,
        selectedType,
        selectedGenre,
        selectedYear,
        selectedSort,
        activeGlobalQuery
    ) {
        val baseList = when {
            isResultsActive && uiState is SearchUiState.Results -> (uiState as SearchUiState.Results).items
            trimmedQuery.isNotEmpty() -> localMatches
            else -> emptyList()
        }
        val filtered = filterSearchMedia(baseList, selectedType, selectedGenre, selectedYear)
        val sorted = when (selectedSort) {
            SearchSortOption.BEST_MATCH -> rankSearchResultsBestMatch(filtered, activeGlobalQuery)
            SearchSortOption.RATING -> filtered.sortedByDescending { it.rating?.toFloatOrNull() ?: 0f }
            SearchSortOption.NEWEST -> filtered.sortedByDescending { it.year ?: 0 }
            SearchSortOption.A_TO_Z -> filtered.sortedBy { it.title.lowercase() }
        }
        sorted.distinctBy { "${it.type.name}_${it.provider ?: "item"}_${it.id}" }
    }

    val displayedResults = if (isPluginSearchEnabled) pluginResults else displayedGlobalResults
    val showLoadingSpinner = if (isPluginSearchEnabled) {
        isPluginLoading
    } else {
        (isResultsActive && uiState is SearchUiState.Searching) ||
            (!isResultsActive && trimmedQuery.length >= 2 && isLiveSearching && displayedGlobalResults.isEmpty())
    }
    val isRefiningInline = if (isPluginSearchEnabled) {
        isPluginLoading && pluginResults.isNotEmpty()
    } else {
        isRefining || (!isResultsActive && isLiveSearching && displayedGlobalResults.isNotEmpty())
    }

    CompositionLocalProviderSafe(searchHazeState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(baseBg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = searchHazeState)
                    .statusBarsPadding()
                    .adaptiveHorizontalSafePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .then(
                            if (isWideScreen) {
                                Modifier
                                    .widthIn(max = Dimens.maxContentWidth)
                                    .align(Alignment.Center)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        )
                        .padding(horizontal = Dimens.spacing16)
                ) {
                    Spacer(modifier = Modifier.height(Dimens.spacing12))

                    // 1. Clean Rounded Obsidian Search Field Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.minTouchTarget),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = isShowingResults,
                            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter)),
                            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit))
                        ) {
                            Row {
                                Box(
                                    modifier = Modifier
                                        .size(Dimens.minTouchTarget)
                                        .tvFocusable(shape = CircleShape)
                                        .pressable(
                                            role = Role.Button,
                                            onClickLabel = "Back to browse",
                                            onClick = {
                                                viewModel.clearQueryAndBack()
                                                textFieldValue = TextFieldValue("", TextRange.Zero)
                                                pluginResults = emptyList()
                                                pluginError = null
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing40)
                                            .clip(CircleShape)
                                            .background(ObsidianField)
                                            .border(Dimens.HairlineWidth, ObsidianHairline, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = "Back",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(Dimens.iconM)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(Dimens.spacing8))
                            }
                        }

                        val fieldShape = RoundedCornerShape(14.dp)
                        val fieldBorder = if (isSearchFocused) ObsidianFocusBorder else ObsidianHairline

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(fieldShape)
                                .background(ObsidianField, fieldShape)
                                .border(Dimens.HairlineWidth, fieldBorder, fieldShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    textFieldValue = textFieldValue.copy(selection = TextRange(textFieldValue.text.length))
                                    searchFocusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                                .padding(start = Dimens.spacing16, end = Dimens.spacing4),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = if (isSearchFocused || query.isNotBlank()) OpticalWhite else Color.White.copy(alpha = 0.48f),
                                    modifier = Modifier.size(Dimens.iconM)
                                )

                                Spacer(modifier = Modifier.width(Dimens.spacing12))

                                Box(modifier = Modifier.weight(1f)) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = if (isPluginSearchEnabled && activePlugin.name != "No Provider") {
                                                "Search ${activePlugin.name}..."
                                            } else {
                                                "Movies, series, anime..."
                                            },
                                            style = AppTypography.bodyLarge.copy(
                                                fontSize = 15.sp,
                                                color = Color.White.copy(alpha = 0.44f)
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    BasicTextField(
                                        value = textFieldValue,
                                        onValueChange = { newValue ->
                                            textFieldValue = newValue
                                            if (newValue.text != query) {
                                                if (isPluginSearchEnabled) {
                                                    viewModel.currentQuery.value = newValue.text
                                                    if (newValue.text.isBlank()) {
                                                        pluginResults = emptyList()
                                                        pluginError = null
                                                    }
                                                } else {
                                                    viewModel.onQueryChange(newValue.text)
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = AppTypography.bodyLarge.copy(
                                            fontSize = 15.sp,
                                            color = TextPrimary
                                        ),
                                        cursorBrush = SolidColor(OpticalWhite),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                            .onFocusChanged { isSearchFocused = it.isFocused },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                            val q = textFieldValue.text.trim()
                                            if (q.isNotEmpty()) {
                                                if (isPluginSearchEnabled) {
                                                    viewModel.commitSearch(q)
                                                    pluginSearchNonce += 1
                                                } else {
                                                    viewModel.submitImmediateSearch(q)
                                                }
                                            }
                                        })
                                    )
                                }

                                Box(
                                    modifier = Modifier.size(Dimens.minTouchTarget),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isRefiningInline) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(Dimens.iconS),
                                            color = OpticalWhite.copy(alpha = 0.78f),
                                            strokeWidth = 2.dp
                                        )
                                    } else if (query.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .tvFocusable(shape = ShapeFull)
                                                .pressable(
                                                    role = Role.Button,
                                                    onClickLabel = "Clear search",
                                                    onClick = {
                                                        viewModel.clearQuery()
                                                        textFieldValue = TextFieldValue("", TextRange.Zero)
                                                        pluginResults = emptyList()
                                                        pluginError = null
                                                        latestCompletedPluginQuery = ""
                                                        searchFocusRequester.requestFocus()
                                                        keyboardController?.show()
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Clear search",
                                                tint = Color.White.copy(alpha = 0.62f),
                                                modifier = Modifier.size(Dimens.iconS)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    // 2. Subtle "Search Plugins" pill toggle row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        val pillShape = RoundedCornerShape(999.dp)
                        val pillBg = if (isPluginSearchEnabled) OpticalWhite else ObsidianField
                        val pillInk = if (isPluginSearchEnabled) OpticalInk else Color.White.copy(alpha = 0.78f)
                        val pillBorder = if (isPluginSearchEnabled) Color.Transparent else ObsidianHairline

                        Box(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .tvFocusable(shape = pillShape)
                                .pressable(
                                    role = Role.Switch,
                                    onClickLabel = if (isPluginSearchEnabled) "Disable Search Plugins" else "Enable Search Plugins",
                                    onClick = {
                                        val next = !isPluginSearchEnabled
                                        isPluginSearchEnabled = next
                                        pluginError = null
                                        val q = textFieldValue.text.trim()
                                        if (!next) {
                                            if (q.isNotEmpty()) {
                                                viewModel.submitImmediateSearch(q)
                                            }
                                        } else if (q.isNotEmpty()) {
                                            pluginSearchNonce += 1
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(pillShape)
                                    .background(pillBg, pillShape)
                                    .border(Dimens.HairlineWidth, pillBorder, pillShape)
                                    .padding(horizontal = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ByngeIcons.Extension,
                                    contentDescription = null,
                                    tint = pillInk,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Search Plugins",
                                    style = AppTypography.bodySmall.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isPluginSearchEnabled) FontWeight.SemiBold else FontWeight.Medium,
                                        color = pillInk
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (isPluginSearchEnabled && activePlugin.name.isNotBlank() && activePlugin.name != "No Provider") {
                            Text(
                                text = activePlugin.name,
                                style = AppTypography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.48f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    OfflineBanner()

                    // 3. Body Content: Flicko 2-col Genre Tiles OR Crisp 3-col 2:3 Poster Results Grid
                    AnimatedContent(
                        targetState = bodyMode,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                fadeIn(tween(Motion.DurationPopoverEnter)) togetherWith
                                    fadeOut(tween(Motion.DurationExit))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = "SearchBodyTransition"
                    ) { mode ->
                        if (mode == SearchBodyMode.BROWSE) {
                            LazyVerticalGrid(
                                state = browseGridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(
                                    top = Dimens.spacing8,
                                    bottom = listBottomClearance
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                // Subtle compact recent chips row when history exists
                                if (recentSearches.isNotEmpty()) {
                                    item(span = { GridItemSpan(2) }, key = "recent_chips_header") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = Dimens.spacing4)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "RECENT",
                                                    style = AppTypography.bodySmall.copy(
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        letterSpacing = 0.9.sp,
                                                        color = Color.White.copy(alpha = 0.45f)
                                                    )
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .heightIn(min = 32.dp)
                                                        .tvFocusable(shape = ShapeS)
                                                        .pressable(
                                                            role = Role.Button,
                                                            onClickLabel = "Clear recent searches",
                                                            onClick = {
                                                                previousRecentSearches = recentSearches
                                                                viewModel.clearRecentSearches()
                                                                toastVisible = true
                                                            }
                                                        )
                                                        .padding(horizontal = Dimens.spacing4),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Text(
                                                        text = "Clear",
                                                        style = AppTypography.bodySmall.copy(
                                                            fontSize = 12.sp,
                                                            color = Color.White.copy(alpha = 0.50f)
                                                        )
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(Dimens.spacing4))
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                items(recentSearches.take(8), key = { "recent_$it" }) { recent ->
                                                    Box(
                                                        modifier = Modifier
                                                            .height(34.dp)
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .background(ObsidianField)
                                                            .border(Dimens.HairlineWidth, ObsidianHairline, RoundedCornerShape(999.dp))
                                                            .tvFocusable(shape = RoundedCornerShape(999.dp))
                                                            .pressable(
                                                                role = Role.Button,
                                                                onClickLabel = "Search $recent",
                                                                onClick = {
                                                                    keyboardController?.hide()
                                                                    focusManager.clearFocus()
                                                                    if (isPluginSearchEnabled) {
                                                                        viewModel.currentQuery.value = recent
                                                                        textFieldValue = TextFieldValue(recent, TextRange(recent.length))
                                                                        viewModel.commitSearch(recent)
                                                                        pluginSearchNonce += 1
                                                                    } else {
                                                                        viewModel.submitImmediateSearch(recent)
                                                                    }
                                                                }
                                                            )
                                                            .padding(horizontal = Dimens.spacing12),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = recent,
                                                            style = AppTypography.bodySmall.copy(
                                                                fontSize = 12.5.sp,
                                                                color = TextPrimary.copy(alpha = 0.88f)
                                                            ),
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Browse Genres header
                                item(span = { GridItemSpan(2) }, key = "genres_header") {
                                    Text(
                                        text = "BROWSE GENRES",
                                        style = AppTypography.bodySmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.9.sp,
                                            color = Color.White.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier.padding(top = Dimens.spacing4)
                                    )
                                }

                                // 2-column Flicko-inspired Genre Tiles
                                itemsIndexed(
                                    items = DefaultSearchGenreTiles,
                                    key = { _, tile -> "genre_${tile.id}" }
                                ) { index, tile ->
                                    GenreTileCard(
                                        tile = tile,
                                        onClick = {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                            viewModel.clearFilters()
                                            if (isPluginSearchEnabled) {
                                                viewModel.currentQuery.value = tile.query
                                                textFieldValue = TextFieldValue(tile.query, TextRange(tile.query.length))
                                                viewModel.commitSearch(tile.query)
                                                pluginSearchNonce += 1
                                            } else {
                                                viewModel.submitImmediateSearch(tile.query)
                                            }
                                        },
                                        modifier = Modifier.gpuStaggeredEntrance(
                                            key = "genre_${tile.id}",
                                            index = index,
                                            revealedKeys = revealedKeys,
                                            translateY = 8.dp
                                        )
                                    )
                                }
                            }
                        } else {
                            // Live typed / submitted / plugin results view
                            val statusText = when {
                                showLoadingSpinner -> "Searching…"
                                isPluginSearchEnabled && pluginError != null -> "Error"
                                !isPluginSearchEnabled && isResultsActive && uiState is SearchUiState.Error -> "Error"
                                displayedResults.isEmpty() && ((isPluginSearchEnabled && latestCompletedPluginQuery == trimmedQuery) ||
                                    (!isPluginSearchEnabled && (uiState is SearchUiState.Empty || uiState is SearchUiState.Results))) -> "0 results"
                                displayedResults.isNotEmpty() -> "${displayedResults.size} result${if (displayedResults.size != 1) "s" else ""}"
                                else -> ""
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                if (statusText.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = Dimens.spacing8, bottom = Dimens.spacing8),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isPluginSearchEnabled) "Plugin results" else if (isResultsActive && activeGlobalQuery.isNotBlank()) "\"$activeGlobalQuery\"" else "Live results",
                                            style = AppTypography.bodySmall.copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White.copy(alpha = 0.72f)
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                                        Text(
                                            text = statusText,
                                            style = AppTypography.bodySmall.copy(
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.48f)
                                            ).tabularNumbers(),
                                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                        )
                                    }
                                }

                                when {
                                    showLoadingSpinner -> {
                                        // Crisp 3-column 2:3 poster skeleton grid
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(gridColumns),
                                            contentPadding = PaddingValues(top = Dimens.spacing4, bottom = listBottomClearance),
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.posterGap),
                                            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                            userScrollEnabled = false,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            items(gridColumns * 3) {
                                                Column {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(2f / 3f)
                                                            .clip(ShapeM)
                                                            .background(SkeletonBase)
                                                            .border(Dimens.HairlineWidth, ObsidianHairline, ShapeM)
                                                    )
                                                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(0.76f)
                                                            .height(11.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(SkeletonBase)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    (isPluginSearchEnabled && pluginError != null) ||
                                        (!isPluginSearchEnabled && isResultsActive && uiState is SearchUiState.Error) -> {
                                        val err = if (isPluginSearchEnabled) {
                                            pluginError ?: UserError.Unknown
                                        } else {
                                            (uiState as SearchUiState.Error).error
                                        }
                                        val errLabel = when (err) {
                                            UserError.Offline -> "You appear to be offline"
                                            UserError.Timeout -> "Search timed out"
                                            UserError.NoSources -> "No enabled search providers"
                                            else -> "Couldn't load results"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = listBottomClearance),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = errLabel,
                                                    style = AppTypography.titleMedium.copy(
                                                        fontWeight = FontWeight.Medium,
                                                        color = TextPrimary
                                                    )
                                                )
                                                Spacer(modifier = Modifier.height(Dimens.spacing16))
                                                SearchActionPill(
                                                    label = "Try again",
                                                    onClick = {
                                                        if (isPluginSearchEnabled) {
                                                            pluginSearchNonce += 1
                                                        } else {
                                                            viewModel.retrySearch()
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    displayedResults.isEmpty() -> {
                                        val isNoPluginConfigured = isPluginSearchEnabled &&
                                            (activePlugin.name.isBlank() || activePlugin.name == "No Provider")
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(bottom = listBottomClearance),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(horizontal = Dimens.spacing24)
                                            ) {
                                                Text(
                                                    text = if (isNoPluginConfigured) {
                                                        "No active plugin selected"
                                                    } else {
                                                        "No results for \"$trimmedQuery\""
                                                    },
                                                    style = AppTypography.titleMedium.copy(
                                                        fontWeight = FontWeight.Medium,
                                                        color = TextPrimary
                                                    ),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(Dimens.spacing8))
                                                Text(
                                                    text = if (isNoPluginConfigured) {
                                                        "Install or enable a plugin to search directly."
                                                    } else if (isPluginSearchEnabled) {
                                                        "Try toggling Search Plugins off for global results."
                                                    } else {
                                                        "Check the spelling or try a different keyword."
                                                    },
                                                    style = AppTypography.bodySmall.copy(
                                                        fontSize = 13.sp,
                                                        color = Color.White.copy(alpha = 0.56f)
                                                    )
                                                )
                                                if (isNoPluginConfigured && onNavigateToPluginManager != null) {
                                                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                                                    SearchActionPill(
                                                        label = "Manage Plugins",
                                                        onClick = onNavigateToPluginManager
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        LazyVerticalGrid(
                                            state = resultsGridState,
                                            columns = GridCells.Fixed(gridColumns),
                                            contentPadding = PaddingValues(
                                                top = Dimens.spacing4,
                                                bottom = listBottomClearance
                                            ),
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.posterGap),
                                            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            itemsIndexed(
                                                items = displayedResults,
                                                key = { _, item -> "${item.type.name}_${item.provider ?: "item"}_${item.id}" }
                                            ) { index, item ->
                                                val itemKey = "${item.type.name}_${item.provider ?: "item"}_${item.id}"
                                                PosterCard(
                                                    id = item.id,
                                                    posterUrl = item.posterUrl ?: item.backdropUrl,
                                                    title = item.title,
                                                    rating = item.rating,
                                                    year = item.year,
                                                    type = when (item.type) {
                                                        MediaType.MOVIE -> "Movie"
                                                        MediaType.TV_SERIES -> "Series"
                                                        MediaType.ANIME -> "Anime"
                                                        MediaType.LIVE_TV -> "Live TV"
                                                    },
                                                    releaseStatus = item.releaseStatus,
                                                    onClick = {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus()
                                                        viewModel.commitSearch(activeGlobalQuery.ifBlank { item.title })
                                                        onMediaClick(item)
                                                    },
                                                    width = Dp.Unspecified,
                                                    modifier = Modifier
                                                        .animateItem()
                                                        .gpuStaggeredEntrance(
                                                            key = itemKey,
                                                            index = index,
                                                            revealedKeys = revealedKeys,
                                                            translateY = 8.dp
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Glass Snackbar Toast for "Recent searches cleared" with Undo
                SearchGlassToast(
                    message = "Recent searches cleared",
                    actionLabel = "Undo",
                    onActionClick = {
                        viewModel.undoClearRecentSearches(previousRecentSearches)
                        toastVisible = false
                    },
                    isVisible = toastVisible,
                    hazeState = searchHazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (navLayout.hasBottomNav) Dimens.bottomClearanceFloating else Dimens.spacing20)
                )

                LaunchedEffect(toastVisible) {
                    if (toastVisible) {
                        delay(4000)
                        toastVisible = false
                    }
                }
            }

            // Subtle bottom scrim so scrolled posters fade cleanly into Android nav bar
            val navScrimHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navScrimHeight)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to baseBg.copy(alpha = 0.72f),
                            1.0f to baseBg.copy(alpha = 0.96f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun CompositionLocalProviderSafe(
    hazeState: dev.chrisbanes.haze.HazeState,
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLongPressHazeState provides hazeState,
        content = content
    )
}

@Composable
private fun SearchActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .clip(RoundedCornerShape(999.dp))
            .background(OpticalWhite)
            .tvFocusable(shape = RoundedCornerShape(999.dp))
            .pressable(
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = AppTypography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = OpticalInk
            ),
            maxLines = 1
        )
    }
}

private fun filterSearchMedia(
    items: List<MediaItem>,
    selectedType: MediaType?,
    selectedGenre: String?,
    selectedYear: String?
): List<MediaItem> {
    var list = items
    if (selectedType != null) {
        list = list.filter { it.type == selectedType }
    }
    if (!selectedYear.isNullOrBlank() && selectedYear != "Any year") {
        list = list.filter { item ->
            val y = item.year ?: return@filter false
            when (selectedYear) {
                "2026" -> y == 2026
                "2025" -> y == 2025
                "2024" -> y == 2024
                "2023" -> y == 2023
                "2022" -> y == 2022
                "2021" -> y == 2021
                "2020" -> y == 2020
                "2010s" -> y in 2010..2019
                "2000s" -> y in 2000..2009
                "1990s" -> y in 1990..1999
                "Classic" -> y < 1990
                else -> selectedYear.toIntOrNull()?.let { y == it } ?: true
            }
        }
    }
    if (!selectedGenre.isNullOrBlank() && selectedGenre != "All genres") {
        list = list.filter { item ->
            item.genres.any { it.equals(selectedGenre, ignoreCase = true) } ||
                item.title.contains(selectedGenre, ignoreCase = true) ||
                (selectedGenre.equals("Anime", ignoreCase = true) && item.type == MediaType.ANIME)
        }
    }
    return list
}
