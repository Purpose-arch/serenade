package dev.purpose.serenade.design.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Refined monoline icon set on a 24x24 optical grid.
 * Uniform stroke weight (1.75), rounded caps/joins, centered visual mass, and smooth geometry.
 */
object SerenadeIcons {
    private val ink = SolidColor(Color.Black)

    private fun symbol(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = "serenade.sf.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.stroke(
        width: Float = 1.75f,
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

    private fun ImageVector.Builder.fill(
        alpha: Float = 1f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = ink,
            fillAlpha = alpha,
            pathBuilder = block,
        )
    }

    /** lock.fill — crisp centered padlock for secure URLs. */
    val Lock: ImageVector by lazy {
        symbol("lock") {
            stroke(width = 1.75f) {
                moveTo(8.5f, 10.2f)
                lineTo(8.5f, 7.6f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 7.6f)
                lineTo(15.5f, 10.2f)
            }
            fill {
                moveTo(7.8f, 10.0f)
                lineTo(16.2f, 10.0f)
                arcTo(2.4f, 2.4f, 0f, false, true, 18.6f, 12.4f)
                lineTo(18.6f, 17.6f)
                arcTo(2.4f, 2.4f, 0f, false, true, 16.2f, 20.0f)
                lineTo(7.8f, 20.0f)
                arcTo(2.4f, 2.4f, 0f, false, true, 5.4f, 17.6f)
                lineTo(5.4f, 12.4f)
                arcTo(2.4f, 2.4f, 0f, false, true, 7.8f, 10.0f)
                close()
            }
        }
    }

    /** lock.open — light outline open padlock. */
    val LockOpen: ImageVector by lazy {
        symbol("lock_open") {
            stroke(width = 1.75f) {
                moveTo(8.5f, 10.0f)
                lineTo(8.5f, 7.4f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.1f, 5.9f)
            }
            stroke(width = 1.75f) {
                moveTo(7.8f, 10.0f)
                lineTo(16.2f, 10.0f)
                arcTo(2.2f, 2.2f, 0f, false, true, 18.4f, 12.2f)
                lineTo(18.4f, 17.6f)
                arcTo(2.2f, 2.2f, 0f, false, true, 16.2f, 19.8f)
                lineTo(7.8f, 19.8f)
                arcTo(2.2f, 2.2f, 0f, false, true, 5.6f, 17.6f)
                lineTo(5.6f, 12.2f)
                arcTo(2.2f, 2.2f, 0f, false, true, 7.8f, 10.0f)
                close()
            }
        }
    }

    /** ellipsis — evenly spaced horizontal dots. */
    val MoreDots: ImageVector by lazy {
        symbol("more_dots") {
            fill {
                listOf(6.0f, 12.0f, 18.0f).forEach { cx ->
                    moveTo(cx + 1.5f, 12.0f)
                    arcTo(1.5f, 1.5f, 0f, true, true, cx - 1.5f, 12.0f)
                    arcTo(1.5f, 1.5f, 0f, true, true, cx + 1.5f, 12.0f)
                    close()
                }
            }
        }
    }

    /** chevron.left — optically centered navigation chevron. */
    val Back: ImageVector by lazy {
        symbol("back") {
            stroke(width = 1.75f) {
                moveTo(14.5f, 6.0f)
                lineTo(8.5f, 12.0f)
                lineTo(14.5f, 18.0f)
            }
        }
    }

    /** chevron.right — optically centered disclosure/forward chevron. */
    val Forward: ImageVector by lazy {
        symbol("forward") {
            stroke(width = 1.75f) {
                moveTo(9.5f, 6.0f)
                lineTo(15.5f, 12.0f)
                lineTo(9.5f, 18.0f)
            }
        }
    }

    /** arrow.clockwise — smooth balanced reload arc. */
    val Reload: ImageVector by lazy {
        symbol("reload") {
            stroke(width = 1.75f) {
                moveTo(18.0f, 8.8f)
                arcTo(6.7f, 6.7f, 0f, true, false, 18.4f, 14.0f)
            }
            stroke(width = 1.75f) {
                moveTo(18.4f, 5.1f)
                lineTo(18.1f, 8.9f)
                lineTo(14.4f, 8.6f)
            }
        }
    }

    /** xmark — refined centered rounded cross. */
    val Stop: ImageVector by lazy {
        symbol("stop") {
            stroke(width = 1.75f) {
                moveTo(7.2f, 7.2f)
                lineTo(16.8f, 16.8f)
                moveTo(16.8f, 7.2f)
                lineTo(7.2f, 16.8f)
            }
        }
    }

    val Close: ImageVector by lazy { Stop }

    /** plus — balanced centered plus symbol. */
    val Plus: ImageVector by lazy {
        symbol("plus") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 5.5f)
                lineTo(12.0f, 18.5f)
                moveTo(5.5f, 12.0f)
                lineTo(18.5f, 12.0f)
            }
        }
    }

    /** magnifyingglass — balanced search icon. */
    val Search: ImageVector by lazy {
        symbol("search") {
            stroke(width = 1.75f) {
                moveTo(10.8f, 4.7f)
                arcTo(6.1f, 6.1f, 0f, true, true, 10.79f, 4.7f)
                close()
                moveTo(15.3f, 15.3f)
                lineTo(19.4f, 19.4f)
            }
        }
    }

    /** bookmark — soft rounded outline bookmark. */
    val Bookmark: ImageVector by lazy {
        symbol("bookmark") {
            stroke(width = 1.75f) {
                moveTo(7.4f, 4.5f)
                lineTo(16.6f, 4.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 18.4f, 6.3f)
                lineTo(18.4f, 19.0f)
                quadTo(18.4f, 19.7f, 17.7f, 19.2f)
                lineTo(12.0f, 15.2f)
                lineTo(6.3f, 19.2f)
                quadTo(5.6f, 19.7f, 5.6f, 19.0f)
                lineTo(5.6f, 6.3f)
                arcTo(1.8f, 1.8f, 0f, false, true, 7.4f, 4.5f)
                close()
            }
        }
    }

    /** bookmark.fill — soft rounded filled bookmark. */
    val BookmarkFilled: ImageVector by lazy {
        symbol("bookmark_filled") {
            fill {
                moveTo(7.4f, 4.2f)
                lineTo(16.6f, 4.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 18.6f, 6.2f)
                lineTo(18.6f, 19.2f)
                quadTo(18.6f, 20.0f, 17.8f, 19.45f)
                lineTo(12.0f, 15.3f)
                lineTo(6.2f, 19.45f)
                quadTo(5.4f, 20.0f, 5.4f, 19.2f)
                lineTo(5.4f, 6.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 7.4f, 4.2f)
                close()
            }
        }
    }

    /** square.and.arrow.up — refined symmetric share icon. */
    val Share: ImageVector by lazy {
        symbol("share") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 14.0f)
                lineTo(12.0f, 4.5f)
                moveTo(8.6f, 7.8f)
                lineTo(12.0f, 4.4f)
                lineTo(15.4f, 7.8f)
            }
            stroke(width = 1.75f) {
                moveTo(8.5f, 10.6f)
                lineTo(7.2f, 10.6f)
                arcTo(2.0f, 2.0f, 0f, false, false, 5.2f, 12.6f)
                lineTo(5.2f, 17.6f)
                arcTo(2.0f, 2.0f, 0f, false, false, 7.2f, 19.6f)
                lineTo(16.8f, 19.6f)
                arcTo(2.0f, 2.0f, 0f, false, false, 18.8f, 17.6f)
                lineTo(18.8f, 12.6f)
                arcTo(2.0f, 2.0f, 0f, false, false, 16.8f, 10.6f)
                lineTo(15.5f, 10.6f)
            }
        }
    }

    /** desktopcomputer — clean rounded display monitor. */
    val Desktop: ImageVector by lazy {
        symbol("desktop") {
            stroke(width = 1.75f) {
                moveTo(5.5f, 5.0f)
                lineTo(18.5f, 5.0f)
                arcTo(2.0f, 2.0f, 0f, false, true, 20.5f, 7.0f)
                lineTo(20.5f, 14.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 18.5f, 16.2f)
                lineTo(5.5f, 16.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 3.5f, 14.2f)
                lineTo(3.5f, 7.0f)
                arcTo(2.0f, 2.0f, 0f, false, true, 5.5f, 5.0f)
                close()
                moveTo(12.0f, 16.2f)
                lineTo(12.0f, 19.2f)
                moveTo(8.8f, 19.2f)
                lineTo(15.2f, 19.2f)
            }
        }
    }

    /** moon — smooth outline crescent moon. */
    val DarkMode: ImageVector by lazy {
        symbol("dark_mode") {
            stroke(width = 1.75f) {
                moveTo(19.2f, 14.6f)
                arcTo(7.5f, 7.5f, 0f, true, true, 9.4f, 4.8f)
                arcTo(5.9f, 5.9f, 0f, false, false, 19.2f, 14.6f)
                close()
            }
        }
    }

    /** clock.arrow.circlepath — balanced monoline history clock with smooth tangent arrow. */
    val History: ImageVector by lazy {
        symbol("history") {
            stroke(width = 1.75f) {
                moveTo(5.4f, 8.8f)
                arcTo(7.3f, 7.3f, 0f, true, true, 5.15f, 14.8f)
            }
            stroke(width = 1.75f) {
                moveTo(4.7f, 5.6f)
                lineTo(5.15f, 8.95f)
                lineTo(8.5f, 8.4f)
            }
            stroke(width = 1.75f) {
                moveTo(12.0f, 8.0f)
                lineTo(12.0f, 12.1f)
                lineTo(14.8f, 13.7f)
            }
        }
    }

    /** arrow.down.circle — clean centered downloads icon. */
    val Downloads: ImageVector by lazy {
        symbol("downloads") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 4.5f)
                arcTo(7.5f, 7.5f, 0f, true, true, 11.99f, 4.5f)
                close()
                moveTo(12.0f, 8.5f)
                lineTo(12.0f, 15.3f)
                moveTo(9.0f, 12.5f)
                lineTo(12.0f, 15.5f)
                lineTo(15.0f, 12.5f)
            }
        }
    }

    /** gear — mathematically symmetric 6-lobe smooth monoline gear on 24x24 grid. */
    val Settings: ImageVector by lazy {
        symbol("settings") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 9.2f)
                arcTo(2.8f, 2.8f, 0f, true, true, 11.99f, 9.2f)
                close()
            }
            stroke(width = 1.75f) {
                val cx = 12f
                val cy = 12f
                val rInner = 6.6f
                val rOuter = 8.4f
                val teeth = 8
                val step = (2.0 * Math.PI) / teeth
                val samples = 64
                for (i in 0..samples) {
                    val theta = (i.toDouble() / samples) * (2.0 * Math.PI) - Math.PI / 2.0
                    val phase = (theta / step) * (2.0 * Math.PI)
                    val wave = ((cos(phase) * 1.15).coerceIn(-1.0, 1.0) + 1.0) * 0.5
                    val r = (rInner + (rOuter - rInner) * wave).toFloat()
                    val x = cx + r * cos(theta).toFloat()
                    val y = cy + r * sin(theta).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        }
    }

    /** archivebox — clean symmetric archive box. */
    val Archive: ImageVector by lazy {
        symbol("archive") {
            stroke(width = 1.75f) {
                moveTo(4.7f, 4.8f)
                lineTo(19.3f, 4.8f)
                arcTo(1.3f, 1.3f, 0f, false, true, 20.6f, 6.1f)
                lineTo(20.6f, 8.0f)
                arcTo(1.3f, 1.3f, 0f, false, true, 19.3f, 9.3f)
                lineTo(4.7f, 9.3f)
                arcTo(1.3f, 1.3f, 0f, false, true, 3.4f, 8.0f)
                lineTo(3.4f, 6.1f)
                arcTo(1.3f, 1.3f, 0f, false, true, 4.7f, 4.8f)
                close()
                moveTo(5.2f, 9.3f)
                lineTo(5.2f, 17.4f)
                arcTo(1.8f, 1.8f, 0f, false, false, 7.0f, 19.2f)
                lineTo(17.0f, 19.2f)
                arcTo(1.8f, 1.8f, 0f, false, false, 18.8f, 17.4f)
                lineTo(18.8f, 9.3f)
                moveTo(9.8f, 13.2f)
                lineTo(14.2f, 13.2f)
            }
        }
    }

    /** incognito — balanced private browsing icon. */
    val PrivateTab: ImageVector by lazy {
        symbol("private_tab") {
            stroke(width = 1.75f) {
                moveTo(6.5f, 10.6f)
                lineTo(8.3f, 5.7f)
                quadTo(8.7f, 4.6f, 9.9f, 4.9f)
                lineTo(12.0f, 5.4f)
                lineTo(14.1f, 4.9f)
                quadTo(15.3f, 4.6f, 15.7f, 5.7f)
                lineTo(17.5f, 10.6f)
                moveTo(3.8f, 10.8f)
                lineTo(20.2f, 10.8f)
                moveTo(7.9f, 13.4f)
                arcTo(2.6f, 2.6f, 0f, true, false, 7.9f, 18.6f)
                arcTo(2.6f, 2.6f, 0f, true, false, 7.9f, 13.4f)
                close()
                moveTo(16.1f, 13.4f)
                arcTo(2.6f, 2.6f, 0f, true, false, 16.1f, 18.6f)
                arcTo(2.6f, 2.6f, 0f, true, false, 16.1f, 13.4f)
                close()
                moveTo(10.5f, 16.0f)
                lineTo(13.5f, 16.0f)
            }
        }
    }

    /** speaker.wave.2 — crisp audio playing icon. */
    val VolumeOn: ImageVector by lazy {
        symbol("volume_on") {
            stroke(width = 1.75f) {
                moveTo(4.5f, 9.5f)
                lineTo(7.8f, 9.5f)
                lineTo(12.0f, 6.0f)
                lineTo(12.0f, 18.0f)
                lineTo(7.8f, 14.5f)
                lineTo(4.5f, 14.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 3.5f, 13.5f)
                lineTo(3.5f, 10.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 4.5f, 9.5f)
                close()
                moveTo(15.4f, 9.4f)
                arcTo(3.6f, 3.6f, 0f, false, true, 15.4f, 14.6f)
                moveTo(18.0f, 7.0f)
                arcTo(6.8f, 6.8f, 0f, false, true, 18.0f, 17.0f)
            }
        }
    }

    /** speaker.slash — crisp muted icon. */
    val VolumeOff: ImageVector by lazy {
        symbol("volume_off") {
            stroke(width = 1.75f) {
                moveTo(4.5f, 9.5f)
                lineTo(7.8f, 9.5f)
                lineTo(12.0f, 6.0f)
                lineTo(12.0f, 18.0f)
                lineTo(7.8f, 14.5f)
                lineTo(4.5f, 14.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 3.5f, 13.5f)
                lineTo(3.5f, 10.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 4.5f, 9.5f)
                close()
                moveTo(15.6f, 9.8f)
                lineTo(19.8f, 14.2f)
                moveTo(19.8f, 9.8f)
                lineTo(15.6f, 14.2f)
            }
        }
    }

    /** square.on.square — balanced overlapping rounded tabs icon. */
    val Copy: ImageVector by lazy {
        symbol("copy") {
            stroke(width = 1.75f) {
                moveTo(10.2f, 8.6f)
                lineTo(17.2f, 8.6f)
                arcTo(2.0f, 2.0f, 0f, false, true, 19.2f, 10.6f)
                lineTo(19.2f, 17.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 17.2f, 19.2f)
                lineTo(10.2f, 19.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 8.2f, 17.2f)
                lineTo(8.2f, 10.6f)
                arcTo(2.0f, 2.0f, 0f, false, true, 10.2f, 8.6f)
                close()
                moveTo(8.2f, 15.2f)
                lineTo(6.8f, 15.2f)
                arcTo(2.0f, 2.0f, 0f, false, true, 4.8f, 13.2f)
                lineTo(4.8f, 6.8f)
                arcTo(2.0f, 2.0f, 0f, false, true, 6.8f, 4.8f)
                lineTo(13.4f, 4.8f)
                arcTo(2.0f, 2.0f, 0f, false, true, 15.4f, 6.8f)
                lineTo(15.4f, 8.6f)
            }
        }
    }

    /** doc.on.clipboard — crisp rounded paste symbol. */
    val Paste: ImageVector by lazy {
        symbol("paste") {
            stroke(width = 1.75f) {
                moveTo(9.4f, 4.2f)
                lineTo(14.6f, 4.2f)
                arcTo(1.2f, 1.2f, 0f, false, true, 15.8f, 5.4f)
                lineTo(15.8f, 6.6f)
                arcTo(1.2f, 1.2f, 0f, false, true, 14.6f, 7.8f)
                lineTo(9.4f, 7.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 8.2f, 6.6f)
                lineTo(8.2f, 5.4f)
                arcTo(1.2f, 1.2f, 0f, false, true, 9.4f, 4.2f)
                close()
                moveTo(8.2f, 6.0f)
                lineTo(6.8f, 6.0f)
                arcTo(1.8f, 1.8f, 0f, false, false, 5.0f, 7.8f)
                lineTo(5.0f, 17.8f)
                arcTo(1.8f, 1.8f, 0f, false, false, 6.8f, 19.6f)
                lineTo(17.2f, 19.6f)
                arcTo(1.8f, 1.8f, 0f, false, false, 19.0f, 17.8f)
                lineTo(19.0f, 7.8f)
                arcTo(1.8f, 1.8f, 0f, false, false, 17.2f, 6.0f)
                lineTo(15.8f, 6.0f)
            }
        }
    }

    /** trash — clean symmetric outline trash bin. */
    val Trash: ImageVector by lazy {
        symbol("trash") {
            stroke(width = 1.75f) {
                moveTo(4.8f, 6.9f)
                lineTo(19.2f, 6.9f)
                moveTo(9.3f, 6.9f)
                lineTo(9.3f, 5.0f)
                arcTo(1.0f, 1.0f, 0f, false, true, 10.3f, 4.0f)
                lineTo(13.7f, 4.0f)
                arcTo(1.0f, 1.0f, 0f, false, true, 14.7f, 5.0f)
                lineTo(14.7f, 6.9f)
                moveTo(6.6f, 6.9f)
                lineTo(7.3f, 17.9f)
                arcTo(1.8f, 1.8f, 0f, false, false, 9.1f, 19.6f)
                lineTo(14.9f, 19.6f)
                arcTo(1.8f, 1.8f, 0f, false, false, 16.7f, 17.9f)
                lineTo(17.4f, 6.9f)
                moveTo(10.3f, 10.9f)
                lineTo(10.3f, 15.9f)
                moveTo(13.7f, 10.9f)
                lineTo(13.7f, 15.9f)
            }
        }
    }

    /** checkmark — clean balanced checkmark. */
    val Check: ImageVector by lazy {
        symbol("check") {
            stroke(width = 1.85f) {
                moveTo(5.6f, 12.6f)
                lineTo(9.9f, 16.9f)
                lineTo(18.4f, 7.6f)
            }
        }
    }

    /** pip — crisp picture-in-picture symbol. */
    val Pip: ImageVector by lazy {
        symbol("pip") {
            stroke(width = 1.75f) {
                moveTo(5.0f, 5.4f)
                lineTo(19.0f, 5.4f)
                arcTo(1.9f, 1.9f, 0f, false, true, 20.9f, 7.3f)
                lineTo(20.9f, 16.7f)
                arcTo(1.9f, 1.9f, 0f, false, true, 19.0f, 18.6f)
                lineTo(5.0f, 18.6f)
                arcTo(1.9f, 1.9f, 0f, false, true, 3.1f, 16.7f)
                lineTo(3.1f, 7.3f)
                arcTo(1.9f, 1.9f, 0f, false, true, 5.0f, 5.4f)
                close()
            }
            fill {
                moveTo(12.6f, 11.4f)
                lineTo(17.3f, 11.4f)
                arcTo(1.2f, 1.2f, 0f, false, true, 18.5f, 12.6f)
                lineTo(18.5f, 15.1f)
                arcTo(1.2f, 1.2f, 0f, false, true, 17.3f, 16.3f)
                lineTo(12.6f, 16.3f)
                arcTo(1.2f, 1.2f, 0f, false, true, 11.4f, 15.1f)
                lineTo(11.4f, 12.6f)
                arcTo(1.2f, 1.2f, 0f, false, true, 12.6f, 11.4f)
                close()
            }
        }
    }

    /** arrow.up.right — diagonal link arrow. */
    val ArrowUpRight: ImageVector by lazy {
        symbol("arrow_up_right") {
            stroke(width = 1.75f) {
                moveTo(7.4f, 16.6f)
                lineTo(16.6f, 7.4f)
                moveTo(9.8f, 7.4f)
                lineTo(16.6f, 7.4f)
                lineTo(16.6f, 14.2f)
            }
        }
    }

    /** exclamationmark.triangle — smooth rounded warning triangle. */
    val Alert: ImageVector by lazy {
        symbol("alert") {
            stroke(width = 1.75f) {
                moveTo(10.6f, 4.8f)
                quadTo(12.0f, 2.4f, 13.4f, 4.8f)
                lineTo(20.0f, 16.6f)
                quadTo(21.2f, 18.8f, 18.7f, 18.8f)
                lineTo(5.3f, 18.8f)
                quadTo(2.8f, 18.8f, 4.0f, 16.6f)
                close()
                moveTo(12.0f, 9.2f)
                lineTo(12.0f, 13.0f)
            }
            fill {
                moveTo(12.0f, 15.0f)
                arcTo(1.0f, 1.0f, 0f, true, false, 12.0f, 17.0f)
                arcTo(1.0f, 1.0f, 0f, true, false, 12.0f, 15.0f)
                close()
            }
        }
    }
}
