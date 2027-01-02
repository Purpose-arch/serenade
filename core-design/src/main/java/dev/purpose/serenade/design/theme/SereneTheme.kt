package dev.purpose.serenade.design.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class ThemeMode { DARK, LIGHT }

enum class ThemePreset {
    GRAPHITE,
    GLASS,
}

enum class AnimationPreset { FULL, REDUCED, OFF }

@Immutable
data class SerenePalette(
    val isDark: Boolean,
    val background: Color,
    val surfaceGlass: Color,
    val surfaceRow: Color,
    val surfaceSubtle: Color,
    val surfaceElevated: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val specularLine: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val glow: Color,
)

fun resolveSerenePalette(preset: ThemePreset): SerenePalette = when (preset) {
    ThemePreset.GRAPHITE -> graphitePalette()
    ThemePreset.GLASS -> glassLightPalette()
}

private fun graphitePalette(): SerenePalette = SerenePalette(
    isDark = true,
    background = Color(0xFF18191C),
    surfaceGlass = Color(0xDC2C2C2E),
    surfaceRow = Color(0xFF262629),
    surfaceSubtle = Color(0xFF343438),
    surfaceElevated = Color(0xF52C2C2E),
    rimTop = Color(0x21FFFFFF),
    rimBottom = Color(0x08FFFFFF),
    specularLine = Color(0x33FFFFFF),
    textPrimary = Color(0xFFE5E7EB),
    textSecondary = Color(0xFFD1D1D6).copy(alpha = 0.74f),
    accent = Color(0xFF409CFF),
    accentSoft = Color(0x28409CFF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFFD60A),
    danger = Color(0xFFFF453A),
    glow = Color.White,
)

private fun glassLightPalette(): SerenePalette = SerenePalette(
    isDark = false,
    background = Color(0xFFEAECEF),
    surfaceGlass = Color(0xDEFFFFFF),
    surfaceRow = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFE0E3EB),
    surfaceElevated = Color(0xF7FFFFFF),
    rimTop = Color(0xCCFFFFFF),
    rimBottom = Color(0x140F172A),
    specularLine = Color(0xE6FFFFFF),
    textPrimary = Color(0xFF0D0F14),
    textSecondary = Color(0xFF3C3C43).copy(alpha = 0.72f),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x1F007AFF),
    success = Color(0xFF16A36A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFE5484D),
    glow = Color(0xFF007AFF),
)

val LocalSerenePalette = staticCompositionLocalOf { graphitePalette() }

var SereneUiFontFamily: FontFamily = FontFamily.SansSerif
var SereneMonoFontFamily: FontFamily = FontFamily.Monospace

private fun buildSereneTypography(): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.15).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 13.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = SereneUiFontFamily,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun SerenadeTheme(
    themePreset: ThemePreset = ThemePreset.GRAPHITE,
    animationPreset: AnimationPreset = AnimationPreset.FULL,
    content: @Composable () -> Unit,
) {
    SideEffect {
        SereneMotionState.preset = animationPreset
    }

    val target = remember(themePreset) { resolveSerenePalette(themePreset) }
    val useDark = target.isDark
    val motionMode = rememberMotionMode()
    val palette = if (motionMode == SereneMotionMode.OFF) {
        target
    } else {
        val spec = SereneMotion.modeAwareFade<Color>(
            mode = motionMode,
            fullDurationMs = MotionArchetype.AMBIENT.cssDurationMs,
        )
        SerenePalette(
            isDark = target.isDark,
            background = animateColorAsState(target.background, spec, label = "bg").value,
            surfaceGlass = animateColorAsState(target.surfaceGlass, spec, label = "glass").value,
            surfaceRow = animateColorAsState(target.surfaceRow, spec, label = "row").value,
            surfaceSubtle = animateColorAsState(target.surfaceSubtle, spec, label = "subtle").value,
            surfaceElevated = animateColorAsState(target.surfaceElevated, spec, label = "elev").value,
            rimTop = animateColorAsState(target.rimTop, spec, label = "rimTop").value,
            rimBottom = animateColorAsState(target.rimBottom, spec, label = "rimBottom").value,
            specularLine = animateColorAsState(target.specularLine, spec, label = "spec").value,
            textPrimary = animateColorAsState(target.textPrimary, spec, label = "fg").value,
            textSecondary = animateColorAsState(target.textSecondary, spec, label = "fg2").value,
            accent = animateColorAsState(target.accent, spec, label = "accent").value,
            accentSoft = animateColorAsState(target.accentSoft, spec, label = "accentSoft").value,
            success = animateColorAsState(target.success, spec, label = "ok").value,
            warning = animateColorAsState(target.warning, spec, label = "warn").value,
            danger = animateColorAsState(target.danger, spec, label = "err").value,
            glow = animateColorAsState(target.glow, spec, label = "glow").value,
        )
    }

    val colorScheme = remember(palette, useDark) {
        if (useDark) {
            darkColorScheme(
                background = palette.background,
                surface = palette.surfaceRow,
                primary = palette.accent,
                onPrimary = Color.White,
                onBackground = palette.textPrimary,
                onSurface = palette.textPrimary,
            )
        } else {
            lightColorScheme(
                background = palette.background,
                surface = palette.surfaceRow,
                primary = palette.accent,
                onPrimary = Color.White,
                onBackground = palette.textPrimary,
                onSurface = palette.textPrimary,
            )
        }
    }
    val typography = remember { buildSereneTypography() }

    CompositionLocalProvider(LocalSerenePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
