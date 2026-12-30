package dev.purpose.serenade.design.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color

/**
 * Minimalist accent color presets selectable from SettingsScreen.
 * Each preset exposes ARGB values so core-design stays lightweight and UI-independent.
 */
enum class ThemeAccentPreset(
    val id: String,
    val displayName: String,
    val lightPrimaryArgb: Long,
    val darkPrimaryArgb: Long,
    val lightSurfaceTintArgb: Long,
    val darkSurfaceTintArgb: Long,
) {
    DYNAMIC(
        id = "dynamic",
        displayName = "System Dynamic",
        lightPrimaryArgb = 0xFF1D4ED8,
        darkPrimaryArgb = 0xFF93C5FD,
        lightSurfaceTintArgb = 0xFFF1F5F9,
        darkSurfaceTintArgb = 0xFF0F172A,
    ),
    OCEAN(
        id = "ocean",
        displayName = "Ocean Glass",
        lightPrimaryArgb = 0xFF0284C7,
        darkPrimaryArgb = 0xFF7DD3FC,
        lightSurfaceTintArgb = 0xFFF0F9FF,
        darkSurfaceTintArgb = 0xFF082F49,
    ),
    SAGE(
        id = "sage",
        displayName = "Quiet Sage",
        lightPrimaryArgb = 0xFF059669,
        darkPrimaryArgb = 0xFF6EE7B7,
        lightSurfaceTintArgb = 0xFFECFDF5,
        darkSurfaceTintArgb = 0xFF064E3B,
    ),
    AMBER(
        id = "amber",
        displayName = "Warm Amber",
        lightPrimaryArgb = 0xFFD97706,
        darkPrimaryArgb = 0xFFFCD34D,
        lightSurfaceTintArgb = 0xFFFFFBEB,
        darkSurfaceTintArgb = 0xFF451A03,
    ),
    GRAPHITE(
        id = "graphite",
        displayName = "Pure Graphite",
        lightPrimaryArgb = 0xFF334155,
        darkPrimaryArgb = 0xFFCBD5E1,
        lightSurfaceTintArgb = 0xFFF8FAFC,
        darkSurfaceTintArgb = 0xFF0F172A,
    ),
    ;

    fun primaryColor(isDark: Boolean): Color = Color(if (isDark) darkPrimaryArgb else lightPrimaryArgb)

    fun surfaceTintColor(isDark: Boolean): Color = Color(if (isDark) darkSurfaceTintArgb else lightSurfaceTintArgb)

    companion object {
        fun fromId(id: String?): ThemeAccentPreset =
            entries.firstOrNull { it.id == id } ?: DYNAMIC
    }
}

/** Smooth `Ambient` crossfade for theme/accent color transitions respecting `SereneMotionMode`. */
@Composable
fun rememberAnimatedThemeColor(
    targetColor: Color,
    mode: SereneMotionMode = rememberMotionMode(),
    label: String = "theme_color_crossfade",
): State<Color> = animateColorAsState(
    targetValue = targetColor,
    animationSpec = SereneMotion.modeAwareFade(mode, MotionArchetype.AMBIENT.cssDurationMs),
    label = label,
)
