package com.bynge.ui.universe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bynge.universe.UniverseEntry
import com.bynge.universe.UniverseMeta
import com.bynge.universe.UniverseRepository
import com.bynge.core.model.MediaType
import com.bynge.data.preferences.PreferencesRepository
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.Background
import com.bynge.ui.theme.LocalByngeAccentColor
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.SurfaceMid
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.TextSecondary
import com.bynge.ui.theme.TextTertiary
import kotlinx.coroutines.launch

@Composable
fun UniverseTrackerScreen(
    onBack: () -> Unit,
    onOpenMedia: (tmdbId: Int, mediaType: MediaType, title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesRepository.getInstance(context) }
    val watchedIds by prefs.universeWatchedIds.collectAsState(initial = emptySet())
    val accent = LocalByngeAccentColor.current

    var universes by remember { mutableStateOf<List<UniverseMeta>>(emptyList()) }
    var isLoadingCatalog by remember { mutableStateOf(true) }
    var selectedRegion by remember { mutableStateOf("All") }
    var selectedUniverseId by remember { mutableStateOf<String?>(null) }
    var continuityFilter by remember { mutableStateOf("all") }

    LaunchedEffect(Unit) {
        isLoadingCatalog = true
        val loaded = UniverseRepository.loadCatalog(context)
        universes = loaded
        if (selectedUniverseId == null && loaded.isNotEmpty()) {
            selectedUniverseId = loaded.first().id
        }
        isLoadingCatalog = false
    }

    val regions = remember { listOf("All", "Global", "Indian", "Prestige TV") }
    val filteredUniverses = remember(universes, selectedRegion) {
        if (selectedRegion == "All") universes
        else universes.filter { it.region.equals(selectedRegion, ignoreCase = true) }
    }

    val activeUniverse = remember(filteredUniverses, selectedUniverseId) {
        filteredUniverses.firstOrNull { it.id == selectedUniverseId } ?: filteredUniverses.firstOrNull()
    }

    val entriesForUniverse = remember(activeUniverse, continuityFilter) {
        val all = activeUniverse?.entries.orEmpty()
        if (continuityFilter == "all") all
        else all.filter { it.continuity.equals(continuityFilter, ignoreCase = true) }
    }

    val groupedPhases = remember(entriesForUniverse) {
        entriesForUniverse.groupBy { it.phase.ifBlank { "Timeline" } }.entries.toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Universe Tracker",
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = TextPrimary
                )
                Text(
                    text = "Chronological release trackers · Tap any title to stream",
                    fontFamily = AppFontFamily,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
        }

        // Region chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(regions) { region ->
                val selected = region == selectedRegion
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) accent else SurfaceLow)
                        .border(1.dp, if (selected) accent else Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                        .clickable {
                            selectedRegion = region
                            val firstMatch = if (region == "All") universes.firstOrNull()
                            else universes.firstOrNull { it.region.equals(region, ignoreCase = true) }
                            if (firstMatch != null) selectedUniverseId = firstMatch.id
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = region,
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (selected) Color(0xFF05070B) else TextSecondary
                    )
                }
            }
        }

        // Universe selector strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            items(filteredUniverses, key = { it.id }) { uni ->
                val isSelected = uni.id == activeUniverse?.id
                val totalCount = uni.entries.size.coerceAtLeast(1)
                val watchedCount = uni.entries.count { it.id in watchedIds }
                Column(
                    modifier = Modifier
                        .width(196.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) SurfaceMid else SurfaceLow)
                        .border(
                            width = if (isSelected) 1.2.dp else 1.dp,
                            color = if (isSelected) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            selectedUniverseId = uni.id
                            continuityFilter = "all"
                        }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = uni.shortName,
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uni.span} · $watchedCount/${uni.entries.size}",
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    LinearProgressIndicator(
                        progress = { watchedCount.toFloat() / totalCount.toFloat() },
                        color = accent,
                        trackColor = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Active Universe Timeline
        if (isLoadingCatalog) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    color = accent,
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 2.5.dp
                )
            }
        } else if (activeUniverse == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No universes available for \"$selectedRegion\".",
                    fontFamily = AppFontFamily,
                    fontSize = 14.sp,
                    color = TextSecondary
                )
            }
        } else {
            val totalEntries = activeUniverse.entries.size.coerceAtLeast(1)
            val watchedEntries = activeUniverse.entries.count { it.id in watchedIds }
            val percent = ((watchedEntries * 100f) / totalEntries).toInt()

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "hero_summary") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(SurfaceLow)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeUniverse.name,
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = activeUniverse.tagline,
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            color = accent
                        )
                        Text(
                            text = activeUniverse.description,
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            color = TextSecondary,
                            lineHeight = 17.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$watchedEntries of ${activeUniverse.entries.size} completed",
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = "$percent%",
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accent
                            )
                        }
                        LinearProgressIndicator(
                            progress = { watchedEntries.toFloat() / totalEntries.toFloat() },
                            color = accent,
                            trackColor = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    }
                }

                groupedPhases.forEach { (phaseTitle, entries) ->
                    item(key = "phase_$phaseTitle") {
                        Column(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) {
                            Text(
                                text = phaseTitle,
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = TextPrimary
                            )
                            entries.firstOrNull()?.phaseSubtitle?.let { sub ->
                                Text(
                                    text = sub,
                                    fontFamily = AppFontFamily,
                                    fontSize = 11.sp,
                                    color = TextTertiary
                                )
                            }
                        }
                    }

                    items(entries, key = { it.id }) { entry ->
                        UniverseEntryCard(
                            entry = entry,
                            isWatched = entry.id in watchedIds,
                            accent = accent,
                            onToggleWatched = {
                                scope.launch { prefs.toggleUniverseEntryWatched(entry.id) }
                            },
                            onOpen = {
                                val tmdb = entry.tmdbId
                                if (tmdb != null && tmdb > 0) {
                                    val mType = if (entry.mediaType.equals("tv", ignoreCase = true) ||
                                        entry.format.equals("tv", ignoreCase = true)
                                    ) MediaType.TV_SERIES else MediaType.MOVIE
                                    onOpenMedia(tmdb, mType, entry.title)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UniverseEntryCard(
    entry: UniverseEntry,
    isWatched: Boolean,
    accent: Color,
    onToggleWatched: () -> Unit,
    onOpen: () -> Unit
) {
    val canStream = entry.tmdbId != null && entry.tmdbId > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isWatched) SurfaceMid.copy(alpha = 0.72f) else SurfaceLow)
            .border(
                1.dp,
                if (isWatched) accent.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(14.dp)
            )
            .clickable(enabled = canStream, onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Watched Checkbox
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (isWatched) accent else Color.White.copy(alpha = 0.06f))
                .border(1.dp, if (isWatched) accent else Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable(onClick = onToggleWatched),
            contentAlignment = Alignment.Center
        ) {
            if (isWatched) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Watched",
                    tint = Color(0xFF05070B),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.title,
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = if (isWatched) TextSecondary else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!entry.seasonLabel.isNullOrBlank()) {
                    Text(
                        text = entry.seasonLabel,
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        color = accent
                    )
                }
            }
            Text(
                text = listOfNotNull(
                    entry.displayDate.ifBlank { entry.year.takeIf { it > 0 }?.toString() },
                    entry.format.uppercase(),
                    entry.continuity.uppercase().takeIf { it != "MAINLINE" }
                ).joinToString(" · "),
                fontFamily = AppFontFamily,
                fontSize = 11.sp,
                color = TextTertiary
            )
            if (!entry.note.isNullOrBlank()) {
                Text(
                    text = entry.note,
                    fontFamily = AppFontFamily,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (canStream) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Stream",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
