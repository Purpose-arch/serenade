package dev.purpose.serenade.design.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom monoline icon set designed from scratch for `serenade`.
 * Unified 24x24 optical grid, 1.8 stroke width, rounded caps & joins.
 * Zero copied SVG placeholders, zero emoji, zero unicode glyphs.
 */
object SerenadeIcons {
    private fun icon(
        name: String,
        strokeWidth: Float = 1.8f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = "serenade.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    ).build()

    val Lock: ImageVector by lazy {
        icon("lock") {
            moveTo(7f, 11f)
            horizontalLineTo(17f)
            arcTo(2f, 2f, 0f, false, true, 19f, 13f)
            verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 17f, 20f)
            horizontalLineTo(7f)
            arcTo(2f, 2f, 0f, false, true, 5f, 18f)
            verticalLineTo(13f)
            arcTo(2f, 2f, 0f, false, true, 7f, 11f)
            close()
            moveTo(8.5f, 11f)
            verticalLineTo(8f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8f)
            verticalLineTo(11f)
        }
    }

    val LockOpen: ImageVector by lazy {
        icon("lock_open") {
            moveTo(7f, 11f)
            horizontalLineTo(17f)
            arcTo(2f, 2f, 0f, false, true, 19f, 13f)
            verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 17f, 20f)
            horizontalLineTo(7f)
            arcTo(2f, 2f, 0f, false, true, 5f, 18f)
            verticalLineTo(13f)
            arcTo(2f, 2f, 0f, false, true, 7f, 11f)
            close()
            moveTo(8.5f, 11f)
            verticalLineTo(7.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15f, 6.2f)
        }
    }

    val MoreDots: ImageVector by lazy {
        ImageVector.Builder(
            name = "serenade.more_dots",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.White)) {
            listOf(6f, 12f, 18f).forEach { cx ->
                moveTo(cx + 1.55f, 12f)
                arcTo(1.55f, 1.55f, 0f, true, true, cx - 1.55f, 12f)
                arcTo(1.55f, 1.55f, 0f, true, true, cx + 1.55f, 12f)
                close()
            }
        }.build()
    }

    val Back: ImageVector by lazy {
        icon("back") {
            moveTo(15f, 6f)
            lineTo(9f, 12f)
            lineTo(15f, 18f)
        }
    }

    val Forward: ImageVector by lazy {
        icon("forward") {
            moveTo(9f, 6f)
            lineTo(15f, 12f)
            lineTo(9f, 18f)
        }
    }

    val Reload: ImageVector by lazy {
        icon("reload") {
            moveTo(19f, 12f)
            arcTo(7f, 7f, 0f, true, true, 16.9f, 7.0f)
            moveTo(19f, 4.5f)
            verticalLineTo(8.5f)
            horizontalLineTo(15f)
        }
    }

    val Stop: ImageVector by lazy {
        icon("stop") {
            moveTo(7f, 7f)
            lineTo(17f, 17f)
            moveTo(17f, 7f)
            lineTo(7f, 17f)
        }
    }

    val Close: ImageVector by lazy { Stop }

    val Plus: ImageVector by lazy {
        icon("plus", strokeWidth = 2.0f) {
            moveTo(12f, 5.5f)
            verticalLineTo(18.5f)
            moveTo(5.5f, 12f)
            horizontalLineTo(18.5f)
        }
    }

    val Search: ImageVector by lazy {
        icon("search") {
            moveTo(10.8f, 4.5f)
            arcTo(6.3f, 6.3f, 0f, true, true, 10.79f, 4.5f)
            close()
            moveTo(15.6f, 15.6f)
            lineTo(20f, 20f)
        }
    }

    val Bookmark: ImageVector by lazy {
        icon("bookmark") {
            moveTo(7f, 4.5f)
            horizontalLineTo(17f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 6f)
            verticalLineTo(19.5f)
            lineTo(12f, 15.2f)
            lineTo(5.5f, 19.5f)
            verticalLineTo(6f)
            arcTo(1.5f, 1.5f, 0f, false, true, 7f, 4.5f)
            close()
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "serenade.bookmark_filled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.White)) {
            moveTo(7f, 4.5f)
            horizontalLineTo(17f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 6f)
            verticalLineTo(19.5f)
            lineTo(12f, 15.2f)
            lineTo(5.5f, 19.5f)
            verticalLineTo(6f)
            arcTo(1.5f, 1.5f, 0f, false, true, 7f, 4.5f)
            close()
        }.build()
    }

    val Share: ImageVector by lazy {
        icon("share") {
            moveTo(12f, 15f)
            verticalLineTo(4.5f)
            moveTo(8.5f, 8f)
            lineTo(12f, 4.5f)
            lineTo(15.5f, 8f)
            moveTo(6f, 12.5f)
            verticalLineTo(18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 7.8f, 19.8f)
            horizontalLineTo(16.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 18f, 18f)
            verticalLineTo(12.5f)
        }
    }

    val Desktop: ImageVector by lazy {
        icon("desktop") {
            moveTo(4.5f, 6f)
            horizontalLineTo(19.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 21f, 7.5f)
            verticalLineTo(15.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 17f)
            horizontalLineTo(4.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 3f, 15.5f)
            verticalLineTo(7.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 6f)
            close()
            moveTo(8.5f, 20f)
            horizontalLineTo(15.5f)
            moveTo(12f, 17f)
            verticalLineTo(20f)
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("dark_mode") {
            moveTo(19f, 14.5f)
            arcTo(7.5f, 7.5f, 0f, true, true, 9.5f, 5f)
            arcTo(5.8f, 5.8f, 0f, false, false, 19f, 14.5f)
            close()
        }
    }

    val History: ImageVector by lazy {
        icon("history") {
            moveTo(12f, 5f)
            arcTo(7f, 7f, 0f, true, true, 5.8f, 8.8f)
            moveTo(5f, 5.2f)
            verticalLineTo(9.2f)
            horizontalLineTo(9f)
            moveTo(12f, 8.5f)
            verticalLineTo(12.2f)
            lineTo(14.8f, 14f)
        }
    }

    val Downloads: ImageVector by lazy {
        icon("downloads") {
            moveTo(12f, 4.5f)
            verticalLineTo(14.5f)
            moveTo(8f, 11f)
            lineTo(12f, 15f)
            lineTo(16f, 11f)
            moveTo(5f, 18.5f)
            horizontalLineTo(19f)
        }
    }

    val Settings: ImageVector by lazy {
        icon("settings") {
            moveTo(12f, 9f)
            arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
            close()
            moveTo(4f, 12f)
            horizontalLineTo(6.2f)
            moveTo(17.8f, 12f)
            horizontalLineTo(20f)
            moveTo(12f, 4f)
            verticalLineTo(6.2f)
            moveTo(12f, 17.8f)
            verticalLineTo(20f)
            moveTo(6.3f, 6.3f)
            lineTo(7.9f, 7.9f)
            moveTo(16.1f, 16.1f)
            lineTo(17.7f, 17.7f)
            moveTo(17.7f, 6.3f)
            lineTo(16.1f, 7.9f)
            moveTo(7.9f, 16.1f)
            lineTo(6.3f, 17.7f)
        }
    }

    val Archive: ImageVector by lazy {
        icon("archive") {
            moveTo(4f, 6.5f)
            horizontalLineTo(20f)
            arcTo(1f, 1f, 0f, false, true, 21f, 7.5f)
            verticalLineTo(9.5f)
            horizontalLineTo(3f)
            verticalLineTo(7.5f)
            arcTo(1f, 1f, 0f, false, true, 4f, 6.5f)
            close()
            moveTo(5f, 9.5f)
            verticalLineTo(17.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 6.5f, 19f)
            horizontalLineTo(17.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 19f, 17.5f)
            verticalLineTo(9.5f)
            moveTo(9.5f, 13.5f)
            horizontalLineTo(14.5f)
        }
    }

    val PrivateTab: ImageVector by lazy {
        icon("private_tab") {
            moveTo(4.5f, 12f)
            lineTo(7.2f, 6f)
            horizontalLineTo(16.8f)
            lineTo(19.5f, 12f)
            moveTo(3f, 12f)
            horizontalLineTo(21f)
            moveTo(8f, 15f)
            arcTo(2.4f, 2.4f, 0f, true, true, 7.99f, 15f)
            close()
            moveTo(16f, 15f)
            arcTo(2.4f, 2.4f, 0f, true, true, 15.99f, 15f)
            close()
            moveTo(10.4f, 17.4f)
            horizontalLineTo(13.6f)
        }
    }

    val VolumeOn: ImageVector by lazy {
        icon("volume_on") {
            moveTo(5f, 10f)
            horizontalLineTo(8.5f)
            lineTo(13f, 6f)
            verticalLineTo(18f)
            lineTo(8.5f, 14f)
            horizontalLineTo(5f)
            close()
            moveTo(16f, 9.2f)
            arcTo(4f, 4f, 0f, false, true, 16f, 14.8f)
            moveTo(18.5f, 7f)
            arcTo(7f, 7f, 0f, false, true, 18.5f, 17f)
        }
    }

    val VolumeOff: ImageVector by lazy {
        icon("volume_off") {
            moveTo(5f, 10f)
            horizontalLineTo(8.5f)
            lineTo(13f, 6f)
            verticalLineTo(18f)
            lineTo(8.5f, 14f)
            horizontalLineTo(5f)
            close()
            moveTo(16f, 9.5f)
            lineTo(20f, 14.5f)
            moveTo(20f, 9.5f)
            lineTo(16f, 14.5f)
        }
    }

    val Copy: ImageVector by lazy {
        icon("copy") {
            moveTo(9f, 9f)
            horizontalLineTo(18.5f)
            verticalLineTo(19f)
            horizontalLineTo(9f)
            close()
            moveTo(15f, 9f)
            verticalLineTo(5.5f)
            horizontalLineTo(5.5f)
            verticalLineTo(15.5f)
            horizontalLineTo(9f)
        }
    }

    val Paste: ImageVector by lazy {
        icon("paste") {
            moveTo(9f, 5f)
            horizontalLineTo(15f)
            verticalLineTo(8f)
            horizontalLineTo(9f)
            close()
            moveTo(9f, 6.5f)
            horizontalLineTo(6.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 5f, 8f)
            verticalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 6.5f, 20f)
            horizontalLineTo(17.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 19f, 18.5f)
            verticalLineTo(8f)
            arcTo(1.5f, 1.5f, 0f, false, false, 17.5f, 6.5f)
            horizontalLineTo(15f)
        }
    }

    val Trash: ImageVector by lazy {
        icon("trash") {
            moveTo(5f, 7f)
            horizontalLineTo(19f)
            moveTo(9.5f, 7f)
            verticalLineTo(4.8f)
            horizontalLineTo(14.5f)
            verticalLineTo(7f)
            moveTo(7f, 7f)
            verticalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 8.5f, 20f)
            horizontalLineTo(15.5f)
            arcTo(1.5f, 1.5f, 0f, false, false, 17f, 18.5f)
            verticalLineTo(7f)
        }
    }

    val Check: ImageVector by lazy {
        icon("check") {
            moveTo(5f, 12.5f)
            lineTo(9.8f, 17.2f)
            lineTo(19f, 7.5f)
        }
    }

    val Pip: ImageVector by lazy {
        icon("pip") {
            moveTo(3.5f, 5.5f)
            horizontalLineTo(20.5f)
            verticalLineTo(18.5f)
            horizontalLineTo(3.5f)
            close()
            moveTo(12f, 11.5f)
            horizontalLineTo(18f)
            verticalLineTo(16f)
            horizontalLineTo(12f)
            close()
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        icon("arrow_up_right") {
            moveTo(7f, 17f)
            lineTo(17f, 7f)
            moveTo(10f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(14f)
        }
    }

    val Alert: ImageVector by lazy {
        icon("alert") {
            moveTo(12f, 4.5f)
            lineTo(20f, 19f)
            horizontalLineTo(4f)
            close()
            moveTo(12f, 10f)
            verticalLineTo(13.8f)
            moveTo(12f, 16.4f)
            verticalLineTo(16.6f)
        }
    }
}
