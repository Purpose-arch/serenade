package dev.purpose.serenade.design.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Final Serenade icon set on a 24x24 optical grid.
 * Imported from serenade_icons_final.zip (28 icons / 29 SVG files; DarkMode, PrivateTab,
 * and PrivateTabOff remain from the previous set as marked ignored in manifest.json).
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

    private fun ImageVector.Builder.svgStroke(
        d: String,
        width: Float = 1.8f,
        alpha: Float = 1f,
    ) {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = ink,
            strokeAlpha = alpha,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.svgFill(
        d: String,
        alpha: Float = 1f,
        fillType: PathFillType = PathFillType.NonZero,
    ) {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            pathFillType = fillType,
            fill = ink,
            fillAlpha = alpha,
        )
    }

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
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = ink,
            fillAlpha = alpha,
            pathFillType = fillType,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.roundedRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        val rr = r.coerceAtMost(minOf(w, h) / 2f)
        moveTo(x + rr, y)
        lineTo(x + w - rr, y)
        arcTo(rr, rr, 0f, false, true, x + w, y + rr)
        lineTo(x + w, y + h - rr)
        arcTo(rr, rr, 0f, false, true, x + w - rr, y + h)
        lineTo(x + rr, y + h)
        arcTo(rr, rr, 0f, false, true, x, y + h - rr)
        lineTo(x, y + rr)
        arcTo(rr, rr, 0f, false, true, x + rr, y)
        close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, false, true, cx - r, cy)
        arcTo(r, r, 0f, false, true, cx + r, cy)
        close()
    }

    /** Lock — Lock.svg (round3 s03, solid clean padlock). */
    val Lock: ImageVector by lazy {
        symbol("lock") {
            svgStroke("M8.2 10.6V7.6A3.8 3.8 0 0 1 15.8 7.6V10.6", width = 2.35f)
            fill { roundedRect(4.6f, 10.2f, 14.8f, 10.2f, 3.2f) }
        }
    }

    /** LockOpen — LockOpen.svg (round3 s03, solid clean open padlock). */
    val LockOpen: ImageVector by lazy {
        symbol("lock_open") {
            svgStroke("M8.2 10.6V7.4A3.8 3.8 0 0 1 15.3 5.6", width = 2.35f)
            fill { roundedRect(4.6f, 10.2f, 14.8f, 10.2f, 3.2f) }
        }
    }

    /** MoreDots — MoreDots.svg (v06, 3 vertical dots). */
    val MoreDots: ImageVector by lazy {
        symbol("more_dots") {
            fill {
                circle(12f, 5.8f, 1.9f)
                circle(12f, 12f, 1.9f)
                circle(12f, 18.2f, 1.9f)
            }
        }
    }

    /** Back — Back.svg (v04, filled blade). */
    val Back: ImageVector by lazy {
        symbol("back") {
            svgFill("M15.8 5.6A1.1 1.1 0 0 1 17.4 6.6V17.4A1.1 1.1 0 0 1 15.8 18.4L6.8 13.0A1.15 1.15 0 0 1 6.8 11.0Z")
        }
    }

    /** Forward — Forward.svg (v04, filled blade). */
    val Forward: ImageVector by lazy {
        symbol("forward") {
            svgFill("M8.2 5.6A1.1 1.1 0 0 0 6.6 6.6V17.4A1.1 1.1 0 0 0 8.2 18.4L17.2 13.0A1.15 1.15 0 0 0 17.2 11.0Z")
        }
    }

    /** Reload — Reload.svg (v01, classic circular reload arrow). */
    val Reload: ImageVector by lazy {
        symbol("reload") {
            svgStroke("M19.5 12A7.5 7.5 0 1 1 17.2 6.6M19.5 4.5V8.6H15.4", width = 1.9f)
        }
    }

    /** Stop — Stop.svg / Close.svg (v02, filled capsule cross). */
    val Stop: ImageVector by lazy {
        symbol("stop") {
            svgFill("M6.0 6.0A1.45 1.45 0 0 1 8.05 6.0L12 9.95L15.95 6.0A1.45 1.45 0 0 1 18.0 8.05L14.05 12L18.0 15.95A1.45 1.45 0 0 1 15.95 18.0L12 14.05L8.05 18.0A1.45 1.45 0 0 1 6.0 15.95L9.95 12L6.0 8.05A1.45 1.45 0 0 1 6.0 6.0Z")
        }
    }

    val Close: ImageVector by lazy { Stop }

    /** Plus — Plus.svg (v02, filled capsule plus). */
    val Plus: ImageVector by lazy {
        symbol("plus") {
            svgFill("M12 4.5A1.45 1.45 0 0 1 13.45 5.95V10.55H18.05A1.45 1.45 0 0 1 19.5 12A1.45 1.45 0 0 1 18.05 13.45H13.45V18.05A1.45 1.45 0 0 1 12 19.5A1.45 1.45 0 0 1 10.55 18.05V13.45H5.95A1.45 1.45 0 0 1 4.5 12A1.45 1.45 0 0 1 5.95 10.55H10.55V5.95A1.45 1.45 0 0 1 12 4.5Z")
        }
    }

    /** Search — Search.svg (v05, bold ring magnifying glass). */
    val Search: ImageVector by lazy {
        symbol("search") {
            svgFill(
                "M10.8 3.6A7.2 7.2 0 1 1 5.7 15.9A7.2 7.2 0 0 1 10.8 3.6ZM10.8 6.4A4.4 4.4 0 1 0 10.8 15.2A4.4 4.4 0 0 0 10.8 6.4Z",
                fillType = PathFillType.EvenOdd,
            )
            stroke(width = 2.8f) {
                moveTo(16.0f, 16.0f)
                lineTo(20.0f, 20.0f)
            }
        }
    }

    /** Bookmark — Bookmark.svg (v06, heart outline). */
    val Bookmark: ImageVector by lazy {
        symbol("bookmark") {
            svgStroke(
                "M12 19.6C12 19.6 4.2 14.8 4.2 9.4A4.4 4.4 0 0 1 12 6.8A4.4 4.4 0 0 1 19.8 9.4C19.8 14.8 12 19.6 12 19.6Z",
                width = 1.85f,
            )
        }
    }

    /** BookmarkFilled — BookmarkFilled.svg (v06, heart filled). */
    val BookmarkFilled: ImageVector by lazy {
        symbol("bookmark_filled") {
            svgFill("M12 20.0C12 20.0 3.8 15.0 3.8 9.2A4.6 4.6 0 0 1 12 6.5A4.6 4.6 0 0 1 20.2 9.2C20.2 15.0 12 20.0 12 20.0Z")
        }
    }

    /** Share — Share.svg (v10, share link). */
    val Share: ImageVector by lazy {
        symbol("share") {
            svgStroke(
                "M10.2 13.8L13.8 10.2M10.9 7.8L12.8 5.9A3.8 3.8 0 0 1 18.2 11.3L16.3 13.2M13.1 16.2L11.2 18.1A3.8 3.8 0 0 1 5.8 12.7L7.7 10.8",
                width = 2.15f,
            )
        }
    }

    /** Desktop — Desktop.svg (v06, floating display). */
    val Desktop: ImageVector by lazy {
        symbol("desktop") {
            stroke(width = 1.9f) { roundedRect(2.8f, 5.2f, 18.4f, 11.4f, 3.6f) }
            stroke(width = 2.5f) {
                moveTo(8.8f, 19.6f)
                lineTo(15.2f, 19.6f)
            }
        }
    }


    /** History — History.svg (v01, clock back). */
    val History: ImageVector by lazy {
        symbol("history") {
            svgStroke(
                "M4.2 12A7.8 7.8 0 1 0 6.5 6.5L4.2 8.8M4.2 4.6V8.8H8.4M12 7.8V12.2L14.8 13.9",
                width = 1.85f,
            )
        }
    }

    /** Downloads — Downloads.svg (v04, cloud down). */
    val Downloads: ImageVector by lazy {
        symbol("downloads") {
            svgStroke(
                "M7.0 16.5H6.2A3.8 3.8 0 0 1 6.0 8.9A5.4 5.4 0 0 1 16.4 7.6A4.0 4.0 0 0 1 17.6 16.5H16.8M12 11.5V20.0M9.0 17.0L12 20.0L15.0 17.0",
                width = 1.85f,
            )
        }
    }

    /** Settings — Settings.svg (round3 s01, 6-tooth solid gear). */
    val Settings: ImageVector by lazy {
        symbol("settings") {
            svgFill(
                "M9.97 4.02Q10.17 2.98 11.22 2.98H12.78Q13.83 2.98 14.03 4.02L14.11 4.45Q14.31 5.48 15.22 6.00L15.58 6.21Q16.49 6.74 17.49 6.39L17.90 6.25Q18.89 5.90 19.42 6.81L20.20 8.17Q20.72 9.08 19.93 9.77L19.60 10.05Q18.80 10.74 18.80 11.79V12.21Q18.80 13.26 19.60 13.95L19.93 14.23Q20.72 14.92 20.20 15.83L19.42 17.19Q18.89 18.10 17.90 17.75L17.49 17.61Q16.49 17.26 15.58 17.79L15.22 18.00Q14.31 18.52 14.11 19.55L14.03 19.98Q13.83 21.02 12.78 21.02H11.22Q10.17 21.02 9.97 19.98L9.89 19.55Q9.69 18.52 8.78 18.00L8.42 17.79Q7.51 17.26 6.51 17.61L6.10 17.75Q5.11 18.10 4.58 17.19L3.80 15.83Q3.28 14.92 4.07 14.23L4.40 13.95Q5.20 13.26 5.20 12.21V11.79Q5.20 10.74 4.40 10.05L4.07 9.77Q3.28 9.08 3.80 8.17L4.58 6.81Q5.11 5.90 6.10 6.25L6.51 6.39Q7.51 6.74 8.42 6.21L8.78 6.00Q9.69 5.48 9.89 4.45ZM12 8.87A3.13 3.13 0 1 0 12 15.13A3.13 3.13 0 1 0 12 8.87Z",
                fillType = PathFillType.EvenOdd,
            )
        }
    }

    /** Archive — Archive.svg (v02, 3-layer stack). */
    val Archive: ImageVector by lazy {
        symbol("archive") {
            fill(alpha = 0.34f) { roundedRect(6.2f, 3.6f, 11.6f, 2.2f, 1.1f) }
            fill(alpha = 0.62f) { roundedRect(4.6f, 6.8f, 14.8f, 2.4f, 1.2f) }
            svgFill(
                "M3.2 11.8A1.8 1.8 0 0 1 5 10H19A1.8 1.8 0 0 1 20.8 11.8V17.4A2.8 2.8 0 0 1 18 20.2H6A2.8 2.8 0 0 1 3.2 17.4ZM9.4 13.4A1.1 1.1 0 0 0 9.4 15.6H14.6A1.1 1.1 0 0 0 14.6 13.4Z",
                fillType = PathFillType.EvenOdd,
            )
        }
    }

    /** minimal rounded mask — Serenadi UI pack (retained; ignored in manifest.json). */
    val PrivateTab: ImageVector by lazy {
        symbol("private_tab") {
            svgStroke("M 3.2 11.4 C 3.2 8.2 6.8 7.0 12.0 7.0 C 17.2 7.0 20.8 8.2 20.8 11.4 C 20.8 15.4 18.2 17.2 15.6 16.6 C 14.2 16.3 13.2 14.8 12.0 14.8 C 10.8 14.8 9.8 16.3 8.4 16.6 C 5.8 17.2 3.2 15.4 3.2 11.4 Z", width = 1.8f)
            svgStroke("M 7.0 11.9 C 7.7 11.0 9.1 11.0 9.8 11.9 C 9.1 12.7 7.7 12.7 7.0 11.9 Z", width = 1.8f)
            svgStroke("M 14.2 11.9 C 14.9 11.0 16.3 11.0 17.0 11.9 C 16.3 12.7 14.9 12.7 14.2 11.9 Z", width = 1.8f)
        }
    }

    /** minimal rounded mask crossed out — Serenadi UI pack (retained; ignored in manifest.json). */
    val PrivateTabOff: ImageVector by lazy {
        symbol("private_tab_off") {
            svgStroke("M 3.2 11.4 C 3.2 8.2 6.8 7.0 12.0 7.0 C 17.2 7.0 20.8 8.2 20.8 11.4 C 20.8 15.4 18.2 17.2 15.6 16.6 C 14.2 16.3 13.2 14.8 12.0 14.8 C 10.8 14.8 9.8 16.3 8.4 16.6 C 5.8 17.2 3.2 15.4 3.2 11.4 Z", width = 1.8f)
            svgStroke("M 7.0 11.9 C 7.7 11.0 9.1 11.0 9.8 11.9 C 9.1 12.7 7.7 12.7 7.0 11.9 Z", width = 1.8f)
            svgStroke("M 14.2 11.9 C 14.9 11.0 16.3 11.0 17.0 11.9 C 16.3 12.7 14.9 12.7 14.2 11.9 Z", width = 1.8f)
            svgStroke("M 4.4 4.4 L 19.6 19.6", width = 1.8f)
        }
    }

    /** VolumeOn — VolumeOn.svg (v10, music note). */
    val VolumeOn: ImageVector by lazy {
        symbol("volume_on") {
            svgStroke("M9.5 17.2V6.6L18.5 4.8V15.4", width = 1.9f)
            fill {
                circle(7.2f, 17.4f, 2.4f)
                circle(16.2f, 15.6f, 2.4f)
            }
        }
    }

    /** VolumeOff — VolumeOff.svg (v10, muted music note). */
    val VolumeOff: ImageVector by lazy {
        symbol("volume_off") {
            svgStroke("M9.5 17.2V6.6L18.5 4.8V15.4", width = 1.7f, alpha = 0.45f)
            fill(alpha = 0.45f) {
                circle(7.2f, 17.4f, 2.3f)
                circle(16.2f, 15.6f, 2.3f)
            }
            stroke(width = 2.2f) {
                moveTo(3.8f, 4.0f)
                lineTo(20.2f, 20.0f)
            }
        }
    }

    /** Copy — Copy.svg (v02, layered cards). */
    val Copy: ImageVector by lazy {
        symbol("copy") {
            svgFill(
                "M6.8 3.4H14.2Q16.2 3.4 16.2 5.4V6.4H10.0Q6.6 6.4 6.6 9.8V16.2H6.8Q4.6 16.2 4.6 14.0V5.6Q4.6 3.4 6.8 3.4Z",
                alpha = 0.36f,
            )
            svgFill("M10.0 7.8H17.2Q19.6 7.8 19.6 10.2V18.0Q19.6 20.4 17.2 20.4H10.0Q7.6 20.4 7.6 18.0V10.2Q7.6 7.8 10.0 7.8Z")
        }
    }

    /** Paste — Paste.svg (round3 s01, clipboard outline). */
    val Paste: ImageVector by lazy {
        symbol("paste") {
            stroke(width = 1.9f) {
                roundedRect(5.0f, 5.2f, 14.0f, 15.2f, 2.6f)
                roundedRect(8.8f, 3.0f, 6.4f, 3.6f, 1.3f)
            }
        }
    }

    /** Trash — Trash.svg (round3 s05, solid bin with 2 cutouts). */
    val Trash: ImageVector by lazy {
        symbol("trash") {
            fill {
                roundedRect(4.2f, 5.2f, 15.6f, 2.4f, 1.2f)
                roundedRect(8.8f, 2.8f, 6.4f, 2.6f, 1.2f)
            }
            svgFill(
                "M6.0 9.0H18.0L17.0 18.4A2.4 2.4 0 0 1 14.6 20.6H9.4A2.4 2.4 0 0 1 7.0 18.4ZM10.0 11.4A0.9 0.9 0 0 0 9.1 12.3V17.1A0.9 0.9 0 0 0 10.9 17.1V12.3A0.9 0.9 0 0 0 10.0 11.4ZM14.0 11.4A0.9 0.9 0 0 0 13.1 12.3V17.1A0.9 0.9 0 0 0 14.9 17.1V12.3A0.9 0.9 0 0 0 14.0 11.4Z",
                fillType = PathFillType.EvenOdd,
            )
        }
    }

    /** Check — Check.svg (v08, calligraphic check). */
    val Check: ImageVector by lazy {
        symbol("check") {
            svgStroke("M4.8 12.4Q8.8 17.8 9.8 16.8Q13.6 12.0 19.2 6.8", width = 2.5f)
        }
    }

    /** Pip — Pip.svg (v05, top-right picture-in-picture). */
    val Pip: ImageVector by lazy {
        symbol("pip") {
            stroke(width = 1.85f) { roundedRect(3.0f, 4.8f, 18.0f, 14.4f, 2.4f) }
            fill { roundedRect(11.4f, 7.2f, 7.2f, 5.2f, 1.2f) }
        }
    }

    /** ArrowUpRight — ArrowUpRight.svg (v02, bold wedge). */
    val ArrowUpRight: ImageVector by lazy {
        symbol("arrow_up_right") {
            svgFill("M7.4 5.8H17.0A1.2 1.2 0 0 1 18.2 7.0V16.6A1.2 1.2 0 0 1 15.8 16.6V9.9L7.65 18.05A1.2 1.2 0 0 1 5.95 16.35L14.1 8.2H7.4A1.2 1.2 0 0 1 7.4 5.8Z")
        }
    }

    /** Alert — Alert.svg (v02, solid warning triangle). */
    val Alert: ImageVector by lazy {
        symbol("alert") {
            svgFill(
                "M10.15 4.35A2.1 2.1 0 0 1 13.85 4.35L20.85 17.1A2.1 2.1 0 0 1 19.0 20.2H5.0A2.1 2.1 0 0 1 3.15 17.1ZM12 8.2A1.15 1.15 0 0 0 10.85 9.35V13.4A1.15 1.15 0 0 0 13.15 13.4V9.35A1.15 1.15 0 0 0 12 8.2ZM12 15.6A1.3 1.3 0 1 0 12 18.2A1.3 1.3 0 1 0 12 15.6Z",
                fillType = PathFillType.EvenOdd,
            )
        }
    }

    /** TextBlocks — TextBlocks.svg (round3 s09, bold filled "Aa" vectorized for ImageVector). */
    val TextBlocks: ImageVector by lazy {
        symbol("text_blocks") {
            svgFill(
                // Capital A (outer + evenodd counter)
                "M6.35 6.8H8.45L12.25 17.6H9.95L9.2 15.25H5.6L4.85 17.6H2.55Z" +
                    "M6.2 13.35H8.6L7.4 9.45Z" +
                    // Lowercase a bowl (outer + evenodd counter)
                    "M16.4 10.0A3.3 3.8 0 1 0 16.4 17.6A3.3 3.8 0 1 0 16.4 10.0Z" +
                    "M16.5 11.8A1.6 2.0 0 1 0 16.5 15.8A1.6 2.0 0 1 0 16.5 11.8Z",
                fillType = PathFillType.EvenOdd,
            )
            // Lowercase a stem in its own NonZero layer so overlap with bowl stays solid
            svgFill("M18.9 10.1H20.9V17.6H18.9Z")
        }
    }

    /** SaveFile — SaveFile.svg (v02, floppy disk). */
    val SaveFile: ImageVector by lazy {
        symbol("save_file") {
            svgStroke(
                "M5.6 4.0H15.8L19.8 8.0V18.2A2.0 2.0 0 0 1 17.8 20.2H5.6A2.0 2.0 0 0 1 3.6 18.2V6.0A2.0 2.0 0 0 1 5.6 4.0ZM7.6 4.0V8.8H14.4V4.0M7.4 20.2V13.8H16.2V20.2",
                width = 1.85f,
            )
        }
    }

    /** Picker — minimal crosshair icon for uBlock-style element hiding. */
    val Picker: ImageVector by lazy {
        symbol("picker") {
            stroke(width = 1.9f) {
                circle(12f, 12f, 6.4f)
                moveTo(12f, 2.8f); lineTo(12f, 6.4f)
                moveTo(12f, 17.6f); lineTo(12f, 21.2f)
                moveTo(2.8f, 12f); lineTo(6.4f, 12f)
                moveTo(17.6f, 12f); lineTo(21.2f, 12f)
            }
            fill { circle(12f, 12f, 1.8f) }
        }
    }
}
