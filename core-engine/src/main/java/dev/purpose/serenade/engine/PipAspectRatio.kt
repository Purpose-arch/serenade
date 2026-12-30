package dev.purpose.serenade.engine

import android.util.Rational

/**
 * Safe PiP aspect ratio clamping and playback-rate stepping helper.
 * Prevents Android `IllegalArgumentException` when a video reports extreme ratios
 * outside `[0.418, 2.39]`.
 */
object PipAspectRatio {
    const val MIN_RATIO = 0.418f
    const val MAX_RATIO = 2.39f
    val SPEED_STEPS: List<Float> = listOf(1.0f, 1.25f, 1.5f, 2.0f)

    /** Pure-JVM ratio calculation safe for unit tests without Android framework mocks. */
    fun safeRatioPair(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 16 to 9
        val raw = width.toFloat() / height.toFloat()
        val clamped = raw.coerceIn(MIN_RATIO, MAX_RATIO)
        return (clamped * 1000).toInt().coerceAtLeast(1) to 1000
    }

    fun safeRational(width: Int, height: Int): Rational {
        val (num, den) = safeRatioPair(width, height)
        return Rational(num, den)
    }

    fun nextSpeed(current: Float): Float {
        val idx = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        return if (idx >= 0) SPEED_STEPS[(idx + 1) % SPEED_STEPS.size] else SPEED_STEPS.first()
    }
}
