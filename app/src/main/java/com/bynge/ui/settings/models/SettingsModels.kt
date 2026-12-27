package com.bynge.ui.settings.models
import com.bynge.ui.icons.ByngeIcons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.bynge.data.profile.UserProfile

enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val description: String
) {
    Account(
        title = "Account & Profile",
        icon = androidx.compose.material.icons.Icons.Outlined.AccountCircle,
        description = "Switch active profile and manage account details"
    ),
    General(
        title = "General",
        icon = androidx.compose.material.icons.Icons.Outlined.Settings,
        description = "Playback controls, subtitles, and appearance"
    ),
    Ecosystem(
        title = "Ecosystem & Plugins",
        icon = ByngeIcons.Extension,
        description = "External scrapers, stream addons, and sync integrations"
    ),
    Advanced(
        title = "Storage",
        icon = ByngeIcons.Storage,
        description = "Cache cleanup and download preferences"
    ),
    Developer(
        title = "Developer",
        icon = ByngeIcons.Terminal,
        description = "Decoder telemetry, P2P, scrapers, keys & diagnostics"
    ),
    About(
        title = "About",
        icon = androidx.compose.material.icons.Icons.Outlined.Info,
        description = "Version, licenses, GitHub repository, and attributions"
    )
}

enum class SettingsPage(
    val route: String,
    val title: String,
    val subtitle: String,
    val category: SettingsCategory,
    val icon: ImageVector
) {
    Playback(
        route = "settings/playback",
        title = "Playback & Captions",
        subtitle = "Default quality, auto-play, auto-skip & subtitles",
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.PlayArrow
    ),
    Appearance(
        route = "settings/appearance",
        title = "Look & Discovery",
        subtitle = "Accent color, glass style, OLED black & regions",
        category = SettingsCategory.General,
        icon = ByngeIcons.Tune
    ),
    Integrations(
        route = "settings/integrations",
        title = "Sync & Debrid",
        subtitle = "Trakt, Simkl, Real-Debrid, AllDebrid & TorBox",
        category = SettingsCategory.Ecosystem,
        icon = ByngeIcons.Cable
    ),
    Plugins(
        route = "settings/plugins",
        title = "Plugins & Addons",
        subtitle = "Repositories & installed streaming addons",
        category = SettingsCategory.Ecosystem,
        icon = ByngeIcons.Extension
    ),
    TvCompanion(
        route = "settings/tv_companion",
        title = "BYNGE TV",
        subtitle = "Pair TV, playback remote & setup push",
        category = SettingsCategory.Ecosystem,
        icon = ByngeIcons.Tv
    ),
    Storage(
        route = "settings/storage",
        title = "Storage & Downloads",
        subtitle = "One-tap cache clear & Wi-Fi download guard",
        category = SettingsCategory.Advanced,
        icon = ByngeIcons.Storage
    ),
    Updates(
        route = "settings/updates",
        title = "Application Updates",
        subtitle = "Check GitHub releases & automatic checks",
        category = SettingsCategory.About,
        icon = ByngeIcons.SystemUpdateAlt
    ),
    About(
        route = "settings/about",
        title = "About BYNGE",
        subtitle = "Build version, stack & developer unlock",
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.Info
    ),
    DeveloperOptions(
        route = "settings/developer",
        title = "Developer Options",
        subtitle = "Decoder tuning, stream sources, cache limits & diagnostics",
        category = SettingsCategory.Developer,
        icon = ByngeIcons.Terminal
    );

    companion object {
        fun fromRoute(route: String?): SettingsPage? = entries.firstOrNull { it.route == route }
    }
}

fun SettingsPage.isVisibleFor(
    profile: UserProfile,
    developerUnlocked: Boolean = false
): Boolean {
    if (this == SettingsPage.DeveloperOptions && !developerUnlocked) {
        return false
    }
    if (profile.isKids) {
        return this != SettingsPage.Integrations &&
               this != SettingsPage.Plugins &&
               this != SettingsPage.TvCompanion &&
               this != SettingsPage.DeveloperOptions
    }
    return true
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val page: SettingsPage,
    val keywords: List<String>,
    val icon: ImageVector
) {
    val searchableText: String = (listOf(title, description, category.title, page.title) + keywords)
        .joinToString(" ")
        .lowercase()
}
