package com.bynge.ui.player
import com.bynge.ui.icons.ByngeIcons

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.bynge.R
import com.bynge.ui.components.tvFocusable
import com.bynge.ui.player.subtitles.SubtitlePreset
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.HairlineWidth
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.animateLiquidPressProgress
import com.bynge.ui.theme.rememberLiquidPressState
import com.bynge.ui.theme.tabularNumbers

enum class PlayerSidePanelType {
    NONE,
    SPEED,
    AUDIO_SUBTITLES,
    AUDIO,
    SUBTITLES,
    SETTINGS,
    SLEEP_TIMER,
    SOURCES,
    VIDEO_QUALITY
}

enum class SidePanelTab(val label: String) {
    AUDIO_SUBTITLES("Audio & Subtitles"),
    VIDEO_QUALITY("Video Quality"),
    STREAM_SOURCES("Stream Sources"),
    SPEED("Speed"),
    SLEEP_TIMER("Sleep Timer")
}

private val DrawerOpticalWhite = Color(0xFFF4F6FA)
private val DrawerOpticalInk = Color(0xFF07080C)
private val DrawerBackdrop = Color(0xE010151E)
private val DrawerDivider = Color.White.copy(alpha = 0.10f)
private val DrawerMutedLabel = Color.White.copy(alpha = 0.50f)

private fun formatSubtitleSyncLabel(offsetMs: Long): String {
    val seconds = offsetMs / 1000.0
    val sign = if (offsetMs >= 0L) "+" else ""
    return String.format(Locale.US, "Sync %s%.1fs", sign, seconds)
}

@Composable
private fun DrawerRadioRow(
    label: String,
    meta: String? = null,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val rowShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16, vertical = 2.dp)
            .heightIn(min = 42.dp)
            .clip(rowShape)
            .background(
                color = if (isSelected) Color(0xFF141821) else Color.Transparent,
                shape = rowShape
            )
            .border(
                width = if (isSelected) 1.dp else 0.dp,
                color = if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                shape = rowShape
            )
            .clickable(
                role = Role.RadioButton,
                onClickLabel = label,
                onClick = onClick
            )
            .tvFocusable(shape = rowShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) DrawerOpticalWhite else Color.White.copy(alpha = 0.78f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!meta.isNullOrBlank()) {
                Text(
                    text = meta,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = Color.White.copy(alpha = 0.50f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(18.dp)
                .border(
                    width = if (isSelected) 5.dp else 1.5.dp,
                    color = if (isSelected) DrawerOpticalWhite else Color.White.copy(alpha = 0.36f),
                    shape = CircleShape
                )
        )
    }
}

/**
 * Unified Audio & Subs right-edge drawer content matching the EIGHT mobile player mockup:
 * - Pill segmented toggle: Tracks | Style (active solid #F4F6FA pill with #07080C ink)
 * - Clean radio-circle track rows for AUDIO and SUBTITLES (Off ALWAYS works cleanly!)
 * - Compact "Search SubDL..." row
 * - Bottom "- Sync +0.0s +" pill stepper
 */
@Composable
private fun AudioSubsDrawerContent(
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    isSearchingExternalSubtitles: Boolean,
    subtitleSearchLanguage: String,
    onSelectSubtitleSearchLanguage: (String) -> Unit,
    onSearchExternalSubtitles: () -> Unit,
    onPickLocalSubtitle: () -> Unit,
    subtitleSizeSp: Int,
    subtitleColor: String,
    subtitleBackgroundEnabled: Boolean,
    subtitleOutline: Boolean,
    onApplySubtitlePreset: (SubtitlePreset) -> Unit,
    onSetSubtitleSize: (Int) -> Unit,
    onSetSubtitleColor: (String) -> Unit,
    onSetSubtitleBackground: (Boolean) -> Unit,
    onSetSubtitleOutline: (Boolean) -> Unit,
    onInteraction: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Tracks, 1 = Style

    Column(modifier = Modifier.fillMaxSize()) {
        // Crisp pill segmented toggle: Tracks | Style
        val pillShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20, vertical = 10.dp)
                .height(36.dp)
                .clip(pillShape)
                .background(Color.White.copy(alpha = 0.08f), pillShape)
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), pillShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Tracks" to 0, "Style" to 1).forEach { (label, tabIndex) ->
                val isActive = selectedTab == tabIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .background(if (isActive) DrawerOpticalWhite else Color.Transparent, pillShape)
                        .clickable(
                            role = Role.Tab,
                            onClickLabel = label,
                            onClick = {
                                onInteraction()
                                selectedTab = tabIndex
                            }
                        )
                        .tvFocusable(shape = pillShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isActive) DrawerOpticalInk else Color.White.copy(alpha = 0.80f)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (selectedTab == 0) {
            val displayAudioTracks = remember(audioTracks) {
                audioTracks
                    .filter { it.displayName.isNotBlank() && !it.displayName.contains("Track -1", ignoreCase = true) }
                    .distinctBy { it.id }
            }
            val displaySubtitles = remember(subtitles) {
                subtitles
                    .filter { !it.id.equals("off", ignoreCase = true) && !it.label.equals("Off", ignoreCase = true) }
                    .distinctBy { it.id }
            }
            val isOffSelected = selectedSubtitle.id.equals("off", ignoreCase = true) ||
                selectedSubtitle.label.equals("Off", ignoreCase = true)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)
            ) {
                // AUDIO section
                item(key = "audio_header") {
                    Text(
                        text = "AUDIO",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.9.sp,
                            color = DrawerMutedLabel
                        ),
                        modifier = Modifier.padding(start = Dimens.spacing20, top = 6.dp, bottom = 4.dp)
                    )
                }

                if (displayAudioTracks.isEmpty()) {
                    item(key = "audio_empty") {
                        Text(
                            text = "Default audio",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.56f)
                            ),
                            modifier = Modifier.padding(horizontal = Dimens.spacing20, vertical = 8.dp)
                        )
                    }
                } else {
                    itemsIndexed(displayAudioTracks, key = { _, t -> "audio_${t.id}" }) { _, track ->
                        DrawerRadioRow(
                            label = track.displayName,
                            isSelected = track.id == selectedAudioTrack.id,
                            onClick = {
                                onInteraction()
                                onSelectAudioTrack(track)
                            }
                        )
                    }
                }

                // SUBTITLES section
                item(key = "subs_header") {
                    Text(
                        text = "SUBTITLES",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.9.sp,
                            color = DrawerMutedLabel
                        ),
                        modifier = Modifier.padding(start = Dimens.spacing20, top = 14.dp, bottom = 4.dp)
                    )
                }

                // Off radio row — ALWAYS works cleanly to turn subtitles off
                item(key = "sub_off_row") {
                    DrawerRadioRow(
                        label = "Off",
                        isSelected = isOffSelected,
                        onClick = {
                            onInteraction()
                            onSelectSubtitle(SubtitleOption("off", "Off"))
                        }
                    )
                }

                itemsIndexed(displaySubtitles, key = { _, s -> "sub_${s.id}" }) { _, sub ->
                    val isSelected = !isOffSelected && sub.id == selectedSubtitle.id
                    DrawerRadioRow(
                        label = sub.label,
                        isSelected = isSelected,
                        onClick = {
                            onInteraction()
                            onSelectSubtitle(sub)
                        }
                    )
                }

                // Compact "Search SubDL..." action row
                item(key = "search_subdl_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Search SubDL",
                                onClick = {
                                    onInteraction()
                                    onSearchExternalSubtitles()
                                }
                            )
                            .tvFocusable(shape = RoundedCornerShape(8.dp))
                            .padding(horizontal = Dimens.spacing20, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isSearchingExternalSubtitles) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = DrawerOpticalWhite,
                                strokeWidth = 1.8.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.62f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = if (isSearchingExternalSubtitles) "Searching SubDL..." else "Search SubDL...",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.68f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom "- Sync +0.0s +" pill stepper
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val syncShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(syncShape)
                        .background(Color.White.copy(alpha = 0.08f), syncShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), syncShape),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .fillMaxHeight()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Decrease subtitle delay by 0.1s",
                                onClick = {
                                    onInteraction()
                                    onAdjustSubtitleOffset(-100L)
                                }
                            )
                            .tvFocusable(shape = syncShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "−",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = DrawerOpticalWhite
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Reset subtitle sync",
                                onClick = {
                                    onInteraction()
                                    onResetSubtitleOffset()
                                }
                            )
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatSubtitleSyncLabel(subtitleOffsetMs),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = DrawerOpticalWhite
                            ).tabularNumbers(),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .fillMaxHeight()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Increase subtitle delay by 0.1s",
                                onClick = {
                                    onInteraction()
                                    onAdjustSubtitleOffset(100L)
                                }
                            )
                            .tvFocusable(shape = syncShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = DrawerOpticalWhite
                            )
                        )
                    }
                }
            }
        } else {
            // Style tab: full caption appearance studio + SubDL language + local file picker
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                item(key = "subtitle_style_section") {
                    InPlayerSubtitleStyleSection(
                        subtitleSizeSp = subtitleSizeSp,
                        subtitleColor = subtitleColor,
                        subtitleBackgroundEnabled = subtitleBackgroundEnabled,
                        subtitleOutline = subtitleOutline,
                        onApplySubtitlePreset = { preset ->
                            onInteraction()
                            onApplySubtitlePreset(preset)
                        },
                        onSetSubtitleSize = { size ->
                            onInteraction()
                            onSetSubtitleSize(size)
                        },
                        onSetSubtitleColor = { color ->
                            onInteraction()
                            onSetSubtitleColor(color)
                        },
                        onSetSubtitleBackground = { enabled ->
                            onInteraction()
                            onSetSubtitleBackground(enabled)
                        },
                        onSetSubtitleOutline = { outline ->
                            onInteraction()
                            onSetSubtitleOutline(outline)
                        }
                    )
                }

                item(key = "subtitle_lang_section") {
                    OnlineSubtitleSearchSection(
                        selectedLanguage = subtitleSearchLanguage,
                        onSelectLanguage = { lang ->
                            onInteraction()
                            onSelectSubtitleSearchLanguage(lang)
                        },
                        isSearching = isSearchingExternalSubtitles,
                        onSearch = {
                            onInteraction()
                            onSearchExternalSubtitles()
                        }
                    )
                }

                item(key = "subtitle_local_picker") {
                    LocalSubtitlePickerButton(
                        onClick = {
                            onInteraction()
                            onPickLocalSubtitle()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Landscape Side Panel (Section 4.1).
 *
 * - Right-edge drawer: 360 dp width (or 45% screen width if narrow), full height, respecting insets.
 * - Sheet glass from tokens, hairline on left edge, 28 dp corners on the two left corners.
 * - Video remains visible to the left with a 30% black scrim over it (tap scrim or back closes).
 * - Header: scrollable tab row (13 sp medium) with 2 dp white underline for selected tab.
 * - Content: hairline-divided rows (>= 56 dp height, 16 dp side padding), no boxed rows.
 * - Selected row shows a 20 dp solid white circle with dark check on the right.
 * - Section labels: 11 sp uppercase, wide spacing, white 45%.
 * - Motion: enter 40 dp slide in + fade (320 ms ease-out), scrim in 240 ms; exit 240 ms ease-in.
 * - Tab crossfade: 180 ms. Row stagger: 40 ms for first 6 rows.
 */
@Composable
fun PlayerSidePanel(
    activePanel: PlayerSidePanelType,
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel = DialogueBoostLevel.OFF,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit = {},
    isNightModeDrcEnabled: Boolean = false,
    onToggleNightModeDrc: (Boolean) -> Unit = {},
    selectedSleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    sleepTimerRemainingSeconds: Int? = null,
    onSelectSleepTimer: (SleepTimerOption) -> Unit = {},
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long = 0L,
    onAdjustSubtitleOffset: (Long) -> Unit = {},
    onResetSubtitleOffset: () -> Unit = {},
    isSearchingExternalSubtitles: Boolean = false,
    subtitleSearchLanguage: String = "en",
    onSelectSubtitleSearchLanguage: (String) -> Unit = {},
    onSearchExternalSubtitles: () -> Unit = {},
    onPickLocalSubtitle: () -> Unit = {},
    subtitleSizeSp: Int = 18,
    subtitleColor: String = "WHITE",
    subtitleBackgroundEnabled: Boolean = false,
    subtitleOutline: Boolean = true,
    onApplySubtitlePreset: (SubtitlePreset) -> Unit = {},
    onSetSubtitleSize: (Int) -> Unit = {},
    onSetSubtitleColor: (String) -> Unit = {},
    onSetSubtitleBackground: (Boolean) -> Unit = {},
    onSetSubtitleOutline: (Boolean) -> Unit = {},
    isSearchingStreams: Boolean = false,
    servers: List<ServerSourceOption>,
    selectedServer: ServerSourceOption?,
    onSelectServer: (ServerSourceOption) -> Unit,
    qualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption? = null,
    onSelectQuality: (VideoQualityOption) -> Unit,
    aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    onSelectAspectRatio: (AspectRatioMode) -> Unit = {},
    videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    activeVideoDecoderName: String? = null,
    onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: () -> Unit = {},
    onLockScreen: () -> Unit = {},
    seekIntervalSeconds: Int = 10,
    onSelectSeekInterval: (Int) -> Unit = {},
    smartFailoverEnabled: Boolean = false,
    onToggleSmartFailover: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var lastActivePanel by remember { mutableStateOf(activePanel) }
    if (activePanel != PlayerSidePanelType.NONE) {
        lastActivePanel = activePanel
    }
    val displayPanel = if (activePanel != PlayerSidePanelType.NONE) activePanel else lastActivePanel

    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.toFloat()
    val drawerWidth = if (screenWidthDp >= 600f) {
        minOf(340f, screenWidthDp * 0.46f).dp
    } else {
        PlayerMotionMath.calculateDrawerWidth(screenWidthDp).dp
    }

    val isAudioSubsPanel = displayPanel == PlayerSidePanelType.AUDIO ||
        displayPanel == PlayerSidePanelType.SUBTITLES ||
        displayPanel == PlayerSidePanelType.AUDIO_SUBTITLES

    val activeTitle = when {
        isAudioSubsPanel -> "Audio & Subs"
        displayPanel == PlayerSidePanelType.SOURCES -> "Sources"
        displayPanel == PlayerSidePanelType.SPEED -> "Playback Speed"
        displayPanel == PlayerSidePanelType.SETTINGS -> "Player Settings"
        displayPanel == PlayerSidePanelType.SLEEP_TIMER -> "Sleep Timer"
        displayPanel == PlayerSidePanelType.VIDEO_QUALITY -> "Video Quality"
        else -> "Options"
    }

    val activeIconRes = when {
        isAudioSubsPanel -> R.drawable.ic_player_audio
        displayPanel == PlayerSidePanelType.SOURCES -> R.drawable.ic_player_sources
        displayPanel == PlayerSidePanelType.SPEED -> R.drawable.ic_player_speed
        displayPanel == PlayerSidePanelType.SETTINGS -> R.drawable.ic_player_tuning
        displayPanel == PlayerSidePanelType.SLEEP_TIMER -> R.drawable.ic_player_tuning
        displayPanel == PlayerSidePanelType.VIDEO_QUALITY -> R.drawable.ic_quality_fhd
        else -> R.drawable.ic_player_tuning
    }

    BackHandler(enabled = activePanel != PlayerSidePanelType.NONE) { onDismiss() }

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim over video (30% black). Tapping scrim dismisses panel.
        AnimatedVisibility(
            visible = activePanel != PlayerSidePanelType.NONE,
            enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.SidePanelScrimFadeMs)),
            exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.SidePanelScrimFadeMs))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PlayerTokens.SidePanelScrim)
                    .pointerInput(Unit) {
                        detectTapGestures { onDismiss() }
                    }
            )
        }

        // Right-Edge Drawer
        AnimatedVisibility(
            visible = activePanel != PlayerSidePanelType.NONE,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(PlayerTokens.SidePanelEnterMs, easing = PlayerTokens.EaseOut)
                ) + fadeIn(tween(PlayerTokens.SidePanelEnterMs, easing = PlayerTokens.EaseOut))
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(PlayerTokens.SidePanelExitMs, easing = PlayerTokens.EaseIn)
                ) + fadeOut(tween(PlayerTokens.SidePanelExitMs, easing = PlayerTokens.EaseIn))
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val drawerShape = if (screenWidthDp >= 600f) RoundedCornerShape(0.dp) else PlayerTokens.RadiusSidePanel
            Box(
                modifier = Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .sheetGlass(shape = drawerShape, border = false)
                    .background(DrawerBackdrop, drawerShape)
                    .sheetLeftHairline(Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onInteraction() }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = if (isAudioSubsPanel) 14.dp else Dimens.spacing16,
                                start = Dimens.spacing20,
                                end = 10.dp,
                                bottom = if (isAudioSubsPanel) 4.dp else Dimens.spacing12
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                            modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                        ) {
                            if (!isAudioSubsPanel) {
                                Icon(
                                    painter = painterResource(id = activeIconRes),
                                    contentDescription = null,
                                    tint = DrawerOpticalWhite,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                            }
                            Text(
                                text = activeTitle,
                                style = PlayerTokens.SheetHeadline.copy(
                                    fontSize = 19.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DrawerOpticalWhite
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Close",
                                    onClick = onDismiss
                                )
                                .tvFocusable(shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (!isAudioSubsPanel) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HairlineWidth)
                                .background(DrawerDivider)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds()
                    ) {
                        when (displayPanel) {
                            PlayerSidePanelType.AUDIO,
                            PlayerSidePanelType.SUBTITLES,
                            PlayerSidePanelType.AUDIO_SUBTITLES -> {
                                AudioSubsDrawerContent(
                                    audioTracks = audioTracks,
                                    selectedAudioTrack = selectedAudioTrack,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    subtitles = subtitles,
                                    selectedSubtitle = selectedSubtitle,
                                    onSelectSubtitle = onSelectSubtitle,
                                    subtitleOffsetMs = subtitleOffsetMs,
                                    onAdjustSubtitleOffset = onAdjustSubtitleOffset,
                                    onResetSubtitleOffset = onResetSubtitleOffset,
                                    isSearchingExternalSubtitles = isSearchingExternalSubtitles,
                                    subtitleSearchLanguage = subtitleSearchLanguage,
                                    onSelectSubtitleSearchLanguage = onSelectSubtitleSearchLanguage,
                                    onSearchExternalSubtitles = onSearchExternalSubtitles,
                                    onPickLocalSubtitle = onPickLocalSubtitle,
                                    subtitleSizeSp = subtitleSizeSp,
                                    subtitleColor = subtitleColor,
                                    subtitleBackgroundEnabled = subtitleBackgroundEnabled,
                                    subtitleOutline = subtitleOutline,
                                    onApplySubtitlePreset = onApplySubtitlePreset,
                                    onSetSubtitleSize = onSetSubtitleSize,
                                    onSetSubtitleColor = onSetSubtitleColor,
                                    onSetSubtitleBackground = onSetSubtitleBackground,
                                    onSetSubtitleOutline = onSetSubtitleOutline,
                                    onInteraction = onInteraction
                                )
                            }
                            PlayerSidePanelType.SOURCES -> {
                                SourcesListContent(
                                    servers = servers,
                                    selectedServer = selectedServer,
                                    isSearching = isSearchingStreams,
                                    onSelectServer = { server ->
                                        onInteraction()
                                        onSelectServer(server)
                                        onDismiss()
                                    }
                                )
                            }
                            PlayerSidePanelType.SPEED -> {
                                SpeedTabContent(
                                    playbackSpeed = playbackSpeed,
                                    onSelectSpeed = { spd ->
                                        onInteraction()
                                        onSelectSpeed(spd)
                                    }
                                )
                            }
                            PlayerSidePanelType.SETTINGS -> {
                                PlayerSettingsPanelContent(
                                    aspectRatioMode = aspectRatioMode,
                                    onSelectAspectRatio = { ar ->
                                        onInteraction()
                                        onSelectAspectRatio(ar)
                                    },
                                    videoDecoderMode = videoDecoderMode,
                                    activeVideoDecoderName = activeVideoDecoderName,
                                    onSelectVideoDecoderMode = { mode ->
                                        onInteraction()
                                        onSelectVideoDecoderMode(mode)
                                    },
                                    onOpenSleepTimer = {
                                        onInteraction()
                                        onOpenSleepTimer()
                                    },
                                    isPipSupported = isPipSupported,
                                    onEnterPip = {
                                        onInteraction()
                                        onEnterPip()
                                    },
                                    onLockScreen = {
                                        onInteraction()
                                        onLockScreen()
                                    },
                                    seekIntervalSeconds = seekIntervalSeconds,
                                    onSelectSeekInterval = { sec ->
                                        onInteraction()
                                        onSelectSeekInterval(sec)
                                    },
                                    smartFailoverEnabled = smartFailoverEnabled,
                                    onToggleSmartFailover = { enabled ->
                                        onInteraction()
                                        onToggleSmartFailover(enabled)
                                    },
                                    dialogueBoostLevel = dialogueBoostLevel,
                                    onSelectDialogueBoost = { boost ->
                                        onInteraction()
                                        onSelectDialogueBoost(boost)
                                    },
                                    isNightModeDrcEnabled = isNightModeDrcEnabled,
                                    onToggleNightModeDrc = { enabled ->
                                        onInteraction()
                                        onToggleNightModeDrc(enabled)
                                    }
                                )
                            }
                            PlayerSidePanelType.SLEEP_TIMER -> {
                                SleepTimerTabContent(
                                    selectedSleepTimer = selectedSleepTimer,
                                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                                    onSelectSleepTimer = { opt ->
                                        onInteraction()
                                        onSelectSleepTimer(opt)
                                    }
                                )
                            }
                            PlayerSidePanelType.VIDEO_QUALITY -> {
                                QualityTabContent(
                                    qualities = qualities,
                                    selectedQuality = selectedQuality ?: VideoQualityOption("auto", "Auto (Adaptive)", isAuto = true),
                                    onSelectQuality = { q ->
                                        onInteraction()
                                        onSelectQuality(q)
                                    }
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Audio Only Tab Content with generous breathing room.
 * Minimum row height 62dp, 20dp padding, Dialogue Boost & Night Mode DRC sections.
 */
@Composable
private fun AudioOnlyTabContent(
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit,
    isNightModeDrcEnabled: Boolean,
    onToggleNightModeDrc: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        // Section: Audio tracks
        item {
            Text(
                text = "Audio tracks",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        val displayTracks = audioTracks.filter { it.displayName.isNotBlank() && !it.displayName.contains("Track -1", ignoreCase = true) }
        if (displayTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing24),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No additional audio tracks found",
                        style = PlayerTokens.SheetSubtitle,
                        color = EuthopiarColors.TextWhite72
                    )
                }
            }
        } else {
            itemsIndexed(displayTracks) { idx, track ->
                val isSelected = track.id == selectedAudioTrack.id
                DrawerSelectionRow(
                    title = track.displayName,
                    meta = if (track.isAuto) "Default Track" else null,
                    isSelected = isSelected,
                    onClick = { onSelectAudioTrack(track) }
                )
            }
        }

        // Section: Audio enhancements
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Audio enhancements",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        // Dialogue Boost Selection Row (Section 3.5)
        item {
            ResponsiveDialogueBoostControl(
                selectedLevel = dialogueBoostLevel,
                onSelectLevel = onSelectDialogueBoost
            )
        }

        // Night Mode DRC Row
        item {
            DrawerActionToggleRow(
                title = "Night Mode DRC",
                subtitle = "Compresses dynamic range so loud sounds are tempered",
                checked = isNightModeDrcEnabled,
                onCheckedChange = onToggleNightModeDrc
            )
        }
    }
}

/**
 * Dedicated Subtitles Only Tab Content.
 */
@Composable
private fun SubtitlesOnlyTabContent(
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    isSearchingExternalSubtitles: Boolean,
    subtitleSearchLanguage: String,
    onSelectSubtitleSearchLanguage: (String) -> Unit,
    onSearchExternalSubtitles: () -> Unit,
    onPickLocalSubtitle: () -> Unit,
    subtitleSizeSp: Int = 18,
    subtitleColor: String = "WHITE",
    subtitleBackgroundEnabled: Boolean = false,
    subtitleOutline: Boolean = true,
    onApplySubtitlePreset: (SubtitlePreset) -> Unit = {},
    onSetSubtitleSize: (Int) -> Unit = {},
    onSetSubtitleColor: (String) -> Unit = {},
    onSetSubtitleBackground: (Boolean) -> Unit = {},
    onSetSubtitleOutline: (Boolean) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        val isOffSelected = selectedSubtitle.id == "off" || selectedSubtitle.label.equals("Off", ignoreCase = true)
        item {
            DrawerSelectionRow(
                title = "Off",
                meta = "Disable subtitles",
                isSelected = isOffSelected,
                onClick = { onSelectSubtitle(SubtitleOption("off", "Off")) }
            )
        }

        // Online Subtitle Language Selector + Search Button
        item {
            OnlineSubtitleSearchSection(
                selectedLanguage = subtitleSearchLanguage,
                onSelectLanguage = onSelectSubtitleSearchLanguage,
                isSearching = isSearchingExternalSubtitles,
                onSearch = onSearchExternalSubtitles
            )
        }

        // Local Subtitle File Picker Button (.srt / .ass / .vtt)
        item {
            LocalSubtitlePickerButton(onClick = onPickLocalSubtitle)
        }

        // In-Player Subtitle Studio (Presets, Font Size, Color, Box & Outline)
        item {
            InPlayerSubtitleStyleSection(
                subtitleSizeSp = subtitleSizeSp,
                subtitleColor = subtitleColor,
                subtitleBackgroundEnabled = subtitleBackgroundEnabled,
                subtitleOutline = subtitleOutline,
                onApplySubtitlePreset = onApplySubtitlePreset,
                onSetSubtitleSize = onSetSubtitleSize,
                onSetSubtitleColor = onSetSubtitleColor,
                onSetSubtitleBackground = onSetSubtitleBackground,
                onSetSubtitleOutline = onSetSubtitleOutline
            )
        }

        val displaySubs = subtitles.filter { it.id != "off" && !it.label.equals("Off", ignoreCase = true) }
        if (displaySubs.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Text(
                    text = "Available tracks (${displaySubs.size})",
                    style = PlayerTokens.SectionLabel,
                    modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing4)
                )
            }
            itemsIndexed(displaySubs) { _, sub ->
                val isSelected = sub.id == selectedSubtitle.id
                DrawerSelectionRow(
                    title = sub.label,
                    meta = sub.language?.takeIf { it.isNotBlank() && !it.equals(sub.label, ignoreCase = true) },
                    isSelected = isSelected,
                    onClick = { onSelectSubtitle(sub) }
                )
            }
        }

        // Subtitle Sync / Delay Adjustment
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Subtitle synchronization",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Offset",
                        style = PlayerTokens.RowTitle
                    )
                    Text(
                        text = if (subtitleOffsetMs == 0L) "0 ms" else "${subtitleOffsetMs} ms",
                        style = PlayerTokens.Timecode,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    listOf(
                        "-250ms" to { onAdjustSubtitleOffset(-250L) },
                        "-50ms" to { onAdjustSubtitleOffset(-50L) },
                        "Reset" to onResetSubtitleOffset,
                        "+50ms" to { onAdjustSubtitleOffset(50L) },
                        "+250ms" to { onAdjustSubtitleOffset(250L) }
                    ).forEach { (label, action) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(Dimens.minTouchTarget)
                                .playerPressable(role = Role.Button, onClickLabel = label, onClick = action),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.chipHeight)
                                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20)
                    .height(HairlineWidth)
                    .background(EuthopiarColors.HairlineDivider)
            )
        }
    }
}

/**
 * Audio & Subtitles Tab Content.
 */
@Composable
private fun AudioSubtitlesTabContent(
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    isSearchingExternalSubtitles: Boolean,
    subtitleSearchLanguage: String,
    onSelectSubtitleSearchLanguage: (String) -> Unit,
    onSearchExternalSubtitles: () -> Unit,
    onPickLocalSubtitle: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        item {
            Text(
                text = "Audio",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        val displayTracks = audioTracks.filter { it.displayName.isNotBlank() && !it.displayName.contains("Track -1", ignoreCase = true) }
        itemsIndexed(displayTracks) { idx, track ->
            val isSelected = track.id == selectedAudioTrack.id
            DrawerSelectionRow(
                title = track.displayName,
                meta = if (track.isAuto) "Default" else null,
                isSelected = isSelected,
                onClick = { onSelectAudioTrack(track) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Subtitles",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
            )
        }

        val isOffSelected = selectedSubtitle.id == "off" || selectedSubtitle.label.equals("Off", ignoreCase = true)
        item {
            DrawerSelectionRow(
                title = "Off",
                meta = null,
                isSelected = isOffSelected,
                onClick = { onSelectSubtitle(SubtitleOption("off", "Off")) }
            )
        }

        val displaySubs = subtitles.filter { it.id != "off" && !it.label.equals("Off", ignoreCase = true) }
        itemsIndexed(displaySubs) { idx, sub ->
            val isSelected = sub.id == selectedSubtitle.id
            DrawerSelectionRow(
                title = sub.label,
                meta = sub.language?.takeIf { it.isNotBlank() && !it.equals(sub.label, ignoreCase = true) },
                isSelected = isSelected,
                onClick = { onSelectSubtitle(sub) }
            )
        }

        item {
            OnlineSubtitleSearchSection(
                selectedLanguage = subtitleSearchLanguage,
                onSelectLanguage = onSelectSubtitleSearchLanguage,
                isSearching = isSearchingExternalSubtitles,
                onSearch = onSearchExternalSubtitles
            )
        }

        item {
            LocalSubtitlePickerButton(onClick = onPickLocalSubtitle)
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Text(
                text = "Subtitle timing",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Dimens.spacing20),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Delay: ${subtitleOffsetMs}ms",
                    style = PlayerTokens.RowTitle.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .playerPressable(role = Role.Button, onClickLabel = "-50ms", onClick = { onAdjustSubtitleOffset(-50L) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.chipHeight)
                                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "-50ms", style = PlayerTokens.PillText, maxLines = 1, softWrap = false)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .playerPressable(role = Role.Button, onClickLabel = "+50ms", onClick = { onAdjustSubtitleOffset(50L) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.chipHeight)
                                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "+50ms", style = PlayerTokens.PillText, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20)
                    .height(HairlineWidth)
                    .background(EuthopiarColors.HairlineDivider)
            )
        }
    }
}

@Composable
private fun InPlayerSubtitleStyleSection(
    subtitleSizeSp: Int,
    subtitleColor: String,
    subtitleBackgroundEnabled: Boolean,
    subtitleOutline: Boolean,
    onApplySubtitlePreset: (SubtitlePreset) -> Unit,
    onSetSubtitleSize: (Int) -> Unit,
    onSetSubtitleColor: (String) -> Unit,
    onSetSubtitleBackground: (Boolean) -> Unit,
    onSetSubtitleOutline: (Boolean) -> Unit
) {
    val activePreset = SubtitlePreset.matchingPreset(
        sizeSp = subtitleSizeSp,
        color = subtitleColor,
        backgroundEnabled = subtitleBackgroundEnabled,
        outline = subtitleOutline
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Text(
            text = "Caption appearance",
            style = PlayerTokens.SectionLabel
        )

        // Presets strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            SubtitlePreset.entries.forEach { preset ->
                val isSelected = activePreset == preset
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .playerPressable(
                            isWhiteElement = isSelected,
                            role = Role.Button,
                            onClickLabel = "${preset.label} preset",
                            onClick = { onApplySubtitlePreset(preset) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.chipHeight)
                            .clip(PlayerTokens.RadiusPill)
                            .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                            color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Font size stepper row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Text size",
                style = PlayerTokens.RowTitle
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .playerPressable(
                            role = Role.Button,
                            onClickLabel = "Decrease caption size",
                            onClick = { onSetSubtitleSize((subtitleSizeSp - 2).coerceIn(12, 34)) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.chipHeight)
                            .videoOverlayGlass(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "−", style = PlayerTokens.PillText, color = Color.White)
                    }
                }
                Text(
                    text = "${subtitleSizeSp}sp",
                    style = PlayerTokens.Timecode,
                    color = Color.White
                )
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .playerPressable(
                            role = Role.Button,
                            onClickLabel = "Increase caption size",
                            onClick = { onSetSubtitleSize((subtitleSizeSp + 2).coerceIn(12, 34)) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.chipHeight)
                            .videoOverlayGlass(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "+", style = PlayerTokens.PillText, color = Color.White)
                    }
                }
            }
        }

        // Caption Color row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            listOf(
                "WHITE" to "White",
                "YELLOW" to "Yellow",
                "CYAN" to "Cyan",
                "GREEN" to "Green"
            ).forEach { (code, label) ->
                val isSelected = subtitleColor.equals(code, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .playerPressable(
                            isWhiteElement = isSelected,
                            role = Role.Button,
                            onClickLabel = "Caption color $label",
                            onClick = { onSetSubtitleColor(code) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.chipHeight)
                            .clip(PlayerTokens.RadiusPill)
                            .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                            color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Dark box & Outline toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            listOf(
                Triple("Dark box", subtitleBackgroundEnabled) { onSetSubtitleBackground(!subtitleBackgroundEnabled) },
                Triple("Outline", subtitleOutline) { onSetSubtitleOutline(!subtitleOutline) }
            ).forEach { (label, active, onToggle) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .playerPressable(
                            isWhiteElement = active,
                            role = Role.Button,
                            onClickLabel = "Toggle $label",
                            onClick = onToggle
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.chipHeight)
                            .clip(PlayerTokens.RadiusPill)
                            .background(if (active) Color.White else PlayerTokens.VideoOverlayGlassBase)
                            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (active) "$label: On" else "$label: Off",
                            style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                            color = if (active) PlayerTokens.LabelDark else Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private val SUBDL_LANGUAGE_OPTIONS = listOf(
    "en" to "English",
    "hi" to "Hindi",
    "en,hi" to "EN + HI",
    "all" to "All",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "ar" to "Arabic",
    "ja" to "Japanese",
    "ko" to "Korean",
    "pt" to "Portuguese",
    "tr" to "Turkish",
    "id" to "Indonesian",
    "it" to "Italian"
)

/**
 * Shared SubDL language selector strip + Search Online Subtitles action button.
 */
@Composable
private fun OnlineSubtitleSearchSection(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    isSearching: Boolean,
    onSearch: () -> Unit
) {
    val normalizedSelected = selectedLanguage.trim().lowercase().ifBlank { "en" }
    val selectedLabel = SUBDL_LANGUAGE_OPTIONS.firstOrNull { it.first == normalizedSelected }?.second
        ?: normalizedSelected.uppercase()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing8, bottom = Dimens.spacing4)
    ) {
        Text(
            text = "SubDL language",
            style = PlayerTokens.SectionLabel,
            modifier = Modifier.padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing4)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.spacing20, vertical = Dimens.spacing4),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            items(SUBDL_LANGUAGE_OPTIONS, key = { it.first }) { (code, label) ->
                val isSelected = code == normalizedSelected
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(PlayerTokens.RadiusPill)
                        .playerPressable(
                            role = Role.RadioButton,
                            onClickLabel = "Subtitles in $label",
                            onClick = { onSelectLanguage(code) }
                        )
                        .tvFocusable(shape = PlayerTokens.RadiusPill)
                        .then(
                            if (isSelected) {
                                Modifier.background(Color.White, PlayerTokens.RadiusPill)
                            } else {
                                Modifier.videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                            }
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = PlayerTokens.PillText.copy(fontSize = 12.sp),
                        color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        val searchSubPressState = rememberLiquidPressState()
        val searchSubPressProgress = animateLiquidPressProgress(searchSubPressState.isPressed)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.buttonHeight)
                    .playerPressable(
                        pressState = searchSubPressState,
                        role = Role.Button,
                        onClickLabel = "Search $selectedLabel Subtitles Online",
                        onClick = onSearch
                    )
                    .tvFocusable(shape = PlayerTokens.RadiusPill)
                    .videoOverlayGlass(
                        shape = PlayerTokens.RadiusPill,
                        pressState = searchSubPressState,
                        pressProgress = searchSubPressProgress
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSearching) {
                    BufferingSpinnerArc(modifier = Modifier.size(Dimens.iconM))
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_player_subtitles),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                        Text(
                            text = "Search $selectedLabel Subtitles",
                            style = PlayerTokens.PillText,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Liquid Glass button to browse and load local `.srt`, `.ass`, `.ssa`, or `.vtt` files.
 */
@Composable
private fun LocalSubtitlePickerButton(
    onClick: () -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(pressState.isPressed)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing4)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.buttonHeight)
                .playerPressable(
                    pressState = pressState,
                    role = Role.Button,
                    onClickLabel = "Load Local Subtitle (.srt / .ass)",
                    onClick = onClick
                )
                .tvFocusable(shape = PlayerTokens.RadiusPill)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusPill,
                    pressState = pressState,
                    pressProgress = pressProgress
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Icon(
                    imageVector = ByngeIcons.FolderOpen,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconM)
                )
                Text(
                    text = "Load Local File (.srt / .ass)",
                    style = PlayerTokens.PillText,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Video Quality Tab Content.
 */
@Composable
private fun QualityTabContent(
    qualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption,
    onSelectQuality: (VideoQualityOption) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        item {
            Text(
                text = "Resolution",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(qualities) { idx, q ->
            val isSelected = q.id == selectedQuality.id
            val (iconRes, cleanTitle) = resolveQualityFullTitle(q)
            val metaText = when {
                (q.id == "auto" || q.isAuto) && (q.height ?: 0) <= 0 -> "Dynamically adapts to bandwidth"
                q.bitrate != null && q.bitrate > 0 -> "${q.bitrate / 1000} kbps"
                q.height != null -> "${q.height}p video stream"
                else -> null
            }
            DrawerSelectionRow(
                title = cleanTitle,
                meta = metaText,
                isSelected = isSelected,
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = if (isSelected) Color.White else EuthopiarColors.TextWhite72,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                },
                onClick = { onSelectQuality(q) }
            )
        }
    }
}

/**
 * Playback Speed Tab Content.
 */
@Composable
private fun SpeedTabContent(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit
) {
    val speeds = listOf(
        0.5f to "0.5x",
        0.75f to "0.75x",
        1.0f to "1.0x (Normal)",
        1.25f to "1.25x",
        1.5f to "1.5x",
        2.0f to "2.0x"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        item {
            Text(
                text = "Playback speed",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(speeds) { idx, (spd, label) ->
            val isSelected = playbackSpeed == spd
            DrawerSelectionRow(
                title = label,
                meta = null,
                isSelected = isSelected,
                onClick = { onSelectSpeed(spd) }
            )
        }
    }
}

/**
 * Sleep Timer Tab Content.
 */
@Composable
private fun SleepTimerTabContent(
    selectedSleepTimer: SleepTimerOption,
    sleepTimerRemainingSeconds: Int?,
    onSelectSleepTimer: (SleepTimerOption) -> Unit
) {
    val options: List<Pair<SleepTimerOption, String>> = listOf(
        SleepTimerOption.OFF to "Off",
        SleepTimerOption.MIN_15 to "15 minutes",
        SleepTimerOption.MIN_30 to "30 minutes",
        SleepTimerOption.MIN_45 to "45 minutes",
        SleepTimerOption.MIN_60 to "60 minutes",
        SleepTimerOption.END_OF_EPISODE to "End of episode"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Dimens.spacing8, bottom = 36.dp)
    ) {
        item {
            Text(
                text = "Sleep timer",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(options) { idx, (opt, label) ->
            val isSelected = selectedSleepTimer == opt
            val meta = if (isSelected && sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0) {
                "${sleepTimerRemainingSeconds / 60}m remaining"
            } else null

            DrawerSelectionRow(
                title = label,
                meta = meta,
                isSelected = isSelected,
                onClick = { onSelectSleepTimer(opt) }
            )
        }
    }
}

/**
 * Player Settings Panel Content.
 */
@Composable
private fun PlayerSettingsPanelContent(
    aspectRatioMode: AspectRatioMode,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    videoDecoderMode: VideoDecoderMode,
    activeVideoDecoderName: String?,
    onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit,
    onOpenSleepTimer: () -> Unit,
    isPipSupported: Boolean,
    onEnterPip: () -> Unit,
    onLockScreen: () -> Unit,
    seekIntervalSeconds: Int,
    onSelectSeekInterval: (Int) -> Unit,
    smartFailoverEnabled: Boolean,
    onToggleSmartFailover: (Boolean) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit,
    isNightModeDrcEnabled: Boolean,
    onToggleNightModeDrc: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Playback preferences",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }

        // Aspect Ratio Mode Segmented Row
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Aspect Ratio",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = "Adjust video frame scaling and crop",
                    style = PlayerTokens.RowMeta
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    val modes = listOf(
                        AspectRatioMode.FIT to "Fit",
                        AspectRatioMode.ZOOM to "Fill",
                        AspectRatioMode.STRETCH to "Stretch"
                    )
                    modes.forEach { (mode, label) ->
                        val isSelected = aspectRatioMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .tvFocusable(shape = PlayerTokens.RadiusPill)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    onClick = { onSelectAspectRatio(mode) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Video Decoder Mode (Auto / HW / SW)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Video Decoder",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                val activeCodecLabel = VideoDecoderSelectorPolicy.describeActiveDecoder(activeVideoDecoderName)
                val decoderHint = when {
                    activeCodecLabel != null -> "Active: $activeCodecLabel"
                    videoDecoderMode == VideoDecoderMode.SOFTWARE -> "Software decoding (best compatibility for downloads)"
                    videoDecoderMode == VideoDecoderMode.HARDWARE -> "Hardware acceleration (lower battery usage)"
                    else -> "Hardware preferred with automatic SW fallback"
                }
                Text(
                    text = decoderHint,
                    style = PlayerTokens.RowMeta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    val decoderOptions = listOf(
                        VideoDecoderMode.AUTO to "Auto",
                        VideoDecoderMode.HARDWARE to "HW",
                        VideoDecoderMode.SOFTWARE to "SW"
                    )
                    decoderOptions.forEach { (mode, label) ->
                        val isSelected = videoDecoderMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    role = Role.Button,
                                    onClickLabel = mode.label,
                                    onClick = { onSelectVideoDecoderMode(mode) }
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Seek Interval
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Double Tap Seek Interval",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = "Number of seconds to skip on double tap",
                    style = PlayerTokens.RowMeta
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        val isSelected = seekIntervalSeconds == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .tvFocusable(shape = PlayerTokens.RadiusPill)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    onClick = { onSelectSeekInterval(sec) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Failover Toggle
        item {
            DrawerActionToggleRow(
                title = "Smart Source Failover",
                subtitle = "Automatically switches to backup server if current stream stalls",
                checked = smartFailoverEnabled,
                onCheckedChange = onToggleSmartFailover
            )
        }

        // Section: Controls & display
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Controls & display",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        item {
            DrawerSelectionRow(
                title = "Lock Screen Gestures",
                meta = "Disables on-screen taps and gestures",
                isSelected = false,
                onClick = onLockScreen
            )
        }

        item {
            DrawerSelectionRow(
                title = "Sleep Timer",
                meta = "Schedule playback shutdown",
                isSelected = false,
                onClick = onOpenSleepTimer
            )
        }

        if (isPipSupported) {
            item {
                DrawerSelectionRow(
                    title = "Picture-in-Picture",
                    meta = "Continue watching in a floating window",
                    isSelected = false,
                    onClick = onEnterPip
                )
            }
        }

        // Section: Audio enhancements
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Audio enhancements",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        item {
            ResponsiveDialogueBoostControl(
                selectedLevel = dialogueBoostLevel,
                onSelectLevel = onSelectDialogueBoost
            )
        }

        item {
            DrawerActionToggleRow(
                title = "Night Mode DRC",
                subtitle = "Normalizes sudden loud sound effects",
                checked = isNightModeDrcEnabled,
                onCheckedChange = onToggleNightModeDrc
            )
        }
    }
}

/**
 * Toggle Row for Side Panel settings.
 */
@Composable
private fun DrawerActionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .playerPressable(
                    role = Role.Switch,
                    onClickLabel = title,
                    onClick = { onCheckedChange(!checked) }
                )
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = PlayerTokens.RowTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = subtitle,
                    style = PlayerTokens.RowMeta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(Dimens.spacing16))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PlayerTokens.LabelDark,
                    checkedTrackColor = Color.White,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.60f),
                    uncheckedTrackColor = PlayerTokens.VideoOverlayGlassBase,
                    uncheckedBorderColor = Color.White.copy(alpha = 0.20f)
                )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .height(HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

/**
 * Hairline-divided row with 20 dp solid white circle with dark check for active items.
 */
@Composable
private fun DrawerSelectionRow(
    title: String,
    meta: String?,
    isSelected: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .playerPressable(
                role = Role.Button,
                onClickLabel = title,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(Dimens.spacing16))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = PlayerTokens.RowTitle.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!meta.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = meta,
                        style = PlayerTokens.RowMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing16))

            // Reserved 20 dp slot
            Box(
                modifier = Modifier.size(PlayerTokens.SizeCheckCircle),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeCheckCircle)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = PlayerTokens.LabelDark,
                            modifier = Modifier.size(PlayerTokens.IconCheck)
                        )
                    }
                }
            }
        }

        // 0.5 dp hairline divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .height(HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

/**
 * Responsive 3-Tier Segmented Control for Dialogue Clarity Boost (Section 3.5).
 */
@Composable
fun ResponsiveDialogueBoostControl(
    selectedLevel: DialogueBoostLevel,
    onSelectLevel: (DialogueBoostLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthDp = configuration.screenWidthDp.toFloat()
    val drawerWidthDp = PlayerMotionMath.calculateDrawerWidth(screenWidthDp)
    val fontScale = density.fontScale.coerceIn(0.85f, 2.0f)
    val buttonWidthDp = PlayerMotionMath.calculateButtonWidth(drawerWidthDp, numButtons = 4)
    val tier = PlayerMotionMath.determineSegmentedControlTier(buttonWidthDp, fontScale)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dialogue Clarity Boost",
                style = PlayerTokens.RowTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
            )
            if (tier == PlayerMotionMath.SegmentedControlTier.TIER_3_NUMERIC_BADGE) {
                Text(
                    text = selectedLevel.label,
                    style = PlayerTokens.RowMeta.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing4))
        Text(
            text = "Enhances vocal frequencies for clearer speech",
            style = PlayerTokens.RowMeta
        )
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
        ) {
            val levels = DialogueBoostLevel.values()
            levels.forEach { level ->
                val isSelected = selectedLevel == level
                val (line1, line2) = when (tier) {
                    PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to "0 dB"
                        DialogueBoostLevel.LOW -> "Low" to "+3 dB"
                        DialogueBoostLevel.MEDIUM -> "Medium" to "+6 dB"
                        DialogueBoostLevel.HIGH -> "High" to "+8 dB"
                    }
                    PlayerMotionMath.SegmentedControlTier.TIER_2_COMPACT_MICRO -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to "—"
                        DialogueBoostLevel.LOW -> "Low" to "+3dB"
                        DialogueBoostLevel.MEDIUM -> "Med" to "+6dB"
                        DialogueBoostLevel.HIGH -> "High" to "+8dB"
                    }
                    PlayerMotionMath.SegmentedControlTier.TIER_3_NUMERIC_BADGE -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to null
                        DialogueBoostLevel.LOW -> "1" to null
                        DialogueBoostLevel.MEDIUM -> "2" to null
                        DialogueBoostLevel.HIGH -> "3" to null
                    }
                }

                val buttonHeight = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 44.dp else Dimens.spacing40

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .tvFocusable(shape = PlayerTokens.RadiusPill)
                        .playerPressable(
                            isWhiteElement = isSelected,
                            onClick = { onSelectLevel(level) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(buttonHeight)
                            .clip(PlayerTokens.RadiusPill)
                            .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                        contentAlignment = Alignment.Center
                    ) {
                        if (line2 != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = line1,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 12.sp else 11.sp,
                                        lineHeight = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 14.sp else 13.sp,
                                        fontFeatureSettings = "tnum",
                                        color = if (isSelected) PlayerTokens.LabelDark else Color.White
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = line2,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontFeatureSettings = "tnum",
                                        color = if (isSelected) PlayerTokens.LabelDark.copy(alpha = 0.75f) else EuthopiarColors.TextWhite72
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            Text(
                                text = line1,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum",
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White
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
}
