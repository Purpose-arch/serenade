package dev.purpose.serenade.design.theme

import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure geometry specification for a Material-style squiggly progress indicator
 * along the bottom edge of the address bar.
 * Features smooth amplitude ramp-in, gentle acceleration toward 100%,
 * flattening near completion, and clean fade-out when finished.
 */
data class SquigglyProgressSpec(
    val wavelengthPx: Float = 48f,
    val amplitudePx: Float = 3.5f,
    val strokeWidthPx: Float = 2.5f,
    val phaseSpeedPxPerSec: Float = 96f,
    val rampInEnd: Float = 0.12f,
    val flattenNearCompleteStart: Float = 0.86f,
) {
    fun effectiveAmplitude(progress: Float, mode: SereneMotionMode = SereneMotionMode.FULL): Float {
        if (mode != SereneMotionMode.FULL) return 0f
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.01f || p >= 0.995f) return 0f
        if (p < rampInEnd && rampInEnd > 0f) {
            return amplitudePx * (p / rampInEnd).coerceIn(0f, 1f)
        }
        if (p >= flattenNearCompleteStart) {
            val t = (p - flattenNearCompleteStart) / (1f - flattenNearCompleteStart)
            return amplitudePx * (1f - t).coerceIn(0f, 1f)
        }
        return amplitudePx
    }

    /** Phase speed accelerates gently as loading approaches 100%. */
    fun effectivePhaseSpeed(progress: Float, mode: SereneMotionMode = SereneMotionMode.FULL): Float {
        if (mode != SereneMotionMode.FULL) return 0f
        val p = progress.coerceIn(0f, 1f)
        return phaseSpeedPxPerSec * (1f + 0.55f * p * p)
    }

    /** Smoothly fades out at 100% completion. */
    fun effectiveAlpha(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return if (p >= 0.98f) ((1f - p) / 0.02f).coerceIn(0f, 1f) else 1f
    }

    fun sampleY(
        xPx: Float,
        phasePx: Float,
        progress: Float,
        mode: SereneMotionMode = SereneMotionMode.FULL,
    ): Float {
        val amp = effectiveAmplitude(progress, mode)
        if (amp == 0f || wavelengthPx <= 0f) return 0f
        val angle = (2.0 * PI * (xPx + phasePx) / wavelengthPx)
        return (sin(angle) * amp).toFloat()
    }

    fun samplePoints(
        widthPx: Float,
        progress: Float,
        phasePx: Float,
        stepPx: Float = 4f,
        mode: SereneMotionMode = SereneMotionMode.FULL,
    ): List<Pair<Float, Float>> {
        val activeWidth = (widthPx * progress.coerceIn(0f, 1f)).coerceAtLeast(0f)
        if (activeWidth <= 0f) return emptyList()
        val step = stepPx.coerceAtLeast(1f)
        val out = ArrayList<Pair<Float, Float>>((activeWidth / step).toInt() + 2)
        var x = 0f
        while (x < activeWidth) {
            out.add(x to sampleY(x, phasePx, progress, mode))
            x += step
        }
        out.add(activeWidth to sampleY(activeWidth, phasePx, progress, mode))
        return out
    }
}
