package dev.purpose.serenade.design.theme

import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure geometry specification for a Material-style squiggly progress indicator
 * along the bottom edge of the address bar.
 */
data class SquigglyProgressSpec(
    val wavelengthPx: Float = 48f,
    val amplitudePx: Float = 3.5f,
    val strokeWidthPx: Float = 2.5f,
    val phaseSpeedPxPerSec: Float = 96f,
    val flattenNearCompleteStart: Float = 0.88f,
) {
    fun effectiveAmplitude(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.02f || p >= 0.995f) return 0f
        if (p >= flattenNearCompleteStart) {
            val t = (p - flattenNearCompleteStart) / (1f - flattenNearCompleteStart)
            return amplitudePx * (1f - t).coerceIn(0f, 1f)
        }
        return amplitudePx
    }

    fun sampleY(xPx: Float, phasePx: Float, progress: Float): Float {
        val amp = effectiveAmplitude(progress)
        if (amp == 0f || wavelengthPx <= 0f) return 0f
        val angle = (2.0 * PI * (xPx + phasePx) / wavelengthPx)
        return (sin(angle) * amp).toFloat()
    }

    fun samplePoints(
        widthPx: Float,
        progress: Float,
        phasePx: Float,
        stepPx: Float = 4f,
    ): List<Pair<Float, Float>> {
        val activeWidth = (widthPx * progress.coerceIn(0f, 1f)).coerceAtLeast(0f)
        if (activeWidth <= 0f) return emptyList()
        val step = stepPx.coerceAtLeast(1f)
        val out = ArrayList<Pair<Float, Float>>((activeWidth / step).toInt() + 2)
        var x = 0f
        while (x < activeWidth) {
            out.add(x to sampleY(x, phasePx, progress))
            x += step
        }
        out.add(activeWidth to sampleY(activeWidth, phasePx, progress))
        return out
    }
}
