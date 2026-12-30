package dev.purpose.serenade.data.policy

import java.util.concurrent.ConcurrentHashMap

/**
 * Temporary navigation allowlist modeled on `.ref/duckduckgo-android/ad-click/`
 * so user-initiated top-level redirects are not falsely dropped during a short window.
 */
class AdClickAllowlistPolicy(
    private val ttlMs: Long = DEFAULT_TTL_MS,
) {
    private val allowedUntilByHost = ConcurrentHashMap<String, Long>()

    fun grantTemporary(host: String, nowMs: Long = System.currentTimeMillis()) {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return
        allowedUntilByHost[h] = nowMs + ttlMs
    }

    fun isTemporarilyAllowed(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return false
        val until = allowedUntilByHost[h] ?: return false
        if (nowMs >= until) {
            allowedUntilByHost.remove(h)
            return false
        }
        return true
    }

    fun clear() = allowedUntilByHost.clear()

    companion object {
        const val DEFAULT_TTL_MS = 10_000L
    }
}
