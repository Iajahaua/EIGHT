package com.bynge.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material-style icon vectors replacing `material-icons-extended`
 * so BYNGE keeps only `material-icons-core` and avoids megabytes of unused icon classes.
 */
object ByngeIcons {

    private fun stroked(name: String, vararg paths: String, width: Float = 1.9f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.White),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private fun seekIntervalIcon(
        name: String,
        isForward: Boolean,
        vararg digitPaths: String
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        val arcPath = if (isForward) {
            "M18.5,16.75 A7.5,7.5 0 1 1 12,5.5"
        } else {
            "M5.5,16.75 A7.5,7.5 0 1 0 12,5.5"
        }
        val arrowPath = if (isForward) {
            "M9.6,3.1 L12.3,5.5 L9.6,7.9"
        } else {
            "M14.4,3.1 L11.7,5.5 L14.4,7.9"
        }
        for (p in listOf(arcPath, arrowPath)) {
            builder.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        for (p in digitPaths) {
            builder.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private fun filled(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p),
                fill = SolidColor(Color.White)
            )
        }
        return builder.build()
    }

    val ArrowDownward: ImageVector by lazy {
        stroked("ArrowDownward", "M12,4 V20", "M5,13 L12,20 L19,13")
    }
    val ArrowForwardIos: ImageVector by lazy {
        stroked("ArrowForwardIos", "M8,4 L16,12 L8,20")
    }
    val AutoAwesome: ImageVector by lazy {
        stroked(
            "AutoAwesome",
            "M12,3 L13.8,8.2 L19,10 L13.8,11.8 L12,17 L10.2,11.8 L5,10 L10.2,8.2 Z",
            "M19,15 L19.9,17.1 L22,18 L19.9,18.9 L19,21 L18.1,18.9 L16,18 L18.1,17.1 Z",
            "M6,3 L6.7,4.5 L8.2,5.2 L6.7,5.9 L6,7.4 L5.3,5.9 L3.8,5.2 L5.3,4.5 Z"
        )
    }
    val AutoDelete: ImageVector by lazy {
        stroked(
            "AutoDelete",
            "M5,7 H19",
            "M9,4 H15",
            "M7,7 V19 A2,2 0 0 0 9,21 H13",
            "M10,11 V16",
            "M17,14 A4,4 0 1 1 17,22 A4,4 0 1 1 17,14 Z",
            "M17,16 V18.2 L18.5,19"
        )
    }
    val Backspace: ImageVector by lazy {
        stroked(
            "Backspace",
            "M21,5 H9 L2,12 L9,19 H21 A1.5,1.5 0 0 0 22.5,17.5 V6.5 A1.5,1.5 0 0 0 21,5 Z",
            "M11,9 L17,15",
            "M17,9 L11,15"
        )
    }
    val Block: ImageVector by lazy {
        stroked("Block", "M12,2 A10,10 0 1 1 12,22 A10,10 0 1 1 12,2 Z", "M5.5,5.5 L18.5,18.5")
    }
    val Bolt: ImageVector by lazy {
        stroked("Bolt", "M13,2 L4,14 H11 L10,22 L20,10 H13 Z")
    }
    val Cable: ImageVector by lazy {
        stroked(
            "Cable",
            "M6,4 V7",
            "M10,4 V7",
            "M5,7 H11 V10 A3,3 0 0 1 5,10 Z",
            "M8,13 V17 A3,3 0 0 0 14,17 V7 A3,3 0 0 1 18,7 V13",
            "M15,13 H21 V16 H15 Z"
        )
    }
    val CardGiftcard: ImageVector by lazy {
        stroked(
            "CardGiftcard",
            "M4,8 H20 V20 A1,1 0 0 1 19,21 H5 A1,1 0 0 1 4,20 Z",
            "M3,8 H21 V11 H3 Z",
            "M12,8 V21",
            "M12,8 C10,8 8,6.5 8,5 C8,3.8 9.2,3 10.5,3.5 C11.5,4 12,6 12,8 Z",
            "M12,8 C14,8 16,6.5 16,5 C16,3.8 14.8,3 13.5,3.5 C12.5,4 12,6 12,8 Z"
        )
    }
    val CastConnected: ImageVector get() = LucideIcons.CastConnected
    val CheckCircleOutline: ImageVector by lazy {
        stroked(
            "CheckCircleOutline",
            "M12,2 A10,10 0 1 1 12,22 A10,10 0 1 1 12,2 Z",
            "M8.5,12.5 L11,15 L15.5,9.5"
        )
    }
    val ChevronRight: ImageVector get() = LucideIcons.ChevronRight
    val CleaningServices: ImageVector by lazy {
        stroked("CleaningServices", "M14,3 V9 L19,12 V20 H5 V12 L10,9 V3 Z", "M5,16 H19", "M9,16 V20", "M15,16 V20")
    }
    val CloudDownload: ImageVector by lazy {
        stroked(
            "CloudDownload",
            "M7,18 H18 A4,4 0 0 0 18.5,10.05 A5.5,5.5 0 0 0 7.8,9.2 A4.2,4.2 0 0 0 7,18 Z",
            "M12,11 V17",
            "M9.5,14.5 L12,17 L14.5,14.5"
        )
    }
    val CloudSync: ImageVector by lazy {
        stroked(
            "CloudSync",
            "M7,17 H17.5 A4,4 0 0 0 18,9.05 A5.5,5.5 0 0 0 7.5,8.2 A4.2,4.2 0 0 0 7,17 Z",
            "M9,20 H15",
            "M13,18 L15,20 L13,22"
        )
    }
    val Coffee: ImageVector by lazy {
        stroked("Coffee", "M4,6 H16 V13 A5,5 0 0 1 4,13 Z", "M16,8 H19 A2,2 0 0 1 19,13 H16", "M4,20 H18")
    }
    val ContentCopy: ImageVector by lazy {
        stroked(
            "ContentCopy",
            "M9,4 H18 A2,2 0 0 1 20,6 V17 H9 A2,2 0 0 1 7,15 V6 A2,2 0 0 1 9,4 Z",
            "M4,9 V20 A2,2 0 0 0 6,22 H15"
        )
    }
    val ContentPaste: ImageVector by lazy {
        stroked(
            "ContentPaste",
            "M6,5 H18 A2,2 0 0 1 20,7 V20 A2,2 0 0 1 18,22 H6 A2,2 0 0 1 4,20 V7 A2,2 0 0 1 6,5 Z",
            "M9,3 H15 V6 H9 Z",
            "M8,12 H16",
            "M8,16 H13"
        )
    }
    val DeleteOutline: ImageVector by lazy {
        stroked(
            "DeleteOutline",
            "M5,6 H19",
            "M9,4 H15",
            "M7,6 V19 A2,2 0 0 0 9,21 H15 A2,2 0 0 0 17,19 V6",
            "M10,10 V17",
            "M14,10 V17"
        )
    }
    val DeleteSweep: ImageVector by lazy {
        stroked(
            "DeleteSweep",
            "M3,6 H13",
            "M6,4 H10",
            "M4.5,6 V18 A1.5,1.5 0 0 0 6,19.5 H10 A1.5,1.5 0 0 0 11.5,18 V6",
            "M14,10 H21",
            "M14,14 H19",
            "M14,18 H17"
        )
    }
    val Description: ImageVector by lazy {
        stroked(
            "Description",
            "M6,3 H14 L19,8 V20 A1,1 0 0 1 18,21 H6 A1,1 0 0 1 5,20 V4 A1,1 0 0 1 6,3 Z",
            "M14,3 V8 H19",
            "M8,13 H16",
            "M8,17 H14"
        )
    }
    val Dns: ImageVector by lazy {
        stroked("Dns", "M4,5 H20 V10 H4 Z", "M4,14 H20 V19 H4 Z", "M7.5,7.5 H7.51", "M7.5,16.5 H7.51")
    }
    val Download: ImageVector get() = LucideIcons.Download
    val DownloadDone: ImageVector by lazy {
        stroked("DownloadDone", "M5,12 L9.5,16.5 L19,7", "M5,20 H19")
    }
    val ErrorOutline: ImageVector get() = LucideIcons.AlertCircle
    val ExpandLess: ImageVector by lazy { stroked("ExpandLess", "M6,15 L12,9 L18,15") }
    val ExpandMore: ImageVector get() = LucideIcons.ChevronDown
    val Explore: ImageVector by lazy {
        stroked(
            "Explore",
            "M12,2 A10,10 0 1 1 12,22 A10,10 0 1 1 12,2 Z",
            "M15.5,8.5 L13.5,13.5 L8.5,15.5 L10.5,10.5 Z"
        )
    }
    val Extension: ImageVector by lazy {
        stroked(
            "Extension",
            "M10,5 A2,2 0 0 1 14,5 V7 H18 A1,1 0 0 1 19,8 V12 H20.5 A2,2 0 0 1 20.5,16 H19 V19 A1,1 0 0 1 18,20 H14 V18.5 A2,2 0 0 0 10,18.5 V20 H6 A1,1 0 0 1 5,19 V15 H6.5 A2,2 0 0 0 6.5,11 H5 V8 A1,1 0 0 1 6,7 H10 Z"
        )
    }
    val FileDownload: ImageVector get() = LucideIcons.Download
    val FileUpload: ImageVector by lazy {
        stroked("FileUpload", "M12,16 V5", "M7.5,9.5 L12,5 L16.5,9.5", "M5,19 H19")
    }
    val FolderOpen: ImageVector by lazy {
        stroked(
            "FolderOpen",
            "M3,7 A2,2 0 0 1 5,5 H9.5 L11.5,7.5 H19 A2,2 0 0 1 21,9.5 V10.5 H5.5",
            "M3,7 V19 H19.5 L22,10.5 H5.5 L3,19"
        )
    }
    val FormatListNumbered: ImageVector by lazy {
        stroked("FormatListNumbered", "M4,6 H5.5 V9", "M4,13 H5.5 L4,15.5 H5.5", "M4,19 H5.5", "M9,7 H20", "M9,12 H20", "M9,17 H20")
    }
    val Forward5: ImageVector by lazy {
        seekIntervalIcon("Forward5", isForward = true, "M14.0,10.8 H10.3 V13.1 H12.4 A1.5,1.5 0 0 1 12.4,16.1 H10.1")
    }
    val Forward10: ImageVector by lazy {
        seekIntervalIcon(
            "Forward10",
            isForward = true,
            "M8.6,11.6 L9.9,10.8 V16.1",
            "M14.1,10.8 A1.75,2.65 0 1 0 14.1,16.1 A1.75,2.65 0 1 0 14.1,10.8 Z"
        )
    }
    val Forward15: ImageVector by lazy {
        seekIntervalIcon(
            "Forward15",
            isForward = true,
            "M8.4,11.6 L9.7,10.8 V16.1",
            "M15.4,10.8 H12.3 V13.1 H13.9 A1.5,1.5 0 0 1 13.9,16.1 H12.1"
        )
    }
    val Forward30: ImageVector by lazy {
        seekIntervalIcon(
            "Forward30",
            isForward = true,
            "M7.7,11.0 H9.7 A1.25,1.25 0 0 1 9.7,13.45 H8.4 M9.7,13.45 A1.35,1.35 0 0 1 9.7,16.1 H7.7",
            "M15.0,10.8 A1.65,2.65 0 1 0 15.0,16.1 A1.65,2.65 0 1 0 15.0,10.8 Z"
        )
    }
    val HighQuality: ImageVector by lazy {
        stroked(
            "HighQuality",
            "M4,6 H20 A1.5,1.5 0 0 1 21.5,7.5 V16.5 A1.5,1.5 0 0 1 20,18 H4 A1.5,1.5 0 0 1 2.5,16.5 V7.5 A1.5,1.5 0 0 1 4,6 Z",
            "M7,9.5 V14.5",
            "M10.5,9.5 V14.5",
            "M7,12 H10.5",
            "M14,9.5 H17 V14.5 H14 Z"
        )
    }
    val History: ImageVector by lazy {
        stroked("History", "M5.1,16.0 A8,8 0 1 0 5.6,7.2", "M4.8,3.8 L5.6,7.2 L9.0,6.9", "M12,7.5 V12 L15,14")
    }
    val Hub: ImageVector by lazy {
        stroked("Hub", "M12,12 m-2.5,0 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0", "M12,4 V9.5", "M5.5,16.5 L9.8,13.5", "M18.5,16.5 L14.2,13.5")
    }
    val Key: ImageVector by lazy {
        stroked(
            "Key",
            "M7.5,15 A4.5,4.5 0 1 1 7.5,6 A4.5,4.5 0 0 1 11.7,9 H21 V12 H18 V14 H16 V12 H11.7 A4.5,4.5 0 0 1 7.5,15 Z"
        )
    }
    val Keyboard: ImageVector by lazy {
        stroked(
            "Keyboard",
            "M4,6 H20 A2,2 0 0 1 22,8 V16 A2,2 0 0 1 20,18 H4 A2,2 0 0 1 2,16 V8 A2,2 0 0 1 4,6 Z",
            "M6.5,10 H8",
            "M11.25,10 H12.75",
            "M16,10 H17.5",
            "M7,14 H17"
        )
    }
    val LightMode: ImageVector by lazy {
        stroked(
            "LightMode",
            "M12,7 A5,5 0 1 1 12,17 A5,5 0 1 1 12,7 Z",
            "M12,2 V4", "M12,20 V22", "M2,12 H4", "M20,12 H22",
            "M4.9,4.9 L6.3,6.3", "M17.7,17.7 L19.1,19.1", "M4.9,19.1 L6.3,17.7", "M17.7,6.3 L19.1,4.9"
        )
    }
    val Link: ImageVector by lazy {
        stroked(
            "Link",
            "M10,13 A4,4 0 0 0 14,17 H17 A4,4 0 0 0 17,9 H15",
            "M14,11 A4,4 0 0 0 10,7 H7 A4,4 0 0 0 7,15 H9"
        )
    }
    val LinkOff: ImageVector by lazy {
        stroked(
            "LinkOff",
            "M10,13 A4,4 0 0 0 14,17 H17 A4,4 0 0 0 20.5,11",
            "M14,11 A4,4 0 0 0 10,7 H7 A4,4 0 0 0 3.5,13",
            "M3,3 L21,21"
        )
    }
    val MoreHoriz: ImageVector by lazy {
        filled(
            "MoreHoriz",
            "M6,12 m-1.5,0 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0",
            "M12,12 m-1.5,0 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0",
            "M18,12 m-1.5,0 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0"
        )
    }
    val MotionPhotosOff: ImageVector by lazy {
        stroked("MotionPhotosOff", "M12,4 A8,8 0 0 1 20,12", "M4,12 A8,8 0 0 0 12,20", "M3,3 L21,21")
    }
    val Movie: ImageVector get() = LucideIcons.Film
    val NavigateBefore: ImageVector by lazy { stroked("NavigateBefore", "M15,6 L9,12 L15,18") }
    val NavigateNext: ImageVector get() = LucideIcons.ChevronRight
    val OpenInNew: ImageVector get() = LucideIcons.External
    val Pause: ImageVector get() = LucideIcons.Pause
    val PlayCircle: ImageVector by lazy {
        stroked("PlayCircle", "M12,2 A10,10 0 1 1 12,22 A10,10 0 1 1 12,2 Z", "M10,8.5 L16,12 L10,15.5 Z")
    }
    val PlayCircleOutline: ImageVector get() = PlayCircle
    val PlaylistAdd: ImageVector get() = LucideIcons.ListPlus
    val Public: ImageVector by lazy {
        stroked(
            "Public",
            "M12,2 A10,10 0 1 1 12,22 A10,10 0 1 1 12,2 Z",
            "M2,12 H22",
            "M12,2 C14.5,5.5 14.5,18.5 12,22 C9.5,18.5 9.5,5.5 12,2 Z"
        )
    }
    val Remove: ImageVector by lazy { stroked("Remove", "M5,12 H19") }
    val Replay5: ImageVector by lazy {
        seekIntervalIcon("Replay5", isForward = false, "M14.0,10.8 H10.3 V13.1 H12.4 A1.5,1.5 0 0 1 12.4,16.1 H10.1")
    }
    val Replay10: ImageVector by lazy {
        seekIntervalIcon(
            "Replay10",
            isForward = false,
            "M8.6,11.6 L9.9,10.8 V16.1",
            "M14.1,10.8 A1.75,2.65 0 1 0 14.1,16.1 A1.75,2.65 0 1 0 14.1,10.8 Z"
        )
    }
    val Replay15: ImageVector by lazy {
        seekIntervalIcon(
            "Replay15",
            isForward = false,
            "M8.4,11.6 L9.7,10.8 V16.1",
            "M15.4,10.8 H12.3 V13.1 H13.9 A1.5,1.5 0 0 1 13.9,16.1 H12.1"
        )
    }
    val Replay30: ImageVector by lazy {
        seekIntervalIcon(
            "Replay30",
            isForward = false,
            "M7.7,11.0 H9.7 A1.25,1.25 0 0 1 9.7,13.45 H8.4 M9.7,13.45 A1.35,1.35 0 0 1 9.7,16.1 H7.7",
            "M15.0,10.8 A1.65,2.65 0 1 0 15.0,16.1 A1.65,2.65 0 1 0 15.0,10.8 Z"
        )
    }
    val Security: ImageVector by lazy {
        stroked("Security", "M12,2 L20,5.5 V11.5 C20,16.5 16.5,20.5 12,22 C7.5,20.5 4,16.5 4,11.5 V5.5 Z", "M9.5,12 L11.5,14 L15,10")
    }
    val SettingsBackupRestore: ImageVector by lazy {
        stroked(
            "SettingsBackupRestore",
            "M5.5,15.75 A7.5,7.5 0 1 0 6.0,7.5",
            "M5.2,4.2 L6.0,7.5 L9.3,7.2",
            "M12,12 m-1.5,0 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0"
        )
    }
    val SettingsRemote: ImageVector by lazy {
        stroked(
            "SettingsRemote",
            "M9,9 H15 A2,2 0 0 1 17,11 V20 A2,2 0 0 1 15,22 H9 A2,2 0 0 1 7,20 V11 A2,2 0 0 1 9,9 Z",
            "M12,14 H12.01",
            "M7,5.5 A7,7 0 0 1 17,5.5",
            "M9.5,7.5 A3.5,3.5 0 0 1 14.5,7.5"
        )
    }
    val SkipNext: ImageVector by lazy { stroked("SkipNext", "M5,6 L14,12 L5,18 Z", "M17,6 V18") }
    val SkipPrevious: ImageVector by lazy { stroked("SkipPrevious", "M19,6 L10,12 L19,18 Z", "M7,6 V18") }
    val SmartDisplay: ImageVector by lazy {
        stroked("SmartDisplay", "M4,6 H20 A2,2 0 0 1 22,8 V16 A2,2 0 0 1 20,18 H4 A2,2 0 0 1 2,16 V8 A2,2 0 0 1 4,6 Z", "M10,9.5 L15.5,12 L10,14.5 Z")
    }
    val Speed: ImageVector get() = LucideIcons.Speed
    val Stop: ImageVector by lazy { stroked("Stop", "M6,6 H18 V18 H6 Z") }
    val Storage: ImageVector get() = Dns
    val Subtitles: ImageVector by lazy {
        stroked(
            "Subtitles",
            "M4,6 H20 A2,2 0 0 1 22,8 V16 A2,2 0 0 1 20,18 H4 A2,2 0 0 1 2,16 V8 A2,2 0 0 1 4,6 Z",
            "M6,12 H10", "M13,12 H18", "M6,15 H14", "M17,15 H18"
        )
    }
    val Sync: ImageVector by lazy {
        stroked(
            "Sync",
            "M20,12 A8,8 0 0 0 7,6.5",
            "M4,12 A8,8 0 0 0 17,17.5",
            "M7,3 V7 H11",
            "M17,21 V17 H13"
        )
    }
    val SystemUpdateAlt: ImageVector get() = Download
    val Terminal: ImageVector by lazy {
        stroked(
            "Terminal",
            "M4,5 H20 A2,2 0 0 1 22,7 V17 A2,2 0 0 1 20,19 H4 A2,2 0 0 1 2,17 V7 A2,2 0 0 1 4,5 Z",
            "M6,10 L10,13 L6,16",
            "M12,16 H17"
        )
    }
    val TouchApp: ImageVector by lazy {
        stroked(
            "TouchApp",
            "M9,11 V6.5 A2,2 0 0 1 13,6.5 V11 H17.5 A2,2 0 0 1 19.5,13 V17.5 A3.5,3.5 0 0 1 16,21 H10.5 A3.5,3.5 0 0 1 7,17.5 V13.5 A2,2 0 0 1 9,11 Z",
            "M6,6.5 A5,5 0 0 1 16,6.5"
        )
    }
    val Tune: ImageVector get() = LucideIcons.Tune
    val Tv: ImageVector get() = LucideIcons.Tv
    val VideoLibrary: ImageVector by lazy {
        stroked(
            "VideoLibrary",
            "M4,7 H20 A2,2 0 0 1 22,9 V19 A2,2 0 0 1 20,21 H4 A2,2 0 0 1 2,19 V9 A2,2 0 0 1 4,7 Z",
            "M6,3 H18",
            "M10,11.5 L15,14 L10,16.5 Z"
        )
    }
    val Visibility: ImageVector by lazy {
        stroked(
            "Visibility",
            "M2,12 C4.5,7.5 8,5.5 12,5.5 C16,5.5 19.5,7.5 22,12 C19.5,16.5 16,18.5 12,18.5 C8,18.5 4.5,16.5 2,12 Z",
            "M12,9 A3,3 0 1 1 12,15 A3,3 0 1 1 12,9 Z"
        )
    }
    val VisibilityOff: ImageVector get() = LucideIcons.EyeOff
    val WarningAmber: ImageVector by lazy {
        stroked("WarningAmber", "M12,3 L22,20 H2 Z", "M12,9 V14", "M12,17.5 H12.01")
    }
    val Widgets: ImageVector by lazy {
        stroked("Widgets", "M4,4 H10 V10 H4 Z", "M14,4 H20 V10 H14 Z", "M4,14 H10 V20 H4 Z", "M17,12 L22,17 L17,22 L12,17 Z")
    }
    val Wifi: ImageVector get() = LucideIcons.Wifi
    val WifiOff: ImageVector get() = LucideIcons.WifiOff
}
