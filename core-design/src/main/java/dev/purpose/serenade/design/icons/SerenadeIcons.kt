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
 * Clean iOS 15 SF Symbols-inspired icon set rebuilt from scratch on a 24x24 optical grid.
 * Uses consistent stroke weight (1.75), rounded caps/joins, and minimal geometric balance.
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

    /** lock.fill — crisp SF Symbol padlock for secure URLs. */
    val Lock: ImageVector by lazy {
        symbol("lock") {
            stroke(width = 1.75f) {
                moveTo(8.5f, 10.5f)
                lineTo(8.5f, 7.6f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 7.6f)
                lineTo(15.5f, 10.5f)
            }
            fill {
                moveTo(7.5f, 10.2f)
                lineTo(16.5f, 10.2f)
                arcTo(2.3f, 2.3f, 0f, false, true, 18.8f, 12.5f)
                lineTo(18.8f, 18.0f)
                arcTo(2.3f, 2.3f, 0f, false, true, 16.5f, 20.3f)
                lineTo(7.5f, 20.3f)
                arcTo(2.3f, 2.3f, 0f, false, true, 5.2f, 18.0f)
                lineTo(5.2f, 12.5f)
                arcTo(2.3f, 2.3f, 0f, false, true, 7.5f, 10.2f)
                close()
            }
        }
    }

    /** lock.open — light outline open padlock. */
    val LockOpen: ImageVector by lazy {
        symbol("lock_open") {
            stroke(width = 1.75f) {
                moveTo(8.5f, 10.2f)
                lineTo(8.5f, 7.4f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.2f, 6.0f)
            }
            stroke(width = 1.75f) {
                moveTo(7.5f, 10.2f)
                lineTo(16.5f, 10.2f)
                arcTo(2.2f, 2.2f, 0f, false, true, 18.7f, 12.4f)
                lineTo(18.7f, 17.8f)
                arcTo(2.2f, 2.2f, 0f, false, true, 16.5f, 20.0f)
                lineTo(7.5f, 20.0f)
                arcTo(2.2f, 2.2f, 0f, false, true, 5.3f, 17.8f)
                lineTo(5.3f, 12.4f)
                arcTo(2.2f, 2.2f, 0f, false, true, 7.5f, 10.2f)
                close()
            }
        }
    }

    /** ellipsis — crisp iOS three dots. */
    val MoreDots: ImageVector by lazy {
        symbol("more_dots") {
            fill {
                listOf(6.2f, 12.0f, 17.8f).forEach { cx ->
                    moveTo(cx + 1.55f, 12.0f)
                    arcTo(1.55f, 1.55f, 0f, true, true, cx - 1.55f, 12.0f)
                    arcTo(1.55f, 1.55f, 0f, true, true, cx + 1.55f, 12.0f)
                    close()
                }
            }
        }
    }

    /** chevron.left — authentic iOS navigation chevron. */
    val Back: ImageVector by lazy {
        symbol("back") {
            stroke(width = 2.0f) {
                moveTo(15.0f, 5.5f)
                lineTo(8.5f, 12.0f)
                lineTo(15.0f, 18.5f)
            }
        }
    }

    /** chevron.right — authentic iOS disclosure/forward chevron. */
    val Forward: ImageVector by lazy {
        symbol("forward") {
            stroke(width = 2.0f) {
                moveTo(9.0f, 5.5f)
                lineTo(15.5f, 12.0f)
                lineTo(9.0f, 18.5f)
            }
        }
    }

    /** arrow.clockwise — iOS 15 Safari reload symbol. */
    val Reload: ImageVector by lazy {
        symbol("reload") {
            stroke(width = 1.75f) {
                moveTo(18.0f, 8.6f)
                arcTo(6.8f, 6.8f, 0f, true, false, 18.5f, 14.0f)
            }
            stroke(width = 1.75f) {
                moveTo(18.3f, 4.7f)
                lineTo(18.1f, 8.7f)
                lineTo(14.2f, 8.5f)
            }
        }
    }

    /** xmark — refined thin rounded cross. */
    val Stop: ImageVector by lazy {
        symbol("stop") {
            stroke(width = 1.9f) {
                moveTo(7.0f, 7.0f)
                lineTo(17.0f, 17.0f)
                moveTo(17.0f, 7.0f)
                lineTo(7.0f, 17.0f)
            }
        }
    }

    val Close: ImageVector by lazy { Stop }

    /** plus — balanced iOS 15 plus symbol. */
    val Plus: ImageVector by lazy {
        symbol("plus") {
            stroke(width = 1.9f) {
                moveTo(12.0f, 5.0f)
                lineTo(12.0f, 19.0f)
                moveTo(5.0f, 12.0f)
                lineTo(19.0f, 12.0f)
            }
        }
    }

    /** magnifyingglass — classic iOS search icon. */
    val Search: ImageVector by lazy {
        symbol("search") {
            stroke(width = 1.75f) {
                moveTo(10.8f, 4.5f)
                arcTo(6.3f, 6.3f, 0f, true, true, 10.79f, 4.5f)
                close()
                moveTo(15.4f, 15.4f)
                lineTo(19.6f, 19.6f)
            }
        }
    }

    /** bookmark — clean SF Symbol outline. */
    val Bookmark: ImageVector by lazy {
        symbol("bookmark") {
            stroke(width = 1.75f) {
                moveTo(6.8f, 4.2f)
                lineTo(17.2f, 4.2f)
                arcTo(1.6f, 1.6f, 0f, false, true, 18.8f, 5.8f)
                lineTo(18.8f, 19.4f)
                lineTo(12.0f, 14.8f)
                lineTo(5.2f, 19.4f)
                lineTo(5.2f, 5.8f)
                arcTo(1.6f, 1.6f, 0f, false, true, 6.8f, 4.2f)
                close()
            }
        }
    }

    /** bookmark.fill — clean filled bookmark. */
    val BookmarkFilled: ImageVector by lazy {
        symbol("bookmark_filled") {
            fill {
                moveTo(6.8f, 4.0f)
                lineTo(17.2f, 4.0f)
                arcTo(1.8f, 1.8f, 0f, false, true, 19.0f, 5.8f)
                lineTo(19.0f, 19.5f)
                quadTo(19.0f, 20.3f, 18.2f, 19.8f)
                lineTo(12.0f, 15.6f)
                lineTo(5.8f, 19.8f)
                quadTo(5.0f, 20.3f, 5.0f, 19.5f)
                lineTo(5.0f, 5.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 6.8f, 4.0f)
                close()
            }
        }
    }

    /** square.and.arrow.up — authentic iOS share icon. */
    val Share: ImageVector by lazy {
        symbol("share") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 14.2f)
                lineTo(12.0f, 3.8f)
                moveTo(8.5f, 7.2f)
                lineTo(12.0f, 3.6f)
                lineTo(15.5f, 7.2f)
            }
            stroke(width = 1.75f) {
                moveTo(8.4f, 10.2f)
                lineTo(6.8f, 10.2f)
                arcTo(1.8f, 1.8f, 0f, false, false, 5.0f, 12.0f)
                lineTo(5.0f, 18.2f)
                arcTo(1.8f, 1.8f, 0f, false, false, 6.8f, 20.0f)
                lineTo(17.2f, 20.0f)
                arcTo(1.8f, 1.8f, 0f, false, false, 19.0f, 18.2f)
                lineTo(19.0f, 12.0f)
                arcTo(1.8f, 1.8f, 0f, false, false, 17.2f, 10.2f)
                lineTo(15.6f, 10.2f)
            }
        }
    }

    /** desktopcomputer — clean iOS desktop site icon. */
    val Desktop: ImageVector by lazy {
        symbol("desktop") {
            stroke(width = 1.75f) {
                moveTo(5.0f, 4.8f)
                lineTo(19.0f, 4.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 20.8f, 6.6f)
                lineTo(20.8f, 14.6f)
                arcTo(1.8f, 1.8f, 0f, false, true, 19.0f, 16.4f)
                lineTo(5.0f, 16.4f)
                arcTo(1.8f, 1.8f, 0f, false, true, 3.2f, 14.6f)
                lineTo(3.2f, 6.6f)
                arcTo(1.8f, 1.8f, 0f, false, true, 5.0f, 4.8f)
                close()
                moveTo(12.0f, 16.4f)
                lineTo(12.0f, 19.8f)
                moveTo(8.5f, 19.8f)
                lineTo(15.5f, 19.8f)
            }
        }
    }

    /** moon — crisp outline crescent moon. */
    val DarkMode: ImageVector by lazy {
        symbol("dark_mode") {
            stroke(width = 1.75f) {
                moveTo(19.4f, 14.6f)
                arcTo(7.8f, 7.8f, 0f, true, true, 9.4f, 4.6f)
                arcTo(6.1f, 6.1f, 0f, false, false, 19.4f, 14.6f)
                close()
            }
        }
    }

    /** clock.arrow.circlepath — crisp monoline history clock with counter-clockwise arrow. */
    val History: ImageVector by lazy {
        symbol("history") {
            // Circular arc leaving open upper-left entry for arrowhead
            stroke(width = 1.75f) {
                moveTo(5.15f, 8.6f)
                arcTo(7.7f, 7.7f, 0f, true, true, 4.9f, 15.1f)
            }
            // Counter-clockwise arrowhead angled along the upper-left tangent
            stroke(width = 1.75f) {
                moveTo(4.3f, 5.1f)
                lineTo(4.8f, 8.9f)
                lineTo(8.5f, 8.2f)
            }
            // Clock hands (12:00 -> ~12:20)
            stroke(width = 1.75f) {
                moveTo(12.0f, 7.7f)
                lineTo(12.0f, 12.1f)
                lineTo(15.0f, 13.8f)
            }
        }
    }

    /** arrow.down.circle — iOS 15 Safari downloads icon. */
    val Downloads: ImageVector by lazy {
        symbol("downloads") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 4.0f)
                arcTo(8.0f, 8.0f, 0f, true, true, 11.99f, 4.0f)
                close()
                moveTo(12.0f, 8.2f)
                lineTo(12.0f, 15.6f)
                moveTo(8.8f, 12.6f)
                lineTo(12.0f, 15.8f)
                lineTo(15.2f, 12.6f)
            }
        }
    }

    /** gearshape — optically centered rounded SF-style settings gear on 24x24 grid. */
    val Settings: ImageVector by lazy {
        symbol("settings") {
            stroke(width = 1.75f) {
                moveTo(12.0f, 8.85f)
                arcTo(3.15f, 3.15f, 0f, true, true, 11.99f, 8.85f)
                close()
            }
            stroke(width = 1.75f) {
                // Smooth 8-tooth symmetric gear centered exactly at (12, 12)
                moveTo(10.55f, 3.25f)
                quadTo(12.0f, 2.9f, 13.45f, 3.25f)
                lineTo(13.95f, 5.45f)
                quadTo(14.9f, 5.75f, 15.7f, 6.2f)
                lineTo(17.6f, 5.0f)
                quadTo(18.75f, 5.75f, 19.55f, 6.95f)
                lineTo(18.35f, 8.85f)
                quadTo(18.8f, 9.65f, 19.1f, 10.6f)
                lineTo(21.25f, 11.05f)
                quadTo(21.55f, 12.5f, 21.25f, 13.95f)
                lineTo(19.1f, 14.4f)
                quadTo(18.8f, 15.35f, 18.35f, 16.15f)
                lineTo(19.55f, 18.05f)
                quadTo(18.75f, 19.25f, 17.6f, 20.0f)
                lineTo(15.7f, 18.8f)
                quadTo(14.9f, 19.25f, 13.95f, 19.55f)
                lineTo(13.45f, 21.75f)
                quadTo(12.0f, 22.1f, 10.55f, 21.75f)
                lineTo(10.05f, 19.55f)
                quadTo(9.1f, 19.25f, 8.3f, 18.8f)
                lineTo(6.4f, 20.0f)
                quadTo(5.25f, 19.25f, 4.45f, 18.05f)
                lineTo(5.65f, 16.15f)
                quadTo(5.2f, 15.35f, 4.9f, 14.4f)
                lineTo(2.75f, 13.95f)
                quadTo(2.45f, 12.5f, 2.75f, 11.05f)
                lineTo(4.9f, 10.6f)
                quadTo(5.2f, 9.65f, 5.65f, 8.85f)
                lineTo(4.45f, 6.95f)
                quadTo(5.25f, 5.75f, 6.4f, 5.0f)
                lineTo(8.3f, 6.2f)
                quadTo(9.1f, 5.75f, 10.05f, 5.45f)
                close()
            }
        }
    }

    /** archivebox — iOS archive symbol. */
    val Archive: ImageVector by lazy {
        symbol("archive") {
            stroke(width = 1.75f) {
                moveTo(4.5f, 4.5f)
                lineTo(19.5f, 4.5f)
                arcTo(1.2f, 1.2f, 0f, false, true, 20.7f, 5.7f)
                lineTo(20.7f, 7.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 19.5f, 9.0f)
                lineTo(4.5f, 9.0f)
                arcTo(1.2f, 1.2f, 0f, false, true, 3.3f, 7.8f)
                lineTo(3.3f, 5.7f)
                arcTo(1.2f, 1.2f, 0f, false, true, 4.5f, 4.5f)
                close()
                moveTo(5.0f, 9.0f)
                lineTo(5.0f, 17.7f)
                arcTo(1.8f, 1.8f, 0f, false, false, 6.8f, 19.5f)
                lineTo(17.2f, 19.5f)
                arcTo(1.8f, 1.8f, 0f, false, false, 19.0f, 17.7f)
                lineTo(19.0f, 9.0f)
                moveTo(9.8f, 13.0f)
                lineTo(14.2f, 13.0f)
            }
        }
    }

    /** hand.raised / eyeglasses — refined iOS private browsing icon. */
    val PrivateTab: ImageVector by lazy {
        symbol("private_tab") {
            stroke(width = 1.75f) {
                moveTo(6.4f, 10.6f)
                lineTo(8.2f, 5.6f)
                quadTo(8.6f, 4.5f, 9.8f, 4.8f)
                lineTo(12.0f, 5.3f)
                lineTo(14.2f, 4.8f)
                quadTo(15.4f, 4.5f, 15.8f, 5.6f)
                lineTo(17.6f, 10.6f)
                moveTo(3.5f, 10.8f)
                lineTo(20.5f, 10.8f)
                moveTo(7.8f, 13.3f)
                arcTo(2.7f, 2.7f, 0f, true, false, 7.8f, 18.7f)
                arcTo(2.7f, 2.7f, 0f, true, false, 7.8f, 13.3f)
                close()
                moveTo(16.2f, 13.3f)
                arcTo(2.7f, 2.7f, 0f, true, false, 16.2f, 18.7f)
                arcTo(2.7f, 2.7f, 0f, true, false, 16.2f, 13.3f)
                close()
                moveTo(10.5f, 16.0f)
                lineTo(13.5f, 16.0f)
            }
        }
    }

    /** speaker.wave.2 — crisp iOS audio playing icon. */
    val VolumeOn: ImageVector by lazy {
        symbol("volume_on") {
            stroke(width = 1.75f) {
                moveTo(4.2f, 9.5f)
                lineTo(7.8f, 9.5f)
                lineTo(12.2f, 5.8f)
                lineTo(12.2f, 18.2f)
                lineTo(7.8f, 14.5f)
                lineTo(4.2f, 14.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 3.2f, 13.5f)
                lineTo(3.2f, 10.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 4.2f, 9.5f)
                close()
                moveTo(15.6f, 9.2f)
                arcTo(3.8f, 3.8f, 0f, false, true, 15.6f, 14.8f)
                moveTo(18.2f, 6.8f)
                arcTo(7.0f, 7.0f, 0f, false, true, 18.2f, 17.2f)
            }
        }
    }

    /** speaker.slash — crisp iOS muted icon. */
    val VolumeOff: ImageVector by lazy {
        symbol("volume_off") {
            stroke(width = 1.75f) {
                moveTo(4.2f, 9.5f)
                lineTo(7.8f, 9.5f)
                lineTo(12.2f, 5.8f)
                lineTo(12.2f, 18.2f)
                lineTo(7.8f, 14.5f)
                lineTo(4.2f, 14.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 3.2f, 13.5f)
                lineTo(3.2f, 10.5f)
                arcTo(1.0f, 1.0f, 0f, false, true, 4.2f, 9.5f)
                close()
                moveTo(15.6f, 9.6f)
                lineTo(20.0f, 14.4f)
                moveTo(20.0f, 9.6f)
                lineTo(15.6f, 14.4f)
            }
        }
    }

    /** square.on.square — authentic iOS Safari tabs icon. */
    val Copy: ImageVector by lazy {
        symbol("copy") {
            stroke(width = 1.75f) {
                moveTo(10.0f, 8.2f)
                lineTo(17.8f, 8.2f)
                arcTo(1.7f, 1.7f, 0f, false, true, 19.5f, 9.9f)
                lineTo(19.5f, 17.8f)
                arcTo(1.7f, 1.7f, 0f, false, true, 17.8f, 19.5f)
                lineTo(10.0f, 19.5f)
                arcTo(1.7f, 1.7f, 0f, false, true, 8.3f, 17.8f)
                lineTo(8.3f, 9.9f)
                arcTo(1.7f, 1.7f, 0f, false, true, 10.0f, 8.2f)
                close()
                moveTo(8.3f, 15.6f)
                lineTo(6.2f, 15.6f)
                arcTo(1.7f, 1.7f, 0f, false, true, 4.5f, 13.9f)
                lineTo(4.5f, 6.2f)
                arcTo(1.7f, 1.7f, 0f, false, true, 6.2f, 4.5f)
                lineTo(14.0f, 4.5f)
                arcTo(1.7f, 1.7f, 0f, false, true, 15.7f, 6.2f)
                lineTo(15.7f, 8.2f)
            }
        }
    }

    /** doc.on.clipboard — crisp iOS paste symbol. */
    val Paste: ImageVector by lazy {
        symbol("paste") {
            stroke(width = 1.75f) {
                moveTo(9.2f, 4.0f)
                lineTo(14.8f, 4.0f)
                arcTo(1.2f, 1.2f, 0f, false, true, 16.0f, 5.2f)
                lineTo(16.0f, 6.6f)
                arcTo(1.2f, 1.2f, 0f, false, true, 14.8f, 7.8f)
                lineTo(9.2f, 7.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 8.0f, 6.6f)
                lineTo(8.0f, 5.2f)
                arcTo(1.2f, 1.2f, 0f, false, true, 9.2f, 4.0f)
                close()
                moveTo(8.0f, 5.9f)
                lineTo(6.6f, 5.9f)
                arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 7.7f)
                lineTo(4.8f, 18.0f)
                arcTo(1.8f, 1.8f, 0f, false, false, 6.6f, 19.8f)
                lineTo(17.4f, 19.8f)
                arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 18.0f)
                lineTo(19.2f, 7.7f)
                arcTo(1.8f, 1.8f, 0f, false, false, 17.4f, 5.9f)
                lineTo(16.0f, 5.9f)
            }
        }
    }

    /** trash — crisp iOS outline trash bin. */
    val Trash: ImageVector by lazy {
        symbol("trash") {
            stroke(width = 1.75f) {
                moveTo(4.5f, 6.8f)
                lineTo(19.5f, 6.8f)
                moveTo(9.2f, 6.8f)
                lineTo(9.2f, 4.8f)
                arcTo(1.0f, 1.0f, 0f, false, true, 10.2f, 3.8f)
                lineTo(13.8f, 3.8f)
                arcTo(1.0f, 1.0f, 0f, false, true, 14.8f, 4.8f)
                lineTo(14.8f, 6.8f)
                moveTo(6.4f, 6.8f)
                lineTo(7.2f, 18.2f)
                arcTo(1.8f, 1.8f, 0f, false, false, 9.0f, 19.9f)
                lineTo(15.0f, 19.9f)
                arcTo(1.8f, 1.8f, 0f, false, false, 16.8f, 18.2f)
                lineTo(17.6f, 6.8f)
                moveTo(10.3f, 10.8f)
                lineTo(10.3f, 16.2f)
                moveTo(13.7f, 10.8f)
                lineTo(13.7f, 16.2f)
            }
        }
    }

    /** checkmark — clean iOS checkmark. */
    val Check: ImageVector by lazy {
        symbol("check") {
            stroke(width = 2.1f) {
                moveTo(5.2f, 12.6f)
                lineTo(9.8f, 17.2f)
                lineTo(18.8f, 7.2f)
            }
        }
    }

    /** pip — crisp picture-in-picture symbol. */
    val Pip: ImageVector by lazy {
        symbol("pip") {
            stroke(width = 1.75f) {
                moveTo(4.8f, 5.2f)
                lineTo(19.2f, 5.2f)
                arcTo(1.8f, 1.8f, 0f, false, true, 21.0f, 7.0f)
                lineTo(21.0f, 17.0f)
                arcTo(1.8f, 1.8f, 0f, false, true, 19.2f, 18.8f)
                lineTo(4.8f, 18.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 3.0f, 17.0f)
                lineTo(3.0f, 7.0f)
                arcTo(1.8f, 1.8f, 0f, false, true, 4.8f, 5.2f)
                close()
            }
            fill {
                moveTo(12.6f, 11.4f)
                lineTo(17.4f, 11.4f)
                arcTo(1.2f, 1.2f, 0f, false, true, 18.6f, 12.6f)
                lineTo(18.6f, 15.2f)
                arcTo(1.2f, 1.2f, 0f, false, true, 17.4f, 16.4f)
                lineTo(12.6f, 16.4f)
                arcTo(1.2f, 1.2f, 0f, false, true, 11.4f, 15.2f)
                lineTo(11.4f, 12.6f)
                arcTo(1.2f, 1.2f, 0f, false, true, 12.6f, 11.4f)
                close()
            }
        }
    }

    /** arrow.up.right — diagonal link arrow. */
    val ArrowUpRight: ImageVector by lazy {
        symbol("arrow_up_right") {
            stroke(width = 1.9f) {
                moveTo(7.2f, 16.8f)
                lineTo(16.8f, 7.2f)
                moveTo(9.8f, 7.2f)
                lineTo(16.8f, 7.2f)
                lineTo(16.8f, 14.2f)
            }
        }
    }

    /** exclamationmark.triangle — crisp outline warning triangle. */
    val Alert: ImageVector by lazy {
        symbol("alert") {
            stroke(width = 1.75f) {
                moveTo(10.6f, 4.6f)
                quadTo(12.0f, 2.2f, 13.4f, 4.6f)
                lineTo(20.2f, 16.8f)
                quadTo(21.4f, 19.0f, 18.9f, 19.0f)
                lineTo(5.1f, 19.0f)
                quadTo(2.6f, 19.0f, 3.8f, 16.8f)
                close()
                moveTo(12.0f, 9.2f)
                lineTo(12.0f, 13.2f)
            }
            fill {
                moveTo(12.0f, 15.1f)
                arcTo(1.05f, 1.05f, 0f, true, false, 12.0f, 17.2f)
                arcTo(1.05f, 1.05f, 0f, true, false, 12.0f, 15.1f)
                close()
            }
        }
    }
}
