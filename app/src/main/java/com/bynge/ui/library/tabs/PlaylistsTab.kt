package com.bynge.ui.library.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.bynge.data.repository.Playlist
import com.bynge.ui.components.EuthopiarGlassDialog
import com.bynge.ui.icons.ByngeIcons
import com.bynge.ui.library.LibraryTypography
import com.bynge.ui.library.sanitizeTitle
import com.bynge.ui.theme.AmoledSurfaceLow
import com.bynge.ui.theme.AppFontFamily
import com.bynge.ui.theme.BorderHairlineAmoled
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.DisplayFontFamily
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.LocalAmoledMode
import com.bynge.ui.theme.LocalNavigationLayout
import com.bynge.ui.theme.LocalWindowDimensions
import com.bynge.ui.theme.Outline
import com.bynge.ui.theme.PlaylistFolderColors
import com.bynge.ui.theme.SurfaceLow
import com.bynge.ui.theme.SurfaceMid
import com.bynge.ui.theme.TextPrimary
import com.bynge.ui.theme.TextSecondary
import com.bynge.ui.theme.TextTertiary
import com.bynge.ui.theme.pressable
import com.bynge.ui.theme.rememberAdaptiveHorizontalPadding
import com.bynge.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PLAYLIST_COLOR_OPTIONS = listOf(
    "slate" to "Slate",
    "indigo" to "Indigo",
    "violet" to "Violet",
    "rose" to "Rose",
    "amber" to "Amber",
    "emerald" to "Emerald",
    "sky" to "Sky",
    "teal" to "Teal"
)

fun playlistFolderColor(colorToken: String): Color = PlaylistFolderColors.byId(colorToken)

fun formatPlaylistShortDate(timestampMs: Long): String? {
    if (timestampMs <= 0L) return null
    return try {
        SimpleDateFormat("MMM d", Locale.US).format(Date(timestampMs))
    } catch (_: Exception) {
        null
    }
}

fun formatPlaylistSubtitle(playlist: Playlist): String {
    val count = playlist.items.size
    val countLabel = "$count ${if (count == 1) "video" else "videos"}"
    val timestamp = maxOf(playlist.lastPlayedAt, playlist.createdAt)
    val dateLabel = formatPlaylistShortDate(timestamp)
    return if (dateLabel != null) "$countLabel · $dateLabel" else countLabel
}

/**
 * Clean flat rounded folder glyph tinted strictly with [PlaylistFolderColors].
 * No neon glows or drop shadows.
 */
@Composable
fun PlaylistFolderGlyph(
    color: Color,
    modifier: Modifier = Modifier,
    width: Dp = 34.dp,
    height: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val w = size.width
        val h = size.height
        val corner = h * 0.17f
        val tabTop = h * 0.04f
        val tabWidth = w * 0.42f
        val bodyTop = h * 0.25f

        // Back plate + folder tab (slightly darker flat tone)
        val backPath = Path().apply {
            val r = corner
            moveTo(0f, tabTop + r)
            quadraticTo(0f, tabTop, r, tabTop)
            lineTo(tabWidth - r * 0.4f, tabTop)
            quadraticTo(tabWidth + r * 0.1f, tabTop, tabWidth + r * 0.55f, tabTop + h * 0.11f)
            lineTo(tabWidth + r * 1.1f, bodyTop)
            lineTo(w - r, bodyTop)
            quadraticTo(w, bodyTop, w, bodyTop + r)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        drawPath(path = backPath, color = color.copy(alpha = 0.72f))

        // Front folder face (crisp flat rounded pane)
        val frontTop = h * 0.30f
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, frontTop),
            size = Size(w, h - frontTop),
            cornerRadius = CornerRadius(corner, corner)
        )
    }
}

/**
 * Full-width horizontal Obsidian playlist folder row matching the approved EIGHT Library mockup:
 * - SurfaceLow (#0E1117), RoundedCornerShape(14.dp), 1.dp hairline Outline border
 * - Left: flat muted rounded folder glyph tinted with [PlaylistFolderColors.byId]
 * - Center: SemiBold title + "N videos · Dec 20" subtitle
 * - Right: crisp vertical three-dot overflow menu
 */
@Composable
fun PlaylistFolderRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onOpen: () -> Unit = onClick,
    onPlayAll: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onEditColor: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val cardBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val borderColor = if (isAmoled) BorderHairlineAmoled else Outline
    val folderColor = remember(playlist.colorToken) { PlaylistFolderColors.byId(playlist.colorToken) }
    val subtitle = remember(playlist.items.size, playlist.lastPlayedAt, playlist.createdAt) {
        formatPlaylistSubtitle(playlist)
    }
    var menuExpanded by remember { mutableStateOf(false) }

    val hasAnyAction = true // Open is always available

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .pressable(
                scaleDown = 0.985f,
                role = Role.Button,
                onClickLabel = "${sanitizeTitle(playlist.title)}, $subtitle",
                onClick = onClick
            )
            .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaylistFolderGlyph(
            color = folderColor,
            width = 34.dp,
            height = 28.dp
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = sanitizeTitle(playlist.title),
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = TextSecondary
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (hasAnyAction) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Playlist options for ${sanitizeTitle(playlist.title)}",
                            onClick = { menuExpanded = true }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Playlist options",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    offset = DpOffset(x = (-8).dp, y = 0.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = cardBg,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Open",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = TextPrimary
                                )
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpen()
                        }
                    )

                    if (onPlayAll != null && playlist.items.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Play all",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = TextPrimary
                                    )
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onPlayAll()
                            }
                        )
                    }

                    if (!playlist.isSystem && onRename != null) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = "Rename",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = TextPrimary
                                    )
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                    }

                    if (!playlist.isSystem && onEditColor != null) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(folderColor)
                                )
                            },
                            text = {
                                Text(
                                    text = "Folder color",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = TextPrimary
                                    )
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEditColor()
                            }
                        )
                    }

                    if (!playlist.isSystem && onDelete != null) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = borderColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = EuthopiarColors.DestructiveText,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = "Delete",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp,
                                        color = EuthopiarColors.DestructiveText
                                    )
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RenamePlaylistDialog(
    playlist: Playlist,
    existingPlaylists: List<Playlist>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val cardBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val borderColor = if (isAmoled) BorderHairlineAmoled else Outline
    var name by remember(playlist.id) { mutableStateOf(sanitizeTitle(playlist.title)) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80)
        try { focusRequester.requestFocus() } catch (_: Exception) {}
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .padding(20.dp)
        ) {
            Text(
                text = "Rename playlist",
                style = TextStyle(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceMid)
                    .border(
                        width = 1.dp,
                        color = if (errorText != null) EuthopiarColors.DestructiveText else borderColor,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (name.isEmpty()) {
                    Text(
                        text = "Playlist name",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 14.sp,
                            color = TextTertiary
                        )
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= 40) {
                            name = it
                            errorText = null
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 14.sp,
                        color = TextPrimary
                    ),
                    cursorBrush = SolidColor(TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errorText!!,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = EuthopiarColors.DestructiveText
                    )
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(SurfaceMid)
                        .border(1.dp, borderColor, CircleShape)
                        .pressable(scaleDown = 0.97f, role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = TextPrimary
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF4F6FA))
                        .pressable(
                            scaleDown = 0.97f,
                            role = Role.Button,
                            onClick = {
                                val trimmed = name.trim()
                                val duplicate = existingPlaylists.any {
                                    it.id != playlist.id && it.title.equals(trimmed, ignoreCase = true)
                                }
                                when {
                                    trimmed.isEmpty() -> errorText = "Enter a name"
                                    duplicate -> errorText = "Name already exists"
                                    else -> {
                                        onConfirm(trimmed)
                                        onDismiss()
                                    }
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = Color(0xFF07080C)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistColorPickerDialog(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onSelectColor: (String) -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val cardBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val borderColor = if (isAmoled) BorderHairlineAmoled else Outline

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .padding(20.dp)
        ) {
            Text(
                text = "Folder color",
                style = TextStyle(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = sanitizeTitle(playlist.title),
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 13.sp,
                    color = TextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PLAYLIST_COLOR_OPTIONS.chunked(4).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        rowOptions.forEach { (token, label) ->
                            val tint = PlaylistFolderColors.byId(token)
                            val isSelected = playlist.colorToken.equals(token, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) SurfaceMid else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) tint.copy(alpha = 0.6f) else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.RadioButton,
                                        onClickLabel = "$label folder color"
                                    ) {
                                        onSelectColor(token)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    PlaylistFolderGlyph(color = tint, width = 32.dp, height = 26.dp)
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = Color(0xFF07080C),
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .size(14.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = label,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 11.sp,
                                        color = if (isSelected) TextPrimary else TextSecondary
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsTab(
    playlists: List<Playlist>,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    gridState: LazyGridState,
    onDeletePlaylist: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    onRenamePlaylist: ((String, String) -> Unit)? = null,
    onUpdatePlaylistColor: ((String, String) -> Unit)? = null
) {
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToRecolor by remember { mutableStateOf<Playlist?>(null) }

    if (playlistToDelete != null) {
        val target = playlistToDelete!!
        EuthopiarGlassDialog(
            onDismissRequest = { playlistToDelete = null },
            title = "Delete Playlist?",
            message = "Are you sure you want to delete \"${sanitizeTitle(target.title)}\"? This collection cannot be recovered.",
            confirmText = "Delete",
            dismissText = "Cancel",
            icon = ByngeIcons.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                val id = target.id
                playlistToDelete = null
                onDeletePlaylist?.invoke(id)
            },
            onDismiss = { playlistToDelete = null }
        )
    }

    if (playlistToRename != null && onRenamePlaylist != null) {
        val target = playlistToRename!!
        RenamePlaylistDialog(
            playlist = target,
            existingPlaylists = playlists,
            onDismiss = { playlistToRename = null },
            onConfirm = { newTitle ->
                onRenamePlaylist(target.id, newTitle)
            }
        )
    }

    if (playlistToRecolor != null && onUpdatePlaylistColor != null) {
        val target = playlistToRecolor!!
        PlaylistColorPickerDialog(
            playlist = target,
            onDismiss = { playlistToRecolor = null },
            onSelectColor = { colorToken ->
                onUpdatePlaylistColor(target.id, colorToken)
            }
        )
    }

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val isAmoled = LocalAmoledMode.current
    val cardBg = if (isAmoled) AmoledSurfaceLow else SurfaceLow
    val borderColor = if (isAmoled) BorderHairlineAmoled else Outline

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(1),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = rememberAdaptiveHorizontalPadding(
            baseStart = windowDimensions.horizontalMargin,
            baseEnd = windowDimensions.horizontalMargin,
            top = Dimens.spacing12,
            bottom = navLayout.recommendedBottomContentPadding
        ),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "playlists_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Playlists",
                    style = TextStyle(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = TextPrimary
                    )
                )
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClickLabel = "Create new playlist",
                            onClick = onCreatePlaylistClick
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "New",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = TextSecondary
                        )
                    )
                }
            }
        }

        if (playlists.isEmpty()) {
            item(key = "empty_playlists_state", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                        .padding(vertical = 28.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PlaylistFolderGlyph(color = PlaylistFolderColors.Slate, width = 38.dp, height = 30.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No playlists yet",
                        style = LibraryTypography.title15,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap + New to organize movies and series.",
                        style = LibraryTypography.metadata11,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            itemsIndexed(
                items = playlists,
                key = { _, pl -> "playlist_${pl.id}" }
            ) { _, playlist ->
                PlaylistFolderRow(
                    playlist = playlist,
                    onClick = { onSelectPlaylist(playlist) },
                    onRename = if (onRenamePlaylist != null && !playlist.isSystem) {
                        { playlistToRename = playlist }
                    } else null,
                    onEditColor = if (onUpdatePlaylistColor != null && !playlist.isSystem) {
                        { playlistToRecolor = playlist }
                    } else null,
                    onDelete = if (onDeletePlaylist != null && !playlist.isSystem) {
                        { playlistToDelete = playlist }
                    } else null
                )
            }
        }
    }
}
