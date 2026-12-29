package com.bynge.ui.details

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.bynge.core.model.CastMember
import com.bynge.core.model.EpisodeItem
import com.bynge.core.model.MediaDetail
import com.bynge.core.model.MediaItem
import com.bynge.core.model.MediaType
import com.bynge.core.streams.StreamItem
import com.bynge.core.streams.StreamsRepository
import com.bynge.data.local.PlaybackHistoryEntity
import com.bynge.data.preferences.GlassStyle
import com.bynge.download.DownloadItem
import com.bynge.download.DownloadRepository
import com.bynge.download.DownloadState
import com.bynge.ui.components.AnchoredInWindowGlassPopup
import com.bynge.ui.components.AppAsyncImage
import com.bynge.ui.components.ErrorState
import com.bynge.ui.components.EuthopiarHeaderBackdrop
import com.bynge.ui.components.EuthopiarStickyHeaderBar
import com.bynge.ui.components.HeaderGlassActionButton
import com.bynge.ui.components.LocalSnackbarController
import com.bynge.ui.components.PosterCard
import com.bynge.ui.components.TrailerPlayerSurface
import com.bynge.ui.components.tvFocusable
import com.bynge.ui.details.downloads.BatchDownloadState
import com.bynge.ui.details.downloads.MultiEpisodeDownloadSheet
import com.bynge.ui.details.sheets.MediaDetailsActionSheet
import com.bynge.ui.details.sheets.SheetScreen
import com.bynge.ui.icons.ByngeIcons
import com.bynge.ui.icons.LucideIcons
import com.bynge.ui.library.components.AddToPlaylistSheet
import com.bynge.ui.library.sanitizeTitle
import com.bynge.ui.longpress.LocalLongPressHazeState
import com.bynge.ui.theme.AccentInk
import com.bynge.ui.theme.AccentInkAmoled
import com.bynge.ui.theme.AccentPrimary
import com.bynge.ui.theme.AccentPrimaryAmoled
import com.bynge.ui.theme.AmoledSurfaceLow
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Background
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.EuthopiarHeaderTokens
import com.bynge.ui.theme.EuthopiarLiquidGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.LiquidGlassVariant
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalGlassStyle
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.LocalUiBlurEnabled
import com.bynge.ui.theme.MonoTechFontFamily
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.ShapeFull
import com.bynge.ui.theme.ShapeM
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.TextSecondary
import com.bynge.ui.theme.TextTertiary
import com.bynge.ui.theme.TextWhite72
import com.bynge.ui.theme.adaptiveGlassSurface
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.appleFrostedEdgeIllumination
import com.bynge.ui.theme.euthopiarGlassCard
import com.bynge.ui.theme.isLowEndHardware
import com.bynge.ui.theme.liquidBackdropSource
import com.bynge.ui.theme.liquidButtonIconMotion
import com.bynge.ui.theme.liquidGlassButtonEdgeOverlay
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.rememberActiveScreenLiquidBackdropController
import com.bynge.ui.theme.rememberWindowDimensions
import com.bynge.ui.theme.tabularNumbers
import com.bynge.ui.util.TrimTransparentTransformation
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val IMAX_EDITION_REGEX = Regex("""\b(?:IMAX(?:\s+ENHANCED)?|OPEN[\s.\-_]?MATTE)\b""", RegexOption.IGNORE_CASE)
private val UHD_4K_REGEX = Regex("""\b(?:4K|2160p|UHD)\b""", RegexOption.IGNORE_CASE)
private val DOLBY_VISION_REGEX = Regex("""\b(?:DOLBY\s*VISION|DOVI|DV)\b""", RegexOption.IGNORE_CASE)

private data class RealMediaFormats(
    val has4k: Boolean = false,
    val hasDolbyVision: Boolean = false,
    val hasImax: Boolean = false
)

/**
 * Inspects strictly real, already-available signals (loaded streams for this exact title,
 * offline downloads for this title, or explicit edition labels in title/url).
 * Zero fabricated badges.
 */
private fun detectRealMediaFormats(
    detail: MediaDetail,
    downloads: List<DownloadItem>,
    matchingStreams: List<StreamItem>
): RealMediaFormats {
    var has4k = false
    var hasDolbyVision = false
    var hasImax = false

    fun scan(text: String?) {
        if (text.isNullOrBlank()) return
        if (!has4k && UHD_4K_REGEX.containsMatchIn(text)) has4k = true
        if (!hasDolbyVision && DOLBY_VISION_REGEX.containsMatchIn(text)) hasDolbyVision = true
        if (!hasImax && IMAX_EDITION_REGEX.containsMatchIn(text)) hasImax = true
    }

    scan(detail.title)
    scan(detail.url)

    for (dl in downloads) {
        if (dl.mediaId == detail.id) {
            scan(dl.qualityLabel)
            scan(dl.subtitle)
        }
    }

    for (stream in matchingStreams) {
        scan(stream.quality)
        scan(stream.hdrType)
        scan(stream.name)
        scan(stream.title)
        scan(stream.filename)
        scan(stream.description)
        for (tag in stream.tags) {
            scan(tag)
        }
    }

    return RealMediaFormats(
        has4k = has4k,
        hasDolbyVision = hasDolbyVision,
        hasImax = hasImax
    )
}

private fun isMediaUnreleased(detail: MediaDetail, todayIso: String, currentYear: Int): Boolean {
    val status = detail.status?.trim().orEmpty()
    if (status.contains("Upcoming", ignoreCase = true) ||
        status.contains("Planned", ignoreCase = true) ||
        status.contains("Post Production", ignoreCase = true) ||
        status.contains("In Production", ignoreCase = true) ||
        status.contains("Rumored", ignoreCase = true)
    ) {
        return true
    }
    val detailYear = detail.year
    if (detailYear != null && detailYear > currentYear) return true
    if (detail.episodes.isNotEmpty()) {
        val dated = detail.episodes.mapNotNull { it.airDate?.take(10)?.takeIf(String::isNotBlank) }
        if (dated.isNotEmpty() && dated.all { it > todayIso }) return true
    }
    return false
}

private fun formatEpisodeMicroMeta(episode: EpisodeItem): String {
    val duration = episode.duration?.trim()?.takeIf { it.isNotBlank() }
    return if (duration != null) "E${episode.episodeNumber} · $duration" else "E${episode.episodeNumber}"
}

private fun cleanEpisodeTitle(episode: EpisodeItem): String {
    val raw = episode.title.trim()
    if (raw.isBlank()) return "Episode ${episode.episodeNumber}"
    val stripped = raw.replace(
        Regex("""^(?:Episode\s+)?${episode.episodeNumber}[:.\s\-]+""", RegexOption.IGNORE_CASE),
        ""
    ).trim()
    return stripped.ifBlank { raw }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailsScreen(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    initialTitle: String? = null,
    initialPosterUrl: String? = null,
    initialLogoUrl: String? = null,
    depth: Int = 1,
    onBack: () -> Unit,
    onCloseToRoot: (() -> Unit)? = null,
    onPlayMedia: (detail: MediaDetail, episode: EpisodeItem?) -> Unit = { _, _ -> },
    onNavigateToMedia: ((MediaItem) -> Unit)? = null,
    onNavigateToPluginManager: (() -> Unit)? = null,
    viewModel: MediaDetailsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pluginService = remember { com.bynge.app.plugin.PluginRepositoryService.getInstance(context) }
    val installedPlugins by pluginService.installedPluginsFlow.collectAsState()
    val addonRepo = remember { com.bynge.core.addons.AddonRepository.getInstance(context) }
    val addonState by addonRepo.uiState.collectAsState()
    var showNoPluginsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        com.bynge.core.p2p.P2pStreamingEngine.prewarmEngine(context)
    }

    val hasAnyStreamProviders = remember(installedPlugins, addonState.addons) {
        installedPlugins.any { it.isEnabled } || addonState.addons.any { addon ->
            addon.enabled &&
                addon.manifestUrl != com.bynge.core.addons.AddonRepository.DEFAULT_CATALOG_MANIFEST_URL &&
                addon.manifestUrl != com.bynge.core.addons.AddonRepository.DEFAULT_OPENSUBTITLES_MANIFEST_URL
        }
    }

    var isNavigatingAway by remember { mutableStateOf(false) }
    val lastNavTime = remember { longArrayOf(0L) }
    val safeNavigate: (() -> Unit) -> Unit = remember {
        { action ->
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastNavTime[0] >= 500L) {
                lastNavTime[0] = now
                isNavigatingAway = true
                action()
            }
        }
    }

    val handlePlayRequest: (detail: MediaDetail, episode: EpisodeItem?) -> Unit = remember(hasAnyStreamProviders, onPlayMedia) {
        { d, ep ->
            if (!hasAnyStreamProviders) {
                showNoPluginsDialog = true
            } else {
                safeNavigate { onPlayMedia(d, ep) }
            }
        }
    }

    BackHandler(onBack = { safeNavigate(onBack) })
    val windowDims = rememberWindowDimensions()
    val parsedType = remember(type) {
        when (type?.uppercase()) {
            "TV_SERIES" -> MediaType.TV_SERIES
            "ANIME" -> MediaType.ANIME
            "LIVE_TV", "CHANNEL", "TV_CHANNEL", "LIVE" -> MediaType.LIVE_TV
            else -> MediaType.MOVIE
        }
    }

    LaunchedEffect(mediaId, provider, parsedType, initialTitle, initialPosterUrl, initialLogoUrl) {
        viewModel.loadDetails(
            mediaId = mediaId,
            provider = provider,
            type = parsedType,
            fallbackTitle = initialTitle,
            fallbackPosterUrl = initialPosterUrl,
            fallbackLogoUrl = initialLogoUrl
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val selectedSeason by viewModel.selectedSeason.collectAsState()
    val isWatchlist by viewModel.isWatchlist.collectAsState()
    val watchlistStatus by viewModel.watchlistStatus.collectAsState()
    val latestPlayback by viewModel.latestPlayback.collectAsState()
    val episodePlaybackMap by viewModel.episodePlaybackMap.collectAsState()
    val castMembers by viewModel.cast.collectAsState()
    val batchDownloadState by viewModel.batchDownloadState.collectAsState()
    val isInPlaylist by viewModel.isInPlaylist.collectAsState()
    val isReminded by viewModel.isReminded.collectAsState()
    val streamsUiState by StreamsRepository.uiState.collectAsState()
    val snackbarController = LocalSnackbarController.current
    LaunchedEffect(viewModel, snackbarController) {
        viewModel.batchNotices.collect { msg ->
            snackbarController.show(msg)
        }
    }
    val downloadRepository = remember { DownloadRepository.getInstance(context) }
    val downloads by downloadRepository.downloads.collectAsState()

    val detailsHazeState = rememberHazeState()
    var selectedTabIndex by remember(mediaId) { mutableIntStateOf(0) }

    var showSeasonSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showBatchDownloadSheet by remember { mutableStateOf(false) }
    var showWatchlistSheet by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var moreButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var selectedEpisodeForPlaylist by remember { mutableStateOf<EpisodeItem?>(null) }
    var selectedRelatedMediaForPlaylist by remember { mutableStateOf<MediaItem?>(null) }
    var showTrailerDialog by remember { mutableStateOf(false) }
    var episodeToDownload by remember { mutableStateOf<EpisodeItem?>(null) }

    var showTvCompanionSheet by remember { mutableStateOf(false) }
    var pendingTvHandoff by remember { mutableStateOf<com.bynge.data.tv.TvHandoffPayload?>(null) }
    val tvCoroutineScope = rememberCoroutineScope()
    val tvManager = remember { com.bynge.data.tv.TvCompanionManager.getInstance(context) }
    val tvConnState by tvManager.connectionState.collectAsState()
    val connectedTv by tvManager.connectedTv.collectAsState()
    val isTvConnected = tvConnState == com.bynge.data.tv.TvConnectionState.CONNECTED
    val openPlayOnTv: (
        MediaDetail,
        EpisodeItem?,
        PlaybackHistoryEntity?,
        Boolean
    ) -> Unit = { detailItem, targetEp, resumePlayback, autoSendIfConnected ->
        val activeProfileId = com.bynge.data.profile.ProfileManager
            .getInstance(context)
            .activeProfile
            .value
            .id
            .ifBlank { "default_user" }
        val payload = com.bynge.data.tv.TvHandoffPayload(
            action = "play",
            mediaId = detailItem.id,
            title = detailItem.title,
            mediaType = detailItem.type.name,
            provider = provider,
            episodeData = targetEp?.data,
            episodeTitle = targetEp?.title,
            seasonNumber = targetEp?.seasonNumber,
            episodeNumber = targetEp?.episodeNumber,
            positionMs = resumePlayback?.currentPositionMs ?: 0L,
            durationMs = resumePlayback?.durationMs ?: 0L,
            posterUrl = detailItem.posterUrl ?: detailItem.backdropUrl,
            backdropUrl = detailItem.backdropUrl ?: detailItem.posterUrl,
            profileId = activeProfileId
        )
        val epTag = com.bynge.data.tv.TvCompanionProtocol.formatEpisodeTag(
            targetEp?.seasonNumber,
            targetEp?.episodeNumber
        )
        val handoffLabel = if (epTag != null) "${detailItem.title} · $epTag" else detailItem.title
        if (autoSendIfConnected && isTvConnected) {
            pendingTvHandoff = null
            tvCoroutineScope.launch {
                val res = tvManager.playOnTv(payload)
                if (res.isSuccess) {
                    val tvName = connectedTv?.name ?: "EIGHT TV"
                    snackbarController.show("Playing \"$handoffLabel\" on $tvName")
                } else {
                    pendingTvHandoff = payload
                    snackbarController.show(res.exceptionOrNull()?.message ?: "Could not reach EIGHT TV")
                    showTvCompanionSheet = true
                }
            }
        } else {
            pendingTvHandoff = payload
            showTvCompanionSheet = true
        }
    }

    val connectivityManager = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }
    val isMetered = try { connectivityManager?.isActiveNetworkMetered == true } catch (_: Exception) { false }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val isPowerSaver = try { powerManager?.isPowerSaveMode == true } catch (_: Exception) { false }

    var isAmbientMuted by remember { mutableStateOf(true) }
    var isTrailerPlaybackActive by remember { mutableStateOf(false) }
    var isBackdropTrailerEnabled by remember(mediaId) { mutableStateOf(true) }
    var hasTrailerFailed by remember(mediaId) { mutableStateOf(false) }

    LaunchedEffect(mediaId) {
        isTrailerPlaybackActive = false
        isBackdropTrailerEnabled = true
        hasTrailerFailed = false
    }

    val coroutineScope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    val screenBg = if (isAmoled) Color.Black else Background
    val rootReduceMotion = LocalReduceMotion.current

    CompositionLocalProvider(LocalLongPressHazeState provides detailsHazeState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(screenBg)
        ) {
            Crossfade(
                targetState = uiState,
                animationSpec = if (rootReduceMotion) {
                    snap()
                } else {
                    tween(
                        durationMillis = Motion.DurationEnter,
                        easing = Motion.EaseOutQuint
                    )
                },
                label = "MediaDetailsTransition"
            ) { state ->
                when (state) {
                    is MediaDetailsUiState.Loading -> {
                        val resolvedLogo = state.logoUrl
                            ?: initialLogoUrl
                            ?: com.bynge.core.util.TmdbBridge.getCachedLogo(
                                mediaId,
                                parsedType == MediaType.TV_SERIES || parsedType == MediaType.ANIME
                            )
                        MediaDetailsLoadingView(
                            title = state.title ?: initialTitle,
                            posterUrl = state.posterUrl ?: initialPosterUrl,
                            logoUrl = resolvedLogo,
                            screenBg = screenBg,
                            onBack = { safeNavigate(onBack) }
                        )
                    }

                    is MediaDetailsUiState.Error -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorState(
                                error = state.error,
                                onRetry = { viewModel.retry() }
                            )
                        }
                    }

                    is MediaDetailsUiState.Success -> {
                        val detail = state.detail
                        val isLiveTv = detail.type == MediaType.LIVE_TV ||
                            detail.url.contains("stremio_type:channel", ignoreCase = true) ||
                            detail.url.contains("stremio_type:tv_channel", ignoreCase = true) ||
                            detail.url.contains("stremio_type:live", ignoreCase = true)
                        val isTv = !isLiveTv && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME)

                        val todayIso = remember {
                            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        }
                        val currentYear = remember {
                            Calendar.getInstance().get(Calendar.YEAR)
                        }
                        val isUnreleased = remember(detail, todayIso, currentYear) {
                            !isLiveTv && isMediaUnreleased(detail, todayIso, currentYear)
                        }

                        val tabTitles = remember(isTv) {
                            if (isTv) listOf("Episodes", "Trailers", "More Like This", "Details")
                            else listOf("Trailers", "More Like This", "Details")
                        }
                        val safeTabIndex = selectedTabIndex.coerceIn(0, tabTitles.lastIndex)

                        val matchingStreams = remember(streamsUiState.requestToken, streamsUiState.groups, detail.id, detail.imdbId) {
                            val token = streamsUiState.requestToken ?: return@remember emptyList<StreamItem>()
                            val idMatch = token.contains("::${detail.id}::")
                            val imdbMatch = !detail.imdbId.isNullOrBlank() && token.contains("::${detail.imdbId}::")
                            if (idMatch || imdbMatch) streamsUiState.allStreams else emptyList()
                        }

                        val realFormats = remember(detail, downloads, matchingStreams) {
                            detectRealMediaFormats(detail, downloads, matchingStreams)
                        }

                        val (targetEpisodeForPlay, resumePlaybackForPlay) = remember(detail, selectedSeason, episodePlaybackMap, latestPlayback) {
                            PlaybackTargetHelper.resolveDetailsPlaybackTarget(
                                detail = detail,
                                selectedSeason = selectedSeason,
                                episodePlaybackMap = episodePlaybackMap,
                                latestPlayback = latestPlayback
                            )
                        }

                        val lazySeasonEpisodes = remember(detail.episodes, selectedSeason) {
                            detail.episodes.filter { it.seasonNumber == selectedSeason }
                        }
                        val chunkSize = 20
                        val totalEpisodes = lazySeasonEpisodes.size
                        val isChunked = totalEpisodes > chunkSize
                        val chunkCount = if (isChunked) (totalEpisodes + chunkSize - 1) / chunkSize else 1
                        var selectedChunkIndex by remember(detail.id, selectedSeason) { mutableIntStateOf(0) }
                        val safeChunkIndex = selectedChunkIndex.coerceIn(0, (chunkCount - 1).coerceAtLeast(0))
                        val displayedEpisodes = remember(lazySeasonEpisodes, safeChunkIndex, isChunked) {
                            if (!isChunked) lazySeasonEpisodes
                            else {
                                val s = safeChunkIndex * chunkSize
                                lazySeasonEpisodes.subList(s, minOf(s + chunkSize, totalEpisodes))
                            }
                        }

                        val episodeDownloadMap = remember(downloads, detail.id, detail.title) {
                            val byId = HashMap<String, DownloadItem>()
                            val bySeasonEp = HashMap<Pair<Int, Int>, DownloadItem>()
                            for (d in downloads) {
                                if (d.episodeId != null) byId[d.episodeId] = d
                                if (d.seasonNumber != null && d.episodeNumber != null &&
                                    (d.mediaId == detail.id || d.title.contains(detail.title, ignoreCase = true))
                                ) {
                                    bySeasonEp[d.seasonNumber to d.episodeNumber] = d
                                }
                            }
                            byId to bySeasonEp
                        }

                        val shareAction: () -> Unit = {
                            val shareYear = if (detail.year != null && detail.year != 0) " (${detail.year})" else ""
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                setType("text/plain")
                                putExtra(Intent.EXTRA_SUBJECT, detail.title)
                                putExtra(Intent.EXTRA_TEXT, "Watch ${detail.title}$shareYear on EIGHT")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share ${detail.title}"))
                        }

                        val downloadAction: () -> Unit = {
                            episodeToDownload = if (isTv) {
                                targetEpisodeForPlay ?: detail.episodes.firstOrNull { it.seasonNumber == selectedSeason }
                                    ?: detail.episodes.firstOrNull()
                                    ?: EpisodeItem(
                                        id = "${detail.id}:1:1",
                                        title = "Episode 1",
                                        seasonNumber = 1,
                                        episodeNumber = 1,
                                        data = "${detail.id}:1:1"
                                    )
                            } else null
                            showDownloadSheet = true
                        }

                        val toggleReminderAction: () -> Unit = {
                            val wasReminded = isReminded
                            viewModel.toggleReminder(detail)
                            snackbarController.show(if (wasReminded) "Reminder removed" else "Added to Upcoming & Reminders")
                        }

                        val hasUpcomingEpisode = remember(detail.episodes, todayIso) {
                            detail.episodes.any { ep -> ep.airDate?.take(10)?.let { it >= todayIso } == true }
                        }
                        val showRemindInMenu = !isLiveTv && (isReminded || isUnreleased || hasUpcomingEpisode)

                        if (windowDims.isWideViewport) {
                            // Wide Viewport (Tablet / Foldable / Landscape): Clean Two-Column Split Layout
                            val canPlayAmbientTrailer = !hasTrailerFailed &&
                                isBackdropTrailerEnabled &&
                                !detail.trailerUrl.isNullOrBlank() &&
                                !isMetered &&
                                !isPowerSaver &&
                                !showTrailerDialog &&
                                !isNavigatingAway

                            val splitPadding = if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24
                            val detailsBackdropController = rememberActiveScreenLiquidBackdropController()

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .adaptiveHorizontalSafePadding(includeRailClearance = false),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val isCompactSplit = windowDims.widthDp < 840.dp
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = Dimens.maxSplitLayoutWidth)
                                        .fillMaxSize()
                                        .hazeSource(state = detailsHazeState)
                                        .liquidBackdropSource(detailsBackdropController, active = detailsBackdropController != null)
                                        .background(screenBg)
                                ) {
                                    // Left Column: Edge-to-edge melted artwork, title stack, action row
                                    val leftScrollState = rememberScrollState()
                                    Column(
                                        modifier = Modifier
                                            .weight(if (isCompactSplit) 0.43f else 0.45f)
                                            .fillMaxHeight()
                                            .verticalScroll(leftScrollState)
                                            .navigationBarsPadding()
                                    ) {
                                        val wideHeroHeight = if (windowDims.isCompactHeight) 220.dp else 300.dp
                                        Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
                                            DetailsBackdropHero(
                                                backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                                                title = detail.title,
                                                height = wideHeroHeight,
                                                screenBg = screenBg,
                                                trailerUrl = detail.trailerUrl,
                                                canPlayTrailer = canPlayAmbientTrailer,
                                                isMuted = isAmbientMuted,
                                                onPlaybackActive = { isTrailerPlaybackActive = it },
                                                onPlaybackError = {
                                                    hasTrailerFailed = true
                                                    isTrailerPlaybackActive = false
                                                },
                                                onHeroClick = if (!detail.trailerUrl.isNullOrBlank() && !hasTrailerFailed) {
                                                    { isBackdropTrailerEnabled = !isBackdropTrailerEnabled }
                                                } else null,
                                                showMuteButton = !hasTrailerFailed && isBackdropTrailerEnabled && isTrailerPlaybackActive,
                                                onToggleMute = { isAmbientMuted = !isAmbientMuted },
                                                hasFailed = hasTrailerFailed,
                                                modifier = Modifier.align(Alignment.TopCenter)
                                            )

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = wideHeroHeight * 0.56f)
                                                    .padding(horizontal = splitPadding)
                                                    .padding(bottom = Dimens.spacing20)
                                            ) {
                                                DetailsTitleHeader(
                                                    title = detail.title,
                                                    logoUrl = detail.logoUrl
                                                )

                                                Spacer(modifier = Modifier.height(6.dp))

                                                DetailsMetaBlock(
                                                    detail = detail,
                                                    realFormats = realFormats,
                                                    isLiveTv = isLiveTv,
                                                    isTv = isTv
                                                )

                                                Spacer(modifier = Modifier.height(10.dp))

                                                ExpandableOverview(overview = detail.synopsis)

                                                Spacer(modifier = Modifier.height(16.dp))

                                                DetailsActionRow(
                                                    detail = detail,
                                                    targetEpisode = targetEpisodeForPlay,
                                                    latestPlayback = resumePlaybackForPlay,
                                                    isTv = isTv,
                                                    isLiveTv = isLiveTv,
                                                    isUnreleased = isUnreleased,
                                                    isReminded = isReminded,
                                                    isInWatchlist = isWatchlist,
                                                    hasRealImax = realFormats.hasImax,
                                                    downloads = downloads,
                                                    hasStreamEngine = hasAnyStreamProviders,
                                                    isAmoled = isAmoled,
                                                    onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                    onPlayImax = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                    onToggleReminder = toggleReminderAction,
                                                    onWatchlist = { showWatchlistSheet = true },
                                                    onDownload = downloadAction,
                                                    onShare = shareAction,
                                                    onShowMessage = { snackbarController.show(it) }
                                                )
                                            }
                                        }
                                    }

                                    // Right Column: Crisp Underline Tabs & Content
                                    val rightScrollState = rememberScrollState()
                                    Column(
                                        modifier = Modifier
                                            .weight(if (isCompactSplit) 0.57f else 0.55f)
                                            .fillMaxHeight()
                                            .verticalScroll(rightScrollState)
                                            .statusBarsPadding()
                                            .navigationBarsPadding()
                                            .padding(
                                                top = Dimens.spacing12,
                                                end = splitPadding,
                                                bottom = splitPadding
                                            )
                                    ) {
                                        DetailsTabsContent(
                                            detail = detail,
                                            tabTitles = tabTitles,
                                            selectedTabIndex = safeTabIndex,
                                            selectedSeason = selectedSeason,
                                            castMembers = castMembers,
                                            episodePlaybackMap = episodePlaybackMap,
                                            downloads = downloads,
                                            onSelectSeason = { showSeasonSheet = true },
                                            onPlayEpisode = { ep -> handlePlayRequest(detail, ep) },
                                            onDownloadEpisode = { ep ->
                                                episodeToDownload = ep
                                                showDownloadSheet = true
                                            },
                                            onToggleWatched = { ep -> viewModel.toggleEpisodeWatched(detail, ep) },
                                            onNavigateToMedia = onNavigateToMedia?.let { nav -> { item -> safeNavigate { nav(item) } } },
                                            onAddToPlaylistEpisode = { selectedEpisodeForPlaylist = it },
                                            onAddToPlaylistMedia = { selectedRelatedMediaForPlaylist = it },
                                            isTvConnected = isTvConnected,
                                            connectedTvName = connectedTv?.name,
                                            onPlayOnTvEpisode = { ep ->
                                                openPlayOnTv(
                                                    detail,
                                                    ep,
                                                    episodePlaybackMap[ep.seasonNumber to ep.episodeNumber],
                                                    true
                                                )
                                            },
                                            onOpenTrailer = { showTrailerDialog = true },
                                            onTabSelected = { selectedTabIndex = it },
                                            isTabRowVisible = true,
                                            displayedEpisodes = displayedEpisodes,
                                            totalEpisodesCount = totalEpisodes,
                                            chunkCount = chunkCount,
                                            selectedChunkIndex = safeChunkIndex,
                                            chunkSize = chunkSize,
                                            onSelectChunk = { selectedChunkIndex = it },
                                            onScrollToEpisodesHeader = {
                                                coroutineScope.launch { rightScrollState.animateScrollTo(0) }
                                            },
                                            renderEpisodes = true,
                                            batchDownloadState = batchDownloadState,
                                            onOpenBatchDownload = if (totalEpisodes > 0) {
                                                { showBatchDownloadSheet = true }
                                            } else null
                                        )
                                    }
                                }

                                // Top-left minimal Back button (and optional Close to Root)
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .statusBarsPadding()
                                        .padding(start = splitPadding, top = Dimens.spacing8)
                                        .zIndex(15f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CleanTopIconButton(
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        isOverArtwork = true,
                                        onClick = { safeNavigate(onBack) }
                                    )
                                    if (depth >= 3 && onCloseToRoot != null) {
                                        CleanTopIconButton(
                                            icon = Icons.Filled.Close,
                                            contentDescription = "Close to tab root",
                                            isOverArtwork = true,
                                            onClick = { safeNavigate { onCloseToRoot() } }
                                        )
                                    }
                                }

                                // Top-right overflow menu on tablet
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .statusBarsPadding()
                                        .padding(end = splitPadding, top = Dimens.spacing8)
                                        .zIndex(15f)
                                ) {
                                    CleanTopIconButton(
                                        icon = Icons.Outlined.MoreVert,
                                        contentDescription = "More actions",
                                        isOverArtwork = true,
                                        modifier = Modifier.onGloballyPositioned { moreButtonBounds = it.boundsInRoot() },
                                        onClick = { showMoreMenu = true }
                                    )
                                }
                            }
                        } else {
                            // Phone Layout: 1:1 Match to Approved EIGHT Mobile Details Mockup
                            val lazyListState = rememberLazyListState()
                            val configuration = LocalConfiguration.current
                            val density = LocalDensity.current
                            val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                            val barContentHeight = EuthopiarHeaderTokens.barHeight(windowDims.isCompactHeight)
                            val topBarHeight = statusBarInset + barContentHeight
                            val topBarHeightPx = with(density) { topBarHeight.toPx() }
                            val backdropHeight = (configuration.screenHeightDp * 0.44f).coerceIn(300f, 390f).dp
                            val backdropRevealHeight = (backdropHeight * 0.54f).coerceIn(160.dp, 220.dp)
                            val detailsBackdropController = rememberActiveScreenLiquidBackdropController()

                            var heroBlockHeightPx by remember { mutableFloatStateOf(0f) }

                            val isAtTop by remember {
                                derivedStateOf {
                                    lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset < 70
                                }
                            }

                            val heroScrollOffset by remember {
                                derivedStateOf {
                                    if (lazyListState.firstVisibleItemIndex == 0) {
                                        lazyListState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        heroBlockHeightPx.coerceAtLeast(1000f)
                                    }
                                }
                            }

                            val playButtonThresholdPx = (if (heroBlockHeightPx > 0f) heroBlockHeightPx else with(density) { backdropHeight.toPx() }) * 0.58f
                            val fadeDistancePx = with(density) { 64.dp.toPx() }
                            val topBarProgress by remember {
                                derivedStateOf {
                                    if (lazyListState.firstVisibleItemIndex >= 1) 1f
                                    else EuthopiarHeaderTokens.smootherStep(
                                        (heroScrollOffset - playButtonThresholdPx) / fadeDistancePx
                                    )
                                }
                            }
                            val isCompactTopBarVisible by remember {
                                derivedStateOf { topBarProgress > 0.01f }
                            }
                            val isScrolled by remember {
                                derivedStateOf { topBarProgress > 0.5f }
                            }
                            val isTabPinned by remember {
                                derivedStateOf {
                                    lazyListState.firstVisibleItemIndex >= 1 ||
                                        (heroBlockHeightPx > 0f && heroScrollOffset >= (heroBlockHeightPx - topBarHeightPx))
                                }
                            }

                            val canPlayAmbientTrailer = !hasTrailerFailed &&
                                isBackdropTrailerEnabled &&
                                !detail.trailerUrl.isNullOrBlank() &&
                                !isMetered &&
                                !isPowerSaver &&
                                isAtTop &&
                                !showTrailerDialog &&
                                !isNavigatingAway

                            var expandedEpisodeId by remember(selectedSeason, safeChunkIndex) { mutableStateOf<String?>(null) }

                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .hazeSource(state = detailsHazeState)
                                        .liquidBackdropSource(detailsBackdropController, active = detailsBackdropController != null)
                                        .background(screenBg)
                                ) {
                                    LazyColumn(
                                        state = lazyListState,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        // 1. Edge-to-edge full-bleed backdrop melting into Obsidian + Title/Meta/Synopsis/Action Row
                                        item(key = "hero_block") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clipToBounds()
                                                    .onGloballyPositioned { coords ->
                                                        heroBlockHeightPx = coords.size.height.toFloat()
                                                    }
                                            ) {
                                                // Full-bleed backdrop with smooth bottom dissolve & optional ambient trailer
                                                DetailsBackdropHero(
                                                    backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                                                    title = detail.title,
                                                    height = backdropHeight,
                                                    screenBg = screenBg,
                                                    trailerUrl = detail.trailerUrl,
                                                    canPlayTrailer = canPlayAmbientTrailer,
                                                    isMuted = isAmbientMuted,
                                                    onPlaybackActive = { isTrailerPlaybackActive = it },
                                                    onPlaybackError = {
                                                        hasTrailerFailed = true
                                                        isTrailerPlaybackActive = false
                                                    },
                                                    showMuteButton = false,
                                                    hasFailed = hasTrailerFailed,
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .graphicsLayer {
                                                            translationY = heroScrollOffset * 0.25f
                                                        }
                                                )

                                                // Subtle upper tap region to toggle ambient trailer without blocking lower buttons
                                                if (!detail.trailerUrl.isNullOrBlank() && !hasTrailerFailed) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(backdropRevealHeight)
                                                            .align(Alignment.TopCenter)
                                                            .clickable(
                                                                interactionSource = remember { MutableInteractionSource() },
                                                                indication = null
                                                            ) {
                                                                isBackdropTrailerEnabled = !isBackdropTrailerEnabled
                                                            }
                                                    ) {
                                                        val reduceMotion = LocalReduceMotion.current
                                                        AnimatedVisibility(
                                                            visible = isBackdropTrailerEnabled && isTrailerPlaybackActive && isAtTop,
                                                            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)),
                                                            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(end = Dimens.spacing16, bottom = Dimens.spacing8)
                                                        ) {
                                                            FrostedMuteButton(
                                                                isMuted = isAmbientMuted,
                                                                onToggle = { isAmbientMuted = !isAmbientMuted },
                                                                hazeState = detailsHazeState
                                                            )
                                                        }
                                                    }
                                                }

                                                // Lower typography stack over melted Obsidian scrim
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = backdropRevealHeight)
                                                        .padding(horizontal = Dimens.spacing16)
                                                        .padding(bottom = Dimens.spacing12)
                                                ) {
                                                    DetailsTitleHeader(
                                                        title = detail.title,
                                                        logoUrl = detail.logoUrl
                                                    )

                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    DetailsMetaBlock(
                                                        detail = detail,
                                                        realFormats = realFormats,
                                                        isLiveTv = isLiveTv,
                                                        isTv = isTv
                                                    )

                                                    Spacer(modifier = Modifier.height(10.dp))

                                                    ExpandableOverview(overview = detail.synopsis)

                                                    Spacer(modifier = Modifier.height(16.dp))

                                                    DetailsActionRow(
                                                        detail = detail,
                                                        targetEpisode = targetEpisodeForPlay,
                                                        latestPlayback = resumePlaybackForPlay,
                                                        isTv = isTv,
                                                        isLiveTv = isLiveTv,
                                                        isUnreleased = isUnreleased,
                                                        isReminded = isReminded,
                                                        isInWatchlist = isWatchlist,
                                                        hasRealImax = realFormats.hasImax,
                                                        downloads = downloads,
                                                        hasStreamEngine = hasAnyStreamProviders,
                                                        isAmoled = isAmoled,
                                                        onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                        onPlayImax = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                        onToggleReminder = toggleReminderAction,
                                                        onWatchlist = { showWatchlistSheet = true },
                                                        onDownload = downloadAction,
                                                        onShare = shareAction,
                                                        onShowMessage = { snackbarController.show(it) }
                                                    )
                                                }
                                            }
                                        }

                                        // 2. Crisp Underline Tab Bar + non-episode tabs content
                                        item(key = "tabs_content") {
                                            Box(modifier = Modifier.background(screenBg)) {
                                                DetailsTabsContent(
                                                    detail = detail,
                                                    tabTitles = tabTitles,
                                                    selectedTabIndex = safeTabIndex,
                                                    selectedSeason = selectedSeason,
                                                    castMembers = castMembers,
                                                    episodePlaybackMap = episodePlaybackMap,
                                                    downloads = downloads,
                                                    onSelectSeason = { showSeasonSheet = true },
                                                    onPlayEpisode = { ep -> handlePlayRequest(detail, ep) },
                                                    onDownloadEpisode = { ep ->
                                                        episodeToDownload = ep
                                                        showDownloadSheet = true
                                                    },
                                                    onToggleWatched = { ep -> viewModel.toggleEpisodeWatched(detail, ep) },
                                                    onNavigateToMedia = onNavigateToMedia?.let { nav -> { item -> safeNavigate { nav(item) } } },
                                                    onAddToPlaylistEpisode = { selectedEpisodeForPlaylist = it },
                                                    onAddToPlaylistMedia = { selectedRelatedMediaForPlaylist = it },
                                                    isTvConnected = isTvConnected,
                                                    connectedTvName = connectedTv?.name,
                                                    onPlayOnTvEpisode = { ep ->
                                                        openPlayOnTv(
                                                            detail,
                                                            ep,
                                                            episodePlaybackMap[ep.seasonNumber to ep.episodeNumber],
                                                            true
                                                        )
                                                    },
                                                    onOpenTrailer = { showTrailerDialog = true },
                                                    onTabSelected = { selectedTabIndex = it },
                                                    isTabRowVisible = !isTabPinned
                                                )
                                            }
                                        }

                                        // 3. Virtualized Episodes list
                                        if (isTv && safeTabIndex == 0) {
                                            item(key = "episodes_header") {
                                                Box(modifier = Modifier.background(screenBg)) {
                                                    EpisodesTabContent(
                                                        selectedSeason = selectedSeason,
                                                        episodeCount = totalEpisodes,
                                                        isAmoled = isAmoled,
                                                        onSelectSeason = { showSeasonSheet = true },
                                                        chunkCount = chunkCount,
                                                        selectedChunkIndex = safeChunkIndex,
                                                        chunkSize = chunkSize,
                                                        onSelectChunk = { selectedChunkIndex = it },
                                                        batchDownloadState = batchDownloadState,
                                                        onOpenBatchDownload = if (totalEpisodes > 0) {
                                                            { showBatchDownloadSheet = true }
                                                        } else null
                                                    )
                                                }
                                            }

                                            if (displayedEpisodes.isEmpty()) {
                                                item(key = "episodes_empty") {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(screenBg)
                                                            .padding(vertical = 32.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "No episodes available for this season",
                                                            style = AppTypography.bodyMedium,
                                                            color = TextTertiary
                                                        )
                                                    }
                                                }
                                            } else {
                                                itemsIndexed(
                                                    items = displayedEpisodes,
                                                    key = { index, ep -> "${ep.id}#${safeChunkIndex * chunkSize + index}" },
                                                    contentType = { _, _ -> "episode_row" }
                                                ) { index, episode ->
                                                    val playback = episodePlaybackMap[episode.seasonNumber to episode.episodeNumber]
                                                    val progress = if (playback != null && playback.durationMs > 0) {
                                                        (playback.currentPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                                                    } else 0f
                                                    val isWatched = playback?.isCompleted == true ||
                                                        (playback != null && playback.durationMs > 0 && playback.currentPositionMs >= (playback.durationMs * 0.9f).toLong())
                                                    val isExpanded = expandedEpisodeId == episode.id
                                                    val epDownload = episodeDownloadMap.first[episode.id]
                                                        ?: episodeDownloadMap.second[episode.seasonNumber to episode.episodeNumber]
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(screenBg)
                                                            .padding(horizontal = Dimens.spacing16)
                                                    ) {
                                                        EpisodeRowItem(
                                                            episode = episode,
                                                            detail = detail,
                                                            progress = progress,
                                                            isWatched = isWatched,
                                                            isExpanded = isExpanded,
                                                            downloadItem = epDownload,
                                                            staggerIndex = index,
                                                            isAmoled = isAmoled,
                                                            onRowClick = { expandedEpisodeId = if (isExpanded) null else episode.id },
                                                            onPlayClick = { handlePlayRequest(detail, episode) },
                                                            onDownloadClick = {
                                                                episodeToDownload = episode
                                                                showDownloadSheet = true
                                                            },
                                                            onToggleWatched = { viewModel.toggleEpisodeWatched(detail, episode) },
                                                            onAddToPlaylist = { selectedEpisodeForPlaylist = episode },
                                                            isTvConnected = isTvConnected,
                                                            connectedTvName = connectedTv?.name,
                                                            onPlayOnTvEpisode = {
                                                                openPlayOnTv(detail, episode, playback, true)
                                                            },
                                                            onShowMessage = { snackbarController.show(it) }
                                                        )
                                                        if (index < displayedEpisodes.lastIndex) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(Dimens.HairlineWidth)
                                                                    .background(Outline)
                                                            )
                                                        }
                                                    }
                                                }

                                                if (isChunked) {
                                                    item(key = "episodes_chunk_pagination") {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .background(screenBg)
                                                                .padding(horizontal = Dimens.spacing16)
                                                        ) {
                                                            EpisodesPaginationButtons(
                                                                safeChunkIndex = safeChunkIndex,
                                                                chunkCount = chunkCount,
                                                                chunkSize = chunkSize,
                                                                totalEpisodes = totalEpisodes,
                                                                hazeState = detailsHazeState,
                                                                onSelectChunk = { selectedChunkIndex = it },
                                                                onScrolled = {
                                                                    coroutineScope.launch {
                                                                        lazyListState.animateScrollToItem(2)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        item(key = "bottom_spacer") {
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .navigationBarsPadding()
                                                    .height(72.dp)
                                                    .background(screenBg)
                                            )
                                        }
                                    }
                                }

                                // Pinned Underline Tab Bar directly below scrolled top bar
                                if (isTabPinned) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = topBarHeight)
                                            .fillMaxWidth()
                                            .background(screenBg.copy(alpha = 0.96f))
                                            .zIndex(14f)
                                    ) {
                                        EuthopiarHeaderBackdrop(
                                            glassFraction = { 1f },
                                            hazeState = detailsHazeState,
                                            liquidBackdropController = detailsBackdropController
                                        )
                                        DetailsUnderlineTabBar(
                                            tabs = tabTitles,
                                            selectedTabIndex = safeTabIndex,
                                            onTabSelected = { selectedTabIndex = it },
                                            isAmoled = isAmoled
                                        )
                                    }
                                }

                                // Compact Sticky Header Bar on scroll
                                val showCompactTopBar = isCompactTopBarVisible || isTabPinned
                                val compactBarFraction by remember(topBarProgress, isTabPinned) {
                                    derivedStateOf { if (isTabPinned) 1f else topBarProgress }
                                }
                                EuthopiarStickyHeaderBar(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .zIndex(15f),
                                    visible = showCompactTopBar,
                                    glassFraction = { compactBarFraction },
                                    hazeState = detailsHazeState,
                                    liquidBackdropController = detailsBackdropController,
                                    showArtworkScrim = false,
                                    horizontalBasePadding = Dimens.spacing16,
                                    includeRailClearance = false
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Spacer(modifier = Modifier.width(Dimens.minTouchTarget))
                                        Spacer(modifier = Modifier.width(Dimens.spacing8))

                                        if (!detail.logoUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(detail.logoUrl)
                                                    .crossfade(200)
                                                    .transformations(TrimTransparentTransformation())
                                                    .build(),
                                                contentDescription = detail.title,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .height(26.dp)
                                                    .widthIn(max = 180.dp),
                                                contentScale = ContentScale.Fit,
                                                alignment = Alignment.CenterStart
                                            )
                                        } else {
                                            Text(
                                                text = sanitizeTitle(detail.title).uppercase(Locale.US),
                                                style = TextStyle(
                                                    fontFamily = DisplayFontFamily,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.01).em,
                                                    color = TextPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }

                                        Spacer(modifier = Modifier.weight(1f))
                                        Spacer(modifier = Modifier.width(if (depth >= 3 && onCloseToRoot != null) 88.dp else Dimens.minTouchTarget))
                                    }
                                }

                                // Persistent Clean Back Button (Top-Left)
                                val dockedTopOffsetDp = ((barContentHeight - Dimens.minTouchTarget).value * 0.5f).coerceAtLeast(0f)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .statusBarsPadding()
                                        .graphicsLayer {
                                            translationY = with(density) { (dockedTopOffsetDp + 4f * (1f - topBarProgress)).dp.toPx() }
                                        }
                                        .adaptiveHorizontalSafePadding(baseStart = 8.dp, includeRailClearance = false)
                                        .zIndex(25f)
                                ) {
                                    CleanTopIconButton(
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        isOverArtwork = !isScrolled,
                                        onClick = { safeNavigate(onBack) }
                                    )
                                }

                                // Persistent Overflow Menu (+ optional Close to Root) Top-Right
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .statusBarsPadding()
                                        .graphicsLayer {
                                            translationY = with(density) { (dockedTopOffsetDp + 4f * (1f - topBarProgress)).dp.toPx() }
                                        }
                                        .adaptiveHorizontalSafePadding(baseEnd = 8.dp, includeRailClearance = false)
                                        .zIndex(25f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (depth >= 3 && onCloseToRoot != null) {
                                        CleanTopIconButton(
                                            icon = Icons.Filled.Close,
                                            contentDescription = "Close to tab root",
                                            isOverArtwork = !isScrolled,
                                            onClick = { safeNavigate { onCloseToRoot() } }
                                        )
                                    }
                                    CleanTopIconButton(
                                        icon = Icons.Outlined.MoreVert,
                                        contentDescription = "More actions",
                                        isOverArtwork = !isScrolled,
                                        modifier = Modifier.onGloballyPositioned { moreButtonBounds = it.boundsInRoot() },
                                        onClick = { showMoreMenu = true }
                                    )
                                }
                            }
                        }

                        // Overflow popup menu for secondary actions (Playlist, Cast/TV, Trailer, Reminder, Batch Download, Watchlist)
                        val densityMore = LocalDensity.current
                        AnchoredInWindowGlassPopup(
                            overlayKey = "details_more_${detail.id}",
                            visible = showMoreMenu,
                            triggerBoundsInRoot = moreButtonBounds,
                            alignment = Alignment.TopEnd,
                            verticalOffsetPx = with(densityMore) { 44.dp.roundToPx() },
                            onDismissRequest = { showMoreMenu = false }
                        ) { inWindowHaze ->
                            Column(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .widthIn(min = 210.dp, max = 270.dp)
                                    .euthopiarGlassCard(
                                        shape = RoundedCornerShape(14.dp),
                                        hazeState = inWindowHaze,
                                        isAmoled = isAmoled,
                                        useSpecularBrush = true
                                    )
                                    .padding(vertical = Dimens.spacing4)
                            ) {
                                DetailsPopupMenuRow(
                                    icon = if (isWatchlist) LucideIcons.Check else LucideIcons.Bookmark,
                                    label = when {
                                        !isWatchlist -> "Add to Watchlist"
                                        watchlistStatus == "WATCHING" -> "Watchlist: Watching"
                                        watchlistStatus == "COMPLETED" -> "Watchlist: Completed"
                                        else -> "Watchlist: To Watch"
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        showWatchlistSheet = true
                                    }
                                )
                                DetailsPopupMenuRow(
                                    icon = ByngeIcons.PlaylistAdd,
                                    label = if (isInPlaylist) "Manage Playlists" else "Add to Playlist",
                                    onClick = {
                                        showMoreMenu = false
                                        showAddToPlaylistSheet = true
                                    }
                                )
                                if (showRemindInMenu) {
                                    DetailsPopupMenuRow(
                                        icon = if (isReminded) Icons.Outlined.Check else LucideIcons.Clock,
                                        label = if (isReminded) "Remove Reminder" else "Remind Me",
                                        onClick = {
                                            showMoreMenu = false
                                            toggleReminderAction()
                                        }
                                    )
                                }
                                if (!detail.trailerUrl.isNullOrBlank()) {
                                    DetailsPopupMenuRow(
                                        icon = ByngeIcons.Movie,
                                        label = "Watch Trailer",
                                        onClick = {
                                            showMoreMenu = false
                                            showTrailerDialog = true
                                        }
                                    )
                                }
                                DetailsPopupMenuRow(
                                    icon = if (isTvConnected) ByngeIcons.CastConnected else ByngeIcons.Tv,
                                    label = if (isTvConnected) "Play on ${connectedTv?.name ?: "TV"}" else "Play on TV",
                                    onClick = {
                                        showMoreMenu = false
                                        openPlayOnTv(detail, targetEpisodeForPlay, resumePlaybackForPlay, !isTv)
                                    }
                                )
                                if (isTv && detail.episodes.isNotEmpty()) {
                                    DetailsPopupMenuRow(
                                        icon = ByngeIcons.Download,
                                        label = "Download Episodes",
                                        onClick = {
                                            showMoreMenu = false
                                            showBatchDownloadSheet = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val successDetail = (uiState as? MediaDetailsUiState.Success)?.detail

            if (showNoPluginsDialog) {
                NoStreamingEngineDialog(
                    onDismiss = { showNoPluginsDialog = false },
                    onNavigateToPlugins = {
                        showNoPluginsDialog = false
                        onNavigateToPluginManager?.invoke()
                    },
                    hazeState = detailsHazeState
                )
            }

            // Season Selector Sheet
            if (showSeasonSheet && successDetail != null) {
                val detail = successDetail
                val availableSeasons = remember(detail.episodes) {
                    detail.episodes.map { it.seasonNumber }.distinct().sorted()
                }
                SeasonSheet(
                    seriesTitle = detail.title,
                    availableSeasons = availableSeasons,
                    selectedSeason = selectedSeason.takeIf { it in availableSeasons } ?: availableSeasons.firstOrNull() ?: 1,
                    episodes = detail.episodes,
                    onSelectSeason = { seasonNum -> viewModel.selectSeason(seasonNum) },
                    onDismiss = { showSeasonSheet = false },
                    hazeState = detailsHazeState
                )
            }

            // Download Quality Bottom Sheet
            if (showDownloadSheet && successDetail != null) {
                val detail = successDetail
                DownloadQualitySheet(
                    detail = detail,
                    episode = episodeToDownload,
                    provider = provider,
                    onDismiss = {
                        showDownloadSheet = false
                        episodeToDownload = null
                    },
                    onDownloadStarted = { msg -> snackbarController.show(msg) }
                )
            }

            // Series Multi-Episode Batch Download Sheet
            if (showBatchDownloadSheet && successDetail != null) {
                val detail = successDetail
                MultiEpisodeDownloadSheet(
                    detail = detail,
                    initialSeason = selectedSeason,
                    episodePlaybackMap = episodePlaybackMap,
                    downloads = downloads,
                    batchState = batchDownloadState,
                    onStartBatchDownload = { selectedEpisodes, preferredQuality, preferSameProvider ->
                        viewModel.startBatchEpisodeDownload(
                            detail = detail,
                            episodes = selectedEpisodes,
                            preferredQuality = preferredQuality,
                            preferSameProvider = preferSameProvider
                        )
                    },
                    onCancelBatchDownload = { viewModel.cancelBatchEpisodeDownload() },
                    onDismiss = { showBatchDownloadSheet = false },
                    hazeState = detailsHazeState
                )
            }

            // Watchlist Category Bottom Sheet
            if (showWatchlistSheet && successDetail != null) {
                val detail = successDetail
                val isTv = detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME
                val currentEp = if (isTv) {
                    detail.episodes.firstOrNull { it.seasonNumber == selectedSeason } ?: detail.episodes.firstOrNull()
                } else null

                MediaDetailsActionSheet(
                    mediaId = detail.id,
                    title = detail.title,
                    posterUrl = detail.posterUrl ?: detail.backdropUrl,
                    backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                    isTvSeries = isTv,
                    year = detail.year,
                    provider = provider,
                    seasonNumber = currentEp?.seasonNumber,
                    episodeNumber = currentEp?.episodeNumber,
                    episodeTitle = currentEp?.title,
                    episodeData = currentEp?.data,
                    initialScreen = SheetScreen.WATCHLIST_CATEGORY,
                    watchlistStatus = watchlistStatus,
                    hazeState = detailsHazeState,
                    onSelectWatchlistCategory = { statusKey, label ->
                        val isMove = !watchlistStatus.isNullOrBlank() && watchlistStatus != statusKey
                        val toastMsg = if (isMove) "Moved to $label" else "Added to $label"
                        viewModel.setWatchlistCategory(statusKey) { err -> snackbarController.show(err) }
                        snackbarController.show(toastMsg)
                    },
                    onRemoveFromWatchlist = {
                        val previousStatus = watchlistStatus ?: "TO_BE_WATCHED"
                        viewModel.setWatchlistCategory("REMOVE") { err -> snackbarController.show(err) }
                        snackbarController.show(
                            message = "Removed from watchlist",
                            actionLabel = "Undo",
                            durationMillis = 4000L
                        ) {
                            viewModel.setWatchlistCategory(previousStatus) { err -> snackbarController.show(err) }
                        }
                    },
                    onPlaylistAction = { msg -> snackbarController.show(msg) },
                    onDismiss = { showWatchlistSheet = false }
                )
            }

            // TV Companion Sheet
            if (showTvCompanionSheet) {
                com.bynge.ui.tv.TvCompanionSheet(
                    pendingHandoff = pendingTvHandoff,
                    availableEpisodes = successDetail?.episodes.orEmpty(),
                    episodePlaybackMap = episodePlaybackMap,
                    onHandoffSent = { pendingTvHandoff = null },
                    onDismiss = { showTvCompanionSheet = false }
                )
            }

            // Playlist Bottom Sheets
            if (showAddToPlaylistSheet && successDetail != null) {
                val detail = successDetail
                val isTv = detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME
                val currentEp = if (isTv) {
                    detail.episodes.firstOrNull { it.seasonNumber == selectedSeason } ?: detail.episodes.firstOrNull()
                } else null

                AddToPlaylistSheet(
                    mediaId = detail.id,
                    title = detail.title,
                    posterUrl = detail.posterUrl ?: detail.backdropUrl,
                    backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                    isTvSeries = isTv,
                    year = detail.year,
                    provider = provider,
                    seasonNumber = currentEp?.seasonNumber,
                    episodeNumber = currentEp?.episodeNumber,
                    episodeTitle = currentEp?.title,
                    episodeData = currentEp?.data,
                    hazeState = detailsHazeState,
                    onDismiss = { showAddToPlaylistSheet = false },
                    onPlaylistAction = { msg -> snackbarController.show(msg) }
                )
            }

            if (selectedEpisodeForPlaylist != null && successDetail != null) {
                val ep = selectedEpisodeForPlaylist!!
                val detail = successDetail
                AddToPlaylistSheet(
                    mediaId = detail.id,
                    title = detail.title,
                    posterUrl = detail.posterUrl ?: detail.backdropUrl,
                    backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                    isTvSeries = true,
                    year = detail.year,
                    provider = provider,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    episodeTitle = ep.title,
                    episodeData = ep.data,
                    hazeState = detailsHazeState,
                    onDismiss = { selectedEpisodeForPlaylist = null },
                    onPlaylistAction = { msg -> snackbarController.show(msg) }
                )
            }

            if (selectedRelatedMediaForPlaylist != null) {
                val related = selectedRelatedMediaForPlaylist!!
                AddToPlaylistSheet(
                    mediaId = related.id,
                    title = related.title,
                    posterUrl = related.posterUrl ?: related.backdropUrl,
                    backdropUrl = related.backdropUrl ?: related.posterUrl,
                    isTvSeries = related.type == MediaType.TV_SERIES,
                    year = related.year,
                    provider = related.provider,
                    hazeState = detailsHazeState,
                    onDismiss = { selectedRelatedMediaForPlaylist = null },
                    onPlaylistAction = { msg -> snackbarController.show(msg) }
                )
            }

            // Full Trailer Interactive In-Window Overlay
            AnimatedVisibility(
                visible = showTrailerDialog && successDetail != null,
                enter = if (rootReduceMotion) {
                    fadeIn(snap())
                } else {
                    fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                        scaleIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialScale = 0.96f)
                },
                exit = if (rootReduceMotion) {
                    fadeOut(snap())
                } else {
                    fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) +
                        scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.96f)
                },
                modifier = Modifier.zIndex(100f)
            ) {
                val trailerDetail = successDetail
                val tUrl = trailerDetail?.trailerUrl
                if (trailerDetail != null && !tUrl.isNullOrBlank()) {
                    val configuration = LocalConfiguration.current
                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val activity = remember(context) { context.findActivity() }

                    var isForcedLandscape by remember { mutableStateOf(false) }
                    var isChromeVisible by remember { mutableStateOf(true) }
                    var dragOffsetY by remember { mutableFloatStateOf(0f) }
                    val overlayScope = rememberCoroutineScope()

                    fun closeTrailerOverlay() {
                        if (isForcedLandscape) {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            isForcedLandscape = false
                        }
                        showTrailerDialog = false
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            if (isForcedLandscape) {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }
                    }

                    BackHandler { closeTrailerOverlay() }

                    val dragProgress = (dragOffsetY / 600f).coerceIn(0f, 1f)
                    val cardScale = 1f - (dragProgress * 0.06f)
                    val uiBlurEnabled = LocalUiBlurEnabled.current
                    val isLiquidTrailer = LocalGlassStyle.current == GlassStyle.LIQUID
                    val canBlurTrailer = uiBlurEnabled &&
                        !context.isLowEndHardware() &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    val trailerBackdropColor = if (isAmoled) Color.Black else EuthopiarColors.Background

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (canBlurTrailer) {
                                    Modifier.hazeEffect(state = detailsHazeState) {
                                        backgroundColor = trailerBackdropColor
                                        blurRadius = if (isLiquidTrailer) {
                                            EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                                        } else {
                                            EuthopiarGlassTokens.AppleFrostBlurRadius
                                        }
                                        tints = if (isLiquidTrailer) {
                                            EuthopiarLiquidGlassTokens.crystalHazeTints(
                                                isAmoled = isAmoled,
                                                variant = LiquidGlassVariant.DARK_CRYSTAL
                                            )
                                        } else {
                                            EuthopiarGlassTokens.appleDarkTints(
                                                material = EuthopiarGlassTokens.AppleHazeMaterial.THICK,
                                                isAmoled = isAmoled,
                                                customFill = trailerBackdropColor.copy(alpha = 0.84f * (1f - dragProgress * 0.4f))
                                            )
                                        }
                                        noiseFactor = if (isLiquidTrailer) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                                        fallbackTint = HazeTint(EuthopiarGlassTokens.fallbackFill(isAmoled))
                                    }
                                } else {
                                    Modifier.background(
                                        trailerBackdropColor.copy(alpha = 0.94f * (1f - dragProgress * 0.4f))
                                    )
                                }
                            )
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { delta ->
                                    val next = dragOffsetY + if (dragOffsetY + delta < 0f) delta * 0.18f else delta
                                    dragOffsetY = next.coerceAtLeast(-24f)
                                },
                                onDragStopped = { velocity ->
                                    val projected = dragOffsetY + velocity * 0.15f
                                    if (dragOffsetY > 140f || (dragOffsetY > 28f && velocity > 900f) || projected > 240f) {
                                        closeTrailerOverlay()
                                    } else {
                                        overlayScope.launch {
                                            Animatable(dragOffsetY).animateTo(
                                                targetValue = 0f,
                                                initialVelocity = velocity,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            ) {
                                                dragOffsetY = value
                                            }
                                        }
                                    }
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { closeTrailerOverlay() }
                            )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = if (isLandscape) {
                                    Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationY = dragOffsetY
                                            scaleX = cardScale
                                            scaleY = cardScale
                                        }
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .aspectRatio(16f / 9f)
                                        .graphicsLayer {
                                            translationY = dragOffsetY
                                            scaleX = cardScale
                                            scaleY = cardScale
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { }
                                )
                            ) {
                                TrailerPlayerSurface(
                                    trailerUrl = tUrl,
                                    startMuted = false,
                                    autoPlay = true,
                                    posterUrl = trailerDetail.backdropUrl ?: trailerDetail.posterUrl,
                                    showBuiltInTopChrome = false,
                                    isFullscreen = isLandscape || isForcedLandscape,
                                    onToggleFullscreen = {
                                        val target = if (isLandscape || isForcedLandscape) {
                                            isForcedLandscape = false
                                            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                        } else {
                                            isForcedLandscape = true
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                        activity?.requestedOrientation = target
                                    },
                                    onControlsVisibilityChanged = { visible -> isChromeVisible = visible },
                                    onPlaybackFailure = {
                                        snackbarController.show("Unable to play trailer right now")
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isChromeVisible,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(220)),
                            modifier = Modifier.align(Alignment.TopCenter)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!trailerDetail.logoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(trailerDetail.logoUrl)
                                            .crossfade(200)
                                            .transformations(TrimTransparentTransformation())
                                            .build(),
                                        contentDescription = trailerDetail.title,
                                        modifier = Modifier
                                            .heightIn(max = 32.dp)
                                            .widthIn(max = 180.dp),
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.CenterStart
                                    )
                                } else {
                                    Text(
                                        text = sanitizeTitle(trailerDetail.title).uppercase(Locale.US),
                                        style = TextStyle(
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.01).em,
                                            color = TextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CleanTopIconButton(
                                        icon = ByngeIcons.OpenInNew,
                                        contentDescription = "Open trailer externally",
                                        isOverArtwork = true,
                                        onClick = {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(tUrl)))
                                            } catch (_: Exception) {}
                                        }
                                    )
                                    CleanTopIconButton(
                                        icon = Icons.Filled.Close,
                                        contentDescription = "Close trailer",
                                        isOverArtwork = true,
                                        onClick = { closeTrailerOverlay() }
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

@Composable
private fun DetailsPopupMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .pressable(scaleDown = 0.98f, role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.spacing16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = AppTypography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean minimal circular back / overflow button matching the EIGHT details mockup.
 */
@Composable
private fun CleanTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOverArtwork: Boolean = true
) {
    Box(
        modifier = modifier
            .size(Dimens.minTouchTarget)
            .pressable(
                role = Role.Button,
                onClickLabel = contentDescription,
                scaleDown = 0.92f,
                onClick = onClick
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isOverArtwork) Color.Black.copy(alpha = 0.34f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TextPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * Small frosted glass mute/unmute button for the ambient backdrop trailer.
 * Kept public with exact signature for unit tests.
 */
@Composable
fun FrostedMuteButton(
    isMuted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    Box(
        modifier = modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                role = Role.Button,
                onClickLabel = if (isMuted) "Unmute trailer" else "Mute trailer",
                debounceIntervalMs = 0L,
                onClick = onToggle
            )
            .tvFocusable(shape = ShapeFull),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = 18.dp,
                    hazeState = hazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                    isAmoled = isAmoled
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun Modifier.mediaDetailsGlassSurface(
    shape: Shape = ShapeM,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    alphaFill: Float = 0.07f
): Modifier {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val canBlur = uiBlurEnabled &&
        !context.isLowEndHardware() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        isOverArtwork &&
        hazeState != null

    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(EuthopiarGlassTokens.fallbackFill(isAmoled))
                }
            } else {
                Modifier.background(
                    when {
                        isOverArtwork && isAmoled -> EuthopiarColors.GlassFallbackAmoled
                        isOverArtwork -> SurfaceLow.copy(alpha = 0.72f)
                        isAmoled -> AmoledSurfaceLow
                        else -> SurfaceLow
                    },
                    shape
                )
            }
        )
        .then(
            if (isLiquidGlass && canBlur) {
                Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = if (isOverArtwork) 0.85.dp else EuthopiarGlassTokens.HairlineWidth,
                    borderColorOverride = if (isOverArtwork) null else EuthopiarGlassTokens.HairlineBorder,
                    showBodySheen = canBlur,
                    showInnerTopGlow = canBlur && isOverArtwork
                )
            }
        )
}

@Composable
fun MediaDetailsGlassChip(
    text: String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    Box(
        modifier = modifier
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = MonoTechFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.04.em,
                color = TextSecondary
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MediaDetailsGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    radius: Dp = 20.dp,
    iconSize: Dp = 20.dp,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = contentDescription ?: "Action",
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = isOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion,
        size = size,
        cornerRadius = radius
    ) { pressProgress ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier
                .size(iconSize)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = if (contentDescription == "Back") (-2).dp else 0.dp,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}

/**
 * Edge-to-edge full-bleed backdrop melting seamlessly into Obsidian `#07080C`.
 */
@Composable
private fun DetailsBackdropHero(
    backdropUrl: String?,
    title: String,
    height: Dp,
    screenBg: Color,
    trailerUrl: String? = null,
    canPlayTrailer: Boolean = false,
    isMuted: Boolean = true,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onHeroClick: (() -> Unit)? = null,
    showMuteButton: Boolean = false,
    onToggleMute: () -> Unit = {},
    hasFailed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val heroArtworkHazeState = remember { HazeState() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(screenBg)
            .then(
                if (onHeroClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onHeroClick() }
                } else Modifier
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = heroArtworkHazeState)
        ) {
            AppAsyncImage(
                model = backdropUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                titleForFallback = title,
                modifier = Modifier.fillMaxSize()
            )

            if (!trailerUrl.isNullOrBlank() && !hasFailed) {
                AmbientBackdropPlayer(
                    trailerUrl = trailerUrl,
                    canPlay = canPlayTrailer,
                    isMuted = isMuted,
                    onPlaybackActive = onPlaybackActive,
                    onPlaybackError = onPlaybackError,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Smooth multi-stop melt into Obsidian canvas + subtle top edge contrast for back arrow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.44f),
                            0.20f to Color.Transparent,
                            0.46f to screenBg.copy(alpha = 0.18f),
                            0.70f to screenBg.copy(alpha = 0.72f),
                            0.88f to screenBg.copy(alpha = 0.94f),
                            1.00f to screenBg
                        )
                    )
            )
        }

        val muteReduceMotion = LocalReduceMotion.current
        AnimatedVisibility(
            visible = showMuteButton,
            enter = if (muteReduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)),
            exit = if (muteReduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 56.dp, top = Dimens.spacing8)
        ) {
            FrostedMuteButton(
                isMuted = isMuted,
                onToggle = onToggleMute,
                hazeState = heroArtworkHazeState
            )
        }
    }
}

@Composable
private fun MediaDetailsLoadingView(
    title: String?,
    posterUrl: String?,
    logoUrl: String?,
    screenBg: Color,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val cleanTitle = remember(title) { title?.let { sanitizeTitle(it) }.orEmpty() }
    val isAmoled = LocalAmoledMode.current
    val accentColor = if (isAmoled) AccentPrimaryAmoled else AccentPrimary

    val breatheAlpha: Float
    val breatheScale: Float
    if (reduceMotion) {
        breatheAlpha = 1f
        breatheScale = 1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "LoadingBreathe")
        breatheAlpha = infiniteTransition.animateFloat(
            initialValue = 0.80f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            ),
            label = "BreatheAlpha"
        ).value
        breatheScale = infiniteTransition.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.015f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            ),
            label = "BreatheScale"
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg),
        contentAlignment = Alignment.Center
    ) {
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .crossfade(250)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.14f },
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                screenBg.copy(alpha = 0.78f),
                                screenBg.copy(alpha = 0.94f),
                                screenBg
                            )
                        )
                    )
            )
        }

        var isLogoFailed by remember(logoUrl) { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing32)
                .graphicsLayer {
                    scaleX = breatheScale
                    scaleY = breatheScale
                    alpha = breatheAlpha
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
        ) {
            if (!logoUrl.isNullOrBlank() && !isLogoFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(logoUrl)
                        .crossfade(260)
                        .transformations(TrimTransparentTransformation())
                        .build(),
                    contentDescription = cleanTitle,
                    onError = { isLogoFailed = true },
                    modifier = Modifier
                        .heightIn(min = 40.dp, max = 72.dp)
                        .widthIn(max = 260.dp),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center
                )
            } else if (cleanTitle.isNotBlank()) {
                Text(
                    text = cleanTitle.uppercase(Locale.US),
                    style = TextStyle(
                        fontFamily = DisplayFontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.02).em,
                        color = TextPrimary
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.14f)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = Dimens.spacing4)
                .adaptiveHorizontalSafePadding(baseStart = 8.dp, includeRailClearance = false)
                .zIndex(10f)
        ) {
            CleanTopIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                isOverArtwork = true,
                onClick = onBack
            )
        }
    }
}

/**
 * Bold uppercase Poppins display title, or ClearLogo PNG when available.
 */
@Composable
private fun DetailsTitleHeader(
    title: String,
    logoUrl: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cleanTitle = remember(title) { sanitizeTitle(title) }
    var isLogoFailed by remember(logoUrl) { mutableStateOf(false) }
    var isLogoLoaded by remember(logoUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        if (logoUrl.isNullOrBlank() || isLogoFailed || !isLogoLoaded) {
            Text(
                text = cleanTitle.uppercase(Locale.US),
                style = TextStyle(
                    fontFamily = DisplayFontFamily,
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                    color = TextPrimary
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
        }
        if (!logoUrl.isNullOrBlank() && !isLogoFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(logoUrl)
                    .crossfade(220)
                    .transformations(TrimTransparentTransformation())
                    .build(),
                contentDescription = cleanTitle,
                onSuccess = { isLogoLoaded = true },
                onError = { isLogoFailed = true },
                modifier = Modifier
                    .heightIn(min = 38.dp, max = 64.dp)
                    .widthIn(max = 260.dp),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart
            )
        }
    }
}

/**
 * Micro-meta line (`2026 · 3 Seasons · IMDb 8.7`) + compact inline hairline badges
 * (`4K`, `DV`, `IMAX` — ONLY when real metadata/streams/downloads indicate them!).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsMetaBlock(
    detail: MediaDetail,
    realFormats: RealMediaFormats,
    isLiveTv: Boolean,
    isTv: Boolean
) {
    val metaItems = remember(detail, isLiveTv, isTv) {
        buildList {
            if (isLiveTv) {
                add("Live TV")
            } else {
                detail.year?.takeIf { it > 0 }?.let { add("$it") }
                val durationOrSeasons = if (isTv && detail.episodes.isNotEmpty()) {
                    val totalSeasons = detail.episodes.map { it.seasonNumber }.distinct().size
                    if (totalSeasons > 1) "$totalSeasons Seasons" else "1 Season"
                } else {
                    detail.duration
                }
                durationOrSeasons?.takeIf { it.isNotBlank() }?.let { add(it) }
                detail.rating?.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { imdbVal ->
                    add("IMDb ${String.format(Locale.US, "%.1f", imdbVal)}")
                }
            }
        }
    }

    val badges = remember(detail.contentRating, realFormats) {
        buildList {
            if (realFormats.has4k) add("4K")
            if (realFormats.hasDolbyVision) add("DV")
            if (realFormats.hasImax) add("IMAX")
            detail.contentRating?.takeIf {
                it.isNotBlank() && !it.equals("NR", ignoreCase = true)
            }?.let { add(it.uppercase(Locale.US)) }
        }
    }

    if (metaItems.isEmpty() && badges.isEmpty()) return

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        metaItems.forEachIndexed { index, text ->
            if (index > 0) {
                Text(
                    text = "·",
                    style = AppTypography.bodySmall.copy(fontSize = 12.sp),
                    color = TextTertiary
                )
            }
            Text(
                text = text,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        badges.forEachIndexed { index, badge ->
            if (index == 0 && metaItems.isNotEmpty()) {
                Text(
                    text = "·",
                    style = AppTypography.bodySmall.copy(fontSize = 12.sp),
                    color = TextTertiary
                )
            }
            HairlineMetaBadge(text = badge)
        }
    }
}

@Composable
private fun HairlineMetaBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = MonoTechFontFamily,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.04.em,
                color = TextSecondary
            ).tabularNumbers(),
            maxLines = 1
        )
    }
}

/**
 * Clean 2–3 line expandable synopsis (`TextSecondary`).
 */
@Composable
private fun ExpandableOverview(overview: String?) {
    if (overview.isNullOrBlank()) return
    val reduceMotion = LocalReduceMotion.current
    var expanded by remember(overview) { mutableStateOf(false) }
    var canExpand by remember(overview) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = overview,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                color = TextSecondary
            ),
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) {
                    canExpand = result.hasVisualOverflow || result.lineCount > 3
                }
            },
            modifier = Modifier.animateContentSize(
                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringAccordionSize
            )
        )
        if (canExpand) {
            Text(
                text = if (expanded) "Less" else "More",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                ),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .defaultMinSize(minHeight = 28.dp)
                    .pressable(role = Role.Button) { expanded = !expanded }
            )
        }
    }
}

/**
 * Action Row matching the approved EIGHT mobile details mockup 1:1:
 * `[▶ Play S1:E4]` solid `#F4F6FA` button + optional `[IMAX Edition]` outlined pill
 * (ONLY when a real IMAX/Open Matte stream exists) + compact `[+]` `[↓]` `[↗]` hairline icon buttons.
 */
@Composable
private fun DetailsActionRow(
    detail: MediaDetail,
    targetEpisode: EpisodeItem?,
    latestPlayback: PlaybackHistoryEntity?,
    isTv: Boolean,
    isLiveTv: Boolean,
    isUnreleased: Boolean,
    isReminded: Boolean,
    isInWatchlist: Boolean,
    hasRealImax: Boolean,
    downloads: List<DownloadItem>,
    hasStreamEngine: Boolean,
    isAmoled: Boolean,
    onPlay: () -> Unit,
    onPlayImax: () -> Unit,
    onToggleReminder: () -> Unit,
    onWatchlist: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accentBg = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val accentInk = if (isAmoled) AccentInkAmoled else AccentInk
    val iconSurface = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val playFocusRequester = remember { FocusRequester() }
    val windowDimensions = rememberWindowDimensions()
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(windowDimensions.isTV, detail.id) {
        if (windowDimensions.isTV) {
            delay(120)
            try { playFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    val actionState = remember(latestPlayback, detail.type) {
        PlaybackTargetHelper.resolveActionState(latestPlayback, detail.type)
    }

    val primaryLabel = remember(isUnreleased, isReminded, isLiveTv, isTv, targetEpisode, actionState) {
        when {
            isUnreleased -> if (isReminded) "Reminded" else "Remind Me"
            isLiveTv -> "Watch Live"
            isTv && targetEpisode != null -> "Play S${targetEpisode.seasonNumber}:E${targetEpisode.episodeNumber}"
            actionState is PlaybackActionState.Resume -> "Resume"
            actionState is PlaybackActionState.Completed -> "Watch Again"
            else -> "Play"
        }
    }

    val primaryIcon = when {
        isUnreleased -> if (isReminded) LucideIcons.Check else LucideIcons.Clock
        else -> Icons.Filled.PlayArrow
    }

    // Download state calculation
    val mediaDownload = remember(downloads, detail.id, detail.title) {
        downloads.firstOrNull {
            (it.mediaId == detail.id || it.title.equals(detail.title, ignoreCase = true)) && it.episodeId == null
        }
    }
    val seriesDownloads = remember(downloads, detail.id, detail.title, detail.episodes) {
        if (!isTv) emptyList()
        else downloads.filter { item ->
            item.mediaId == detail.id ||
                item.title.contains(detail.title, ignoreCase = true) ||
                detail.episodes.any { ep -> ep.id == item.episodeId }
        }
    }
    val activeDownloadingEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
    }
    val activePausedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.PAUSED }
    }
    val activeFailedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.FAILED }
    }
    val targetEpDownload = remember(seriesDownloads, targetEpisode) {
        if (targetEpisode == null) null
        else seriesDownloads.firstOrNull {
            it.episodeId == targetEpisode.id ||
                (it.seasonNumber == targetEpisode.seasonNumber && it.episodeNumber == targetEpisode.episodeNumber)
        }
    }

    val (resolvedDownloadState, resolvedProgressFraction) = remember(
        isTv, mediaDownload, seriesDownloads, activeDownloadingEp, activePausedEp, activeFailedEp, targetEpDownload
    ) {
        if (isTv) {
            when {
                activeDownloadingEp != null -> DownloadState.DOWNLOADING to (activeDownloadingEp.progressPercentage / 100f).coerceIn(0f, 1f)
                activePausedEp != null -> DownloadState.PAUSED to (activePausedEp.progressPercentage / 100f).coerceIn(0f, 1f)
                targetEpDownload != null -> targetEpDownload.state to (targetEpDownload.progressPercentage / 100f).coerceIn(0f, 1f)
                activeFailedEp != null -> DownloadState.FAILED to 0f
                seriesDownloads.isNotEmpty() && seriesDownloads.all { it.state == DownloadState.COMPLETED } -> DownloadState.COMPLETED to 1f
                else -> null to 0f
            }
        } else {
            if (mediaDownload != null) mediaDownload.state to (mediaDownload.progressPercentage / 100f).coerceIn(0f, 1f)
            else null to 0f
        }
    }

    val isDownloading = resolvedDownloadState == DownloadState.DOWNLOADING || resolvedDownloadState == DownloadState.QUEUED
    val isPaused = resolvedDownloadState == DownloadState.PAUSED
    val isDownloaded = resolvedDownloadState == DownloadState.COMPLETED
    val isDownloadFailed = resolvedDownloadState == DownloadState.FAILED

    val handleDownloadClick: () -> Unit = {
        val downloadRepo = DownloadRepository.getInstance(context)
        when {
            isLiveTv -> onShowMessage("Live channels cannot be downloaded offline")
            isUnreleased -> onShowMessage("Downloads available after release")
            isDownloading -> {
                val activeItem = if (isTv) activeDownloadingEp else mediaDownload
                if (activeItem != null) downloadRepo.pauseDownload(activeItem.id)
            }
            isPaused -> {
                val pausedItem = if (isTv) (activePausedEp ?: targetEpDownload) else mediaDownload
                if (pausedItem != null) downloadRepo.resumeDownload(pausedItem.id)
            }
            isDownloadFailed -> {
                val failedItem = if (isTv) (activeFailedEp ?: targetEpDownload) else mediaDownload
                if (failedItem != null) downloadRepo.resumeDownload(failedItem.id) else onDownload()
            }
            isDownloaded -> onShowMessage("Media is already downloaded for offline playback")
            else -> onDownload()
        }
    }

    val animatedDownloadProgress by animateFloatAsState(
        targetValue = resolvedProgressFraction.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "detailsDownloadProgress"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val ctaShape = RoundedCornerShape(10.dp)
        val tightWithImax = hasRealImax && !isUnreleased && maxWidth < 380.dp
        val iconBtnSize = if (tightWithImax) 36.dp else 40.dp
        val rowGap = if (tightWithImax) 6.dp else 8.dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            // Primary SOLID #F4F6FA CTA
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .weight(1f, fill = !hasRealImax || isUnreleased)
                    .focusRequester(playFocusRequester)
                    .clip(ctaShape)
                    .background(if (hasStreamEngine || isUnreleased) accentBg else accentBg.copy(alpha = 0.72f))
                    .pressable(
                        role = Role.Button,
                        onClickLabel = primaryLabel,
                        scaleDown = 0.96f,
                        onClick = if (isUnreleased) onToggleReminder else onPlay
                    )
                    .tvFocusable(shape = ctaShape)
                    .padding(horizontal = if (tightWithImax) 10.dp else if (hasRealImax) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = primaryIcon,
                    contentDescription = null,
                    tint = accentInk,
                    modifier = Modifier.size(if (isUnreleased) 16.dp else 18.dp)
                )
                Spacer(modifier = Modifier.width(if (tightWithImax) 4.dp else 6.dp))
                Text(
                    text = primaryLabel,
                    style = TextStyle(
                        fontFamily = DisplayFontFamily,
                        fontSize = if (tightWithImax) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentInk
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Optional secondary outlined pill: ONLY when a REAL IMAX / Open Matte stream exists!
            if (hasRealImax && !isUnreleased) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(ctaShape)
                        .background(iconSurface.copy(alpha = 0.85f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), ctaShape)
                        .pressable(
                            role = Role.Button,
                            onClickLabel = "Play IMAX Edition",
                            scaleDown = 0.96f,
                            onClick = onPlayImax
                        )
                        .tvFocusable(shape = ctaShape)
                        .padding(horizontal = if (tightWithImax) 10.dp else 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "IMAX Edition",
                        style = TextStyle(
                            fontFamily = DisplayFontFamily,
                            fontSize = if (tightWithImax) 11.5.sp else 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // [+] Watchlist / Status
            CompactActionIconButton(
                icon = if (isInWatchlist) LucideIcons.Check else LucideIcons.Plus,
                contentDescription = if (isInWatchlist) "Manage watchlist status" else "Add to watchlist",
                isActive = isInWatchlist,
                surfaceColor = iconSurface,
                size = iconBtnSize,
                onClick = onWatchlist
            )

            // [↓] Download
            Box(
                modifier = Modifier
                    .size(iconBtnSize)
                    .clip(ctaShape)
                    .background(if (isDownloaded || isDownloading) Color.White.copy(alpha = 0.12f) else iconSurface)
                    .border(
                        width = 0.75.dp,
                        color = if (isDownloaded || isDownloading) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                        shape = ctaShape
                    )
                    .pressable(
                        role = Role.Button,
                        onClickLabel = when {
                            isDownloaded -> "Downloaded"
                            isDownloading -> "Pause download"
                            isPaused -> "Resume download"
                            isDownloadFailed -> "Retry download"
                            else -> "Download"
                        },
                        scaleDown = 0.92f,
                        onClick = handleDownloadClick
                    )
                    .tvFocusable(shape = ctaShape),
                contentAlignment = Alignment.Center
            ) {
                if (isDownloading) {
                    Box(contentAlignment = Alignment.Center) {
                        if (resolvedProgressFraction <= 0.001f) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 1.75.dp,
                                color = accentBg,
                                trackColor = Color.White.copy(alpha = 0.20f),
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            CircularProgressIndicator(
                                progress = { animatedDownloadProgress.coerceAtLeast(0.04f) },
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 1.75.dp,
                                color = accentBg,
                                trackColor = Color.White.copy(alpha = 0.20f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                        Icon(
                            imageVector = LucideIcons.Pause,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(9.dp)
                        )
                    }
                } else if (isPaused) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { animatedDownloadProgress.coerceAtLeast(0.04f) },
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 1.75.dp,
                            color = Color.White.copy(alpha = 0.55f),
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeCap = StrokeCap.Round
                        )
                        Icon(
                            imageVector = LucideIcons.Play,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = when {
                            isDownloaded -> LucideIcons.Check
                            isDownloadFailed -> Icons.Outlined.Refresh
                            else -> LucideIcons.Download
                        },
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // [↗] Share
            CompactActionIconButton(
                icon = LucideIcons.External,
                contentDescription = "Share ${detail.title}",
                isActive = false,
                surfaceColor = iconSurface,
                size = iconBtnSize,
                onClick = onShare
            )
        }
    }

        // Subtle resume progress indicator beneath action row when in progress
        if (!isLiveTv && !isUnreleased && actionState is PlaybackActionState.Resume) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(actionState.progress.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(accentBg)
                    )
                }
                Text(
                    text = "${actionState.minutesLeft}m left",
                    style = AppTypography.timeLabel.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextTertiary
                    )
                )
            }
        }
    }
}

@Composable
private fun CompactActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    surfaceColor: Color,
    size: Dp = 40.dp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(if (isActive) Color.White.copy(alpha = 0.14f) else surfaceColor)
            .border(
                width = 0.75.dp,
                color = if (isActive) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .pressable(
                role = Role.Button,
                onClickLabel = contentDescription,
                scaleDown = 0.92f,
                onClick = onClick
            )
            .tvFocusable(shape = shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Crisp Underline Tab Bar:
 * `Episodes | Trailers | More Like This | Details` (omit `Episodes` for movies).
 * Solid `#F4F6FA` 2.dp active indicator underline; inactive labels `TextSecondary`.
 */
@Composable
private fun DetailsUnderlineTabBar(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    isAmoled: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tabOffsetsPx = remember { mutableStateMapOf<Int, Float>() }
    val tabWidthsPx = remember { mutableStateMapOf<Int, Float>() }
    val activeOffsetPx = tabOffsetsPx[selectedTabIndex] ?: 0f
    val activeWidthPx = tabWidthsPx[selectedTabIndex] ?: 0f
    var hasMeasured by remember { mutableStateOf(false) }

    LaunchedEffect(activeWidthPx) {
        if (activeWidthPx > 0f) hasMeasured = true
    }

    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val indicatorColor = if (isAmoled) AccentPrimaryAmoled else AccentPrimary

    val animatedOffsetPx by animateFloatAsState(
        targetValue = activeOffsetPx,
        animationSpec = if (reduceMotion || !hasMeasured) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "detailsTabOffset"
    )
    val animatedWidthPx by animateFloatAsState(
        targetValue = activeWidthPx,
        animationSpec = if (reduceMotion || !hasMeasured) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "detailsTabWidth"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.spacing16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTabIndex == index
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) TextPrimary else TextSecondary,
                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
                        label = "tabColor_$index"
                    )
                    Box(
                        modifier = Modifier
                            .sizeIn(minHeight = 44.dp)
                            .onGloballyPositioned { coords ->
                                tabOffsetsPx[index] = coords.positionInParent().x
                                tabWidthsPx[index] = coords.size.width.toFloat()
                            }
                            .tvFocusable(shape = ShapeS, focusedScale = 1.02f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.Confirm) } catch (_: Throwable) {}
                                    onTabSelected(index)
                                }
                            )
                            .semantics {
                                this.role = Role.Tab
                                this.selected = isSelected
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(
                                fontFamily = DisplayFontFamily,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor
                            )
                        )
                    }
                }
            }

            val indicatorHeightPx = with(density) { 2.dp.toPx() }
            val startPadPx = with(density) { Dimens.spacing16.toPx() }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            ) {
                if (animatedWidthPx > 0f) {
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(startPadPx + animatedOffsetPx, 0f),
                        size = Size(animatedWidthPx, indicatorHeightPx),
                        cornerRadius = CornerRadius(indicatorHeightPx / 2f, indicatorHeightPx / 2f)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(Outline)
        )
    }
}

@Composable
private fun DetailsTabsContent(
    detail: MediaDetail,
    tabTitles: List<String>,
    selectedTabIndex: Int,
    selectedSeason: Int,
    castMembers: List<CastMember>,
    episodePlaybackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity>,
    downloads: List<DownloadItem> = emptyList(),
    onSelectSeason: () -> Unit,
    onPlayEpisode: (EpisodeItem) -> Unit,
    onDownloadEpisode: (EpisodeItem) -> Unit,
    onToggleWatched: (EpisodeItem) -> Unit,
    onNavigateToMedia: ((MediaItem) -> Unit)?,
    onAddToPlaylistEpisode: (EpisodeItem) -> Unit = {},
    onAddToPlaylistMedia: ((MediaItem) -> Unit)? = null,
    isTvConnected: Boolean = false,
    connectedTvName: String? = null,
    onPlayOnTvEpisode: ((EpisodeItem) -> Unit)? = null,
    onOpenTrailer: () -> Unit = {},
    onTabSelected: (Int) -> Unit,
    isTabRowVisible: Boolean = true,
    displayedEpisodes: List<EpisodeItem> = emptyList(),
    totalEpisodesCount: Int = 0,
    chunkCount: Int = 1,
    selectedChunkIndex: Int = 0,
    chunkSize: Int = 20,
    onSelectChunk: (Int) -> Unit = {},
    onScrollToEpisodesHeader: (() -> Unit)? = null,
    renderEpisodes: Boolean = false,
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onOpenBatchDownload: (() -> Unit)? = null
) {
    val isAmoled = LocalAmoledMode.current
    val episodeDownloadMap = remember(downloads, detail.id, detail.title) {
        val byId = HashMap<String, DownloadItem>()
        val bySeasonEp = HashMap<Pair<Int, Int>, DownloadItem>()
        for (d in downloads) {
            if (d.episodeId != null) byId[d.episodeId] = d
            if (d.seasonNumber != null && d.episodeNumber != null &&
                (d.mediaId == detail.id || d.title.contains(detail.title, ignoreCase = true))
            ) {
                bySeasonEp[d.seasonNumber to d.episodeNumber] = d
            }
        }
        byId to bySeasonEp
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isTabRowVisible) {
            DetailsUnderlineTabBar(
                tabs = tabTitles,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = onTabSelected,
                isAmoled = isAmoled
            )
        } else {
            Spacer(modifier = Modifier.height(46.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))

        val reduceMotion = LocalReduceMotion.current
        val density = LocalDensity.current
        val slideOffsetPx = with(density) { 6.dp.roundToPx() }
        val currentTitle = tabTitles.getOrNull(selectedTabIndex) ?: ""
        val tabSnackbarController = LocalSnackbarController.current

        AnimatedContent(
            targetState = currentTitle,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    val targetIdx = tabTitles.indexOf(targetState)
                    val initialIdx = tabTitles.indexOf(initialState)
                    val slideDirection = if (targetIdx >= initialIdx) 1 else -1
                    (fadeIn(tween(180)) + slideInHorizontally(tween(180)) { slideOffsetPx * slideDirection })
                        .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(140)) { -slideOffsetPx * slideDirection })
                }
            },
            label = "detailsTabContentAnim"
        ) { title ->
            when (title) {
                "Episodes" -> {
                    if (renderEpisodes) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            var expandedEpId by remember(selectedSeason, selectedChunkIndex) { mutableStateOf<String?>(null) }
                            EpisodesTabContent(
                                selectedSeason = selectedSeason,
                                episodeCount = totalEpisodesCount,
                                isAmoled = isAmoled,
                                onSelectSeason = onSelectSeason,
                                chunkCount = chunkCount,
                                selectedChunkIndex = selectedChunkIndex,
                                chunkSize = chunkSize,
                                onSelectChunk = onSelectChunk,
                                batchDownloadState = batchDownloadState,
                                onOpenBatchDownload = onOpenBatchDownload
                            )
                            if (displayedEpisodes.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No episodes available for this season",
                                        style = AppTypography.bodyMedium,
                                        color = TextTertiary
                                    )
                                }
                            } else {
                                displayedEpisodes.forEachIndexed { index, episode ->
                                    val playback = episodePlaybackMap[episode.seasonNumber to episode.episodeNumber]
                                    val progress = if (playback != null && playback.durationMs > 0) {
                                        (playback.currentPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                    val isWatched = playback?.isCompleted == true ||
                                        (playback != null && playback.durationMs > 0 && playback.currentPositionMs >= (playback.durationMs * 0.9f).toLong())
                                    val isExpanded = expandedEpId == episode.id
                                    val epDownload = episodeDownloadMap.first[episode.id]
                                        ?: episodeDownloadMap.second[episode.seasonNumber to episode.episodeNumber]
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Dimens.spacing16)
                                    ) {
                                        EpisodeRowItem(
                                            episode = episode,
                                            detail = detail,
                                            progress = progress,
                                            isWatched = isWatched,
                                            isExpanded = isExpanded,
                                            downloadItem = epDownload,
                                            staggerIndex = index,
                                            isAmoled = isAmoled,
                                            onRowClick = { expandedEpId = if (isExpanded) null else episode.id },
                                            onPlayClick = { onPlayEpisode(episode) },
                                            onDownloadClick = { onDownloadEpisode(episode) },
                                            onToggleWatched = { onToggleWatched(episode) },
                                            onAddToPlaylist = { onAddToPlaylistEpisode(episode) },
                                            isTvConnected = isTvConnected,
                                            connectedTvName = connectedTvName,
                                            onPlayOnTvEpisode = onPlayOnTvEpisode?.let { handler -> { handler(episode) } },
                                            onShowMessage = { tabSnackbarController.show(it) }
                                        )
                                        if (index < displayedEpisodes.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(Dimens.HairlineWidth)
                                                    .background(Outline)
                                            )
                                        }
                                    }
                                }

                                if (chunkCount > 1) {
                                    Box(modifier = Modifier.padding(horizontal = Dimens.spacing16)) {
                                        EpisodesPaginationButtons(
                                            safeChunkIndex = selectedChunkIndex,
                                            chunkCount = chunkCount,
                                            chunkSize = chunkSize,
                                            totalEpisodes = totalEpisodesCount,
                                            onSelectChunk = onSelectChunk,
                                            onScrolled = { onScrollToEpisodesHeader?.invoke() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "Trailers" -> {
                    TrailersTabContent(
                        detail = detail,
                        isAmoled = isAmoled,
                        onOpenTrailer = onOpenTrailer
                    )
                }
                "More Like This" -> {
                    RecommendationsTabContent(
                        recommendations = detail.recommendations,
                        onNavigateToMedia = onNavigateToMedia,
                        onAddToPlaylistMedia = onAddToPlaylistMedia
                    )
                }
                "Details" -> {
                    DetailsMetaTabContent(
                        detail = detail,
                        castMembers = castMembers
                    )
                }
            }
        }
    }
}

@Composable
private fun TrailersTabContent(
    detail: MediaDetail,
    isAmoled: Boolean,
    onOpenTrailer: () -> Unit
) {
    val context = LocalContext.current
    val trailerUrl = detail.trailerUrl
    val surfaceColor = if (isAmoled) AmoledSurfaceLow else SurfaceLow

    if (trailerUrl.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacing32),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No trailers available for this title",
                style = AppTypography.bodyMedium,
                color = TextTertiary
            )
        }
        return
    }

    val cardShape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(cardShape)
                .background(surfaceColor)
                .border(0.75.dp, Color.White.copy(alpha = 0.12f), cardShape)
                .pressable(
                    role = Role.Button,
                    onClickLabel = "Play official trailer",
                    scaleDown = 0.98f,
                    onClick = onOpenTrailer
                )
        ) {
            AppAsyncImage(
                model = detail.backdropUrl ?: detail.posterUrl,
                contentDescription = "${detail.title} official trailer",
                contentScale = ContentScale.Crop,
                titleForFallback = detail.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.15f),
                            0.55f to Color.Black.copy(alpha = 0.30f),
                            1.0f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.50f))
                    .border(1.dp, Color.White.copy(alpha = 0.34f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Text(
                    text = "Official Trailer",
                    style = AppTypography.titleSmall.copy(color = TextPrimary)
                )
                Text(
                    text = "Tap to play fullscreen",
                    style = AppTypography.bodySmall.copy(color = TextSecondary)
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(surfaceColor)
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                .pressable(
                    role = Role.Button,
                    onClickLabel = "Open trailer in external player",
                    scaleDown = 0.96f
                ) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(trailerUrl)))
                    } catch (_: Exception) {}
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = ByngeIcons.OpenInNew,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Open in external player",
                style = AppTypography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            )
        }
    }
}

/**
 * Episodes Tab Header: Crisp rounded `Season 1 ▾` pill dropdown (`#0E1117` + hairline border)
 * invoking the existing Season selector sheet, plus quiet episode count and batch download pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodesTabContent(
    selectedSeason: Int,
    episodeCount: Int,
    isAmoled: Boolean,
    onSelectSeason: () -> Unit,
    chunkCount: Int = 1,
    selectedChunkIndex: Int = 0,
    chunkSize: Int = 20,
    onSelectChunk: (Int) -> Unit = {},
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onOpenBatchDownload: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val pillBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val pillShape = CircleShape

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16)
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val dropdownHaptic = LocalHapticFeedback.current
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(pillShape)
                        .background(pillBg)
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), pillShape)
                        .pressable(
                            role = Role.Button,
                            onClickLabel = "Select season, currently Season $selectedSeason",
                            scaleDown = 0.96f
                        ) {
                            try { dropdownHaptic.performHapticFeedback(HapticFeedbackType.Confirm) } catch (_: Throwable) {}
                            onSelectSeason()
                        }
                        .tvFocusable(shape = pillShape)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnimatedContent(
                        targetState = selectedSeason,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(tween(Motion.DurationFast)) togetherWith fadeOut(tween(Motion.DurationFast))
                        },
                        label = "seasonPillLabel"
                    ) { s ->
                        Text(
                            text = "Season $s",
                            style = TextStyle(
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            ).tabularNumbers(),
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Text(
                    text = if (episodeCount == 1) "1 ep" else "$episodeCount eps",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = TextTertiary
                    ).tabularNumbers()
                )
            }

            if (onOpenBatchDownload != null) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(pillShape)
                        .background(pillBg)
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), pillShape)
                        .pressable(
                            role = Role.Button,
                            onClickLabel = "Download multiple episodes",
                            scaleDown = 0.96f,
                            onClick = onOpenBatchDownload
                        )
                        .tvFocusable(shape = pillShape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (batchDownloadState.isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.6.dp,
                            color = TextPrimary,
                            trackColor = Color.White.copy(alpha = 0.2f)
                        )
                    } else {
                        Icon(
                            imageVector = LucideIcons.Download,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (batchDownloadState.isRunning && batchDownloadState.totalCount > 0) {
                            "Resolving ${batchDownloadState.processedCount}/${batchDownloadState.totalCount}"
                        } else if (batchDownloadState.isRunning) {
                            "Resolving…"
                        } else {
                            "Download All"
                        },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (chunkCount > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chunkCount) { chunkIdx ->
                    val startEp = chunkIdx * chunkSize + 1
                    val endEp = minOf((chunkIdx + 1) * chunkSize, episodeCount)
                    val isSelected = chunkIdx == selectedChunkIndex
                    val accentBg = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
                    val accentInk = if (isAmoled) AccentInkAmoled else AccentInk

                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(pillShape)
                            .background(if (isSelected) accentBg else pillBg)
                            .border(
                                width = 0.75.dp,
                                color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.12f),
                                shape = pillShape
                            )
                            .pressable(scaleDown = 0.96f) { onSelectChunk(chunkIdx) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Episodes $startEp–$endEp",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) accentInk else TextSecondary
                            ).tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EpisodesPaginationButtons(
    safeChunkIndex: Int,
    chunkCount: Int,
    chunkSize: Int,
    totalEpisodes: Int,
    hazeState: HazeState? = null,
    onSelectChunk: (Int) -> Unit,
    onScrolled: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chunkCount <= 1) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (safeChunkIndex > 0) {
            val prevStart = (safeChunkIndex - 1) * chunkSize + 1
            val prevEnd = safeChunkIndex * chunkSize
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.08f
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex - 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Previous: Episodes $prevStart–$prevEnd",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (safeChunkIndex < chunkCount - 1) {
            val nextStart = (safeChunkIndex + 1) * chunkSize + 1
            val nextEnd = minOf((safeChunkIndex + 2) * chunkSize, totalEpisodes)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.12f
                    )
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = 0.24f),
                        shape = ShapeM
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex + 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = "Episodes $nextStart–$nextEnd",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Horizontal Episode Card matching the approved EIGHT mobile details mockup 1:1:
 * - Left: 16:9 thumbnail (`RoundedCornerShape(8.dp)`) with subtle centered translucent play icon overlay
 *   + thin solid white `#F4F6FA` bottom progress bar when watched/in-progress.
 * - Right: `E1 · 44m` micro-label (`TextTertiary` tabular) + crisp SemiBold title (`TextPrimary`)
 *   + concise 2-line overview (`TextSecondary`).
 * - Download, long-press options menu, expand/collapse, and mark-watched actions preserved!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRowItem(
    episode: EpisodeItem,
    detail: MediaDetail,
    progress: Float,
    isWatched: Boolean,
    isExpanded: Boolean,
    downloadItem: DownloadItem? = null,
    staggerIndex: Int,
    isAmoled: Boolean,
    onRowClick: () -> Unit,
    onPlayClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onToggleWatched: () -> Unit,
    onAddToPlaylist: () -> Unit,
    isTvConnected: Boolean = false,
    connectedTvName: String? = null,
    onPlayOnTvEpisode: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val accentBarColor = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
    val thumbBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    var showOptions by remember { mutableStateOf(false) }
    var overflowBounds by remember { mutableStateOf<Rect?>(null) }
    val densityOptions = LocalDensity.current

    val enterAnimProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(episode.id) {
        if (!reduceMotion && staggerIndex < 8) {
            delay(staggerIndex * Motion.DurationStaggerStep.toLong())
            enterAnimProgress.animateTo(1f, animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
        } else {
            enterAnimProgress.snapTo(1f)
        }
    }

    val epDownloadState = downloadItem?.state
    val epDownloadProgress = if (downloadItem != null && downloadItem.progressPercentage > 0f) {
        (downloadItem.progressPercentage / 100f).coerceIn(0f, 1f)
    } else 0f
    val isEpDownloading = epDownloadState == DownloadState.DOWNLOADING || epDownloadState == DownloadState.QUEUED
    val isEpPaused = epDownloadState == DownloadState.PAUSED
    val isEpDownloaded = epDownloadState == DownloadState.COMPLETED
    val isEpDownloadFailed = epDownloadState == DownloadState.FAILED

    val animatedEpProgress by animateFloatAsState(
        targetValue = epDownloadProgress,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "epDownloadProgress"
    )

    val microMeta = remember(episode.episodeNumber, episode.duration) {
        formatEpisodeMicroMeta(episode)
    }
    val cleanTitle = remember(episode.episodeNumber, episode.title) {
        cleanEpisodeTitle(episode)
    }
    val displayProgress = when {
        isWatched -> 1f
        progress > 0f -> progress.coerceIn(0f, 1f)
        else -> 0f
    }

    val handleEpDownloadClick: () -> Unit = {
        val downloadRepo = DownloadRepository.getInstance(context)
        when {
            isEpDownloading && downloadItem != null -> downloadRepo.pauseDownload(downloadItem.id)
            isEpPaused && downloadItem != null -> downloadRepo.resumeDownload(downloadItem.id)
            isEpDownloadFailed && downloadItem != null -> downloadRepo.resumeDownload(downloadItem.id)
            isEpDownloaded -> onShowMessage("Episode is downloaded")
            else -> onDownloadClick()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = (1f - enterAnimProgress.value) * 8f
                alpha = enterAnimProgress.value
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onRowClick,
                onLongClick = { showOptions = true }
            )
            .padding(vertical = 12.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isNarrowRow = maxWidth < 340.dp
            val thumbWidth = if (isNarrowRow) 108.dp else 128.dp
            val thumbShape = RoundedCornerShape(8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Left 16:9 Thumbnail with centered translucent play overlay + bottom progress bar
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .aspectRatio(16f / 9f)
                        .clip(thumbShape)
                        .background(thumbBg)
                        .border(0.5.dp, Color.White.copy(alpha = 0.10f), thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Play episode ${episode.episodeNumber}",
                            onClick = onPlayClick
                        )
                ) {
                    AppAsyncImage(
                        model = episode.thumbnail ?: detail.backdropUrl ?: detail.posterUrl,
                        contentDescription = cleanTitle,
                        contentScale = ContentScale.Crop,
                        titleForFallback = "E${episode.episodeNumber}",
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle dark scrim so centered play icon stays crisp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f))
                    )

                    // Centered translucent play icon overlay
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.30f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // Thin solid white #F4F6FA bottom progress bar when watched / in-progress
                    if (displayProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(displayProgress)
                                    .background(accentBarColor)
                            )
                        }
                    }

                    // Tiny watched badge top-end
                    if (isWatched) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Watched",
                                tint = accentBarColor,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right column: E1 · 44m micro-row (+ download / overflow icons) + SemiBold title + 2-line overview
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = microMeta,
                            style = TextStyle(
                                fontFamily = MonoTechFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextTertiary
                            ).tabularNumbers(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        // Compact download trigger
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = when {
                                        isEpDownloaded -> "Episode downloaded"
                                        isEpDownloading -> "Pause episode download"
                                        isEpPaused -> "Resume episode download"
                                        isEpDownloadFailed -> "Retry episode download"
                                        else -> "Download episode"
                                    },
                                    onClick = handleEpDownloadClick
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isEpDownloading) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (epDownloadProgress <= 0.001f) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 1.6.dp,
                                            color = accentBarColor,
                                            trackColor = Color.White.copy(alpha = 0.20f),
                                            strokeCap = StrokeCap.Round
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            progress = { animatedEpProgress.coerceAtLeast(0.04f) },
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 1.6.dp,
                                            color = accentBarColor,
                                            trackColor = Color.White.copy(alpha = 0.20f),
                                            strokeCap = StrokeCap.Round
                                        )
                                    }
                                    Icon(
                                        imageVector = LucideIcons.Pause,
                                        contentDescription = null,
                                        tint = TextPrimary,
                                        modifier = Modifier.size(8.dp)
                                    )
                                }
                            } else if (isEpPaused) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { animatedEpProgress.coerceAtLeast(0.04f) },
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 1.6.dp,
                                        color = Color.White.copy(alpha = 0.55f),
                                        trackColor = Color.White.copy(alpha = 0.18f),
                                        strokeCap = StrokeCap.Round
                                    )
                                    Icon(
                                        imageVector = LucideIcons.Play,
                                        contentDescription = null,
                                        tint = TextPrimary,
                                        modifier = Modifier.size(8.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = when {
                                        isEpDownloaded -> LucideIcons.Check
                                        isEpDownloadFailed -> Icons.Outlined.Refresh
                                        else -> LucideIcons.Download
                                    },
                                    contentDescription = null,
                                    tint = if (isEpDownloaded) TextPrimary else TextTertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        // Compact overflow options trigger
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .onGloballyPositioned { overflowBounds = it.boundsInRoot() }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = "Episode options",
                                    onClick = { showOptions = true }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Episode options",
                                tint = TextTertiary,
                                modifier = Modifier.size(16.dp)
                            )

                            AnchoredInWindowGlassPopup(
                                overlayKey = "episode_options_${episode.id}",
                                visible = showOptions,
                                triggerBoundsInRoot = overflowBounds,
                                alignment = Alignment.TopEnd,
                                verticalOffsetPx = with(densityOptions) { 30.dp.roundToPx() },
                                onDismissRequest = { showOptions = false }
                            ) { inWindowHaze ->
                                Column(
                                    modifier = Modifier
                                        .width(IntrinsicSize.Max)
                                        .widthIn(min = 196.dp, max = 260.dp)
                                        .euthopiarGlassCard(
                                            shape = RoundedCornerShape(14.dp),
                                            hazeState = inWindowHaze,
                                            isAmoled = isAmoled,
                                            useSpecularBrush = true
                                        )
                                        .padding(vertical = Dimens.spacing4)
                                ) {
                                    if (onPlayOnTvEpisode != null) {
                                        DetailsPopupMenuRow(
                                            icon = ByngeIcons.CastConnected,
                                            label = "Play on ${connectedTvName ?: "TV"}",
                                            onClick = {
                                                showOptions = false
                                                onPlayOnTvEpisode()
                                            }
                                        )
                                    }
                                    DetailsPopupMenuRow(
                                        icon = if (isWatched) ByngeIcons.CheckCircleOutline else Icons.Filled.CheckCircle,
                                        label = if (isWatched) "Mark as unwatched" else "Mark as watched",
                                        onClick = {
                                            showOptions = false
                                            onToggleWatched()
                                        }
                                    )
                                    DetailsPopupMenuRow(
                                        icon = LucideIcons.Download,
                                        label = if (isEpDownloaded) "Downloaded" else "Download episode",
                                        onClick = {
                                            showOptions = false
                                            handleEpDownloadClick()
                                        }
                                    )
                                    DetailsPopupMenuRow(
                                        icon = ByngeIcons.PlaylistAdd,
                                        label = "Add to playlist…",
                                        onClick = {
                                            showOptions = false
                                            onAddToPlaylist()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = cleanTitle,
                        style = TextStyle(
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWatched) TextWhite72 else TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val epDescription = episode.description
                    if (!epDescription.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = epDescription,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = if (isWatched) TextTertiary else TextSecondary
                            ),
                            maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.animateContentSize(
                                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringAccordionSize
                            )
                        )
                    }
                }
            }

            if (isExpanded) {
                val accentBg = if (isAmoled) AccentPrimaryAmoled else AccentPrimary
                val accentInk = if (isAmoled) AccentInkAmoled else AccentInk
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, start = thumbWidth + 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentBg)
                            .pressable(role = Role.Button, scaleDown = 0.95f, onClick = onPlayClick)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = accentInk,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (progress > 0f && !isWatched) "Resume (${(progress * 100).toInt()}%)" else "Play Episode",
                            style = TextStyle(
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentInk
                            ).tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationsTabContent(
    recommendations: List<MediaItem>,
    onNavigateToMedia: ((MediaItem) -> Unit)?,
    onAddToPlaylistMedia: ((MediaItem) -> Unit)? = null
) {
    if (recommendations.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacing32),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No related titles found",
                style = AppTypography.bodyMedium,
                color = TextTertiary
            )
        }
        return
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = Dimens.spacing16),
        horizontalArrangement = Arrangement.spacedBy(Dimens.posterGap),
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsIndexed(recommendations, key = { index, item -> "${item.id}_$index" }) { _, item ->
            PosterCard(
                posterUrl = item.posterUrl ?: item.backdropUrl,
                title = item.title,
                onClick = { onNavigateToMedia?.invoke(item) },
                onLongClick = onAddToPlaylistMedia?.let { cb -> { cb(item) } }
            )
        }
    }
}

@Composable
private fun DetailsMetaTabContent(
    detail: MediaDetail,
    castMembers: List<CastMember>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16)
    ) {
        if (castMembers.isNotEmpty()) {
            Text(
                text = "Cast & Crew",
                style = AppTypography.titleSmall.copy(fontSize = 15.sp, color = TextPrimary),
                modifier = Modifier
                    .padding(bottom = 10.dp)
                    .semantics { heading() }
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(castMembers, key = { index, it -> "${it.name}_${it.character}_$index" }) { _, cast ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(74.dp)
                    ) {
                        AppAsyncImage(
                            model = cast.profileUrl,
                            contentDescription = cast.name,
                            contentScale = ContentScale.Crop,
                            titleForFallback = cast.name,
                            modifier = Modifier
                                .size(width = 74.dp, height = 84.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = cast.name,
                            style = AppTypography.labelSmall.copy(fontWeight = FontWeight.Medium, color = TextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val character = cast.character
                        if (!character.isNullOrBlank()) {
                            Text(
                                text = character,
                                style = AppTypography.labelSmall.copy(fontSize = 10.sp, color = TextTertiary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        Text(
            text = "Information",
            style = AppTypography.titleSmall.copy(fontSize = 15.sp, color = TextPrimary),
            modifier = Modifier
                .padding(bottom = 8.dp)
                .semantics { heading() }
        )

        detail.genres.takeIf { it.isNotEmpty() }?.let { genres ->
            MetaRow(label = "Genres", value = genres.joinToString(", "))
        }
        detail.directors.takeIf { it.isNotEmpty() }?.let { directors ->
            MetaRow(label = if (directors.size > 1) "Directors" else "Director", value = directors.joinToString(", "))
        }
        detail.status?.takeIf { it.isNotBlank() }?.let { status ->
            MetaRow(label = "Status", value = status)
        }
        detail.contentRating?.takeIf { it.isNotBlank() }?.let { rating ->
            MetaRow(label = "Content Rating", value = rating)
        }

        val cleanCatalogSource = remember(detail.provider) {
            val raw = detail.provider?.trim().orEmpty()
            when {
                raw.isBlank() -> "EIGHT Catalog"
                raw.equals("tmdb", ignoreCase = true) -> "TMDB"
                else -> raw.replaceFirstChar { it.uppercase() }
            }
        }
        MetaRow(label = "Catalog Source", value = cleanCatalogSource)
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = label, style = AppTypography.bodySmall.copy(color = TextTertiary))
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = AppTypography.bodySmall.tabularNumbers().copy(color = TextPrimary),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
