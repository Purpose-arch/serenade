package dev.purpose.serenade.design.theme

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Shader
import android.util.LruCache
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Rounded-rect SDF distance texture backed by `BitmapShader(TileMode.CLAMP)`
 * (modeled after `.ref/AndroidLiquidGlass/backdrop/.../SdfShader.android.kt`).
 */
object SdfShaderMask {
    private val cache = LruCache<String, BitmapShader>(8)

    fun roundedRectShader(sizePx: Int, radiusPx: Float): BitmapShader {
        val s = sizePx.coerceIn(32, 256)
        val r = radiusPx.coerceIn(2f, s / 2f)
        val key = "$s:${r.toInt()}"
        cache.get(key)?.let { return it }

        val pixels = IntArray(s * s)
        val half = s / 2f
        val innerHalf = half - r
        for (y in 0 until s) {
            val py = kotlin.math.abs(y + 0.5f - half) - innerHalf
            for (x in 0 until s) {
                val px = kotlin.math.abs(x + 0.5f - half) - innerHalf
                val outDist = hypot(max(px, 0f), max(py, 0f))
                val inDist = min(max(px, py), 0f)
                val sdf = outDist + inDist - r
                val coverage = (0.5f - sdf).coerceIn(0f, 1f)
                val alpha = (coverage * 255f).toInt().coerceIn(0, 255)
                pixels[y * s + x] = Color.argb(alpha, 255, 255, 255)
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, s, s, Bitmap.Config.ARGB_8888)
        return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
            cache.put(key, it)
        }
    }
}
