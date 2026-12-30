package dev.purpose.serenade.design.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Thread-safe AGSL RuntimeShader cache (modeled after `AndroidLiquidGlass/backdrop/.../RuntimeShaderCache.kt`).
 * Prevents recompiling shaders on every Compose frame or recomposition.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class RuntimeShaderCache {
    private val cache = LinkedHashMap<String, RuntimeShader>(8, 0.75f, true)

    @Synchronized
    fun obtain(key: String, source: String): RuntimeShader {
        cache[key]?.let { return it }
        val compiled = RuntimeShader(source)
        cache[key] = compiled
        while (cache.size > MAX_SHADERS) {
            val it = cache.entries.iterator()
            if (!it.hasNext()) break
            it.next()
            it.remove()
        }
        return compiled
    }

    @Synchronized
    fun clear() {
        cache.clear()
    }

    companion object {
        private const val MAX_SHADERS = 24
    }
}
