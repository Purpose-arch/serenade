package dev.purpose.serenade.design.theme

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Generates and caches eased 1×N alpha-gradient mask Bitmaps modeled on
 * `.ref/BlurUIKit/BlurGradientImageRenderer.swift` to eliminate banding on
 * variable-blur edges under the address bar and bottom omnibox sheet.
 */
object BlurGradientMask {
    private val cache = LruCache<String, Bitmap>(8)

    fun verticalMask(
        heightPx: Int,
        fadeFromTop: Boolean = true,
        exponent: Float = 1.6f,
    ): Bitmap {
        val h = heightPx.coerceIn(16, 1024)
        val key = "v:$h:$fadeFromTop:$exponent"
        cache.get(key)?.let { return it }

        val pixels = IntArray(h)
        for (y in 0 until h) {
            val t = if (fadeFromTop) y.toFloat() / (h - 1).coerceAtLeast(1)
            else 1f - (y.toFloat() / (h - 1).coerceAtLeast(1))
            val eased = t.pow(exponent).coerceIn(0f, 1f)
            val alpha = (eased * 255f).toInt().coerceIn(0, 255)
            pixels[y] = Color.argb(alpha, 0, 0, 0)
        }
        return Bitmap.createBitmap(pixels, 1, h, Bitmap.Config.ARGB_8888).also {
            cache.put(key, it)
        }
    }

    /** Computes frame-synchronous mask height from unified bar/omnibox progress (0..1). */
    fun progressScaledHeightPx(baseHeightPx: Int, progress: Float): Int {
        val p = progress.coerceIn(0f, 1f)
        return (baseHeightPx * (0.45f + 0.55f * p)).roundToInt().coerceAtLeast(16)
    }

    /** Computes frame-synchronous blur radius respecting `SereneMotionMode`. */
    fun effectiveBlurRadiusDp(
        baseBlurDp: Float,
        progress: Float,
        mode: SereneMotionMode,
    ): Float = when (mode) {
        SereneMotionMode.FULL -> baseBlurDp * progress.coerceIn(0f, 1f)
        SereneMotionMode.REDUCED, SereneMotionMode.OFF -> 0f
    }
}
