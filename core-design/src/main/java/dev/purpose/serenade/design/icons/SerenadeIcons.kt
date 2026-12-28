package dev.purpose.serenade.design.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Sculptural geometric icon set for `serenade`, aligned to Serenity's optical style.
 * Built on a 24x24 grid with rounded squircles, EvenOdd cutouts, and balanced duotone depth.
 */
object SerenadeIcons {
    private val ink = SolidColor(Color.Black)

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = "serenade.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.fillPath(
        fillType: PathFillType = PathFillType.NonZero,
        alpha: Float = 1f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = ink,
            fillAlpha = alpha,
            pathFillType = fillType,
            pathBuilder = block,
        )
    }

    private fun ImageVector.Builder.strokePath(
        width: Float = 2.2f,
        alpha: Float = 1f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            stroke = ink,
            strokeAlpha = alpha,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    val Lock: ImageVector by lazy {
        icon("lock") {
            strokePath(width = 2.25f) {
                moveTo(8.1f, 10.6f)
                lineTo(8.1f, 7.6f)
                arcTo(3.9f, 3.9f, 0f, false, true, 15.9f, 7.6f)
                lineTo(15.9f, 10.6f)
            }
            fillPath(PathFillType.EvenOdd) {
                moveTo(7.4f, 10.2f)
                lineTo(16.6f, 10.2f)
                quadTo(19.6f, 10.2f, 19.6f, 13.2f)
                lineTo(19.6f, 17.8f)
                quadTo(19.6f, 20.8f, 16.6f, 20.8f)
                lineTo(7.4f, 20.8f)
                quadTo(4.4f, 20.8f, 4.4f, 17.8f)
                lineTo(4.4f, 13.2f)
                quadTo(4.4f, 10.2f, 7.4f, 10.2f)
                close()
                moveTo(12.0f, 13.9f)
                arcTo(1.45f, 1.45f, 0f, true, false, 12.0f, 16.8f)
                arcTo(1.45f, 1.45f, 0f, true, false, 12.0f, 13.9f)
                close()
            }
        }
    }

    val LockOpen: ImageVector by lazy {
        icon("lock_open") {
            strokePath(width = 2.25f, alpha = 0.85f) {
                moveTo(8.1f, 10.6f)
                lineTo(8.1f, 7.3f)
                arcTo(3.9f, 3.9f, 0f, false, true, 15.3f, 5.4f)
            }
            fillPath(PathFillType.EvenOdd) {
                moveTo(7.4f, 10.2f)
                lineTo(16.6f, 10.2f)
                quadTo(19.6f, 10.2f, 19.6f, 13.2f)
                lineTo(19.6f, 17.8f)
                quadTo(19.6f, 20.8f, 16.6f, 20.8f)
                lineTo(7.4f, 20.8f)
                quadTo(4.4f, 20.8f, 4.4f, 17.8f)
                lineTo(4.4f, 13.2f)
                quadTo(4.4f, 10.2f, 7.4f, 10.2f)
                close()
                moveTo(12.0f, 13.9f)
                arcTo(1.45f, 1.45f, 0f, true, false, 12.0f, 16.8f)
                arcTo(1.45f, 1.45f, 0f, true, false, 12.0f, 13.9f)
                close()
            }
        }
    }

    val MoreDots: ImageVector by lazy {
        icon("more_dots") {
            fillPath {
                listOf(5.8f, 12f, 18.2f).forEach { cx ->
                    moveTo(cx + 1.85f, 12f)
                    arcTo(1.85f, 1.85f, 0f, true, true, cx - 1.85f, 12f)
                    arcTo(1.85f, 1.85f, 0f, true, true, cx + 1.85f, 12f)
                    close()
                }
            }
        }
    }

    val Back: ImageVector by lazy {
        icon("back") {
            strokePath(width = 2.4f) {
                moveTo(14.8f, 5.8f)
                lineTo(8.6f, 12f)
                lineTo(14.8f, 18.2f)
            }
        }
    }

    val Forward: ImageVector by lazy {
        icon("forward") {
            strokePath(width = 2.4f) {
                moveTo(9.2f, 5.8f)
                lineTo(15.4f, 12f)
                lineTo(9.2f, 18.2f)
            }
        }
    }

    val Reload: ImageVector by lazy {
        icon("reload") {
            strokePath(width = 2.25f) {
                moveTo(5.0f, 10.2f)
                arcTo(7.2f, 7.2f, 0f, false, true, 17.5f, 7.1f)
            }
            strokePath(width = 2.25f, alpha = 0.72f) {
                moveTo(19.0f, 13.8f)
                arcTo(7.2f, 7.2f, 0f, false, true, 6.5f, 16.9f)
            }
            strokePath(width = 2.15f) {
                moveTo(18.1f, 4.6f)
                lineTo(18.0f, 8.1f)
                lineTo(14.5f, 8.0f)
            }
            strokePath(width = 2.15f, alpha = 0.72f) {
                moveTo(5.9f, 19.4f)
                lineTo(6.0f, 15.9f)
                lineTo(9.5f, 16.0f)
            }
        }
    }

    val Stop: ImageVector by lazy {
        icon("stop") {
            strokePath(width = 2.4f) {
                moveTo(7.0f, 7.0f)
                lineTo(17.0f, 17.0f)
                moveTo(17.0f, 7.0f)
                lineTo(7.0f, 17.0f)
            }
        }
    }

    val Close: ImageVector by lazy { Stop }

    val Plus: ImageVector by lazy {
        icon("plus") {
            fillPath {
                moveTo(12f, 4.5f)
                arcTo(1.45f, 1.45f, 0f, false, true, 13.45f, 5.95f)
                lineTo(13.45f, 10.55f)
                lineTo(18.05f, 10.55f)
                arcTo(1.45f, 1.45f, 0f, false, true, 19.5f, 12.0f)
                arcTo(1.45f, 1.45f, 0f, false, true, 18.05f, 13.45f)
                lineTo(13.45f, 13.45f)
                lineTo(13.45f, 18.05f)
                arcTo(1.45f, 1.45f, 0f, false, true, 12.0f, 19.5f)
                arcTo(1.45f, 1.45f, 0f, false, true, 10.55f, 18.05f)
                lineTo(10.55f, 13.45f)
                lineTo(5.95f, 13.45f)
                arcTo(1.45f, 1.45f, 0f, false, true, 4.5f, 12.0f)
                arcTo(1.45f, 1.45f, 0f, false, true, 5.95f, 10.55f)
                lineTo(10.55f, 10.55f)
                lineTo(10.55f, 5.95f)
                arcTo(1.45f, 1.45f, 0f, false, true, 12.0f, 4.5f)
                close()
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("search") {
            fillPath(alpha = 0.24f) {
                moveTo(10.8f, 4.2f)
                arcTo(6.6f, 6.6f, 0f, true, true, 10.79f, 4.2f)
                close()
            }
            strokePath(width = 2.25f) {
                moveTo(10.8f, 4.2f)
                arcTo(6.6f, 6.6f, 0f, true, true, 10.79f, 4.2f)
                close()
                moveTo(15.6f, 15.6f)
                lineTo(20.0f, 20.0f)
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        icon("bookmark") {
            fillPath(alpha = 0.20f) {
                moveTo(7.4f, 4.0f)
                lineTo(16.6f, 4.0f)
                quadTo(19.0f, 4.0f, 19.0f, 6.4f)
                lineTo(19.0f, 19.2f)
                quadTo(19.0f, 20.4f, 17.9f, 19.8f)
                lineTo(12.0f, 16.0f)
                lineTo(6.1f, 19.8f)
                quadTo(5.0f, 20.4f, 5.0f, 19.2f)
                lineTo(5.0f, 6.4f)
                quadTo(5.0f, 4.0f, 7.4f, 4.0f)
                close()
            }
            strokePath(width = 2.15f) {
                moveTo(7.4f, 4.0f)
                lineTo(16.6f, 4.0f)
                quadTo(19.0f, 4.0f, 19.0f, 6.4f)
                lineTo(19.0f, 19.2f)
                quadTo(19.0f, 20.4f, 17.9f, 19.8f)
                lineTo(12.0f, 16.0f)
                lineTo(6.1f, 19.8f)
                quadTo(5.0f, 20.4f, 5.0f, 19.2f)
                lineTo(5.0f, 6.4f)
                quadTo(5.0f, 4.0f, 7.4f, 4.0f)
                close()
            }
        }
    }

    val BookmarkFilled: ImageVector by lazy {
        icon("bookmark_filled") {
            fillPath {
                moveTo(7.4f, 3.6f)
                lineTo(16.6f, 3.6f)
                quadTo(19.2f, 3.6f, 19.2f, 6.2f)
                lineTo(19.2f, 19.4f)
                quadTo(19.2f, 20.7f, 18.0f, 20.0f)
                lineTo(12.0f, 16.0f)
                lineTo(6.0f, 20.0f)
                quadTo(4.8f, 20.7f, 4.8f, 19.4f)
                lineTo(4.8f, 6.2f)
                quadTo(4.8f, 3.6f, 7.4f, 3.6f)
                close()
            }
        }
    }

    val Share: ImageVector by lazy {
        icon("share") {
            fillPath(alpha = 0.24f) {
                moveTo(5.6f, 11.4f)
                lineTo(18.4f, 11.4f)
                quadTo(20.0f, 11.4f, 20.0f, 13.0f)
                lineTo(20.0f, 17.6f)
                quadTo(20.0f, 20.4f, 17.2f, 20.4f)
                lineTo(6.8f, 20.4f)
                quadTo(4.0f, 20.4f, 4.0f, 17.6f)
                lineTo(4.0f, 13.0f)
                quadTo(4.0f, 11.4f, 5.6f, 11.4f)
                close()
            }
            strokePath(width = 2.25f) {
                moveTo(12f, 15.2f)
                lineTo(12f, 4.2f)
                moveTo(8.1f, 8.0f)
                lineTo(12f, 4.0f)
                lineTo(15.9f, 8.0f)
                moveTo(5.2f, 12.6f)
                lineTo(5.2f, 17.6f)
                quadTo(5.2f, 20.0f, 7.6f, 20.0f)
                lineTo(16.4f, 20.0f)
                quadTo(18.8f, 20.0f, 18.8f, 17.6f)
                lineTo(18.8f, 12.6f)
            }
        }
    }

    val Desktop: ImageVector by lazy {
        icon("desktop") {
            fillPath(alpha = 0.22f) {
                moveTo(5.8f, 5.0f)
                lineTo(18.2f, 5.0f)
                quadTo(21.0f, 5.0f, 21.0f, 7.8f)
                lineTo(21.0f, 14.2f)
                quadTo(21.0f, 17.0f, 18.2f, 17.0f)
                lineTo(5.8f, 17.0f)
                quadTo(3.0f, 17.0f, 3.0f, 14.2f)
                lineTo(3.0f, 7.8f)
                quadTo(3.0f, 5.0f, 5.8f, 5.0f)
                close()
            }
            strokePath(width = 2.15f) {
                moveTo(5.8f, 5.0f)
                lineTo(18.2f, 5.0f)
                quadTo(21.0f, 5.0f, 21.0f, 7.8f)
                lineTo(21.0f, 14.2f)
                quadTo(21.0f, 17.0f, 18.2f, 17.0f)
                lineTo(5.8f, 17.0f)
                quadTo(3.0f, 17.0f, 3.0f, 14.2f)
                lineTo(3.0f, 7.8f)
                quadTo(3.0f, 5.0f, 5.8f, 5.0f)
                close()
                moveTo(8.5f, 20.0f)
                lineTo(15.5f, 20.0f)
                moveTo(12.0f, 17.0f)
                lineTo(12.0f, 20.0f)
            }
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("dark_mode") {
            fillPath {
                moveTo(19.6f, 14.4f)
                arcTo(7.9f, 7.9f, 0f, true, true, 9.6f, 4.4f)
                arcTo(6.1f, 6.1f, 0f, false, false, 19.6f, 14.4f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        icon("history") {
            fillPath(alpha = 0.22f) {
                moveTo(12.0f, 4.4f)
                arcTo(7.6f, 7.6f, 0f, true, false, 12.0f, 19.6f)
                arcTo(7.6f, 7.6f, 0f, true, false, 12.0f, 4.4f)
                close()
            }
            strokePath(width = 2.15f) {
                moveTo(12.0f, 4.6f)
                arcTo(7.4f, 7.4f, 0f, true, true, 5.4f, 8.6f)
                moveTo(4.8f, 4.9f)
                lineTo(4.8f, 9.1f)
                lineTo(9.0f, 9.1f)
                moveTo(12.0f, 8.4f)
                lineTo(12.0f, 12.2f)
                lineTo(14.9f, 14.1f)
            }
        }
    }

    val Downloads: ImageVector by lazy {
        icon("downloads") {
            fillPath(alpha = 0.36f) {
                moveTo(5.0f, 17.6f)
                lineTo(19.0f, 17.6f)
                arcTo(1.4f, 1.4f, 0f, false, true, 19.0f, 20.4f)
                lineTo(5.0f, 20.4f)
                arcTo(1.4f, 1.4f, 0f, false, true, 5.0f, 17.6f)
                close()
            }
            strokePath(width = 2.4f) {
                moveTo(12.0f, 4.0f)
                lineTo(12.0f, 14.0f)
                moveTo(7.8f, 10.6f)
                lineTo(12.0f, 14.8f)
                lineTo(16.2f, 10.6f)
            }
        }
    }

    /** Smooth chunky 6-tooth rounded gear matching Serenity's Set B trace. */
    val Settings: ImageVector by lazy {
        icon("settings") {
            fillPath(PathFillType.EvenOdd) {
                moveTo(9.97f, 4.02f)
                quadTo(10.17f, 2.98f, 11.22f, 2.98f)
                lineTo(12.78f, 2.98f)
                quadTo(13.83f, 2.98f, 14.03f, 4.02f)
                lineTo(14.11f, 4.45f)
                quadTo(14.31f, 5.48f, 15.22f, 6.00f)
                lineTo(15.58f, 6.21f)
                quadTo(16.49f, 6.74f, 17.49f, 6.39f)
                lineTo(17.90f, 6.25f)
                quadTo(18.89f, 5.90f, 19.42f, 6.81f)
                lineTo(20.20f, 8.17f)
                quadTo(20.72f, 9.08f, 19.93f, 9.77f)
                lineTo(19.60f, 10.05f)
                quadTo(18.80f, 10.74f, 18.80f, 11.79f)
                lineTo(18.80f, 12.21f)
                quadTo(18.80f, 13.26f, 19.60f, 13.95f)
                lineTo(19.93f, 14.23f)
                quadTo(20.72f, 14.92f, 20.20f, 15.83f)
                lineTo(19.42f, 17.19f)
                quadTo(18.89f, 18.10f, 17.90f, 17.75f)
                lineTo(17.49f, 17.61f)
                quadTo(16.49f, 17.26f, 15.58f, 17.79f)
                lineTo(15.22f, 18.00f)
                quadTo(14.31f, 18.52f, 14.11f, 19.55f)
                lineTo(14.03f, 19.98f)
                quadTo(13.83f, 21.02f, 12.78f, 21.02f)
                lineTo(11.22f, 21.02f)
                quadTo(10.17f, 21.02f, 9.97f, 19.98f)
                lineTo(9.89f, 19.55f)
                quadTo(9.69f, 18.52f, 8.78f, 18.00f)
                lineTo(8.42f, 17.79f)
                quadTo(7.51f, 17.26f, 6.51f, 17.61f)
                lineTo(6.10f, 17.75f)
                quadTo(5.11f, 18.10f, 4.58f, 17.19f)
                lineTo(3.80f, 15.83f)
                quadTo(3.28f, 14.92f, 4.07f, 14.23f)
                lineTo(4.40f, 13.95f)
                quadTo(5.20f, 13.26f, 5.20f, 12.21f)
                lineTo(5.20f, 11.79f)
                quadTo(5.20f, 10.74f, 4.40f, 10.05f)
                lineTo(4.07f, 9.77f)
                quadTo(3.28f, 9.08f, 3.80f, 8.17f)
                lineTo(4.58f, 6.81f)
                quadTo(5.11f, 5.90f, 6.10f, 6.25f)
                lineTo(6.51f, 6.39f)
                quadTo(7.51f, 6.74f, 8.42f, 6.21f)
                lineTo(8.78f, 6.00f)
                quadTo(9.69f, 5.48f, 9.89f, 4.45f)
                close()
                moveTo(12.0f, 8.87f)
                arcTo(3.13f, 3.13f, 0f, true, false, 12.0f, 15.13f)
                arcTo(3.13f, 3.13f, 0f, true, false, 12.0f, 8.87f)
                close()
            }
        }
    }

    val Archive: ImageVector by lazy {
        icon("archive") {
            fillPath(alpha = 0.56f) {
                moveTo(4.6f, 4.2f)
                lineTo(19.4f, 4.2f)
                quadTo(21.2f, 4.2f, 21.2f, 6.0f)
                lineTo(21.2f, 7.2f)
                quadTo(21.2f, 8.6f, 19.8f, 8.6f)
                lineTo(4.2f, 8.6f)
                quadTo(2.8f, 8.6f, 2.8f, 7.2f)
                lineTo(2.8f, 6.0f)
                quadTo(2.8f, 4.2f, 4.6f, 4.2f)
                close()
            }
            fillPath(PathFillType.EvenOdd) {
                moveTo(4.2f, 9.8f)
                lineTo(19.8f, 9.8f)
                lineTo(19.8f, 17.2f)
                quadTo(19.8f, 20.0f, 17.0f, 20.0f)
                lineTo(7.0f, 20.0f)
                quadTo(4.2f, 20.0f, 4.2f, 17.2f)
                close()
                moveTo(9.4f, 13.0f)
                lineTo(14.6f, 13.0f)
                arcTo(1.1f, 1.1f, 0f, false, true, 14.6f, 15.2f)
                lineTo(9.4f, 15.2f)
                arcTo(1.1f, 1.1f, 0f, false, true, 9.4f, 13.0f)
                close()
            }
        }
    }

    val PrivateTab: ImageVector by lazy {
        icon("private_tab") {
            fillPath(alpha = 0.88f) {
                moveTo(6.2f, 10.6f)
                lineTo(8.1f, 5.4f)
                quadTo(8.5f, 4.2f, 9.8f, 4.5f)
                lineTo(12.0f, 5.1f)
                lineTo(14.2f, 4.5f)
                quadTo(15.5f, 4.2f, 15.9f, 5.4f)
                lineTo(17.8f, 10.6f)
                close()
            }
            strokePath(width = 2.25f) {
                moveTo(3.2f, 11.4f)
                lineTo(20.8f, 11.4f)
            }
            fillPath(alpha = 0.35f) {
                moveTo(7.8f, 13.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 7.8f, 19.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 7.8f, 13.4f)
                close()
                moveTo(16.2f, 13.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 16.2f, 19.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 16.2f, 13.4f)
                close()
            }
            strokePath(width = 2.0f) {
                moveTo(7.8f, 13.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 7.8f, 19.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 7.8f, 13.4f)
                close()
                moveTo(16.2f, 13.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 16.2f, 19.4f)
                arcTo(3.0f, 3.0f, 0f, true, false, 16.2f, 13.4f)
                close()
                moveTo(10.8f, 16.4f)
                lineTo(13.2f, 16.4f)
            }
        }
    }

    val VolumeOn: ImageVector by lazy {
        icon("volume_on") {
            fillPath {
                moveTo(4.0f, 9.6f)
                lineTo(7.8f, 9.6f)
                lineTo(12.2f, 5.8f)
                quadTo(13.4f, 4.9f, 13.4f, 6.4f)
                lineTo(13.4f, 17.6f)
                quadTo(13.4f, 19.1f, 12.2f, 18.2f)
                lineTo(7.8f, 14.4f)
                lineTo(4.0f, 14.4f)
                quadTo(2.8f, 14.4f, 2.8f, 13.2f)
                lineTo(2.8f, 10.8f)
                quadTo(2.8f, 9.6f, 4.0f, 9.6f)
                close()
            }
            strokePath(width = 2.15f) {
                moveTo(16.2f, 9.0f)
                arcTo(4.2f, 4.2f, 0f, false, true, 16.2f, 15.0f)
            }
            strokePath(width = 2.15f, alpha = 0.56f) {
                moveTo(19.0f, 6.6f)
                arcTo(7.4f, 7.4f, 0f, false, true, 19.0f, 17.4f)
            }
        }
    }

    val VolumeOff: ImageVector by lazy {
        icon("volume_off") {
            fillPath(alpha = 0.85f) {
                moveTo(4.0f, 9.6f)
                lineTo(7.8f, 9.6f)
                lineTo(12.2f, 5.8f)
                quadTo(13.4f, 4.9f, 13.4f, 6.4f)
                lineTo(13.4f, 17.6f)
                quadTo(13.4f, 19.1f, 12.2f, 18.2f)
                lineTo(7.8f, 14.4f)
                lineTo(4.0f, 14.4f)
                quadTo(2.8f, 14.4f, 2.8f, 13.2f)
                lineTo(2.8f, 10.8f)
                quadTo(2.8f, 9.6f, 4.0f, 9.6f)
                close()
            }
            strokePath(width = 2.25f) {
                moveTo(16.2f, 9.5f)
                lineTo(20.6f, 14.5f)
                moveTo(20.6f, 9.5f)
                lineTo(16.2f, 14.5f)
            }
        }
    }

    /** Layered dual-tone glass copy cards matching Serenity. */
    val Copy: ImageVector by lazy {
        icon("copy") {
            fillPath(alpha = 0.34f) {
                moveTo(6.8f, 3.4f)
                lineTo(14.2f, 3.4f)
                quadTo(16.2f, 3.4f, 16.2f, 5.4f)
                lineTo(16.2f, 6.4f)
                lineTo(10.0f, 6.4f)
                quadTo(6.6f, 6.4f, 6.6f, 9.8f)
                lineTo(6.6f, 16.2f)
                lineTo(6.8f, 16.2f)
                quadTo(4.6f, 16.2f, 4.6f, 14.0f)
                lineTo(4.6f, 5.6f)
                quadTo(4.6f, 3.4f, 6.8f, 3.4f)
                close()
            }
            fillPath {
                moveTo(10.0f, 7.8f)
                lineTo(17.2f, 7.8f)
                quadTo(19.6f, 7.8f, 19.6f, 10.2f)
                lineTo(19.6f, 18.0f)
                quadTo(19.6f, 20.4f, 17.2f, 20.4f)
                lineTo(10.0f, 20.4f)
                quadTo(7.6f, 20.4f, 7.6f, 18.0f)
                lineTo(7.6f, 10.2f)
                quadTo(7.6f, 7.8f, 10.0f, 7.8f)
                close()
            }
        }
    }

    val Paste: ImageVector by lazy {
        icon("paste") {
            fillPath(alpha = 0.62f) {
                moveTo(9.4f, 3.4f)
                lineTo(14.6f, 3.4f)
                quadTo(16.0f, 3.4f, 16.0f, 4.8f)
                lineTo(16.0f, 6.8f)
                quadTo(16.0f, 8.2f, 14.6f, 8.2f)
                lineTo(9.4f, 8.2f)
                quadTo(8.0f, 8.2f, 8.0f, 6.8f)
                lineTo(8.0f, 4.8f)
                quadTo(8.0f, 3.4f, 9.4f, 3.4f)
                close()
            }
            fillPath(alpha = 0.30f) {
                moveTo(6.8f, 6.4f)
                lineTo(17.2f, 6.4f)
                quadTo(19.6f, 6.4f, 19.6f, 8.8f)
                lineTo(19.6f, 18.2f)
                quadTo(19.6f, 20.6f, 17.2f, 20.6f)
                lineTo(6.8f, 20.6f)
                quadTo(4.4f, 20.6f, 4.4f, 18.2f)
                lineTo(4.4f, 8.8f)
                quadTo(4.4f, 6.4f, 6.8f, 6.4f)
                close()
            }
            strokePath(width = 2.0f) {
                moveTo(6.8f, 6.4f)
                lineTo(17.2f, 6.4f)
                quadTo(19.6f, 6.4f, 19.6f, 8.8f)
                lineTo(19.6f, 18.2f)
                quadTo(19.6f, 20.6f, 17.2f, 20.6f)
                lineTo(6.8f, 20.6f)
                quadTo(4.4f, 20.6f, 4.4f, 18.2f)
                lineTo(4.4f, 8.8f)
                quadTo(4.4f, 6.4f, 6.8f, 6.4f)
                close()
            }
        }
    }

    /** Soft rounded trash bin with floating translucent lid matching Serenity. */
    val Trash: ImageVector by lazy {
        icon("trash") {
            fillPath(alpha = 0.62f) {
                moveTo(9.4f, 3.3f)
                lineTo(14.6f, 3.3f)
                quadTo(15.8f, 3.3f, 15.8f, 4.5f)
                lineTo(15.8f, 5.5f)
                lineTo(19.2f, 5.5f)
                quadTo(20.2f, 5.5f, 20.2f, 6.5f)
                quadTo(20.2f, 7.5f, 19.2f, 7.5f)
                lineTo(4.8f, 7.5f)
                quadTo(3.8f, 7.5f, 3.8f, 6.5f)
                quadTo(3.8f, 5.5f, 4.8f, 5.5f)
                lineTo(8.2f, 5.5f)
                lineTo(8.2f, 4.5f)
                quadTo(8.2f, 3.3f, 9.4f, 3.3f)
                close()
            }
            fillPath(PathFillType.EvenOdd) {
                moveTo(6.1f, 8.9f)
                lineTo(17.9f, 8.9f)
                lineTo(17.0f, 18.6f)
                quadTo(16.8f, 20.8f, 14.6f, 20.8f)
                lineTo(9.4f, 20.8f)
                quadTo(7.2f, 20.8f, 7.0f, 18.6f)
                close()
                moveTo(10.0f, 11.4f)
                quadTo(10.8f, 11.4f, 10.8f, 12.2f)
                lineTo(10.8f, 17.2f)
                quadTo(10.8f, 18.0f, 10.0f, 18.0f)
                quadTo(9.2f, 18.0f, 9.2f, 17.2f)
                lineTo(9.2f, 12.2f)
                quadTo(9.2f, 11.4f, 10.0f, 11.4f)
                close()
                moveTo(14.0f, 11.4f)
                quadTo(14.8f, 11.4f, 14.8f, 12.2f)
                lineTo(14.8f, 17.2f)
                quadTo(14.8f, 18.0f, 14.0f, 18.0f)
                quadTo(13.2f, 18.0f, 13.2f, 17.2f)
                lineTo(13.2f, 12.2f)
                quadTo(13.2f, 11.4f, 14.0f, 11.4f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("check") {
            strokePath(width = 2.5f) {
                moveTo(5.0f, 12.6f)
                lineTo(9.8f, 17.4f)
                lineTo(19.0f, 7.0f)
            }
        }
    }

    val Pip: ImageVector by lazy {
        icon("pip") {
            fillPath(alpha = 0.24f) {
                moveTo(5.8f, 5.0f)
                lineTo(18.2f, 5.0f)
                quadTo(21.0f, 5.0f, 21.0f, 7.8f)
                lineTo(21.0f, 16.2f)
                quadTo(21.0f, 19.0f, 18.2f, 19.0f)
                lineTo(5.8f, 19.0f)
                quadTo(3.0f, 19.0f, 3.0f, 16.2f)
                lineTo(3.0f, 7.8f)
                quadTo(3.0f, 5.0f, 5.8f, 5.0f)
                close()
            }
            strokePath(width = 2.0f) {
                moveTo(5.8f, 5.0f)
                lineTo(18.2f, 5.0f)
                quadTo(21.0f, 5.0f, 21.0f, 7.8f)
                lineTo(21.0f, 16.2f)
                quadTo(21.0f, 19.0f, 18.2f, 19.0f)
                lineTo(5.8f, 19.0f)
                quadTo(3.0f, 19.0f, 3.0f, 16.2f)
                lineTo(3.0f, 7.8f)
                quadTo(3.0f, 5.0f, 5.8f, 5.0f)
                close()
            }
            fillPath {
                moveTo(12.6f, 11.4f)
                lineTo(17.2f, 11.4f)
                quadTo(18.8f, 11.4f, 18.8f, 13.0f)
                lineTo(18.8f, 15.2f)
                quadTo(18.8f, 16.8f, 17.2f, 16.8f)
                lineTo(12.6f, 16.8f)
                quadTo(11.0f, 16.8f, 11.0f, 15.2f)
                lineTo(11.0f, 13.0f)
                quadTo(11.0f, 11.4f, 12.6f, 11.4f)
                close()
            }
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        icon("arrow_up_right") {
            strokePath(width = 2.35f) {
                moveTo(7.0f, 17.0f)
                lineTo(17.0f, 7.0f)
                moveTo(9.8f, 7.0f)
                lineTo(17.0f, 7.0f)
                lineTo(17.0f, 14.2f)
            }
        }
    }

    val Alert: ImageVector by lazy {
        icon("alert") {
            fillPath(PathFillType.EvenOdd) {
                moveTo(10.35f, 4.1f)
                quadTo(12.0f, 1.5f, 13.65f, 4.1f)
                lineTo(20.6f, 17.2f)
                quadTo(21.7f, 19.6f, 19.2f, 19.6f)
                lineTo(4.8f, 19.6f)
                quadTo(2.3f, 19.6f, 3.4f, 17.2f)
                close()
                moveTo(12.0f, 8.8f)
                arcTo(1.1f, 1.1f, 0f, false, true, 13.1f, 9.9f)
                lineTo(13.1f, 13.2f)
                arcTo(1.1f, 1.1f, 0f, false, true, 10.9f, 13.2f)
                lineTo(10.9f, 9.9f)
                arcTo(1.1f, 1.1f, 0f, false, true, 12.0f, 8.8f)
                close()
                moveTo(12.0f, 15.1f)
                arcTo(1.2f, 1.2f, 0f, true, false, 12.0f, 17.5f)
                arcTo(1.2f, 1.2f, 0f, true, false, 12.0f, 15.1f)
                close()
            }
        }
    }
}
