package com.bynge.ui.settings.pages

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.bynge.ui.theme.SubtitleColors
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bynge.ui.components.EuthopiarGlassDialog
import com.bynge.ui.settings.components.*
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppGlassTypography
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.ShapeL
import com.bynge.ui.theme.ShapeM
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Subtitle color options helper.
 */
private fun resolveSubtitleColor(colorName: String): Color {
    return when (colorName.uppercase()) {
        "YELLOW" -> SubtitleColors.Yellow
        "CYAN" -> SubtitleColors.Cyan
        "GREEN" -> SubtitleColors.Green
        else -> SubtitleColors.White
    }
}

/**
 * Redesigned "Playback" Settings Screen (formerly "Playback & Subtitles").
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Playback").
 * - Upgraded "LIVE CINEMA & CAPTION STAGE" preview card:
 *   - Architectural glass container with resolution badge and GPU HW ACCEL indicator (monochrome glass chips).
 *   - Live caption viewport centered with sample dialogue reacting live to size, color, background box, and shadow outline.
 *   - Bottom telemetry with 2dp animated buffer meter and live seek readout chip.
 * - Section 1: STREAMING & QUALITY with Frosted Glass Dropdowns, Monochrome Segmented Buffer Row, and HW Acceleration toggle.
 * - Section 2: CONTROLS & AUTOMATIONS with Seek Interval popover, Auto-play toggle, Custom Glass Steppers, and smooth auto-skip sub-rows.
 * - Section 3: SUBTITLES & CAPTIONS with font size stepper, color dropdown with swatches, and high-contrast toggles.
 * - Bottom "Reset playback defaults" glass pill wired to shared Glass Confirmation Dialog.
 * - 100% monochrome design language, 98% press scale on all interactive elements.
 */
@Composable
fun PlaybackSettingsPage(
    onBack: () -> Unit,
    viewModel: PlaybackSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    val defaultQuality by viewModel.defaultQuality.collectAsState()
    val autoPlayNext by viewModel.autoPlayNext.collectAsState()
    val autoSkipIntro by viewModel.autoSkipIntro.collectAsState()
    val skipIntroDuration by viewModel.skipIntroDuration.collectAsState()
    val skipOutroDuration by viewModel.skipOutroDuration.collectAsState()
    val countdownDuration by viewModel.countdownDuration.collectAsState()
    val seekInterval by viewModel.seekInterval.collectAsState()
    val subtitleSize by viewModel.subtitleSize.collectAsState()
    val subtitleBgEnabled by viewModel.subtitleBgEnabled.collectAsState()
    val subtitleColor by viewModel.subtitleColor.collectAsState()
    val subtitleOutline by viewModel.subtitleOutline.collectAsState()
    val externalSubtitlesEnabled by viewModel.externalSubtitlesEnabled.collectAsState()
    val bufferSizeMb by viewModel.bufferSizeMb.collectAsState()
    val hardwareAccel by viewModel.hardwareAcceleration.collectAsState()
    val smartFailover by viewModel.smartFailover.collectAsState()
    val audioPassthrough by viewModel.audioPassthrough.collectAsState()
    val p2pStreamsEnabled by viewModel.p2pStreamsEnabled.collectAsState()

    var showResetDialog by remember { mutableStateOf(false) }

    val qualityOptions = remember {
        listOf(
            PopoverOption("Auto", "Auto", "Adaptive resolution based on connection"),
            PopoverOption("1080p", "1080p FHD", "High-definition for Wi-Fi"),
            PopoverOption("720p", "720p HD", "Balanced for data saving"),
            PopoverOption("480p", "480p SD", "Low bandwidth on mobile")
        )
    }

    val seekOptions = remember {
        listOf(
            PopoverOption(5, "5 Seconds", "Precise scrub for short jumps"),
            PopoverOption(10, "10 Seconds", "Default double-tap jump"),
            PopoverOption(15, "15 Seconds", "Quick scene skip"),
            PopoverOption(30, "30 Seconds", "Extended jump")
        )
    }

    val colorOptions = remember {
        listOf(
            PopoverOption("WHITE", "White", "Classic clean subtitle", SubtitleColors.White),
            PopoverOption("YELLOW", "Yellow", "High-contrast cinema standard", SubtitleColors.Yellow),
            PopoverOption("CYAN", "Cyan", "Modern high-visibility blue", SubtitleColors.Cyan),
            PopoverOption("GREEN", "Green", "Retro high-contrast tint", SubtitleColors.Green)
        )
    }

    val bufferOptions = remember { listOf(25, 50, 75, 100) }

    SettingsScaffold(
        title = "Playback",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Top Preview Card — Essential Stream & Caption Preview
        LiveCinemaCaptionStageCard(
            quality = defaultQuality,
            autoPlayNext = autoPlayNext,
            autoSkipIntro = autoSkipIntro,
            subtitleSize = subtitleSize,
            subtitleColorName = subtitleColor,
            subtitleBgEnabled = subtitleBgEnabled,
            subtitleOutline = subtitleOutline,
            hazeState = hazeState
        )

        // Section 1: Streaming & Automations
        OpenSettingsSectionHeader(title = "Streaming & Automations")

        // 1. Default Stream Quality Row
        OpenSettingsRow(
            title = "Default stream quality",
            subtitle = "Preferred video resolution when playback begins",
            trailingContent = {
                FrostedGlassDropdown(
                    options = qualityOptions,
                    selected = defaultQuality,
                    onSelected = { viewModel.setDefaultQuality(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 2. Auto-Play Next Episode Row
        OpenSettingsToggleRow(
            title = "Auto-play next episode",
            subtitle = "Plays the subsequent chapter automatically",
            checked = autoPlayNext,
            onCheckedChange = { viewModel.setAutoPlayNext(it) },
            hazeState = hazeState
        )

        // 3. Auto-Skip Intro Row
        OpenSettingsToggleRow(
            title = "Auto-skip intro",
            subtitle = "Jumps past opening sequence automatically",
            checked = autoSkipIntro,
            onCheckedChange = { viewModel.setAutoSkipIntro(it) },
            hazeState = hazeState
        )

        // Section 2: Subtitles & Captions
        OpenSettingsSectionHeader(title = "Subtitles & Captions")

        // 1. Caption Font Size Row
        OpenSettingsRow(
            title = "Caption font size",
            subtitle = "Display scale for dialogue text",
            trailingContent = {
                CustomGlassStepper(
                    value = subtitleSize,
                    unit = "sp",
                    onValueChange = { viewModel.setSubtitleSize(it) },
                    min = 12,
                    max = 34,
                    step = 2,
                    hazeState = hazeState
                )
            }
        )

        // 2. Subtitle Color Row
        OpenSettingsRow(
            title = "Subtitle color",
            subtitle = "Text foreground hue for closed captions",
            trailingContent = {
                FrostedGlassDropdown(
                    options = colorOptions,
                    selected = subtitleColor.uppercase(),
                    onSelected = { viewModel.setSubtitleColor(it) },
                    hazeState = hazeState,
                    popoverWidth = 230.dp
                )
            }
        )

        // 3. Dark Background Box Row
        OpenSettingsToggleRow(
            title = "Dark background box",
            subtitle = "Draws high-contrast pill behind caption lines",
            checked = subtitleBgEnabled,
            onCheckedChange = { viewModel.setSubtitleBgEnabled(it) },
            hazeState = hazeState
        )

        // 4. Text Edge Outline Row
        OpenSettingsToggleRow(
            title = "Text edge outline",
            subtitle = "Adds drop shadow and outline around caption text",
            checked = subtitleOutline,
            onCheckedChange = { viewModel.setSubtitleOutline(it) },
            hazeState = hazeState
        )

        // 5. External Online Subtitles Row
        OpenSettingsToggleRow(
            title = "External online subtitles",
            subtitle = "Auto-downloads OpenSubtitles & SubDL matching tracks",
            checked = externalSubtitlesEnabled,
            onCheckedChange = { viewModel.setExternalSubtitlesEnabled(it) },
            hazeState = hazeState
        )
    }
}

/**
 * Cinema Viewport Glass Card — "LIVE CINEMA & CAPTION STAGE"
 */
@Composable
private fun LiveCinemaCaptionStageCard(
    quality: String,
    autoPlayNext: Boolean,
    autoSkipIntro: Boolean,
    subtitleSize: Int,
    subtitleColorName: String,
    subtitleBgEnabled: Boolean,
    subtitleOutline: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val activeColor = remember(subtitleColorName) { resolveSubtitleColor(subtitleColorName) }
    val accent = com.bynge.ui.theme.LocalByngeAccentColor.current

    // Caption background box alpha
    val captionBgAlpha by animateFloatAsState(
        targetValue = if (subtitleBgEnabled) 0.72f else 0.0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter),
        label = "captionBgAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeL)
            .background(EuthopiarColors.SurfaceLow)
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
            .padding(Dimens.spacing16)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            // Top Telemetry Row: Stream Quality + Auto-Play indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsMetadataChip(
                    text = if (quality == "Auto") "Quality: Auto" else "Quality: $quality",
                    hazeState = hazeState
                )

                SettingsMetadataChip(
                    text = if (autoPlayNext) "Auto-Play On" else "Auto-Play Off",
                    hazeState = hazeState
                )
            }

            // Center Live Caption Viewport (80-112dp height, 12dp radius, dark cinema frame)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 112.dp)
                    .clip(ShapeM)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .border(
                        Dimens.HairlineWidth,
                        EuthopiarColors.HairlineDividerSubtle,
                        ShapeM
                    )
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = captionBgAlpha))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "\"I'm going to make him an offer he can't refuse.\"",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = subtitleSize.coerceIn(12, 34).sp,
                            lineHeight = (subtitleSize + 4).coerceIn(16, 38).sp,
                            textAlign = TextAlign.Center,
                            color = activeColor,
                            shadow = if (subtitleOutline) {
                                Shadow(
                                    color = Color.Black.copy(alpha = 0.90f),
                                    offset = Offset(2f, 2f),
                                    blurRadius = 4f
                                )
                            } else null
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Bottom Row: Captions style + Auto-Skip state (matching controls on this page)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                    Text(
                        text = "Captions · ${subtitleSize}sp ${subtitleColorName.lowercase().replaceFirstChar { it.uppercase() }}",
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.TextWhite82
                        ).tabularNumbers()
                    )
                }

                Text(
                    text = if (autoSkipIntro) "Intro Skip On" else "Intro Skip Off",
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = if (autoSkipIntro) accent else EuthopiarColors.TextWhite54
                    )
                )
            }
        }
    }
}
