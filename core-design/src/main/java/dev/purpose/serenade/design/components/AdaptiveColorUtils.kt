package dev.purpose.serenade.design.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/**
 * WCAG relative luminance and contrast helpers for the adaptive top/bottom address bar.
 * Ensures zero blinding white bars on darkened pages and crisp ink contrast everywhere.
 */
object AdaptiveColorUtils {
    private fun linearize(channel: Float): Float =
        if (channel <= 0.03928f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)

    fun relativeLuminance(color: Color): Float =
        0.2126f * linearize(color.red) +
            0.7152f * linearize(color.green) +
            0.0722f * linearize(color.blue)

    fun isLightSurface(color: Color): Boolean = relativeLuminance(color) > 0.42f

    /**
     * Parses `#RRGGBB` safely. Returns null for empty/malformed/transparent inputs.
     */
    fun parseHexColor(raw: String?): Color? {
        val cleaned = raw?.trim()?.removePrefix("#") ?: return null
        if (cleaned.length != 6) return null
        val rgb = cleaned.toLongOrNull(16) ?: return null
        return Color(
            red = ((rgb shr 16) and 0xFF).toInt(),
            green = ((rgb shr 8) and 0xFF).toInt(),
            blue = (rgb and 0xFF).toInt(),
            alpha = 255,
        )
    }

    /**
     * When algorithmic darkening is active on a page, clamp overly bright `theme-color`
     * samples (`L > 0.72`) down to a harmonious dark surface so a white bar never sits
     * on top of a darkened page.
     */
    fun applyDarkModeClamp(color: Color, darkeningActive: Boolean): Color {
        if (!darkeningActive) return color
        return if (relativeLuminance(color) > 0.72f) {
            lerp(color, Color(0xFF121214), 0.88f)
        } else {
            color
        }
    }

    data class AdaptiveBarColors(
        val background: Color,
        val ink: Color,
        val secondaryInk: Color,
        val capsuleFill: Color,
        val capsuleRimTop: Color,
        val capsuleRimBottom: Color,
        val lightStatusBarIcons: Boolean,
    )

    fun resolveBarColors(barBackground: Color): AdaptiveBarColors {
        val light = isLightSurface(barBackground)
        return if (light) {
            AdaptiveBarColors(
                background = barBackground,
                ink = Color(0xFF111113),
                secondaryInk = Color(0xFF4B5563),
                capsuleFill = Color.Black.copy(alpha = 0.065f),
                capsuleRimTop = Color.Black.copy(alpha = 0.12f),
                capsuleRimBottom = Color.Black.copy(alpha = 0.05f),
                lightStatusBarIcons = true,
            )
        } else {
            AdaptiveBarColors(
                background = barBackground,
                ink = Color(0xFFF3F4F6),
                secondaryInk = Color(0xFFB3B8C2),
                capsuleFill = Color.White.copy(alpha = 0.09f),
                capsuleRimTop = Color.White.copy(alpha = 0.16f),
                capsuleRimBottom = Color.White.copy(alpha = 0.05f),
                lightStatusBarIcons = false,
            )
        }
    }
}
