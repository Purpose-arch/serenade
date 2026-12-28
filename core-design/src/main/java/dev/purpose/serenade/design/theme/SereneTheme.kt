package dev.purpose.serenade.design.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class ThemeMode { AUTO, DARK, LIGHT }

enum class ThemePreset {
    PURE_MONOCHROME,
    IOS_26_GLASS,
    IOS_CLASSIC,
    GRAPHITE,
    MATERIAL_YOU,
    OLED_PURE,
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

fun resolveSerenePalette(
    context: Context,
    preset: ThemePreset,
    dark: Boolean,
): SerenePalette = when (preset) {
    ThemePreset.PURE_MONOCHROME -> pureMonochromePalette()
    ThemePreset.IOS_CLASSIC -> iosClassicPalette(dark)
    ThemePreset.IOS_26_GLASS -> ios26GlassPalette(dark)
    ThemePreset.GRAPHITE -> graphitePalette()
    ThemePreset.MATERIAL_YOU -> materialYouPalette(context, dark)
    ThemePreset.OLED_PURE -> oledPurePalette()
}

/**
 * Default Serenade theme: pure monochrome `#E5E7EB` foreground on `#000000` pure OLED.
 */
private fun pureMonochromePalette(): SerenePalette = SerenePalette(
    isDark = true,
    background = Color(0xFF000000),
    surfaceGlass = Color(0xE0141416),
    surfaceRow = Color(0xFF111113),
    surfaceSubtle = Color(0xFF1C1C1F),
    surfaceElevated = Color(0xF017171A),
    rimTop = Color(0x24FFFFFF),
    rimBottom = Color(0x0AFFFFFF),
    specularLine = Color(0x33FFFFFF),
    textPrimary = Color(0xFFE5E7EB),
    textSecondary = Color(0xFF9CA3AF),
    accent = Color(0xFFE5E7EB),
    accentSoft = Color(0x24E5E7EB),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    glow = Color(0xFFE5E7EB),
)

private fun iosClassicPalette(dark: Boolean): SerenePalette = if (dark) {
    SerenePalette(
        isDark = true,
        background = Color(0xFF000000),
        surfaceGlass = Color(0xE61C1C1E),
        surfaceRow = Color(0xFF1C1C1E),
        surfaceSubtle = Color(0xFF2C2C2E),
        surfaceElevated = Color(0xF2242426),
        rimTop = Color(0xFF38383A),
        rimBottom = Color(0xFF2C2C2E),
        specularLine = Color(0x1FFFFFFF),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFEBEBF5).copy(alpha = 0.62f),
        accent = Color(0xFF0A84FF),
        accentSoft = Color(0x260A84FF),
        success = Color(0xFF30D158),
        warning = Color(0xFFFFD60A),
        danger = Color(0xFFFF453A),
        glow = Color(0xFF0A84FF),
    )
} else {
    SerenePalette(
        isDark = false,
        background = Color(0xFFF2F2F7),
        surfaceGlass = Color(0xEBFFFFFF),
        surfaceRow = Color(0xFFFFFFFF),
        surfaceSubtle = Color(0xFFE5E5EA),
        surfaceElevated = Color(0xF7FFFFFF),
        rimTop = Color(0xFFC6C6C8),
        rimBottom = Color(0xFFD1D1D6),
        specularLine = Color(0x88FFFFFF),
        textPrimary = Color(0xFF000000),
        textSecondary = Color(0xFF3C3C43).copy(alpha = 0.60f),
        accent = Color(0xFF007AFF),
        accentSoft = Color(0x1A007AFF),
        success = Color(0xFF34C759),
        warning = Color(0xFFFF9500),
        danger = Color(0xFFFF3B30),
        glow = Color(0xFF007AFF),
    )
}

private fun ios26GlassPalette(dark: Boolean): SerenePalette = if (dark) {
    SerenePalette(
        isDark = true,
        background = Color(0xFF121114),
        surfaceGlass = Color(0xEA1D1C22),
        surfaceRow = Color(0xFF1D1C22),
        surfaceSubtle = Color(0xFF26242D),
        surfaceElevated = Color(0xFC1D1C22),
        rimTop = Color(0x1CFFFFFF),
        rimBottom = Color(0x08FFFFFF),
        specularLine = Color(0x30CFC4FF),
        textPrimary = Color(0xFFF4F3F7),
        textSecondary = Color(0xFFB7B3C2),
        accent = Color(0xFFCFC4FF),
        accentSoft = Color(0x26CFC4FF),
        success = Color(0xFF71E39B),
        warning = Color(0xFFF8C66E),
        danger = Color(0xFFFF7E75),
        glow = Color(0xFFCFC4FF),
    )
} else {
    SerenePalette(
        isDark = false,
        background = Color(0xFFEAECEF),
        surfaceGlass = Color(0xDEFFFFFF),
        surfaceRow = Color(0xFFFFFFFF),
        surfaceSubtle = Color(0xFFE0E3EB),
        surfaceElevated = Color(0xF5FFFFFF),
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
}

private fun graphitePalette(): SerenePalette = SerenePalette(
    isDark = true,
    background = Color(0xFF18191C),
    surfaceGlass = Color(0xDC2C2C2E),
    surfaceRow = Color(0xFF262629),
    surfaceSubtle = Color(0xFF343438),
    surfaceElevated = Color(0xFF2C2C2E),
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

private fun oledPurePalette(): SerenePalette = SerenePalette(
    isDark = true,
    background = Color(0xFF000000),
    surfaceGlass = Color(0xF0141317),
    surfaceRow = Color(0xFF141317),
    surfaceSubtle = Color(0xFF1D1C22),
    surfaceElevated = Color(0xFC141317),
    rimTop = Color(0x24FFFFFF),
    rimBottom = Color(0x0DFFFFFF),
    specularLine = Color(0x30CFC4FF),
    textPrimary = Color(0xFFF4F3F7),
    textSecondary = Color(0xFFB7B3C2),
    accent = Color(0xFFCFC4FF),
    accentSoft = Color(0x26CFC4FF),
    success = Color(0xFF71E39B),
    warning = Color(0xFFF8C66E),
    danger = Color(0xFFFF7E75),
    glow = Color(0xFFCFC4FF),
)

private fun materialYouPalette(context: Context, dark: Boolean): SerenePalette {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return iosClassicPalette(dark)
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val bg = if (dark) {
        lerp(scheme.surfaceContainerLow, scheme.primaryContainer, 0.16f)
    } else {
        lerp(scheme.surfaceContainer, scheme.primaryContainer, 0.10f)
    }
    val row = if (dark) {
        lerp(scheme.surfaceContainerHigh, scheme.secondaryContainer, 0.22f)
    } else {
        lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.04f)
    }
    val subtle = if (dark) {
        lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.20f)
    } else {
        lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.08f)
    }
    return SerenePalette(
        isDark = dark,
        background = bg,
        surfaceGlass = row.copy(alpha = if (dark) 0.88f else 0.92f),
        surfaceRow = row,
        surfaceSubtle = subtle,
        surfaceElevated = if (dark) lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.18f) else scheme.surfaceContainerLowest,
        rimTop = scheme.outlineVariant.copy(alpha = if (dark) 0.34f else 0.38f),
        rimBottom = scheme.outlineVariant.copy(alpha = 0.10f),
        specularLine = scheme.outlineVariant.copy(alpha = 0.55f),
        textPrimary = scheme.onSurface,
        textSecondary = scheme.onSurfaceVariant,
        accent = scheme.primary,
        accentSoft = scheme.primary.copy(alpha = 0.20f),
        success = if (dark) Color(0xFF34D399) else Color(0xFF16A36A),
        warning = if (dark) Color(0xFFFBBF24) else Color(0xFFD97706),
        danger = scheme.error,
        glow = scheme.primary,
    )
}

val LocalSerenePalette = staticCompositionLocalOf { pureMonochromePalette() }

/**
 * Font family tokens — cleanly swappable to bundled Golos Text & IBM Plex Mono resources.
 */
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
    themeMode: ThemeMode = ThemeMode.DARK,
    themePreset: ThemePreset = ThemePreset.PURE_MONOCHROME,
    liquidGlassEnabled: Boolean = true,
    animationPreset: AnimationPreset = AnimationPreset.FULL,
    content: @Composable () -> Unit,
) {
    SereneGlassState.enabled = liquidGlassEnabled
    SereneMotionState.preset = animationPreset

    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreset) {
        ThemePreset.PURE_MONOCHROME, ThemePreset.GRAPHITE, ThemePreset.OLED_PURE -> true
        else -> when (themeMode) {
            ThemeMode.AUTO -> systemDark
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
    }

    val target = remember(context, themePreset, useDark) {
        resolveSerenePalette(context, themePreset, useDark)
    }
    val reducedMotion = rememberPrefersReducedMotion()
    val palette = if (reducedMotion) {
        target
    } else {
        val spec = remember { spring<Color>(dampingRatio = 0.88f, stiffness = 280f) }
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

    val onPrimary = if (dev.purpose.serenade.design.components.AdaptiveColorUtils.isLightSurface(palette.accent)) {
        Color.Black
    } else {
        Color.White
    }
    val colorScheme = remember(palette, useDark, onPrimary) {
        if (useDark) {
            darkColorScheme(
                background = palette.background,
                surface = palette.surfaceRow,
                primary = palette.accent,
                onPrimary = onPrimary,
                onBackground = palette.textPrimary,
                onSurface = palette.textPrimary,
            )
        } else {
            lightColorScheme(
                background = palette.background,
                surface = palette.surfaceRow,
                primary = palette.accent,
                onPrimary = onPrimary,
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
