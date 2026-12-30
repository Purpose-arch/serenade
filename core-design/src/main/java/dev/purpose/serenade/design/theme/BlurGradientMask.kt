package dev.purpose.serenade.design.theme

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import kotlin.math.pow

/**
 * Generates and caches eased 1×N / N×1 alpha-gradient mask Bitmaps modeled on
 * `.ref/BlurUIKit/BlurGradientImageRenderer.swift` to eliminate banding on
 * variable-blur edges under the address bar and bottom sheets.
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
}
