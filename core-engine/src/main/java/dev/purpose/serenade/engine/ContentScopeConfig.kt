package dev.purpose.serenade.engine

import org.json.JSONObject

/**
 * Unified versioned configuration passed once per origin to document-start content scripts
 * (modeled after `duckduckgo-android/content-scope-privacy-features/`).
 */
data class ContentScopeConfig(
    val version: Int = SCHEMA_VERSION,
    val gpc: Boolean = true,
    val dnt: Boolean = true,
    val webrtcStrict: Boolean = false,
    val cosmetics: Boolean = true,
    val pipHook: Boolean = true,
    val spaObserver: Boolean = true,
    val blobHook: Boolean = true,
    val fullscreenPopupGuard: Boolean = true,
    val elementRules: Boolean = true,
    val fingerprintSeed: Long = 0L,
) {
    fun toJson(): String = JSONObject().apply {
        put("version", version)
        put("gpc", gpc)
        put("dnt", dnt)
        put("webrtcStrict", webrtcStrict)
        put("cosmetics", cosmetics)
        put("pipHook", pipHook)
        put("spaObserver", spaObserver)
        put("blobHook", blobHook)
        put("fullscreenPopupGuard", fullscreenPopupGuard)
        put("elementRules", elementRules)
        put("fingerprintSeed", fingerprintSeed)
    }.toString()

    companion object {
        const val SCHEMA_VERSION = 1
    }
}
