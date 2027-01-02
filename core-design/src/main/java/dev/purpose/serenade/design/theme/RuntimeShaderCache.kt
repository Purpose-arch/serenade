package dev.purpose.serenade.design.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Thread-safe AGSL RuntimeShader cache (modeled after `AndroidLiquidGlass/backdrop/.../RuntimeShaderCache.kt`).
 * Supports warmup precompilation and safe fallback on compilation failure or API < 33.
 * Callers that mutate uniforms across multiple concurrent composables should pass a
 * unique `ownerKey` (or use [obtainFresh]) so instances do not overwrite each other's uniforms.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class RuntimeShaderCache {
    private val cache = LinkedHashMap<String, RuntimeShader>(8, 0.75f, true)

    @Synchronized
    fun obtain(key: String, source: String, ownerKey: Any? = null): RuntimeShader {
        val scopedKey = if (ownerKey != null) "$key@${System.identityHashCode(ownerKey)}" else key
        cache[scopedKey]?.let { return it }
        val compiled = RuntimeShader(source)
        cache[scopedKey] = compiled
        while (cache.size > MAX_SHADERS) {
            val it = cache.entries.iterator()
            if (!it.hasNext()) break
            it.next()
            it.remove()
        }
        return compiled
    }

    @Synchronized
    fun obtainOrNull(key: String, source: String, ownerKey: Any? = null): RuntimeShader? =
        runCatching { obtain(key, source, ownerKey) }.getOrNull()

    fun obtainFresh(source: String): RuntimeShader? =
        runCatching { RuntimeShader(source) }.getOrNull()

    /** Precompiles core Liquid Glass lens shaders off the critical draw path. */
    @Synchronized
    fun warmup() {
        obtainOrNull(
            LiquidGlassLens.SHADER_KEY_REFRACTION,
            LiquidGlassLens.ROUNDED_RECT_REFRACTION_SHADER,
        )
        obtainOrNull(
            LiquidGlassLens.SHADER_KEY_DISPERSION,
            LiquidGlassLens.ROUNDED_RECT_DISPERSION_SHADER,
        )
    }

    @Synchronized
    fun size(): Int = cache.size

    @Synchronized
    fun clear() {
        cache.clear()
    }

    companion object {
        private const val MAX_SHADERS = 24

        val shared: RuntimeShaderCache by lazy { RuntimeShaderCache() }
    }
}
