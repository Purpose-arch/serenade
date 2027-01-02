package dev.purpose.serenade.data.policy

import java.util.concurrent.ConcurrentHashMap

/**
 * Prevents infinite reload loops when autoconsent cookie-banner rejection triggers a page reload
 * (modeled after `duckduckgo-android/autoconsent/.../AutoconsentReloadLoopDetector.kt`).
 */
class AutoconsentReloadLoopDetector(
    private val maxReloadsPerWindow: Int = MAX_RELOADS,
    private val windowMs: Long = WINDOW_MS,
) {
    private val timestampsByHost = ConcurrentHashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun isBlocked(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return false
        val deque = timestampsByHost[h] ?: return false
        while (deque.isNotEmpty() && (nowMs - deque.first()) > windowMs) {
            deque.removeFirst()
        }
        return deque.size >= maxReloadsPerWindow
    }

    @Synchronized
    fun recordAndShouldPause(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val h = SitePolicy.normalizeHost(host)
        if (h.isEmpty()) return false
        if (timestampsByHost.size >= MAX_TRACKED_HOSTS && !timestampsByHost.containsKey(h)) {
            timestampsByHost.entries.removeIf { (_, deque) ->
                while (deque.isNotEmpty() && (nowMs - deque.first()) > windowMs) {
                    deque.removeFirst()
                }
                deque.isEmpty()
            }
            if (timestampsByHost.size >= MAX_TRACKED_HOSTS) {
                timestampsByHost.keys().takeIf { it.hasMoreElements() }?.nextElement()?.let {
                    timestampsByHost.remove(it)
                }
            }
        }
        val deque = timestampsByHost.getOrPut(h) { ArrayDeque() }
        while (deque.isNotEmpty() && (nowMs - deque.first()) > windowMs) {
            deque.removeFirst()
        }
        deque.addLast(nowMs)
        return deque.size >= maxReloadsPerWindow
    }

    @Synchronized
    fun reset(host: String) {
        timestampsByHost.remove(SitePolicy.normalizeHost(host))
    }

    @Synchronized
    fun clear() {
        timestampsByHost.clear()
    }

    companion object {
        const val MAX_RELOADS = 2
        const val WINDOW_MS = 10_000L
        private const val MAX_TRACKED_HOSTS = 256
    }
}
