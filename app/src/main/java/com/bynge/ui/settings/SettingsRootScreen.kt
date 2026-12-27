package com.bynge.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bynge.data.profile.ProfileManager
import com.bynge.ui.components.tvFocusable
import com.bynge.ui.profile.AvatarWithThinRing
import com.bynge.ui.profile.ProfileGlassChip
import com.bynge.ui.profile.ProfileGlassPill
import com.bynge.ui.profile.ProfileManagementSheet
import com.bynge.ui.profile.SettingsHairlineRow
import com.bynge.ui.settings.components.settingsPressable
import com.bynge.ui.settings.models.SettingsCategory
import com.bynge.ui.settings.models.SettingsPage
import com.bynge.ui.settings.models.isVisibleFor
import com.bynge.ui.settings.search.SettingsSearchBar
import com.bynge.ui.settings.search.getAllSettingsSearchEntries
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.AppGlassTypography
import com.bynge.ui.theme.AppTypography
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.GoldAccent
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.ShapeCard
import com.bynge.ui.theme.ShapeM
import com.bynge.ui.theme.gpuStaggeredEntrance
import com.bynge.ui.theme.rememberCenteredContentPadding
import com.bynge.ui.theme.tabularNumbers

@Composable
fun SettingsRootScreen(
    onNavigateToPage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profileManager = remember { ProfileManager.getInstance(context) }
    val activeProfile by profileManager.activeProfile.collectAsState()
    val tvManager = remember { com.bynge.data.tv.TvCompanionManager.getInstance(context) }
    val tvConnectionState by tvManager.connectionState.collectAsState()
    val tvConnectedDevice by tvManager.connectedTv.collectAsState()
    val tvSavedDevice by tvManager.savedTv.collectAsState()
    val prefs = remember(context) { com.bynge.data.preferences.PreferencesRepository.getInstance(context) }
    val developerUnlocked by prefs.developerOptionsEnabled.collectAsState(initial = false)

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    var showProfileSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val allSearchEntries = remember { getAllSettingsSearchEntries() }
    val filteredSearchEntries = remember(searchQuery, activeProfile, developerUnlocked) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            val q = searchQuery.trim().lowercase()
            allSearchEntries.filter { entry ->
                entry.page.isVisibleFor(activeProfile, developerUnlocked) && entry.searchableText.contains(q)
            }
        }
    }

    // One-shot GPU entrance tracking across scroll/subpage returns
    val revealedKeys = remember { mutableSetOf<Any>() }
    var hasAnimatedHeader by rememberSaveable { mutableStateOf(false) }
    var headerTriggered by remember { mutableStateOf(hasAnimatedHeader || reduceMotion) }

    LaunchedEffect(Unit) {
        if (!hasAnimatedHeader && !reduceMotion) {
            headerTriggered = true
            hasAnimatedHeader = true
        }
    }

    val headerAlpha by animateFloatAsState(
        targetValue = if (headerTriggered || hasAnimatedHeader || reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "headerAlpha"
    )
    val headerTranslationY by animateFloatAsState(
        targetValue = if (headerTriggered || hasAnimatedHeader || reduceMotion) 0f else 10f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "headerTranslationY"
    )

    val backgroundColor = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    val navLayout = LocalNavigationLayout.current
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = if (navLayout.hasBottomNav) {
        Dimens.bottomClearanceFloating + Dimens.spacing40 + navBarBottomInset
    } else {
        Dimens.spacing32 + navBarBottomInset
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .then(
                if (!isAmoled) {
                    Modifier.drawBehind {
                        val maxDim = maxOf(size.width, size.height)
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to EuthopiarColors.AmbientIndigo.copy(alpha = 0.14f),
                                0.45f to EuthopiarColors.AmbientIndigo.copy(alpha = 0.06f),
                                0.80f to Color.Transparent,
                                center = Offset(size.width * 0.90f, size.height * 0.15f),
                                radius = maxDim * 0.90f
                            )
                        )
                    }
                } else Modifier
            )
    ) {
        val centeredPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxContentWidth,
            bottom = listBottomPadding
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = centeredPadding
        ) {
            // 1. Headline "Settings"
            item(key = "header_title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = Dimens.spacing20)
                        .padding(top = Dimens.spacing24, bottom = Dimens.spacing16)
                        .graphicsLayer {
                            alpha = headerAlpha
                            translationY = headerTranslationY * density
                        }
                ) {
                    Text(
                        text = "Settings",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 38.sp,
                            lineHeight = 40.sp,
                            letterSpacing = (-0.8).sp,
                            color = EuthopiarColors.TextWhite96
                        ),
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            // 2. Search Field
            item(key = "header_search") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20)
                        .padding(bottom = Dimens.spacing20)
                        .graphicsLayer {
                            alpha = headerAlpha
                            translationY = headerTranslationY * density
                        }
                ) {
                    SettingsSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it }
                    )
                }
            }

            // Search Results Mode
            if (searchQuery.isNotBlank()) {
                if (filteredSearchEntries.isEmpty()) {
                    item(key = "search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing48),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "No matching settings",
                                style = AppTypography.titleSmall.copy(color = EuthopiarColors.TextWhite96),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing8))

                            Text(
                                text = "Try searching for playback, card scale, or plugins",
                                style = AppGlassTypography.caption,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    items(filteredSearchEntries, key = { "search_${it.id}" }) { entry ->
                        Box(modifier = Modifier.animateItem()) {
                            Column {
                                SettingsHairlineRow(
                                    title = entry.title,
                                    subtitle = "${entry.page.title}: ${entry.description}",
                                    icon = entry.icon,
                                    onClick = {
                                        searchQuery = ""
                                        onNavigateToPage(entry.page.route)
                                    }
                                )
                                SettingsRowHairline()
                            }
                        }
                    }
                }
            } else {
                // Normal Hub Categories Mode

                // 3. BYNGE Profile Identity Bento Card
                item(key = "account_row") {
                    val accent = com.bynge.ui.theme.LocalByngeAccentColor.current
                    val profileCardBg = if (isAmoled) {
                        Color.White.copy(alpha = 0.03f)
                    } else {
                        Color.White.copy(alpha = 0.052f)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20)
                            .padding(bottom = Dimens.spacing20)
                            .gpuStaggeredEntrance(
                                key = "account_row",
                                index = 0,
                                revealedKeys = revealedKeys
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeCard)
                                .background(profileCardBg)
                                .border(
                                    width = EuthopiarGlassTokens.HairlineWidth,
                                    color = accent.copy(alpha = 0.24f),
                                    shape = ShapeCard
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .settingsPressable(
                                        scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                        role = Role.Button,
                                        onClickLabel = "Switch or manage accounts",
                                        onClick = { showProfileSheet = true }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16)
                                    .tvFocusable(shape = ShapeCard),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarWithThinRing(
                                    avatarId = activeProfile.avatarId,
                                    avatarSize = 50.dp,
                                    ringGap = Dimens.spacing4,
                                    ringBorderWidth = 1.dp,
                                    ringColor = accent.copy(alpha = 0.65f)
                                )

                                Spacer(modifier = Modifier.width(Dimens.spacing16))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                    ) {
                                        Text(
                                            text = activeProfile.name,
                                            style = AppTypography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                color = EuthopiarColors.TextWhite96
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )

                                        ProfileGlassChip(
                                            text = if (activeProfile.isKids) "Kids" else activeProfile.type.displayName,
                                            showLockIcon = activeProfile.isPinLocked
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(Dimens.spacing4))

                                    Text(
                                        text = "Manage or switch profile",
                                        style = AppGlassTypography.caption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(Dimens.spacing12))

                                ProfileGlassPill(
                                    text = "Switch",
                                    onClick = { showProfileSheet = true },
                                    visualHeight = 32.dp,
                                    horizontalPadding = Dimens.spacing16,
                                    fontSize = 13
                                )
                            }
                        }
                    }
                }

                // 4. Bento Settings Groups

                // Group 1: Watch & Look
                item(key = "group_general_header") {
                    SettingsSectionHeader(title = SettingsCategory.General.title)
                }

                item(key = "row_playback") {
                    BentoSettingsTile(
                        title = SettingsPage.Playback.title,
                        subtitle = SettingsPage.Playback.subtitle,
                        icon = SettingsPage.Playback.icon,
                        index = 2,
                        revealedKeys = revealedKeys,
                        onClick = { onNavigateToPage(SettingsPage.Playback.route) }
                    )
                }

                item(key = "row_appearance") {
                    BentoSettingsTile(
                        title = SettingsPage.Appearance.title,
                        subtitle = SettingsPage.Appearance.subtitle,
                        icon = SettingsPage.Appearance.icon,
                        index = 3,
                        revealedKeys = revealedKeys,
                        onClick = { onNavigateToPage(SettingsPage.Appearance.route) }
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                }

                // Group 2: Ecosystem & Plugins (Hidden for Kids)
                if (SettingsPage.Plugins.isVisibleFor(activeProfile, developerUnlocked)) {
                    item(key = "group_ecosystem_header") {
                        SettingsSectionHeader(title = SettingsCategory.Ecosystem.title)
                    }

                    item(key = "row_integrations") {
                        BentoSettingsTile(
                            title = SettingsPage.Integrations.title,
                            subtitle = SettingsPage.Integrations.subtitle,
                            icon = SettingsPage.Integrations.icon,
                            index = 4,
                            revealedKeys = revealedKeys,
                            onClick = { onNavigateToPage(SettingsPage.Integrations.route) }
                        )
                    }

                    item(key = "row_plugins") {
                        val rowDensity = LocalDensity.current
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coordinates ->
                                    val bounds = coordinates.boundsInRoot()
                                    val radiusPx = with(rowDensity) { 18.dp.toPx() }
                                    com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.reportTarget(
                                        step = com.bynge.ui.walkthrough.WalkthroughStep.STEP_2_PLUGINS_TILE,
                                        bounds = bounds,
                                        cornerRadiusPx = radiusPx,
                                        isInteractive = false
                                    )
                                }
                        ) {
                            BentoSettingsTile(
                                title = SettingsPage.Plugins.title,
                                subtitle = SettingsPage.Plugins.subtitle,
                                icon = SettingsPage.Plugins.icon,
                                index = 5,
                                revealedKeys = revealedKeys,
                                onClick = {
                                    com.bynge.ui.walkthrough.WalkthroughCoordinator.instance.onTargetTapped(
                                        com.bynge.ui.walkthrough.WalkthroughStep.STEP_2_PLUGINS_TILE
                                    )
                                    onNavigateToPage(SettingsPage.Plugins.route)
                                }
                            )
                        }
                    }

                    item(key = "row_tv_companion") {
                        val tvSubtitle = when {
                            tvConnectionState == com.bynge.data.tv.TvConnectionState.CONNECTED && tvConnectedDevice != null ->
                                "Connected · ${tvConnectedDevice?.name}"
                            tvConnectionState == com.bynge.data.tv.TvConnectionState.RECONNECTING && tvSavedDevice != null ->
                                "Reconnecting to ${tvSavedDevice?.name}…"
                            tvSavedDevice != null ->
                                "Paired · ${tvSavedDevice?.name}"
                            else -> SettingsPage.TvCompanion.subtitle
                        }
                        BentoSettingsTile(
                            title = SettingsPage.TvCompanion.title,
                            subtitle = tvSubtitle,
                            icon = SettingsPage.TvCompanion.icon,
                            index = 6,
                            revealedKeys = revealedKeys,
                            onClick = { onNavigateToPage(SettingsPage.TvCompanion.route) }
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                    }
                }

                // Group 3: Storage
                item(key = "group_advanced_header") {
                    SettingsSectionHeader(title = SettingsCategory.Advanced.title)
                }

                item(key = "row_storage") {
                    BentoSettingsTile(
                        title = SettingsPage.Storage.title,
                        subtitle = SettingsPage.Storage.subtitle,
                        icon = SettingsPage.Storage.icon,
                        index = 6,
                        revealedKeys = revealedKeys,
                        onClick = { onNavigateToPage(SettingsPage.Storage.route) }
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                }

                // Group 4: About & Developer Options
                item(key = "group_about_header") {
                    SettingsSectionHeader(title = SettingsCategory.About.title)
                }

                item(key = "row_updates") {
                    BentoSettingsTile(
                        title = SettingsPage.Updates.title,
                        subtitle = SettingsPage.Updates.subtitle,
                        icon = SettingsPage.Updates.icon,
                        index = 6,
                        revealedKeys = revealedKeys,
                        onClick = { onNavigateToPage(SettingsPage.Updates.route) }
                    )
                }

                item(key = "row_about") {
                    BentoSettingsTile(
                        title = SettingsPage.About.title,
                        subtitle = SettingsPage.About.subtitle,
                        icon = SettingsPage.About.icon,
                        index = 6,
                        revealedKeys = revealedKeys,
                        onClick = { onNavigateToPage(SettingsPage.About.route) }
                    )
                }

                if (developerUnlocked && SettingsPage.DeveloperOptions.isVisibleFor(activeProfile, developerUnlocked)) {
                    item(key = "row_developer_options") {
                        BentoSettingsTile(
                            title = SettingsPage.DeveloperOptions.title,
                            subtitle = "Decoder tuning, stream sources, cache limits & diagnostics",
                            icon = SettingsPage.DeveloperOptions.icon,
                            accentHighlight = true,
                            index = 6,
                            revealedKeys = revealedKeys,
                            onClick = { onNavigateToPage(SettingsPage.DeveloperOptions.route) }
                        )
                    }
                }

                item(key = "group_about_end_spacer") {
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                }

                // App version caption
                item(key = "app_version_caption") {
                    val appVersionCaption = remember(context) {
                        try {
                            val ver = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
                            "EIGHT v$ver"
                        } catch (_: Exception) {
                            "EIGHT"
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = appVersionCaption,
                            style = AppTypography.labelSmall.tabularNumbers().copy(
                                color = EuthopiarColors.TextWhite42
                            )
                        )
                    }
                }
            }
        }
    }

    if (showProfileSheet) {
        ProfileManagementSheet(
            onDismiss = { showProfileSheet = false }
        )
    }
}

@Composable
private fun BentoSettingsTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    index: Int,
    revealedKeys: MutableSet<Any>,
    onClick: () -> Unit,
    accentHighlight: Boolean = false
) {
    val isAmoled = LocalAmoledMode.current
    val accent = com.bynge.ui.theme.LocalByngeAccentColor.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    val bg = if (isAmoled) Color.White.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.048f)
    val borderColor = if (accentHighlight) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.09f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20)
            .padding(bottom = Dimens.spacing8)
            .gpuStaggeredEntrance(
                key = "bento_$title",
                index = index,
                revealedKeys = revealedKeys
            )
            .clip(shape)
            .background(bg)
            .border(Dimens.HairlineWidth, borderColor, shape)
    ) {
        SettingsHairlineRow(
            title = title,
            subtitle = subtitle,
            icon = icon,
            contentPadding = PaddingValues(horizontal = Dimens.spacing16, vertical = 14.dp),
            onClick = onClick
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    val accent = com.bynge.ui.theme.LocalByngeAccentColor.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20)
            .padding(top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.85f))
        )
        Text(
            text = title.uppercase(),
            style = AppGlassTypography.sectionLabel.copy(
                color = EuthopiarColors.TextWhite72
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )
    }
}

@Composable
private fun SettingsRowHairline() {
    Box(modifier = Modifier.padding(horizontal = Dimens.spacing20)) {
        HorizontalDivider(
            thickness = Dimens.HairlineWidth,
            color = EuthopiarColors.HairlineDivider
        )
    }
}

