package dev.purpose.serenade.design.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Distinct motion degradation modes (TODO.md §0.7).
 * Separating REDUCED and OFF lets callers keep gentle 140ms alpha crossfades
 * in REDUCED while snapping immediately in OFF.
 */
enum class SereneMotionMode {
    FULL,
    REDUCED,
    OFF,
    ;

    val isFull: Boolean get() = this == FULL
    val isReduced: Boolean get() = this == REDUCED
    val isOff: Boolean get() = this == OFF
    val prefersReducedMotion: Boolean get() = this != FULL
}

object SereneMotionState {
    var preset: AnimationPreset by mutableStateOf(AnimationPreset.FULL)

    /** Debug playback speed multiplier: 1f (normal), 0.5f (slow), 0.25f (inspect). */
    var debugSpeedScale: Float by mutableFloatStateOf(1f)

    fun scaledDurationMs(baseMs: Int): Int {
        val scale = debugSpeedScale.coerceIn(0.25f, 1f)
        return (baseMs / scale).roundToInt().coerceAtLeast(1)
    }

    fun scaledStiffness(baseStiffness: Float): Float {
        val scale = debugSpeedScale.coerceIn(0.25f, 1f)
        return baseStiffness * scale * scale
    }
}

/**
 * Serenade unified motion tokens derived from the 5 archetypes in TODO.md §0.1.
 */
object SereneMotion {
    // Shared choreography rhythm constants (TODO.md §0.2 & §0.3)
    const val StaggerStepMs: Int = 24
    const val StaggerMaxCount: Int = 6
    const val ExitFadeFraction: Float = 0.45f
    const val CornerLeadMultiplier: Float = 1.12f
    const val CornerDampingBonus: Float = 0.04f
    const val ReducedFadeMs: Int = 140
    const val AdaptiveColorDebounceMs: Long = 120L
    const val GestureLockRatio: Float = 1.25f
    const val GestureLockThresholdDp: Float = 8f
    const val EdgeSwipeZoneDp: Float = 24f

    fun staggerDelayMs(index: Int, stepMs: Int = StaggerStepMs, maxCount: Int = StaggerMaxCount): Int =
        min(index.coerceAtLeast(0), (maxCount - 1).coerceAtLeast(0)) * stepMs

    // Expressive easing curves aligned with §0.8 JS parity
    val EaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
    val EaseOutCubic = CubicBezierEasing(0.25f, 1.0f, 0.35f, 1.0f)
    val EaseInCubic = CubicBezierEasing(0.42f, 0.04f, 0.62f, 0.24f)
    val EaseOutBack = CubicBezierEasing(0.22f, 1.06f, 0.36f, 1.0f)
    val BloomCurve = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val ButterEase = EaseOut

    // Durations (ms)
    const val STATE_DURATION_MS = 190
    const val OVERLAY_FADE_MS = 280
    const val COLLAPSE_DURATION_MS = 210
    const val TAB_SLIDE_MS = 340
    const val EXPAND_DURATION_MS = 340
    const val BLOOM_CLOSE_MS = 210
    const val SEARCH_SETTLE_MS = 280
    const val OUTBOUND_MORPH_MS = 280
    const val BLOOM_SPAN_MS = 360

    // Canonical archetype spring builders
    fun <T> archetypeSpring(
        archetype: MotionArchetype,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> = spring(
        dampingRatio = archetype.dampingRatio,
        stiffness = SereneMotionState.scaledStiffness(archetype.stiffness),
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> modeAwareFade(mode: SereneMotionMode, fullDurationMs: Int = OVERLAY_FADE_MS): FiniteAnimationSpec<T> =
        when (mode) {
            SereneMotionMode.FULL -> tween(
                durationMillis = SereneMotionState.scaledDurationMs(fullDurationMs),
                easing = EaseOut,
            )
            SereneMotionMode.REDUCED -> tween(
                durationMillis = ReducedFadeMs,
                easing = EaseOut,
            )
            SereneMotionMode.OFF -> snap()
        }

    // Unified archetype springs (Touch / Morph / Spatial / Settle / Ambient)
    val TouchSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.TOUCH)
    val MorphSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val SpatialSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val SettleSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val AmbientSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.AMBIENT)
    val MorphSizeSpring: SpringSpec<IntSize>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val SpatialSizeSpring: SpringSpec<IntSize>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val MorphOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val SpatialOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val SettleOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SETTLE)

    val MorphCornerSpring: SpringSpec<Float>
        get() = spring(
            dampingRatio = (MotionArchetype.MORPH.dampingRatio + CornerDampingBonus).coerceAtMost(1f),
            stiffness = SereneMotionState.scaledStiffness(MotionArchetype.MORPH.stiffness * CornerLeadMultiplier),
        )

    // Backwards-compatible semantic spring aliases backed strictly by the 5 archetypes
    val SearchOpenSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val SearchCloseSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val SearchMorphSpring: SpringSpec<Float>
        get() = SearchOpenSpring
    val SearchOpenOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val SearchCloseOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SETTLE)

    val TabStackEnterSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val TabStackExitSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val TabStackEnterOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val TabStackExitOffsetSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val TabSwitchSpring: SpringSpec<Float>
        get() = spring(
            dampingRatio = 0.96f,
            stiffness = SereneMotionState.scaledStiffness(380f),
            visibilityThreshold = 0.0005f,
        )
    val HeroZoomEnterSpring: SpringSpec<Float>
        get() = TabStackEnterSpring
    val SpaceTransitionSpring: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.AMBIENT, visibilityThreshold = 0.0005f)
    val SheetSlideSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SPATIAL)
    val IosSheetEnterSpring: SpringSpec<IntOffset>
        get() = SheetSlideSpring
    val IosSheetExitSpring: SpringSpec<IntOffset>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val IosSheetParallaxPushSpring: SpringSpec<Float>
        get() = TabStackEnterSpring
    val IosSheetParallaxPopSpring: SpringSpec<Float>
        get() = TabStackExitSpring

    // Color & surface transitions (Ambient)
    val ColorTween
        get() = tween<Color>(
            durationMillis = SereneMotionState.scaledDurationMs(MotionArchetype.AMBIENT.cssDurationMs),
            easing = EaseOut,
        )
    val AdaptiveBarColorTween
        get() = tween<Color>(
            durationMillis = SereneMotionState.scaledDurationMs(380),
            easing = EaseOut,
        )

    // Interactive UI physics
    val SpatialFast: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.MORPH)
    val PanelResize: SpringSpec<Float>
        get() = TabStackEnterSpring
    val SoftResize: SpringSpec<Float>
        get() = TabStackEnterSpring
    val PressReturn: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.SETTLE)
    val TactilePress: SpringSpec<Float>
        get() = archetypeSpring(MotionArchetype.TOUCH)
    val CardSwipeBack: SpringSpec<Float>
        get() = TabStackExitSpring

    // Reusable overlay / sheet transitions
    fun <T> enterSpec(durationMillis: Int = TAB_SLIDE_MS) =
        tween<T>(
            durationMillis = SereneMotionState.scaledDurationMs(durationMillis),
            easing = EaseOut,
        )

    fun <T> exitSpec(durationMillis: Int = COLLAPSE_DURATION_MS) =
        tween<T>(
            durationMillis = SereneMotionState.scaledDurationMs(durationMillis),
            easing = EaseInCubic,
        )
}

private object SystemAnimatorScaleObserver {
    private var observer: ContentObserver? = null
    private var appResolver: android.content.ContentResolver? = null
    private var refCount = 0
    var scale: Float by mutableFloatStateOf(1f)
        private set

    @Synchronized
    fun acquire(context: android.content.Context) {
        val resolver = context.applicationContext.contentResolver
        if (refCount == 0) {
            appResolver = resolver
            scale = readSystemAnimatorScale(resolver)
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    appResolver?.let { scale = readSystemAnimatorScale(it) }
                }
            }
            observer = obs
            runCatching { resolver.registerContentObserver(uri, false, obs) }
        }
        refCount++
    }

    @Synchronized
    fun release() {
        if (refCount <= 0) return
        refCount--
        if (refCount == 0) {
            val obs = observer
            val resolver = appResolver
            observer = null
            appResolver = null
            if (obs != null && resolver != null) {
                runCatching { resolver.unregisterContentObserver(obs) }
            }
        }
    }

    fun isInitialized(): Boolean = appResolver != null
}

/**
 * Returns whether reduced motion is currently active using the shared cached
 * `SystemAnimatorScaleObserver` value (avoiding per-touch binder calls).
 */
fun isReducedMotionActive(context: android.content.Context): Boolean {
    if (SereneMotionState.preset == AnimationPreset.OFF ||
        SereneMotionState.preset == AnimationPreset.REDUCED
    ) {
        return true
    }
    val scale = if (SystemAnimatorScaleObserver.isInitialized()) {
        SystemAnimatorScaleObserver.scale
    } else {
        readSystemAnimatorScale(context.applicationContext.contentResolver)
    }
    return scale < 0.6f
}

/**
 * Observes `Settings.Global.ANIMATOR_DURATION_SCALE` live via a single shared
 * ref-counted `ContentObserver` so multiple composables never duplicate binder calls.
 */
@Composable
fun rememberMotionMode(): SereneMotionMode {
    val context = LocalContext.current
    DisposableEffect(context.applicationContext) {
        SystemAnimatorScaleObserver.acquire(context)
        onDispose { SystemAnimatorScaleObserver.release() }
    }
    val systemScale = SystemAnimatorScaleObserver.scale

    return when {
        SereneMotionState.preset == AnimationPreset.OFF || systemScale <= 0.01f -> SereneMotionMode.OFF
        SereneMotionState.preset == AnimationPreset.REDUCED || systemScale < 0.6f -> SereneMotionMode.REDUCED
        else -> SereneMotionMode.FULL
    }
}

private fun readSystemAnimatorScale(resolver: android.content.ContentResolver): Float =
    runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)

@Composable
fun rememberPrefersReducedMotion(): Boolean = rememberMotionMode().prefersReducedMotion
