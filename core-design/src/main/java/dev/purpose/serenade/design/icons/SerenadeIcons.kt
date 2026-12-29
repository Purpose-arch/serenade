package dev.purpose.serenade.design.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Refined monoline icon set on a 24x24 optical grid.
 * Uses the exact Serenadi UI icon pack vector geometry (14 icons) plus companion utility glyphs.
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

    private fun ImageVector.Builder.svgStroke(d: String, width: Float = 1.8f) {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = ink,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.svgFill(d: String) {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = ink,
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

    /** sidebar drawer rectangle — Serenadi UI pack (ic_menu). */
    val MoreDots: ImageVector by lazy {
        symbol("more_dots") {
            svgStroke("M 5.6 5.2 H 18.4 A 2.4 2.4 0 0 1 20.8 7.6 V 16.4 A 2.4 2.4 0 0 1 18.4 18.8 H 5.6 A 2.4 2.4 0 0 1 3.2 16.4 V 7.6 A 2.4 2.4 0 0 1 5.6 5.2 Z", width = 1.8f)
            svgStroke("M 8.8 5.2 V 18.8", width = 1.8f)
        }
    }

    /** chevron.left — Serenadi UI pack (ic_back). */
    val Back: ImageVector by lazy {
        symbol("back") {
            svgStroke("M 14.5 6.8 L 9.3 12 L 14.5 17.2", width = 2.15f)
        }
    }

    /** chevron.right — Serenadi UI pack (ic_forward). */
    val Forward: ImageVector by lazy {
        symbol("forward") {
            svgStroke("M 9.5 6.8 L 14.7 12 L 9.5 17.2", width = 2.15f)
        }
    }

    /** circular reload arrow — Serenadi UI pack (ic_reload). */
    val Reload: ImageVector by lazy {
        symbol("reload") {
            svgStroke("M 18.8 11.2 A 7.1 7.1 0 1 1 14.4 5.4", width = 1.8f)
            svgStroke("M 12.2 3.1 L 15.2 5.4 L 12.2 7.8", width = 1.8f)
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

    /** compact bold plus — Serenadi UI pack (ic_plus). */
    val Plus: ImageVector by lazy {
        symbol("plus") {
            svgStroke("M 12 6.0 V 18.0", width = 2.15f)
            svgStroke("M 6.0 12 H 18.0", width = 2.15f)
        }
    }

    /** magnifying glass — Serenadi UI pack (ic_search). */
    val Search: ImageVector by lazy {
        symbol("search") {
            svgStroke("M 10.7 4.4 A 6.3 6.3 0 1 0 10.7 17.0 A 6.3 6.3 0 1 0 10.7 4.4 Z", width = 1.8f)
            svgStroke("M 15.3 15.3 L 19.7 19.7", width = 1.8f)
        }
    }

    /** 5-point outline star — Serenadi UI pack (ic_bookmark). */
    val Bookmark: ImageVector by lazy {
        symbol("bookmark") {
            svgStroke("M 11.67 5.08 Q 12.00 4.30 12.33 5.08 L 13.81 8.56 Q 14.15 9.35 14.99 9.42 L 18.76 9.75 Q 19.61 9.83 18.97 10.39 L 16.11 12.87 Q 15.47 13.43 15.66 14.26 L 16.51 17.94 Q 16.70 18.77 15.97 18.33 L 12.73 16.39 Q 12.00 15.95 11.27 16.39 L 8.03 18.33 Q 7.30 18.77 7.49 17.94 L 8.34 14.26 Q 8.53 13.43 7.89 12.87 L 5.03 10.39 Q 4.39 9.83 5.24 9.75 L 9.01 9.42 Q 9.85 9.35 10.19 8.56 Z", width = 1.8f)
        }
    }

    /** 5-point filled star matching ic_bookmark. */
    val BookmarkFilled: ImageVector by lazy {
        symbol("bookmark_filled") {
            svgFill("M 11.67 5.08 Q 12.00 4.30 12.33 5.08 L 13.81 8.56 Q 14.15 9.35 14.99 9.42 L 18.76 9.75 Q 19.61 9.83 18.97 10.39 L 16.11 12.87 Q 15.47 13.43 15.66 14.26 L 16.51 17.94 Q 16.70 18.77 15.97 18.33 L 12.73 16.39 Q 12.00 15.95 11.27 16.39 L 8.03 18.33 Q 7.30 18.77 7.49 17.94 L 8.34 14.26 Q 8.53 13.43 7.89 12.87 L 5.03 10.39 Q 4.39 9.83 5.24 9.75 L 9.01 9.42 Q 9.85 9.35 10.19 8.56 Z")
        }
    }

    /** share square arrow up — Serenadi UI pack (ic_share). */
    val Share: ImageVector by lazy {
        symbol("share") {
            svgStroke("M 8.5 9.2 H 7 A 2.4 2.4 0 0 0 4.6 11.6 V 17.8 A 2.4 2.4 0 0 0 7 20.2 H 17 A 2.4 2.4 0 0 0 19.4 17.8 V 11.6 A 2.4 2.4 0 0 0 17 9.2 H 15.5", width = 1.8f)
            svgStroke("M 12 14.6 V 4.0", width = 1.8f)
            svgStroke("M 8.7 7.3 L 12 4.0 L 15.3 7.3", width = 1.8f)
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

    /** continuous time spiral — Serenadi UI pack (ic_history). */
    val History: ImageVector by lazy {
        symbol("history") {
            svgStroke("M 11.77 12.45 L 11.69 12.48 L 11.60 12.50 L 11.51 12.51 L 11.41 12.49 L 11.31 12.47 L 11.21 12.42 L 11.12 12.36 L 11.03 12.29 L 10.95 12.20 L 10.88 12.10 L 10.82 11.99 L 10.77 11.86 L 10.73 11.73 L 10.71 11.58 L 10.71 11.43 L 10.73 11.28 L 10.76 11.12 L 10.81 10.96 L 10.89 10.81 L 10.98 10.66 L 11.09 10.52 L 11.22 10.38 L 11.37 10.26 L 11.54 10.16 L 11.72 10.07 L 11.91 9.99 L 12.12 9.94 L 12.33 9.91 L 12.55 9.90 L 12.78 9.92 L 13.01 9.96 L 13.24 10.03 L 13.46 10.12 L 13.68 10.24 L 13.89 10.39 L 14.08 10.56 L 14.26 10.75 L 14.43 10.96 L 14.57 11.20 L 14.69 11.45 L 14.78 11.72 L 14.85 12.00 L 14.88 12.29 L 14.89 12.59 L 14.86 12.89 L 14.80 13.20 L 14.71 13.50 L 14.59 13.79 L 14.44 14.08 L 14.25 14.35 L 14.03 14.61 L 13.78 14.84 L 13.51 15.05 L 13.21 15.24 L 12.89 15.39 L 12.56 15.51 L 12.20 15.60 L 11.84 15.65 L 11.46 15.67 L 11.08 15.64 L 10.70 15.58 L 10.33 15.47 L 9.96 15.33 L 9.60 15.15 L 9.26 14.93 L 8.95 14.67 L 8.65 14.37 L 8.39 14.05 L 8.15 13.70 L 7.96 13.31 L 7.80 12.91 L 7.68 12.49 L 7.60 12.05 L 7.57 11.60 L 7.58 11.15 L 7.64 10.69 L 7.75 10.24 L 7.91 9.80 L 8.11 9.37 L 8.36 8.96 L 8.65 8.57 L 8.98 8.22 L 9.35 7.89 L 9.76 7.60 L 10.20 7.35 L 10.66 7.15 L 11.15 6.99 L 11.65 6.88 L 12.17 6.82 L 12.70 6.82 L 13.23 6.87 L 13.76 6.97 L 14.28 7.13 L 14.78 7.35 L 15.26 7.61 L 15.72 7.93 L 16.15 8.29 L 16.54 8.70 L 16.89 9.15 L 17.20 9.64 L 17.46 10.16 L 17.66 10.71 L 17.81 11.28 L 17.90 11.87 L 17.93 12.47 L 17.90 13.07 L 17.81 13.67 L 17.65 14.27 L 17.44 14.85 L 17.16 15.41 L 16.83 15.94 L 16.44 16.44 L 16.00 16.90 L 15.51 17.32 L 14.98 17.69 L 14.41 18.01 L 13.80 18.26 L 13.17 18.46 L 12.52 18.59 L 11.85 18.66 L 11.17 18.66 L 10.50 18.59 L 9.83 18.45 L 9.17 18.24 L 8.53 17.96 L 7.92 17.62 L 7.34 17.21 L 6.81 16.75 L 6.32 16.23 L 5.88 15.66 L 5.50 15.04 L 5.18 14.39 L 4.93 13.70 L 4.75 12.98 L 4.64 12.25 L 4.60 11.50 L 4.65 10.75 L 4.76 10.00 L 4.96 9.27 L 5.23 8.55", width = 1.7f)
        }
    }

    /** arrow entering rounded square — Serenadi UI pack (ic_download). */
    val Downloads: ImageVector by lazy {
        symbol("downloads") {
            svgStroke("M 8.5 8 H 6.8 A 2.6 2.6 0 0 0 4.2 10.6 V 17.4 A 2.6 2.6 0 0 0 6.8 20 H 17.2 A 2.6 2.6 0 0 0 19.8 17.4 V 10.6 A 2.6 2.6 0 0 0 17.2 8 H 15.5", width = 1.8f)
            svgStroke("M 12 3.8 V 14.2", width = 1.8f)
            svgStroke("M 8.5 10.8 L 12 14.3 L 15.5 10.8", width = 1.8f)
        }
    }

    /** soft rounded 6-tooth gear — Serenadi UI pack (ic_settings). */
    val Settings: ImageVector by lazy {
        symbol("settings") {
            svgStroke("M 9.19 6.47 Q 10.10 5.94 10.33 4.92 L 10.45 4.38 Q 10.68 3.35 11.73 3.35 L 12.27 3.35 Q 13.32 3.35 13.55 4.38 L 13.67 4.92 Q 13.90 5.94 14.81 6.47 L 15.39 6.80 Q 16.30 7.33 17.30 7.01 L 17.83 6.84 Q 18.83 6.53 19.35 7.44 L 19.63 7.91 Q 20.15 8.82 19.38 9.53 L 18.97 9.91 Q 18.20 10.61 18.20 11.66 L 18.20 12.34 Q 18.20 13.39 18.97 14.09 L 19.38 14.47 Q 20.15 15.18 19.63 16.09 L 19.35 16.56 Q 18.83 17.47 17.83 17.16 L 17.30 16.99 Q 16.30 16.67 15.39 17.20 L 14.81 17.53 Q 13.90 18.06 13.67 19.08 L 13.55 19.62 Q 13.32 20.65 12.27 20.65 L 11.73 20.65 Q 10.68 20.65 10.45 19.62 L 10.33 19.08 Q 10.10 18.06 9.19 17.53 L 8.61 17.20 Q 7.70 16.67 6.70 16.99 L 6.17 17.16 Q 5.17 17.47 4.65 16.56 L 4.37 16.09 Q 3.85 15.18 4.62 14.47 L 5.03 14.09 Q 5.80 13.39 5.80 12.34 L 5.80 11.66 Q 5.80 10.61 5.03 9.91 L 4.62 9.53 Q 3.85 8.82 4.37 7.91 L 4.65 7.44 Q 5.17 6.53 6.17 6.84 L 6.70 7.01 Q 7.70 7.33 8.61 6.80 Z", width = 1.8f)
            svgStroke("M 12.0 8.95 A 3.05 3.05 0 1 0 12.0 15.05 A 3.05 3.05 0 1 0 12.0 8.95 Z", width = 1.8f)
        }
    }

    /** open inbox tray with floating layers — Serenadi UI pack (ic_archive). */
    val Archive: ImageVector by lazy {
        symbol("archive") {
            svgStroke("M 4.4 15.4 L 6.0 11.8 H 18.0 L 19.6 15.4", width = 1.7f)
            svgStroke("M 4.4 15.4 V 17.4 A 2.2 2.2 0 0 0 6.6 19.6 H 17.4 A 2.2 2.2 0 0 0 19.6 17.4 V 15.4 H 15.2 L 13.8 17.0 H 10.2 L 8.8 15.4 Z", width = 1.7f)
            svgStroke("M 6.6 8.2 H 17.4", width = 1.7f)
            svgStroke("M 8.6 4.8 H 15.4", width = 1.7f)
        }
    }

    /** minimal rounded mask — Serenadi UI pack (ic_incognito). */
    val PrivateTab: ImageVector by lazy {
        symbol("private_tab") {
            svgStroke("M 3.2 11.4 C 3.2 8.2 6.8 7.0 12.0 7.0 C 17.2 7.0 20.8 8.2 20.8 11.4 C 20.8 15.4 18.2 17.2 15.6 16.6 C 14.2 16.3 13.2 14.8 12.0 14.8 C 10.8 14.8 9.8 16.3 8.4 16.6 C 5.8 17.2 3.2 15.4 3.2 11.4 Z", width = 1.8f)
            svgStroke("M 7.0 11.9 C 7.7 11.0 9.1 11.0 9.8 11.9 C 9.1 12.7 7.7 12.7 7.0 11.9 Z", width = 1.8f)
            svgStroke("M 14.2 11.9 C 14.9 11.0 16.3 11.0 17.0 11.9 C 16.3 12.7 14.9 12.7 14.2 11.9 Z", width = 1.8f)
        }
    }

    /** minimal rounded mask crossed out — Serenadi UI pack (ic_incognito_off). */
    val PrivateTabOff: ImageVector by lazy {
        symbol("private_tab_off") {
            svgStroke("M 3.2 11.4 C 3.2 8.2 6.8 7.0 12.0 7.0 C 17.2 7.0 20.8 8.2 20.8 11.4 C 20.8 15.4 18.2 17.2 15.6 16.6 C 14.2 16.3 13.2 14.8 12.0 14.8 C 10.8 14.8 9.8 16.3 8.4 16.6 C 5.8 17.2 3.2 15.4 3.2 11.4 Z", width = 1.8f)
            svgStroke("M 7.0 11.9 C 7.7 11.0 9.1 11.0 9.8 11.9 C 9.1 12.7 7.7 12.7 7.0 11.9 Z", width = 1.8f)
            svgStroke("M 14.2 11.9 C 14.9 11.0 16.3 11.0 17.0 11.9 C 16.3 12.7 14.9 12.7 14.2 11.9 Z", width = 1.8f)
            svgStroke("M 4.4 4.4 L 19.6 19.6", width = 1.8f)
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

    /** overlapping rounded squares — Serenadi UI pack (ic_copy). */
    val Copy: ImageVector by lazy {
        symbol("copy") {
            svgStroke("M 11.2 8.8 H 17.2 A 2.2 2.2 0 0 1 19.4 11.0 V 17.2 A 2.2 2.2 0 0 1 17.2 19.4 H 11.2 A 2.2 2.2 0 0 1 9.0 17.2 V 11.0 A 2.2 2.2 0 0 1 11.2 8.8 Z", width = 1.8f)
            svgStroke("M 6.8 15.0 H 6.6 A 2.2 2.2 0 0 1 4.4 12.8 V 6.6 A 2.2 2.2 0 0 1 6.6 4.4 H 12.8 A 2.2 2.2 0 0 1 15.0 6.6 V 6.8", width = 1.8f)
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

    /** text.alignleft — crisp monoline stacked text blocks icon. */
    val TextBlocks: ImageVector by lazy {
        symbol("text_blocks") {
            stroke(width = 1.85f) {
                moveTo(4.5f, 6.2f)
                lineTo(19.5f, 6.2f)
                moveTo(4.5f, 10.2f)
                lineTo(15.0f, 10.2f)
                moveTo(4.5f, 14.2f)
                lineTo(19.5f, 14.2f)
                moveTo(4.5f, 18.2f)
                lineTo(12.2f, 18.2f)
            }
        }
    }

    /** doc.arrow.down — minimal save-to-file icon. */
    val SaveFile: ImageVector by lazy {
        symbol("save_file") {
            stroke(width = 1.8f) {
                moveTo(7.2f, 4.0f)
                lineTo(13.6f, 4.0f)
                lineTo(18.0f, 8.4f)
                lineTo(18.0f, 18.2f)
                arcTo(1.8f, 1.8f, 0f, false, true, 16.2f, 20.0f)
                lineTo(7.2f, 20.0f)
                arcTo(1.8f, 1.8f, 0f, false, true, 5.4f, 18.2f)
                lineTo(5.4f, 5.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 7.2f, 4.0f)
                close()
                moveTo(13.4f, 4.0f)
                lineTo(13.4f, 8.6f)
                lineTo(18.0f, 8.6f)
                moveTo(11.7f, 11.2f)
                lineTo(11.7f, 16.4f)
                moveTo(9.4f, 14.1f)
                lineTo(11.7f, 16.4f)
                lineTo(14.0f, 14.1f)
            }
        }
    }
}
