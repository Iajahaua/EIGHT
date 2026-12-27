package com.bynge.ui.settings
import com.bynge.ui.icons.ByngeIcons

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bynge.data.cache.CacheCategory
import com.bynge.data.preferences.PreferencesRepository
import com.bynge.data.preferences.SectionLabelStyle
import com.bynge.data.preferences.Top10Style
import com.bynge.data.update.AppUpdateConfig
import com.bynge.data.update.AppUpdateManager
import com.bynge.download.DownloadEngine
import com.bynge.download.DownloadRepository
import com.bynge.download.DownloadStorageVolume
import com.bynge.ui.components.EuthopiarGlassDialog
import com.bynge.ui.components.LocalSnackbarController
import com.bynge.ui.longpress.LongPressSheetStyle
import com.bynge.ui.settings.components.ByngeBentoSurface
import com.bynge.ui.settings.components.CustomGlassStepper
import com.bynge.ui.settings.components.FrostedGlassDropdown
import com.bynge.ui.settings.components.MonochromeSegmentedPillRow
import com.bynge.ui.settings.components.OpenSettingsRow
import com.bynge.ui.settings.components.OpenSettingsSectionHeader
import com.bynge.ui.settings.components.OpenSettingsToggleRow
import com.bynge.ui.settings.components.PopoverOption
import com.bynge.ui.settings.components.SettingsMetadataChip
import com.bynge.ui.settings.components.SettingsPillButton
import com.bynge.ui.settings.components.SettingsResetPill
import com.bynge.ui.settings.components.SettingsScaffold
import com.bynge.ui.settings.components.SettingsTokens
import com.bynge.ui.settings.components.settingsPressable
import com.bynge.ui.settings.pages.AppearanceSettingsViewModel
import com.bynge.ui.settings.pages.BackupInspectionPreviewCard
import com.bynge.ui.settings.pages.BackupUiState
import com.bynge.ui.settings.pages.IntegrationsSettingsViewModel
import com.bynge.ui.settings.pages.PlaybackSettingsViewModel
import com.bynge.ui.settings.pages.StorageSettingsViewModel
import com.bynge.ui.settings.pages.formatBytesSplit
import com.bynge.ui.settings.pages.restartAppFromSettings
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppGlassTypography
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.LocalByngeAccentColor
import com.bynge.ui.theme.MonoTechFontFamily
import com.bynge.ui.theme.ShapeM
import com.bynge.ui.theme.tabularNumbers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * BYNGE Developer Options ("Linear Telemetry + Nothing Matrix"):
 * Houses power-user engine, decoder, P2P, scraper diagnostics, cache eviction/backup internals,
 * UI rendering tweaks, API keys, pre-release updates, and walkthrough triggers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperOptionsPage(
    onBack: () -> Unit,
    onNavigateToPlugins: () -> Unit,
    onNavigateHome: () -> Unit,
    playbackViewModel: PlaybackSettingsViewModel = viewModel(),
    appearanceViewModel: AppearanceSettingsViewModel = viewModel(),
    integrationsViewModel: IntegrationsSettingsViewModel = viewModel(),
    storageViewModel: StorageSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarController = LocalSnackbarController.current
    val scope = rememberCoroutineScope()
    val accent = LocalByngeAccentColor.current

    val prefs = remember(context) { PreferencesRepository.getInstance(context) }
    val updateManager = remember(context) { AppUpdateManager.getInstance(context) }
    val includePrereleases by prefs.includePrereleases.collectAsState(initial = false)

    // Playback internals
    val bufferSizeMb by playbackViewModel.bufferSizeMb.collectAsState()
    val hardwareAccel by playbackViewModel.hardwareAcceleration.collectAsState()
    val smartFailover by playbackViewModel.smartFailover.collectAsState()
    val audioPassthrough by playbackViewModel.audioPassthrough.collectAsState()
    val p2pStreamsEnabled by playbackViewModel.p2pStreamsEnabled.collectAsState()
    val seekInterval by playbackViewModel.seekInterval.collectAsState()
    val countdownDuration by playbackViewModel.countdownDuration.collectAsState()
    val skipIntroDuration by playbackViewModel.skipIntroDuration.collectAsState()
    val skipOutroDuration by playbackViewModel.skipOutroDuration.collectAsState()

    // Appearance internals
    val sectionLabelStyle by appearanceViewModel.sectionLabelStyle.collectAsState()
    val top10Style by appearanceViewModel.top10Style.collectAsState()
    val longPressStyle by appearanceViewModel.longPressStyle.collectAsState()
    val reduceMotion by appearanceViewModel.reduceMotion.collectAsState()

    // Keys
    val customTmdbKey by integrationsViewModel.customTmdbApiKey.collectAsState()
    val githubOtaToken by integrationsViewModel.githubOtaToken.collectAsState()

    // Storage & backup internals
    val cacheFormatted by storageViewModel.cacheSizeFormatted.collectAsState()
    val cacheBreakdown by storageViewModel.cacheBreakdown.collectAsState()
    val clearingCategory by storageViewModel.clearingCategory.collectAsState()
    val autoCleanupEnabled by storageViewModel.autoCleanupEnabled.collectAsState()
    val maxCacheLimitMb by storageViewModel.maxCacheLimitMb.collectAsState()
    val cacheRetentionDays by storageViewModel.cacheRetentionDays.collectAsState()
    val autoClearP2pOnExit by storageViewModel.autoClearP2pOnExit.collectAsState()
    val lastAutoCleanTimestamp by storageViewModel.lastAutoCleanTimestamp.collectAsState()
    val lastAutoCleanReclaimedBytes by storageViewModel.lastAutoCleanReclaimedBytes.collectAsState()
    val customDownloadDir by storageViewModel.customDownloadDir.collectAsState()
    val isCalculating by storageViewModel.isCalculating.collectAsState()
    val isClearing by storageViewModel.isClearing.collectAsState()
    val backupUiState by storageViewModel.backupUiState.collectAsState()
    val isExporting = backupUiState is BackupUiState.Exporting
    val isImporting = backupUiState is BackupUiState.Inspecting || backupUiState is BackupUiState.Restoring

    var activeKeyEditor by remember { mutableStateOf<String?>(null) }
    var tempKeyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }

    var showResetPlaybackDialog by remember { mutableStateOf(false) }
    var showResetUiDialog by remember { mutableStateOf(false) }
    var showDownloadVolumeDialog by remember { mutableStateOf(false) }
    var availableDownloadVolumes by remember { mutableStateOf<List<DownloadStorageVolume>>(emptyList()) }
    var unwritablePathWarning by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(backupUiState) {
        val state = backupUiState
        if (state is BackupUiState.ExportSuccess) {
            snackbarController.show(state.message)
            storageViewModel.dismissBackupState()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {}
            val resolvedPath = DownloadEngine.resolveTreeUriToPath(uri)
            scope.launch {
                val isWritable = storageViewModel.isDirectoryWritable(resolvedPath)
                if (isWritable) {
                    storageViewModel.setCustomDownloadDir(resolvedPath)
                    snackbarController.show("Download directory updated")
                } else {
                    unwritablePathWarning = resolvedPath
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) storageViewModel.exportConfiguration(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) storageViewModel.inspectBackup(uri)
    }

    val bufferOptions = remember { listOf(25, 50, 75, 100) }
    val seekOptions = remember {
        listOf(
            PopoverOption(5, "5s", "Fine step"),
            PopoverOption(10, "10s", "Standard jump"),
            PopoverOption(15, "15s", "Quick scene skip"),
            PopoverOption(30, "30s", "Extended jump")
        )
    }
    val retentionOptions = remember {
        listOf(
            PopoverOption(3, "3 Days", "Aggressive cleanup"),
            PopoverOption(7, "7 Days", "Balanced pruning"),
            PopoverOption(14, "14 Days", "Extended poster cache"),
            PopoverOption(30, "30 Days", "Monthly ceiling")
        )
    }
    val cacheLimitOptions = remember { listOf(250, 500, 1024, 2048) }

    SettingsScaffold(
        title = "Developer Options",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Top Telemetry Matrix Block (Linear + Nothing OS Style)
        ByngeBentoSurface(accentBorder = true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing12),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = "DEV // SYSTEM MATRIX",
                            style = TextStyle(
                                fontFamily = MonoTechFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                letterSpacing = 0.08.em,
                                color = accent
                            )
                        )
                    }

                    SettingsPillButton(
                        text = "Lock",
                        onClick = {
                            scope.launch {
                                prefs.setDeveloperOptionsEnabled(false)
                                snackbarController.show("Developer Options hidden")
                                onBack()
                            }
                        },
                        hazeState = hazeState
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DevTelemetryStat("MAX_BUF", "${playbackViewModel.maxSupportedBufferSizeMb} MB")
                    DevTelemetryStat("DISK_CACHE", cacheFormatted)
                    DevTelemetryStat("VER_TAG", "v${updateManager.getCurrentVersionName()}")
                }
            }
        }

        // 01 · DECODER & ENGINE TELEMETRY
        OpenSettingsSectionHeader(title = "01 · Decoder & Engine")

        ByngeBentoSurface {
            Column(modifier = Modifier.padding(vertical = Dimens.spacing12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Video buffer ceiling",
                            style = AppTypography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                color = SettingsTokens.TextWhite96
                            )
                        )
                        Text(
                            text = "Clamped by available device RAM (${playbackViewModel.maxSupportedBufferSizeMb} MB max)",
                            style = AppGlassTypography.caption.copy(color = SettingsTokens.TextWhite54)
                        )
                    }
                    SettingsMetadataChip(text = "$bufferSizeMb MB", hazeState = hazeState)
                }
                MonochromeSegmentedPillRow(
                    options = bufferOptions,
                    selected = bufferSizeMb,
                    onSelected = { playbackViewModel.setBufferSizeMb(it) },
                    hazeState = hazeState,
                    labelProvider = { "${it}M" },
                    isAllowed = { it <= playbackViewModel.maxSupportedBufferSizeMb }
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        OpenSettingsToggleRow(
            title = "Hardware video acceleration",
            subtitle = "MediaCodec GPU surface tunneling for 4K / HEVC (restart to apply)",
            checked = hardwareAccel,
            onCheckedChange = { playbackViewModel.setHardwareAcceleration(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = "Audio passthrough",
            subtitle = "Direct bitstream Dolby & DTS output to compatible receivers",
            checked = audioPassthrough,
            onCheckedChange = { playbackViewModel.setAudioPassthrough(it) },
            hazeState = hazeState
        )

        OpenSettingsRow(
            title = "Double-tap seek interval",
            subtitle = "Skip jump delta on player surface double-tap",
            trailingContent = {
                FrostedGlassDropdown(
                    options = seekOptions,
                    selected = seekInterval,
                    onSelected = { playbackViewModel.setSeekInterval(it) },
                    hazeState = hazeState,
                    popoverWidth = 200.dp
                )
            }
        )

        OpenSettingsRow(
            title = "Next episode countdown",
            subtitle = "Auto-advance timer delay between series episodes",
            trailingContent = {
                CustomGlassStepper(
                    value = countdownDuration,
                    unit = "s",
                    onValueChange = { playbackViewModel.setCountdownDuration(it) },
                    min = 3,
                    max = 30,
                    step = 1,
                    hazeState = hazeState
                )
            }
        )

        OpenSettingsRow(
            title = "Intro skip duration",
            subtitle = "Seconds jumped on opening theme sequence",
            trailingContent = {
                CustomGlassStepper(
                    value = skipIntroDuration,
                    unit = "s",
                    onValueChange = { playbackViewModel.setSkipIntroDuration(it) },
                    min = 10,
                    max = 180,
                    step = 5,
                    hazeState = hazeState
                )
            }
        )

        OpenSettingsRow(
            title = "Outro skip duration",
            subtitle = "Seconds jumped at end credits",
            trailingContent = {
                CustomGlassStepper(
                    value = skipOutroDuration,
                    unit = "s",
                    onValueChange = { playbackViewModel.setSkipOutroDuration(it) },
                    min = 10,
                    max = 180,
                    step = 5,
                    hazeState = hazeState
                )
            }
        )

        // 02 · STREAMING, P2P & SCRAPERS
        OpenSettingsSectionHeader(title = "02 · Streaming, P2P & Scrapers")

        OpenSettingsToggleRow(
            title = "Allow P2P torrent streams",
            subtitle = "Include BitTorrent swarm & magnet links in source resolution",
            checked = p2pStreamsEnabled,
            onCheckedChange = { playbackViewModel.setP2pStreamsEnabled(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = "Smart stream failover",
            subtitle = "Automatically switch to backup providers when links stall or fail",
            checked = smartFailover,
            onCheckedChange = { playbackViewModel.setSmartFailover(it) },
            hazeState = hazeState
        )

        OpenSettingsRow(
            title = "Repositories & Live Scraper Lab",
            subtitle = "Inspect QuickJS providers, Stremio transports & source diagnostics",
            onClick = onNavigateToPlugins,
            trailingContent = {
                Icon(
                    imageVector = ByngeIcons.ChevronRight,
                    contentDescription = null,
                    tint = SettingsTokens.TextWhite42,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        // 03 · STORAGE INTERNALS & BACKUP
        OpenSettingsSectionHeader(title = "03 · Storage Internals & Backup")

        OpenSettingsToggleRow(
            title = "Automatic cache cleanup",
            subtitle = "Prunes stale video & P2P chunks while preserving fast posters",
            checked = autoCleanupEnabled,
            onCheckedChange = { storageViewModel.setAutoCleanupEnabled(it) },
            hazeState = hazeState
        )

        ByngeBentoSurface {
            Column(modifier = Modifier.padding(vertical = Dimens.spacing12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Max cache ceiling",
                        style = AppTypography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = if (autoCleanupEnabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite42
                        )
                    )
                    SettingsMetadataChip(
                        text = if (maxCacheLimitMb >= 1024) "${maxCacheLimitMb / 1024} GB" else "$maxCacheLimitMb MB",
                        hazeState = hazeState
                    )
                }
                MonochromeSegmentedPillRow(
                    options = cacheLimitOptions,
                    selected = maxCacheLimitMb,
                    onSelected = { storageViewModel.setMaxCacheLimitMb(it) },
                    hazeState = hazeState,
                    labelProvider = { if (it >= 1024) "${it / 1024}G" else "${it}M" },
                    isAllowed = { autoCleanupEnabled }
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        OpenSettingsRow(
            title = "Stale cache retention",
            subtitle = if (lastAutoCleanTimestamp > 0L) {
                val (recNum, recUnit) = formatBytesSplit(lastAutoCleanReclaimedBytes)
                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastAutoCleanTimestamp))
                "Last clean: $dateStr ($recNum $recUnit reclaimed)"
            } else {
                "Auto-expires unused stream chunks & expired media cache"
            },
            enabled = autoCleanupEnabled,
            trailingContent = {
                FrostedGlassDropdown(
                    options = retentionOptions,
                    selected = cacheRetentionDays,
                    onSelected = { if (autoCleanupEnabled) storageViewModel.setCacheRetentionDays(it) },
                    hazeState = hazeState,
                    popoverWidth = 210.dp
                )
            }
        )

        OpenSettingsToggleRow(
            title = "Auto-clear P2P cache on exit",
            subtitle = "Frees torrent piece files immediately when player closes",
            checked = autoClearP2pOnExit,
            onCheckedChange = { storageViewModel.setAutoClearP2pOnExit(it) },
            hazeState = hazeState
        )

        val categoryEntries = remember {
            listOf(
                Triple(CacheCategory.IMAGES, "Images & artwork cache", "Posters, backdrops & logos"),
                Triple(CacheCategory.VIDEO_BUFFERS, "Video & stream segments", "Temporary buffered chunks"),
                Triple(CacheCategory.P2P_TORRENT, "P2P piece cache", "BitTorrent chunk directory"),
                Triple(CacheCategory.METADATA_AND_TEMP, "Metadata & temp APKs", "TMDB cache & installer files")
            )
        }
        categoryEntries.forEach { (category, label, desc) ->
            val catBytes = cacheBreakdown.bytesFor(category)
            val (catNum, catUnit) = formatBytesSplit(catBytes)
            val isCatClearing = clearingCategory == category
            val isCatEmpty = catBytes <= 0L && !isCatClearing && !isCalculating
            OpenSettingsRow(
                title = label,
                subtitle = "$desc · $catNum $catUnit",
                trailingContent = {
                    SettingsPillButton(
                        text = if (isCatClearing) "" else if (isCatEmpty) "Empty" else "Clear",
                        onClick = {
                            storageViewModel.clearCacheCategory(category) { reclaimed ->
                                val (rNum, rUnit) = formatBytesSplit(reclaimed)
                                snackbarController.show("Cleared $label ($rNum $rUnit)")
                            }
                        },
                        isLoading = isCatClearing,
                        enabled = !isCatEmpty && !isCatClearing && !isClearing && !isCalculating,
                        hazeState = hazeState
                    )
                }
            )
        }

        val isCustomDownloadDirSet = !customDownloadDir.isNullOrBlank()
        val displayDownloadDir = if (isCustomDownloadDirSet) customDownloadDir!! else storageViewModel.defaultDownloadDir
        OpenSettingsRow(
            title = "Custom download directory",
            subtitle = if (isCustomDownloadDirSet) "Custom: $displayDownloadDir" else "Default: $displayDownloadDir",
            trailingContent = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    if (isCustomDownloadDirSet) {
                        SettingsPillButton(
                            text = "Reset",
                            onClick = {
                                storageViewModel.setCustomDownloadDir(null)
                                snackbarController.show("Reset to default location")
                            },
                            hazeState = hazeState
                        )
                    }
                    SettingsPillButton(
                        text = "Change",
                        onClick = {
                            scope.launch {
                                availableDownloadVolumes = storageViewModel.getAvailableDownloadVolumes()
                                showDownloadVolumeDialog = true
                            }
                        },
                        hazeState = hazeState
                    )
                }
            }
        )

        OpenSettingsRow(
            title = "Export JSON configuration",
            subtitle = "Save preferences, profiles & repositories",
            enabled = !isExporting && !isImporting,
            onClick = {
                val timestamp = System.currentTimeMillis() / 1000
                exportLauncher.launch("bynge_backup_$timestamp.json")
            },
            trailingContent = {
                if (isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 1.7.dp)
                } else {
                    Icon(ByngeIcons.ChevronRight, null, tint = SettingsTokens.TextWhite42, modifier = Modifier.size(16.dp))
                }
            }
        )

        OpenSettingsRow(
            title = "Import JSON configuration",
            subtitle = "Restore app settings, profiles & repositories",
            enabled = !isImporting && !isExporting,
            onClick = {
                importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
            },
            trailingContent = {
                if (isImporting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 1.7.dp)
                } else {
                    Icon(ByngeIcons.ChevronRight, null, tint = SettingsTokens.TextWhite42, modifier = Modifier.size(16.dp))
                }
            }
        )

        // 04 · UI RENDERING & MOTION LAB
        OpenSettingsSectionHeader(title = "04 · UI Rendering & Motion")

        ByngeBentoSurface {
            Column(modifier = Modifier.padding(vertical = Dimens.spacing12)) {
                Text(
                    text = "Section header ornamentation",
                    style = AppTypography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = SettingsTokens.TextWhite96)
                )
                MonochromeSegmentedPillRow(
                    options = SectionLabelStyle.entries,
                    selected = sectionLabelStyle,
                    onSelected = { appearanceViewModel.setSectionLabelStyle(it) },
                    hazeState = hazeState,
                    labelProvider = { it.label }
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        ByngeBentoSurface {
            Column(modifier = Modifier.padding(vertical = Dimens.spacing12)) {
                Text(
                    text = "Top 10 shelf presentation",
                    style = AppTypography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = SettingsTokens.TextWhite96)
                )
                MonochromeSegmentedPillRow(
                    options = Top10Style.entries,
                    selected = top10Style,
                    onSelected = { appearanceViewModel.setTop10Style(it) },
                    hazeState = hazeState,
                    labelProvider = { it.label }
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        ByngeBentoSurface {
            Column(modifier = Modifier.padding(vertical = Dimens.spacing12)) {
                Text(
                    text = "Long-press peek card variant",
                    style = AppTypography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = SettingsTokens.TextWhite96)
                )
                MonochromeSegmentedPillRow(
                    options = LongPressSheetStyle.entries,
                    selected = longPressStyle,
                    onSelected = { appearanceViewModel.setLongPressStyle(it) },
                    hazeState = hazeState,
                    labelProvider = { it.displayName }
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        OpenSettingsToggleRow(
            title = "Reduce motion",
            subtitle = "Disable heavy spring physics & blur transitions",
            checked = reduceMotion,
            onCheckedChange = { appearanceViewModel.setReduceMotion(it) },
            hazeState = hazeState
        )

        OpenSettingsRow(
            title = "Replay setup walkthrough",
            subtitle = "Trigger the 3-step spotlight guide from Home",
            onClick = {
                onNavigateHome()
                com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.start(isFreshInstall = false)
            },
            trailingContent = { SettingsMetadataChip(text = "Trigger", hazeState = hazeState) }
        )

        // 05 · KEYS, OTA & RESETS
        OpenSettingsSectionHeader(title = "05 · Keys, OTA & Resets")

        OpenSettingsRow(
            title = "Custom TMDB API key",
            subtitle = if (customTmdbKey.isNotBlank()) "\u2022\u2022\u2022\u2022\u2022\u2022${customTmdbKey.takeLast(4)}" else "Using built-in EIGHT TMDB key",
            trailingContent = {
                SettingsPillButton(
                    text = if (activeKeyEditor == "TMDB") "Close" else if (customTmdbKey.isNotBlank()) "Edit" else "Set key",
                    onClick = {
                        if (activeKeyEditor == "TMDB") activeKeyEditor = null
                        else {
                            activeKeyEditor = "TMDB"
                            tempKeyInput = customTmdbKey
                            keyVisible = false
                        }
                    },
                    hazeState = hazeState
                )
            }
        )

        OpenSettingsRow(
            title = "Private GitHub OTA token",
            subtitle = if (githubOtaToken.isNotBlank()) "\u2022\u2022\u2022\u2022\u2022\u2022${githubOtaToken.takeLast(4)}" else "Required to pull private GitHub release APKs",
            trailingContent = {
                SettingsPillButton(
                    text = if (activeKeyEditor == "GitHub OTA") "Close" else if (githubOtaToken.isNotBlank()) "Edit" else "Set token",
                    onClick = {
                        if (activeKeyEditor == "GitHub OTA") activeKeyEditor = null
                        else {
                            activeKeyEditor = "GitHub OTA"
                            tempKeyInput = githubOtaToken
                            keyVisible = false
                        }
                    },
                    hazeState = hazeState
                )
            }
        )

        AnimatedVisibility(visible = activeKeyEditor != null) {
            val provider = activeKeyEditor
            if (provider != null) {
                ByngeBentoSurface(accentBorder = true) {
                    Column(
                        modifier = Modifier.padding(vertical = Dimens.spacing12),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$provider secret",
                                style = AppTypography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = Color.White)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                                SettingsPillButton(
                                    text = "Paste",
                                    onClick = {
                                        clipboardManager.getText()?.text?.let { tempKeyInput = it.trim() }
                                    },
                                    hazeState = hazeState
                                )
                                SettingsPillButton(
                                    text = if (keyVisible) "Hide" else "Show",
                                    onClick = { keyVisible = !keyVisible },
                                    hazeState = hazeState
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .clip(ShapeM)
                                .background(EuthopiarColors.SurfaceMid)
                                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM)
                                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (tempKeyInput.isEmpty()) {
                                Text(
                                    text = "Paste token or API key...",
                                    style = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite38)
                                )
                            }
                            BasicTextField(
                                value = tempKeyInput,
                                onValueChange = { tempKeyInput = it },
                                singleLine = true,
                                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = AppTypography.bodySmall.copy(color = EuthopiarColors.TextWhite96),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8, Alignment.End)
                        ) {
                            SettingsPillButton(
                                text = "Cancel",
                                onClick = { activeKeyEditor = null },
                                hazeState = hazeState
                            )
                            SettingsPillButton(
                                text = "Save",
                                isSolidWhite = true,
                                onClick = {
                                    val clean = tempKeyInput.trim()
                                    when (provider) {
                                        "TMDB" -> integrationsViewModel.setCustomTmdbApiKey(clean)
                                        "GitHub OTA" -> integrationsViewModel.setGithubOtaToken(clean)
                                    }
                                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                    activeKeyEditor = null
                                }
                            )
                        }
                    }
                }
            }
        }

        OpenSettingsToggleRow(
            title = "Receive pre-release builds",
            subtitle = "Include beta & release-candidate tags from GitHub Releases",
            checked = includePrereleases,
            onCheckedChange = { enabled ->
                scope.launch {
                    prefs.setIncludePrereleases(enabled)
                    updateManager.checkForUpdates(forceManual = true)
                }
            },
            hazeState = hazeState
        )

        OpenSettingsRow(
            title = "GitHub releases repository",
            subtitle = "Browse build artifacts & release history",
            onClick = {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateConfig.GITHUB_RELEASES_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: Exception) {}
            },
            trailingContent = { Icon(ByngeIcons.ChevronRight, null, tint = SettingsTokens.TextWhite42, modifier = Modifier.size(16.dp)) }
        )

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        SettingsResetPill(
            text = "Reset playback & decoder defaults",
            onClick = { showResetPlaybackDialog = true },
            hazeState = hazeState
        )

        SettingsResetPill(
            text = "Reset interface defaults",
            onClick = { showResetUiDialog = true },
            hazeState = hazeState
        )

        if (showResetPlaybackDialog) {
            EuthopiarGlassDialog(
                title = "Reset playback defaults?",
                message = "Restores buffer ceiling, hardware acceleration, passthrough, seek interval and subtitle timings.",
                confirmText = "Reset",
                dismissText = "Cancel",
                onConfirm = {
                    playbackViewModel.resetDefaults()
                    showResetPlaybackDialog = false
                },
                onDismiss = { showResetPlaybackDialog = false }
            )
        }

        if (showResetUiDialog) {
            EuthopiarGlassDialog(
                title = "Reset interface defaults?",
                message = "Restores accent, glass style, card scale, header ornamentation, long-press variant and motion preferences.",
                confirmText = "Reset",
                dismissText = "Cancel",
                onConfirm = {
                    appearanceViewModel.resetDefaults()
                    showResetUiDialog = false
                },
                onDismiss = { showResetUiDialog = false }
            )
        }

        if (showDownloadVolumeDialog) {
            val activeDirPath = customDownloadDir ?: storageViewModel.defaultDownloadDir
            EuthopiarGlassDialog(
                title = "Download location",
                message = "Choose a verified app storage volume for offline downloads.",
                confirmText = "Browse Folder",
                dismissText = "Cancel",
                icon = ByngeIcons.CheckCircleOutline,
                itemPreview = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableDownloadVolumes.forEach { volume ->
                            val isSelected = activeDirPath == volume.directory.absolutePath ||
                                (customDownloadDir.isNullOrBlank() && volume.isDefault)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .clip(ShapeM)
                                    .background(if (isSelected) EuthopiarColors.SurfaceHigh else EuthopiarColors.SurfaceLow)
                                    .border(
                                        width = if (isSelected) Dimens.StrokeWidth else Dimens.HairlineWidth,
                                        color = if (isSelected) EuthopiarColors.HairlineBorderBright else EuthopiarColors.HairlineBorder,
                                        shape = ShapeM
                                    )
                                    .settingsPressable {
                                        val nextDir = if (volume.isDefault) null else volume.directory.absolutePath
                                        storageViewModel.setCustomDownloadDir(nextDir)
                                        showDownloadVolumeDialog = false
                                        snackbarController.show("Download storage set to ${volume.label}")
                                    }
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(volume.label, style = AppTypography.bodySmall.copy(color = Color.White, fontWeight = FontWeight.Medium))
                                    Text("${DownloadRepository.formatBytes(volume.availableBytes)} free", style = AppTypography.labelSmall.copy(color = SettingsTokens.TextWhite54).tabularNumbers())
                                }
                                if (isSelected) {
                                    Icon(ByngeIcons.CheckCircleOutline, "Selected", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                },
                onConfirm = {
                    showDownloadVolumeDialog = false
                    folderPickerLauncher.launch(null)
                },
                onDismiss = { showDownloadVolumeDialog = false }
            )
        }

        if (unwritablePathWarning != null) {
            EuthopiarGlassDialog(
                title = "Folder not supported",
                message = "Android restricts writes to \"$unwritablePathWarning\". Select an app storage volume instead.",
                confirmText = "Choose App Storage",
                dismissText = "Dismiss",
                icon = ByngeIcons.ErrorOutline,
                onConfirm = {
                    unwritablePathWarning = null
                    scope.launch {
                        availableDownloadVolumes = storageViewModel.getAvailableDownloadVolumes()
                        showDownloadVolumeDialog = true
                    }
                },
                onDismiss = { unwritablePathWarning = null }
            )
        }

        when (val state = backupUiState) {
            is BackupUiState.ReadyToRestore -> {
                EuthopiarGlassDialog(
                    title = "Restore configuration?",
                    message = "Replaces current settings, profiles, and repository configurations.",
                    confirmText = "Restore backup",
                    dismissText = "Cancel",
                    icon = ByngeIcons.SettingsBackupRestore,
                    itemPreview = { BackupInspectionPreviewCard(state.inspection.summary) },
                    onConfirm = { storageViewModel.confirmRestore(state.inspection) },
                    onDismiss = { storageViewModel.dismissBackupState() }
                )
            }
            is BackupUiState.RestoreSuccess -> {
                EuthopiarGlassDialog(
                    title = "Backup restored",
                    message = "Configuration restored. Restart EIGHT to apply all changes.",
                    confirmText = "Restart now",
                    dismissText = "Later",
                    icon = ByngeIcons.CheckCircleOutline,
                    onConfirm = { restartAppFromSettings(context) },
                    onDismiss = { storageViewModel.dismissBackupState() }
                )
            }
            is BackupUiState.RestoreError -> {
                EuthopiarGlassDialog(
                    title = "Restore failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = ByngeIcons.ErrorOutline,
                    onConfirm = { storageViewModel.dismissBackupState() }
                )
            }
            is BackupUiState.ExportError -> {
                EuthopiarGlassDialog(
                    title = "Export failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = ByngeIcons.ErrorOutline,
                    onConfirm = { storageViewModel.dismissBackupState() }
                )
            }
            else -> {}
        }
    }
}

@Composable
private fun DevTelemetryStat(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = MonoTechFontFamily,
                fontSize = 10.sp,
                color = SettingsTokens.TextWhite42
            )
        )
        Text(
            text = value,
            style = TextStyle(
                fontFamily = MonoTechFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = SettingsTokens.TextWhite96
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
