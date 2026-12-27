package com.bynge.ui.home

import android.app.Application
import kotlin.coroutines.coroutineContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.transformations
import com.bynge.ui.util.TrimTransparentTransformation
import com.bynge.core.model.CatalogRow
import com.bynge.core.model.MediaItem
import com.bynge.core.repository.ProviderRepository
import com.bynge.core.util.AppSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.data.repository.LibraryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi

import com.bynge.ui.util.UserError
import com.bynge.ui.util.toUserError
import com.bynge.ui.theme.ItemRemovalVisualState
import com.bynge.ui.theme.QuietRecedeMotionTokens
import com.bynge.ui.theme.computeBatchExitStaggers
import com.bynge.ui.theme.computeClearAllExitStaggers
import kotlinx.coroutines.Job

enum class HomeFilterTab(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    TV_SHOWS("TV Shows"),
    ANIME("Anime"),
    TRENDING("Trending")
}

sealed interface HomeUiState {
    object Loading : HomeUiState
    data class Success(
        val heroItems: List<MediaItem>,
        val catalogRows: List<CatalogRow>,
        val availableTabs: List<HomeFilterTab> = listOf(HomeFilterTab.ALL),
        val filteredRows: List<CatalogRow> = catalogRows,
        val rowsByTab: Map<HomeFilterTab, List<CatalogRow>> = emptyMap()
    ) : HomeUiState
    data class Error(
        val error: UserError = UserError.Unknown,
        val message: String = ""
    ) : HomeUiState
}

class HomeViewModel(
    application: Application,
    private val repository: ProviderRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, ProviderRepository.Default)

    private val libraryRepository = LibraryRepository.getInstance(application)
    private val topTenRepository = com.bynge.data.repository.TopTenRepository.getInstance(application)
    private val preferencesRepository = com.bynge.data.preferences.PreferencesRepository.getInstance(application)
    private val profileManager = com.bynge.data.profile.ProfileManager.getInstance(application)
    private val reminderDao = com.bynge.data.local.AppDatabase.getInstance(application).reminderDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    val remindedIds: StateFlow<Set<String>> = profileManager.activeProfile
        .flatMapLatest { profile ->
            reminderDao.observeForProfile(profile.id).map { list ->
                list.map { it.mediaId }.toSet()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggleReminder(item: MediaItem) {
        viewModelScope.launch {
            val profileId = profileManager.activeProfile.value.id
            val id = com.bynge.data.local.ReminderEntity.buildId(profileId, item.type.name, item.id)
            val existing = reminderDao.getById(id)
            if (existing != null) {
                reminderDao.deleteById(id)
            } else {
                val tmdbId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").toLongOrNull()
                reminderDao.upsert(
                    com.bynge.data.local.ReminderEntity(
                        id = id,
                        profileId = profileId,
                        mediaId = item.id,
                        tmdbId = tmdbId,
                        mediaType = item.type.name,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        backdropUrl = item.backdropUrl,
                        releaseDateIso = item.releaseDate
                    )
                )
            }
        }
    }
    private val _pendingRemovalContinueWatchingIds = MutableStateFlow<Set<String>>(emptySet())
    private val _pendingClearContinueWatching = MutableStateFlow(false)
    private val _continueWatchingRemovalStates = MutableStateFlow<Map<String, ItemRemovalVisualState>>(emptyMap())
    val continueWatchingRemovalStates: StateFlow<Map<String, ItemRemovalVisualState>> = _continueWatchingRemovalStates.asStateFlow()

    private val _isContinueWatchingClearing = MutableStateFlow(false)
    val isContinueWatchingClearing: StateFlow<Boolean> = _isContinueWatchingClearing.asStateFlow()

    private val _isContinueWatchingShelfCollapsed = MutableStateFlow(false)
    val isContinueWatchingShelfCollapsed: StateFlow<Boolean> = _isContinueWatchingShelfCollapsed.asStateFlow()

    private val _keepContinueWatchingShelfAlive = MutableStateFlow(false)
    val keepContinueWatchingShelfAlive: StateFlow<Boolean> = _keepContinueWatchingShelfAlive.asStateFlow()

    private var removalTxCounter = 0L

    private data class NewEpisodeRadarEntry(
        val promotedEntity: PlaybackHistoryEntity,
        val badgeLabel: String
    )
    private val _newEpisodeEntries = MutableStateFlow<Map<String, NewEpisodeRadarEntry>>(emptyMap())
    private val newEpisodeCheckedAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    val top10Style: StateFlow<com.bynge.data.preferences.Top10Style> = preferencesRepository.top10Style
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.bynge.data.preferences.Top10Style.PosterTinted)

    val sectionLabelStyle: StateFlow<com.bynge.data.preferences.SectionLabelStyle> = preferencesRepository.sectionLabelStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.bynge.data.preferences.SectionLabelStyle.AccentBar)

    val longPressStyle: StateFlow<com.bynge.ui.longpress.LongPressSheetStyle> = preferencesRepository.longPressStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.bynge.ui.longpress.LongPressSheetStyle.GLASS_MENU)

    val mediaReactions: StateFlow<Map<String, String>> = preferencesRepository.mediaReactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun setMediaReaction(mediaId: String, reaction: com.bynge.ui.longpress.UserReaction) {
        viewModelScope.launch {
            preferencesRepository.setMediaReaction(mediaId, if (reaction == com.bynge.ui.longpress.UserReaction.NONE) null else reaction.id)
        }
    }

    private val _selectedTab = MutableStateFlow(HomeFilterTab.ALL)
    val selectedTab: StateFlow<HomeFilterTab> = _selectedTab.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val universalTopTen: StateFlow<List<MediaItem>> =
        combine(_selectedTab, preferencesRepository.contentRegionPresets) { tab, presets ->
            tab to presets
        }.flatMapLatest { (tab, presets) ->
            val mediaType = when (tab) {
                HomeFilterTab.ANIME -> com.bynge.core.model.MediaType.ANIME
                HomeFilterTab.TV_SHOWS -> com.bynge.core.model.MediaType.TV_SERIES
                else -> com.bynge.core.model.MediaType.MOVIE
            }
            topTenRepository.observeTopTen(mediaType, presets = presets)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val watchlistItems: StateFlow<List<MediaItem>> =
        libraryRepository.watchlist
            .map { list ->
                list.map { entity ->
                    val type = try {
                        com.bynge.core.model.MediaType.valueOf(entity.mediaType)
                    } catch (_: Exception) {
                        com.bynge.core.model.MediaType.MOVIE
                    }
                    MediaItem(
                        id = entity.mediaId,
                        title = entity.title,
                        url = "",
                        posterUrl = entity.posterUrl,
                        backdropUrl = entity.backdropUrl,
                        type = type,
                        rating = entity.rating?.toString(),
                        year = entity.year
                    )
                }
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val continueWatching: StateFlow<List<PlaybackHistoryEntity>> =
        combine(
            libraryRepository.continueWatching,
            _newEpisodeEntries,
            _pendingRemovalContinueWatchingIds,
            _pendingClearContinueWatching
        ) { items, newEpEntries, pendingIds, pendingClear ->
            if (pendingClear) {
                emptyList()
            } else {
                val activeCw = items.filter { it.id !in pendingIds }
                val activeMediaIds = activeCw.map { it.mediaId }.toSet()
                val radarPromoted = newEpEntries.values
                    .map { it.promotedEntity }
                    .filter { it.id !in pendingIds && it.mediaId !in activeMediaIds }
                (activeCw + radarPromoted)
                    .sortedByDescending { it.lastWatchedTimestamp }
                    .distinctBy { it.mediaId }
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val newEpisodeBadges: StateFlow<Map<String, String>> =
        combine(continueWatching, _newEpisodeEntries) { visibleItems, entries ->
            if (entries.isEmpty()) emptyMap()
            else buildMap {
                visibleItems.forEach { item ->
                    val entry = entries[item.mediaId]
                    if (entry != null && entry.promotedEntity.id == item.id) {
                        put(item.id, entry.badgeLabel)
                    }
                }
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyMap()
        )

    val bookmarkedIds: StateFlow<Set<String>> =
        libraryRepository.watchlist
            .map { list -> list.map { it.mediaId }.toSet() }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptySet()
            )

    val playbackHistoryMap: StateFlow<Map<String, PlaybackHistoryEntity>> =
        combine(
            continueWatching,
            libraryRepository.history
        ) { cwList, histList ->
            val map = mutableMapOf<String, PlaybackHistoryEntity>()
            histList.forEach { item ->
                map.putIfAbsent(item.mediaId, item)
            }
            cwList.forEach { item ->
                map.putIfAbsent(item.mediaId, item)
            }
            map
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyMap()
        )

    val watchlistStatusMap: StateFlow<Map<String, String>> =
        libraryRepository.watchlist
            .map { list -> list.associate { it.mediaId to it.status } }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyMap()
            )

    fun toggleBookmark(item: MediaItem) {
        viewModelScope.launch {
            libraryRepository.toggleWatchlist(item)
        }
    }

    fun setWatchlistStatus(item: MediaItem, status: String) {
        viewModelScope.launch {
            if (status == "REMOVE") {
                libraryRepository.removeFromWatchlist(item.id)
            } else {
                libraryRepository.setWatchlistStatus(item, status)
            }
        }
    }

    fun removeFromWatchlist(mediaId: String) {
        viewModelScope.launch {
            libraryRepository.removeFromWatchlist(mediaId)
        }
    }

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var rawCatalogRows: List<CatalogRow> = emptyList()
    private var rawHeroItems: List<MediaItem> = emptyList()
    private var computedTabs: List<HomeFilterTab> = listOf(HomeFilterTab.ALL)
    private var animeCatalogRows: List<CatalogRow> = emptyList()
    private var animeLoadJob: kotlinx.coroutines.Job? = null
    private val _isAnimeLoading = MutableStateFlow(false)
    val isAnimeLoading: StateFlow<Boolean> = _isAnimeLoading.asStateFlow()

    private fun deduplicateCatalogRows(rows: List<CatalogRow>): List<CatalogRow> {
        val seen = mutableSetOf<String>()
        return rows.filter { row ->
            val key = "${row.title.trim().lowercase()}|${row.subtitle?.trim()?.lowercase().orEmpty()}"
            seen.add(key)
        }
    }

    /**
     * Deduplicates items across the first [maxRows] catalog rows among themselves.
     * Subsequent rows (index >= maxRows) are preserved untouched to avoid starving genre rails.
     */
    private fun deduplicateProminentCatalogItems(rows: List<CatalogRow>, maxRows: Int = 3): List<CatalogRow> {
        if (rows.isEmpty()) return rows
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()

        fun normTitle(t: String): String = t.lowercase().filter { it.isLetterOrDigit() }
        fun normId(id: String): String = id.trim().removePrefix("movie_").removePrefix("tv_")

        return rows.mapIndexed { index, row ->
            if (index < maxRows) {
                val uniqueItems = row.items.filter { item ->
                    val cleanId = normId(item.id)
                    val cleanTitle = normTitle(item.title)
                    val isDup = (cleanId.isNotEmpty() && cleanId in seenIds) ||
                            (cleanTitle.isNotEmpty() && cleanTitle in seenTitles)
                    if (!isDup) {
                        if (cleanId.isNotEmpty()) seenIds.add(cleanId)
                        if (cleanTitle.isNotEmpty()) seenTitles.add(cleanTitle)
                        true
                    } else false
                }
                if (uniqueItems.size >= 3) row.copy(items = uniqueItems) else row
            } else {
                row
            }
        }
    }

    fun selectTab(tab: HomeFilterTab) {
        _selectedTab.value = tab
        updateSuccessState()
        if (tab == HomeFilterTab.ANIME && animeCatalogRows.isEmpty()) {
            loadAnimeCatalogIfNeeded()
        }
    }

    private fun loadAnimeCatalogIfNeeded() {
        if (_isAnimeLoading.value) return
        animeLoadJob?.cancel()
        animeLoadJob = viewModelScope.launch {
            _isAnimeLoading.value = true
            try {
                val fetched = repository.getAnimeCatalog()
                if (fetched.isNotEmpty()) {
                    animeCatalogRows = deduplicateCatalogRows(fetched)
                    updateSuccessState()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("HomeViewModel", "Failed to load anime catalog: ${e.message}")
            } finally {
                _isAnimeLoading.value = false
            }
        }
    }

    private fun updateSuccessState() {
        if (rawCatalogRows.isEmpty()) return
        val rowsMap = computedTabs.associateWith { tab -> filterRowsForTab(tab, rawCatalogRows) }
        val filtered = rowsMap[_selectedTab.value] ?: filterRowsForTab(_selectedTab.value, rawCatalogRows)
        _uiState.value = HomeUiState.Success(
            heroItems = rawHeroItems,
            catalogRows = rawCatalogRows,
            availableTabs = computedTabs,
            filteredRows = filtered,
            rowsByTab = rowsMap
        )
    }

    private fun filterRowsForTab(tab: HomeFilterTab, rows: List<CatalogRow>): List<CatalogRow> {
        return when (tab) {
            HomeFilterTab.ALL -> rows
            HomeFilterTab.TRENDING -> {
                val trendingRows = rows.filter { row ->
                    val t = row.title.lowercase()
                    t.contains("trend") || t.contains("popular") || t.contains("featured") || t.contains("top")
                }
                if (trendingRows.isNotEmpty()) trendingRows else rows.take(2)
            }
            HomeFilterTab.MOVIES -> {
                val filtered = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.MOVIES }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                if (filtered.isNotEmpty()) filtered else rows
            }
            HomeFilterTab.TV_SHOWS -> {
                val filtered = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.TV_SHOWS }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                if (filtered.isNotEmpty()) filtered else rows
            }
            HomeFilterTab.ANIME -> {
                val existingAnimeRows = rows.mapNotNull { row ->
                    val matching = row.items.filter { classifyItem(it, row.title) == HomeFilterTab.ANIME }
                    if (matching.isNotEmpty()) row.copy(items = matching) else null
                }
                deduplicateCatalogRows(animeCatalogRows + existingAnimeRows)
            }
        }
    }

    private fun classifyItem(item: MediaItem, rowTitle: String): HomeFilterTab =
        classifyCatalogItem(item, rowTitle)

    init {
        viewModelScope.launch {
            preferencesRepository.contentRegionPresets
                .distinctUntilChanged()
                .collect { presets ->
                    com.bynge.core.util.TmdbBridge.activeRegionPresets = presets
                    loadCatalog()
                }
        }
        viewModelScope.launch {
            var lastRealPluginName: String? = null
            repository.activePlugin.collect { plugin ->
                val pluginName = plugin.name.trim()
                if (pluginName.isNotBlank() && !pluginName.equals("No Provider", ignoreCase = true)) {
                    if (lastRealPluginName != null && lastRealPluginName != pluginName) {
                        _selectedTab.value = HomeFilterTab.ALL
                    }
                    lastRealPluginName = pluginName
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                libraryRepository.continueWatching,
                libraryRepository.history
            ) { cwItems, historyItems ->
                cwItems to historyItems
            }.distinctUntilChanged().collect { (cwItems, historyItems) ->
                try {
                    val activeCwMediaIds = cwItems.map { it.mediaId }.toSet()
                    val nowMs = System.currentTimeMillis()
                    val candidatePairs = historyItems
                        .filter { row ->
                            row.mediaId !in activeCwMediaIds &&
                                !row.mediaType.equals("MOVIE", ignoreCase = true) &&
                                !row.mediaType.equals("LIVE_TV", ignoreCase = true) &&
                                (row.seasonNumber != null && row.seasonNumber > 0 && row.episodeNumber != null && row.episodeNumber > 0)
                        }
                        .groupBy { it.mediaId }
                        .mapNotNull { (mediaId, rows) ->
                            val latestByTs = rows.maxByOrNull { it.lastWatchedTimestamp } ?: return@mapNotNull null
                            if (latestByTs.isDismissedFromContinueWatching) return@mapNotNull null
                            val highestEp = rows.maxWithOrNull(
                                compareBy<PlaybackHistoryEntity>({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 })
                            ) ?: return@mapNotNull null
                            val s = highestEp.seasonNumber ?: return@mapNotNull null
                            val e = highestEp.episodeNumber ?: return@mapNotNull null
                            latestByTs to ProviderRepository.SeriesWatchCheckpoint(mediaId, s, e)
                        }
                        .sortedByDescending { it.first.lastWatchedTimestamp }
                        .take(8)

                    val eligibleIds = candidatePairs.map { it.second.mediaId }.toSet()
                    val staleCheckpoints = candidatePairs.filter { (_, cp) ->
                        val lastChecked = newEpisodeCheckedAtMs[cp.mediaId] ?: 0L
                        nowMs - lastChecked >= 15 * 60 * 1000L
                    }
                    if (staleCheckpoints.isEmpty()) {
                        _newEpisodeEntries.update { existing ->
                            existing.filterKeys { it !in activeCwMediaIds && it in eligibleIds }
                        }
                        return@collect
                    }

                    val alerts = repository.findNewAiredNextEpisodes(staleCheckpoints.map { it.second })
                    val checkedNow = System.currentTimeMillis()
                    staleCheckpoints.forEach { (_, cp) -> newEpisodeCheckedAtMs[cp.mediaId] = checkedNow }
                    val checkedSet = staleCheckpoints.map { it.second.mediaId }.toSet()

                    val nextMap = mutableMapOf<String, NewEpisodeRadarEntry>()
                    _newEpisodeEntries.value.forEach { (id, entry) ->
                        if (id !in activeCwMediaIds && id in eligibleIds && id !in checkedSet) {
                            nextMap[id] = entry
                        }
                    }
                    for ((baseRow, cp) in candidatePairs) {
                        val alert = alerts[cp.mediaId]
                        if (alert != null) {
                            val canRouteViaTmdb = baseRow.mediaId.all { it.isDigit() } ||
                                baseRow.mediaId.startsWith("tt") ||
                                baseRow.mediaId.startsWith("tmdb:", ignoreCase = true)
                            val promoted = baseRow.copy(
                                seasonNumber = alert.seasonNumber,
                                episodeNumber = alert.episodeNumber,
                                episodeTitle = alert.episodeTitle,
                                episodeData = "${baseRow.mediaId}:${alert.seasonNumber}:${alert.episodeNumber}",
                                provider = if (canRouteViaTmdb) "tmdb" else baseRow.provider,
                                backdropUrl = alert.backdropUrl ?: baseRow.backdropUrl,
                                currentPositionMs = 0L,
                                durationMs = 0L,
                                isCompleted = false
                            )
                            nextMap[cp.mediaId] = NewEpisodeRadarEntry(
                                promotedEntity = promoted,
                                badgeLabel = "New · S${alert.seasonNumber} E${alert.episodeNumber}"
                            )
                        }
                    }
                    _newEpisodeEntries.value = nextMap
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                }
            }
        }
    }

    fun removeFromContinueWatching(id: String) {
        viewModelScope.launch {
            libraryRepository.dismissFromContinueWatching(id)
        }
    }

    fun clearContinueWatching() {
        viewModelScope.launch {
            libraryRepository.clearContinueWatching(null)
        }
    }

    fun removeFromContinueWatchingWithUndo(
        id: String,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        _pendingRemovalContinueWatchingIds.update { it + id }
        val job = viewModelScope.launch {
            delay(5000L)
            libraryRepository.dismissFromContinueWatching(id)
            _pendingRemovalContinueWatchingIds.update { it - id }
        }
        onUndoAvailable {
            job.cancel()
            _pendingRemovalContinueWatchingIds.update { it - id }
        }
    }

    fun clearContinueWatchingWithUndo(
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        _pendingClearContinueWatching.value = true
        val job = viewModelScope.launch {
            delay(5000L)
            val currentProvider = repository.activePlugin.value.name
            libraryRepository.clearContinueWatching(currentProvider)
            _pendingClearContinueWatching.value = false
        }
        onUndoAvailable {
            job.cancel()
            _pendingClearContinueWatching.value = false
        }
    }

    fun requestRemoveFromContinueWatchingWithUndo(
        id: String,
        reduceMotion: Boolean = false,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        val currentList = continueWatching.value
        val activeRemaining = currentList.count {
            it.id != id && _continueWatchingRemovalStates.value[it.id] !is ItemRemovalVisualState.Exiting
        }
        val isLastRemaining = activeRemaining == 0
        val txId = ++removalTxCounter
        val handoffDelay = if (reduceMotion) 0L else QuietRecedeMotionTokens.DialogHandoffMs

        if (isLastRemaining) {
            _isContinueWatchingClearing.value = true
            _keepContinueWatchingShelfAlive.value = true
            _isContinueWatchingShelfCollapsed.value = false
            _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Exiting(txId, 0L)) }

            var pendingDbJob: Job? = null
            lateinit var coordinatorJob: Job

            val undoAction: () -> Unit = {
                coordinatorJob.cancel()
                pendingDbJob?.cancel()
                val restoreTxId = ++removalTxCounter
                _isContinueWatchingClearing.value = false
                _isContinueWatchingShelfCollapsed.value = false
                _keepContinueWatchingShelfAlive.value = false
                _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Restoring(restoreTxId, 0L)) }
                _pendingRemovalContinueWatchingIds.update { it - id }
                viewModelScope.launch {
                    delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs)
                    _continueWatchingRemovalStates.update { state ->
                        state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                    }
                }
            }

            coordinatorJob = viewModelScope.launch {
                val collapseDelay = handoffDelay + if (reduceMotion) {
                    QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
                } else {
                    QuietRecedeMotionTokens.ClearAllCollapseDelayMs
                }
                delay(collapseDelay)
                _isContinueWatchingShelfCollapsed.value = true

                val undoBeatOffset = if (reduceMotion) 0L else 20L
                if (undoBeatOffset > 0L) delay(undoBeatOffset)
                onUndoAvailable(undoAction)

                val settleDelay = if (reduceMotion) QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong() else 240L
                delay(settleDelay)
                _pendingRemovalContinueWatchingIds.update { it + id }
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
                }
                _isContinueWatchingClearing.value = false
                _keepContinueWatchingShelfAlive.value = false
                _isContinueWatchingShelfCollapsed.value = false

                pendingDbJob = viewModelScope.launch {
                    delay(5000L)
                    libraryRepository.dismissFromContinueWatching(id)
                    _pendingRemovalContinueWatchingIds.update { it - id }
                }
            }
            return
        }

        _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Exiting(txId, 0L)) }
        var pendingDbJob: Job? = null
        lateinit var exitJob: Job

        val undoAction: () -> Unit = {
            exitJob.cancel()
            pendingDbJob?.cancel()
            val restoreTxId = ++removalTxCounter
            _continueWatchingRemovalStates.update { it + (id to ItemRemovalVisualState.Restoring(restoreTxId, 0L)) }
            _pendingRemovalContinueWatchingIds.update { it - id }
            viewModelScope.launch {
                delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs)
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                }
            }
        }

        val commitDelay = if (reduceMotion) {
            QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
        } else {
            handoffDelay + QuietRecedeMotionTokens.ReflowCommitOffsetMs
        }
        exitJob = viewModelScope.launch {
            delay(commitDelay)
            _pendingRemovalContinueWatchingIds.update { it + id }
            _continueWatchingRemovalStates.update { state ->
                state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
            }
            onUndoAvailable(undoAction)
            pendingDbJob = viewModelScope.launch {
                delay(5000L)
                libraryRepository.dismissFromContinueWatching(id)
                _pendingRemovalContinueWatchingIds.update { it - id }
            }
        }
    }

    fun requestClearContinueWatchingWithUndo(
        visibleIdsInOrder: List<String> = emptyList(),
        reduceMotion: Boolean = false,
        onUndoAvailable: (undoAction: () -> Unit) -> Unit
    ) {
        val currentItems = continueWatching.value
        if (currentItems.isEmpty()) return

        val txId = ++removalTxCounter
        val allIds = currentItems.map { it.id }
        val staggers = if (reduceMotion) {
            allIds.associateWith { 0L }
        } else {
            computeClearAllExitStaggers(allIds, visibleIdsInOrder)
        }
        val handoffDelay = if (reduceMotion) 0L else QuietRecedeMotionTokens.DialogHandoffMs

        _isContinueWatchingClearing.value = true
        _keepContinueWatchingShelfAlive.value = true
        _isContinueWatchingShelfCollapsed.value = false
        _continueWatchingRemovalStates.update { state ->
            state + allIds.associateWith { ItemRemovalVisualState.Exiting(txId, staggers[it] ?: 0L) }
        }

        var pendingDbJob: Job? = null
        lateinit var coordinatorJob: Job

        val undoAction: () -> Unit = {
            coordinatorJob.cancel()
            pendingDbJob?.cancel()
            val restoreTxId = ++removalTxCounter
            val restoreStaggers = if (reduceMotion) {
                allIds.associateWith { 0L }
            } else {
                computeBatchExitStaggers(allIds.toSet(), visibleIdsInOrder, perItemCapMs = 16L, totalBudgetMs = 48L)
            }
            _isContinueWatchingClearing.value = false
            _isContinueWatchingShelfCollapsed.value = false
            _keepContinueWatchingShelfAlive.value = false
            _continueWatchingRemovalStates.update { state ->
                state + allIds.associateWith { ItemRemovalVisualState.Restoring(restoreTxId, restoreStaggers[it] ?: 0L) }
            }
            _pendingClearContinueWatching.value = false
            viewModelScope.launch {
                delay(QuietRecedeMotionTokens.RestoreCleanupDelayMs + 48L)
                _continueWatchingRemovalStates.update { state ->
                    state.filterValues { (it as? ItemRemovalVisualState.Restoring)?.transactionId != restoreTxId }
                }
            }
        }

        coordinatorJob = viewModelScope.launch {
            val collapseDelay = handoffDelay + if (reduceMotion) {
                QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong()
            } else {
                QuietRecedeMotionTokens.ClearAllCollapseDelayMs
            }
            delay(collapseDelay)
            _isContinueWatchingShelfCollapsed.value = true

            if (!reduceMotion) delay(70L)
            onUndoAvailable(undoAction)

            val settleDelay = if (reduceMotion) QuietRecedeMotionTokens.ReduceMotionFadeMs.toLong() else 240L
            delay(settleDelay)
            _pendingClearContinueWatching.value = true
            _continueWatchingRemovalStates.update { state ->
                state.filterValues { (it as? ItemRemovalVisualState.Exiting)?.transactionId != txId }
            }
            _isContinueWatchingClearing.value = false
            _keepContinueWatchingShelfAlive.value = false
            _isContinueWatchingShelfCollapsed.value = false

            pendingDbJob = viewModelScope.launch {
                delay(5000L)
                val currentProvider = repository.activePlugin.value.name
                libraryRepository.clearContinueWatching(currentProvider)
                // Also dismiss radar-promoted finished series cards so Clear All doesn't resurrect them
                val radarIds = _newEpisodeEntries.value.values.map { it.promotedEntity.id }
                radarIds.forEach { radarRowId ->
                    libraryRepository.dismissFromContinueWatching(radarRowId)
                }
                _newEpisodeEntries.value = emptyMap()
                _pendingClearContinueWatching.value = false
            }
        }
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refreshCatalog() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                animeCatalogRows = emptyList()
                com.bynge.core.util.TmdbBridge.clearHomeCatalogCache()
                AppSessionManager.increment()
                fetchCatalog(isPullToRefresh = true)
                if (_selectedTab.value == HomeFilterTab.ANIME) {
                    loadAnimeCatalogIfNeeded()
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private var loadCatalogJob: kotlinx.coroutines.Job? = null
    private var heroLogoBackfillJob: kotlinx.coroutines.Job? = null

    fun loadCatalog() {
        heroLogoBackfillJob?.cancel()
        val prevJob = loadCatalogJob
        loadCatalogJob = viewModelScope.launch {
            prevJob?.cancelAndJoin()
            fetchCatalog(isPullToRefresh = false)
        }
    }

    private var progressiveOffset: Int = 0
    private var hasMoreRails: Boolean = true
    private val _isProgressiveLoading = MutableStateFlow(false)
    val isProgressiveLoading: StateFlow<Boolean> = _isProgressiveLoading.asStateFlow()

    fun loadMoreRails() {
        if (_isProgressiveLoading.value || !hasMoreRails) return
        viewModelScope.launch {
            _isProgressiveLoading.value = true
            try {
                val limit = 4
                val newRails = repository.getProgressiveHomeRails(progressiveOffset, limit)
                if (newRails.isNotEmpty()) {
                    progressiveOffset += limit
                    rawCatalogRows = deduplicateCatalogRows(rawCatalogRows + newRails)
                    updateSuccessState()
                } else {
                    hasMoreRails = false
                }
            } catch (e: Exception) {
                android.util.Log.w("HomeViewModel", "Failed to load progressive rails: ${e.message}")
            } finally {
                _isProgressiveLoading.value = false
            }
        }
    }

    private suspend fun fetchCatalog(isPullToRefresh: Boolean) {
        if (!isPullToRefresh && rawCatalogRows.isEmpty()) {
            _uiState.value = HomeUiState.Loading
        }
        progressiveOffset = if (com.bynge.core.util.TmdbBridge.activeRegionPresets == listOf(com.bynge.core.model.ContentRegionPreset.GLOBAL)) {
            com.bynge.core.util.TmdbBridge.INITIAL_PROGRESSIVE_RAIL_COUNT
        } else {
            0
        }
        hasMoreRails = true

        try {
            // 1. Fetch entire home catalog rows with graceful polling for startup plugin readiness
            var rows = repository.getHomeCatalog()
            var attempts = 0
            while (rows.isEmpty() && attempts < 6) {
                delay(500)
                if (!coroutineContext.isActive) return
                attempts++
                rows = repository.getHomeCatalog()
            }
            if (!coroutineContext.isActive) return

            if (rows.isEmpty()) {
                android.util.Log.w("HomeViewModel", "No content available for current provider after $attempts attempts")
                if (rawCatalogRows.isEmpty()) {
                    _uiState.value = HomeUiState.Error(
                        error = UserError.NoSources,
                        message = "No sources yet"
                    )
                }
                return
            }

                // 2. Deterministic provider + session seed ensures carousel & feed change per provider and launch
                val currentProvider = repository.activePlugin.value.name
                val providerHash = currentProvider.hashCode().toLong()
                val sessionIdx = AppSessionManager.getSessionIndex().toLong()
                val combinedSeed = (providerHash * 37L) xor (sessionIdx * 10007L)
                val providerRandom = kotlin.random.Random(combinedSeed)

                // 3. Select hero candidates from the top regional/core rows so regional presets never get diluted by global progressive rails
                val activePresets = com.bynge.core.util.TmdbBridge.activeRegionPresets
                val activePreset = activePresets.firstOrNull() ?: com.bynge.core.model.ContentRegionPreset.GLOBAL
                val pinnedCoreCount = when {
                    activePresets.size > 1 -> (activePresets.size * 2).coerceAtLeast(4)
                    activePreset == com.bynge.core.model.ContentRegionPreset.GLOBAL -> 4
                    activePreset == com.bynge.core.model.ContentRegionPreset.SOUTH_INDIA_ALL -> 9
                    else -> 5
                }.coerceAtMost(rows.size)

                val heroSourceRows = rows.take(pinnedCoreCount).ifEmpty { rows }
                val rawCandidates = heroSourceRows.flatMap { it.items }
                    .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                    .distinctBy { it.id }

                val filteredByRegion = if (activePresets.any { it.isIndianRegion }) {
                    rawCandidates.filterNot { com.bynge.core.util.TmdbBridge.isIndianTvSerial(it) }
                } else {
                    rawCandidates
                }
                val qualityHeroCandidates = filteredByRegion.filterNot { item ->
                    val isSoap = item.genres.any { it.equals("Soap", ignoreCase = true) }
                    val scoreNum = item.rating?.toDoubleOrNull() ?: 7.0
                    val isOldLowRated = (item.year ?: 2026) < 2016 && scoreNum < 6.6
                    isSoap || isOldLowRated
                }
                val candidates = (if (qualityHeroCandidates.size >= 4) qualityHeroCandidates else filteredByRegion).map { item ->
                    if (!item.logoUrl.isNullOrBlank()) {
                        item
                    } else {
                        val isTv = item.type == com.bynge.core.model.MediaType.TV_SERIES ||
                            item.type == com.bynge.core.model.MediaType.ANIME
                        val cachedLogo = com.bynge.core.util.TmdbBridge.getCachedLogo(item.id, isTv)
                        if (!cachedLogo.isNullOrBlank()) item.copy(logoUrl = cachedLogo) else item
                    }
                }

                val skipVaultHeroCalls = com.bynge.core.util.TmdbBridge.isStaticCatalogReady() ||
                    com.bynge.core.util.TmdbBridge.isQuotaLimited()

                val candidatesWithLogos = candidates.filter { !it.logoUrl.isNullOrBlank() }.shuffled(providerRandom)
                val otherCandidates = candidates.filter { it.logoUrl.isNullOrBlank() }.shuffled(providerRandom)
                val heroCandidatesToResolve = if (candidatesWithLogos.size >= 4) {
                    candidatesWithLogos.take(6)
                } else {
                    (candidatesWithLogos + otherCandidates).take(6)
                }

                // 4. Concurrently resolve logos for hero candidates
                val resolvedHeroes = coroutineScope {
                    heroCandidatesToResolve.map { item ->
                        async(Dispatchers.IO) {
                            if (!item.logoUrl.isNullOrBlank() || skipVaultHeroCalls) {
                                item
                            } else {
                                try {
                                    withTimeoutOrNull(4500L) {
                                        repository.resolveHeroItem(item)
                                    } ?: item
                                } catch (_: Throwable) {
                                    item
                                }
                            }
                        }
                    }.awaitAll()
                }

                // Prioritize items that have verified studio clear logos (up to 6 in carousel)
                val heroCandidatesPool = if (activePresets.any { it.isIndianRegion }) {
                    resolvedHeroes.filterNot { com.bynge.core.util.TmdbBridge.isIndianTvSerial(it) }
                } else {
                    resolvedHeroes
                }
                val heroWithLogos = heroCandidatesPool.filter { !it.logoUrl.isNullOrBlank() }
                val heroItems = if (heroWithLogos.size >= 4) {
                    heroWithLogos.take(6)
                } else {
                    (heroWithLogos + heroCandidatesPool.filter { it.logoUrl.isNullOrBlank() }).take(6)
                }

                val resolvedLogosById = heroItems
                    .mapNotNull { h -> h.logoUrl?.takeIf { it.isNotBlank() }?.let { h.id to it } }
                    .toMap()

                // 5. Keep regional/core rows pinned at the top; permute secondary discovery rows and rotate item offsets
                val processedRows = if (rows.size > pinnedCoreCount) {
                    val pinnedRows = rows.take(pinnedCoreCount)
                    val otherRows = rows.drop(pinnedCoreCount).shuffled(providerRandom)
                    pinnedRows + otherRows.map { row ->
                        if (row.items.size > 4) {
                            val offset = providerRandom.nextInt(row.items.size)
                            row.copy(items = row.items.drop(offset) + row.items.take(offset))
                        } else {
                            row
                        }
                    }
                } else {
                    rows
                }

                val enrichedRows = processedRows.map { row ->
                    val hydratedItems = row.items.map { item ->
                        if (!item.logoUrl.isNullOrBlank()) {
                            item
                        } else {
                            val isTv = item.type == com.bynge.core.model.MediaType.TV_SERIES ||
                                item.type == com.bynge.core.model.MediaType.ANIME
                            val cachedLogo = resolvedLogosById[item.id]
                                ?: com.bynge.core.util.TmdbBridge.getCachedLogo(item.id, isTv)
                            if (!cachedLogo.isNullOrBlank()) item.copy(logoUrl = cachedLogo) else item
                        }
                    }
                    val rowWithLogos = row.copy(items = hydratedItems)
                    val t = rowWithLogos.title.lowercase()
                    when {
                        t.contains("trend") -> rowWithLogos.copy(
                            subtitle = rowWithLogos.subtitle ?: "Based on recent views",
                            eyebrow = rowWithLogos.eyebrow ?: "Right now"
                        )
                        t.contains("popular") -> rowWithLogos.copy(
                            subtitle = rowWithLogos.subtitle ?: "Most watched this week",
                            eyebrow = rowWithLogos.eyebrow ?: "Featured"
                        )
                        else -> rowWithLogos
                    }
                }

                val distinctRowHeaders = deduplicateCatalogRows(enrichedRows)
                rawCatalogRows = deduplicateProminentCatalogItems(distinctRowHeaders, maxRows = 3)
                rawHeroItems = heroItems

                // Compute bulletproof self-pruning tabs (with first-class Anime tab always accessible)
                computedTabs = computeHomeTabs(enrichedRows)

                if (_selectedTab.value !in computedTabs) {
                    _selectedTab.value = HomeFilterTab.ALL
                }

                val rowsMap = computedTabs.associateWith { tab -> filterRowsForTab(tab, enrichedRows) }
                val filtered = rowsMap[_selectedTab.value] ?: filterRowsForTab(_selectedTab.value, enrichedRows)

                if (!coroutineContext.isActive) return
                // 6. Emit Success IMMEDIATELY so the home feed appears instantaneously
                _uiState.value = HomeUiState.Success(
                    heroItems = heroItems,
                    catalogRows = enrichedRows,
                    availableTabs = computedTabs,
                    filteredRows = filtered,
                    rowsByTab = rowsMap
                )

                // Non-blocking backfill for any hero slide whose logo timed out during initial paint
                val missingHeroLogos = heroItems.filter { it.logoUrl.isNullOrBlank() }
                if (missingHeroLogos.isNotEmpty() && !skipVaultHeroCalls && !com.bynge.core.util.TmdbBridge.isQuotaLimited()) {
                    heroLogoBackfillJob?.cancel()
                    heroLogoBackfillJob = viewModelScope.launch(Dispatchers.IO) {
                        val backfilled = coroutineScope {
                            missingHeroLogos.map { item ->
                                async {
                                    val resolved = try {
                                        withTimeoutOrNull(4500L) {
                                            repository.resolveLogo(item, item.provider)
                                        }
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    if (!resolved.isNullOrBlank()) item.id to resolved else null
                                }
                            }.awaitAll().filterNotNull().toMap()
                        }
                        if (backfilled.isNotEmpty() && isActive) {
                            rawHeroItems = rawHeroItems.map { hero ->
                                val logo = backfilled[hero.id]
                                if (!logo.isNullOrBlank() && hero.logoUrl.isNullOrBlank()) hero.copy(logoUrl = logo) else hero
                            }
                            rawCatalogRows = rawCatalogRows.map { row ->
                                row.copy(items = row.items.map { item ->
                                    val logo = backfilled[item.id]
                                    if (!logo.isNullOrBlank() && item.logoUrl.isNullOrBlank()) item.copy(logoUrl = logo) else item
                                })
                            }
                            updateSuccessState()
                        }
                    }
                }

                // 7. Preload above-the-fold hero & first two rows gently without flooding Coil's network queue
                viewModelScope.launch(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val imageLoader = app.imageLoader

                    val heroBackdropUrls = heroItems.take(2).mapNotNull { it.backdropUrl }
                    val heroLogoUrls = heroItems.take(4).mapNotNull { it.logoUrl }.distinct()
                    val visiblePosterUrls = rows.take(2).flatMap { it.items.take(6) }
                        .mapNotNull { it.posterUrl }

                    for (logoUrl in heroLogoUrls) {
                        try {
                            val req = ImageRequest.Builder(app)
                                .data(logoUrl)
                                .transformations(TrimTransparentTransformation())
                                .build()
                            imageLoader.enqueue(req)
                        } catch (_: Exception) {}
                    }

                    val allPreloadUrls = (heroBackdropUrls + visiblePosterUrls).distinct()
                    for (url in allPreloadUrls) {
                        try {
                            val req = ImageRequest.Builder(app)
                                .data(url)
                                .build()
                            imageLoader.enqueue(req)
                        } catch (_: Exception) {}
                    }
                }

            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) {
                    throw e
                }
                if (!coroutineContext.isActive) return
                android.util.Log.w("HomeViewModel", "Failed to load catalog", e)
                if (rawCatalogRows.isEmpty()) {
                    _uiState.value = HomeUiState.Error(
                        error = e.toUserError(),
                        message = ""
                    )
                }
            }
    }
}

internal fun classifyCatalogItem(item: MediaItem, rowTitle: String): HomeFilterTab {
    val rLower = rowTitle.lowercase()
    val tLower = item.title.lowercase()

    if (item.type == com.bynge.core.model.MediaType.ANIME ||
        rLower.contains("anime") ||
        (tLower.contains("season") && rLower.contains("anime"))
    ) {
        return HomeFilterTab.ANIME
    }
    if (item.type == com.bynge.core.model.MediaType.TV_SERIES ||
        rLower.contains("series") || rLower.contains("show") || rLower.contains("season") ||
        tLower.contains("season") || tLower.contains("episode") || tLower.contains("s0") || tLower.contains("s1")
    ) {
        return HomeFilterTab.TV_SHOWS
    }
    return HomeFilterTab.MOVIES
}

internal fun computeHomeTabs(rows: List<CatalogRow>): List<HomeFilterTab> {
    val hasMovies = rows.any { row -> row.items.any { classifyCatalogItem(it, row.title) == HomeFilterTab.MOVIES } }
    val hasTv = rows.any { row -> row.items.any { classifyCatalogItem(it, row.title) == HomeFilterTab.TV_SHOWS } }
    val hasTrending = rows.any {
        val t = it.title.lowercase()
        t.contains("trend") || t.contains("popular") || t.contains("featured") || t.contains("top")
    }

    val tabs = mutableListOf(HomeFilterTab.ALL)
    if (hasMovies) tabs.add(HomeFilterTab.MOVIES)
    if (hasTv) tabs.add(HomeFilterTab.TV_SHOWS)
    tabs.add(HomeFilterTab.ANIME)
    if (hasTrending) tabs.add(HomeFilterTab.TRENDING)
    return tabs
}
