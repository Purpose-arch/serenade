package dev.purpose.serenade.data.policy

import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks temporary OAuth/SSO auth-cookie exemptions (`AuthCookieAllowedDomain` pattern
 * from `duckduckgo-android`) and per-host granular cookie rules (`CookiesControlStore`
 * pattern from `ClintBrowser`).
 */
class CookiesControlStore {
    private val hostModes = ConcurrentHashMap<String, CookieMode>()
    private val tempAuthAllowed = ConcurrentHashMap<String, Long>()

    fun setMode(host: String, mode: CookieMode) {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return
        if (mode == CookieMode.DEFAULT) {
            hostModes.remove(h)
        } else {
            hostModes[h] = mode
        }
    }

    fun getMode(host: String): CookieMode {
        val h = SitePolicy.normalizeHost(host)
        return hostModes[h] ?: CookieMode.DEFAULT
    }

    fun allOverrides(): Map<String, CookieMode> = hostModes.toMap()

    fun allowAuthCookiesTemporarily(host: String, ttlMs: Long = DEFAULT_AUTH_TTL_MS) {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        if (tempAuthAllowed.size >= MAX_TEMP_AUTH_HOSTS && !tempAuthAllowed.containsKey(h)) {
            tempAuthAllowed.entries.removeIf { (_, expiresAt) -> nowMs >= expiresAt }
            if (tempAuthAllowed.size >= MAX_TEMP_AUTH_HOSTS) {
                tempAuthAllowed.entries.minByOrNull { it.value }?.key?.let { tempAuthAllowed.remove(it) }
            }
        }
        tempAuthAllowed[h] = nowMs + ttlMs
    }

    fun isAuthCookieTemporarilyAllowed(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return false
        val expiresAt = tempAuthAllowed[h] ?: return false
        if (nowMs >= expiresAt) {
            tempAuthAllowed.remove(h)
            return false
        }
        return true
    }

    fun revokeTempAuth(host: String) {
        tempAuthAllowed.remove(SitePolicy.normalizeHost(host))
    }

    fun clearTempAuth() {
        tempAuthAllowed.clear()
    }

    fun shouldAllowThirdPartyCookies(host: String, globalBlockThirdParty: Boolean): Boolean {
        if (isAuthCookieTemporarilyAllowed(host)) return true
        return when (getMode(host)) {
            CookieMode.ALLOW -> true
            CookieMode.BLOCK -> false
            CookieMode.SESSION_ONLY -> true
            CookieMode.DEFAULT -> !globalBlockThirdParty
        }
    }

    companion object {
        const val DEFAULT_AUTH_TTL_MS = 5 * 60 * 1000L
        private const val MAX_TEMP_AUTH_HOSTS = 256
    }
}
