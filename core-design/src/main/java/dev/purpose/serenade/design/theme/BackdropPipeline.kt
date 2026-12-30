package dev.purpose.serenade.design.theme

import android.os.Build

/**
 * Capability-aware Liquid Glass GPU backdrop pipeline descriptor modeled on
 * `.ref/AndroidLiquidGlass/backdrop/` (`LayerBackdrop`, `CombinedBackdrop`,
 * `Lens`, `Highlight`, `InnerShadow`) with graceful degradation below API 31/33,
 * `SereneMotionMode`, and clean separation between `ThemePreset.GRAPHITE` and `ThemePreset.GLASS`.
 */
enum class GlassRenderTier {
    /** API 33+ & GLASS & FULL: AGSL RuntimeShader lens refraction + chromatic dispersion + RenderEffect blur. */
    FULL_AGSL_REFRACTION,

    /** API 31–32 (or reduced dispersion): Native RenderEffect blur + translucent tint + hairline highlight. */
    RENDER_EFFECT_BLUR,

    /** API < 31, REDUCED/OFF, or GRAPHITE preset: Static translucent/graphite layer + rim (zero frame drops). */
    TRANSLUCENT_FALLBACK,
}

data class BackdropLayerSpec(
    val id: String,
    val blurRadiusDp: Float = 24f,
    val refractionHeightDp: Float = 12f,
    val refractionAmountDp: Float = 20f,
    val dispersionEnabled: Boolean = false,
    val highlightAlpha: Float = 0.24f,
    val innerShadowAlpha: Float = 0.14f,
    val cornerRadiusDp: Float = 28f,
)

class CombinedBackdropSpec(
    val layers: List<BackdropLayerSpec>,
) {
    fun effectiveTier(
        sdkInt: Int = Build.VERSION.SDK_INT,
        motionMode: SereneMotionMode = SereneMotionMode.FULL,
        themePreset: ThemePreset = ThemePreset.GLASS,
    ): GlassRenderTier = BackdropPipeline.resolveTier(
        sdkInt = sdkInt,
        motionMode = motionMode,
        themePreset = themePreset,
    )

    fun activeBlurRadiusDp(
        layer: BackdropLayerSpec,
        sdkInt: Int = Build.VERSION.SDK_INT,
        motionMode: SereneMotionMode = SereneMotionMode.FULL,
        themePreset: ThemePreset = ThemePreset.GLASS,
    ): Float = when (effectiveTier(sdkInt, motionMode, themePreset)) {
        GlassRenderTier.FULL_AGSL_REFRACTION -> layer.blurRadiusDp
        GlassRenderTier.RENDER_EFFECT_BLUR -> layer.blurRadiusDp.coerceAtMost(20f)
        GlassRenderTier.TRANSLUCENT_FALLBACK -> 0f
    }
}

object BackdropPipeline {
    fun resolveTier(
        sdkInt: Int = Build.VERSION.SDK_INT,
        motionMode: SereneMotionMode = SereneMotionMode.FULL,
        themePreset: ThemePreset = ThemePreset.GLASS,
    ): GlassRenderTier = when {
        // Pure GRAPHITE preset and reduced/off motion always stay on the crisp static layer.
        themePreset == ThemePreset.GRAPHITE -> GlassRenderTier.TRANSLUCENT_FALLBACK
        motionMode != SereneMotionMode.FULL -> GlassRenderTier.TRANSLUCENT_FALLBACK
        sdkInt >= Build.VERSION_CODES.TIRAMISU -> GlassRenderTier.FULL_AGSL_REFRACTION
        sdkInt >= Build.VERSION_CODES.S -> GlassRenderTier.RENDER_EFFECT_BLUR
        else -> GlassRenderTier.TRANSLUCENT_FALLBACK
    }

    fun supportsRefractionShader(
        sdkInt: Int = Build.VERSION.SDK_INT,
        motionMode: SereneMotionMode = SereneMotionMode.FULL,
        themePreset: ThemePreset = ThemePreset.GLASS,
    ): Boolean = resolveTier(sdkInt, motionMode, themePreset) == GlassRenderTier.FULL_AGSL_REFRACTION

    fun supportsNativeBlur(
        sdkInt: Int = Build.VERSION.SDK_INT,
        motionMode: SereneMotionMode = SereneMotionMode.FULL,
        themePreset: ThemePreset = ThemePreset.GLASS,
    ): Boolean = resolveTier(sdkInt, motionMode, themePreset) != GlassRenderTier.TRANSLUCENT_FALLBACK
}
