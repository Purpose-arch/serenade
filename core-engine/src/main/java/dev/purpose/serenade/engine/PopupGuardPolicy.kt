package dev.purpose.serenade.engine

import java.util.concurrent.ConcurrentHashMap

/**
 * Anti-popunder and `window.open` / `target="_blank"` gatekeeper.
 * Blocks scripted popups without a user gesture and rate-limits rapid tab spawns per host.
 */
class PopupGuardPolicy(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxPopupsPerWindow: Int = DEFAULT_MAX_POPUPS,
) {
    private val timestampsByHost = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allowNewWindow(
        sourceHost: String,
        hasUserGesture: Boolean,
        isFullscreen: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (isFullscreen) return false
        if (!hasUserGesture) return false
        val host = sourceHost.lowercase().trim().ifEmpty { "_global" }
        val deque = timestampsByHost.getOrPut(host) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && nowMs - deque.first() > windowMs) {
                deque.removeFirst()
            }
            if (deque.size >= maxPopupsPerWindow) return false
            deque.addLast(nowMs)
            return true
        }
    }

    fun clearHost(host: String) {
        timestampsByHost.remove(host.lowercase().trim())
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 5_000L
        const val DEFAULT_MAX_POPUPS = 2
    }
}
