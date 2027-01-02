package dev.purpose.serenade.engine

import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory negative cache of hosts that failed HTTPS upgrade so repeat visits
 * skip the failing HTTPS attempt and avoid flashing/stalling (modeled on
 * `duckduckgo-android/httpsupgrade/`).
 */
class HttpsUpgradeCache(
    private val ttlMs: Long = DEFAULT_TTL_MS,
) {
    private val httpOnlyHosts = ConcurrentHashMap<String, Long>()

    fun markHttpOnly(host: String, nowMs: Long = System.currentTimeMillis()) {
        val normalized = host.lowercase(java.util.Locale.ROOT).trim()
        if (normalized.isEmpty()) return
        httpOnlyHosts[normalized] = nowMs + ttlMs
    }

    fun isHttpOnly(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val normalized = host.lowercase(java.util.Locale.ROOT).trim()
        if (normalized.isEmpty()) return false
        val expiresAt = httpOnlyHosts[normalized] ?: return false
        if (nowMs >= expiresAt) {
            httpOnlyHosts.remove(normalized)
            return false
        }
        return true
    }

    fun clearHost(host: String) {
        httpOnlyHosts.remove(host.lowercase(java.util.Locale.ROOT).trim())
    }

    fun clear() {
        httpOnlyHosts.clear()
    }

    companion object {
        const val DEFAULT_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
    }
}
