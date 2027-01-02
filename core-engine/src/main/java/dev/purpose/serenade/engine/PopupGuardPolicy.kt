package dev.purpose.serenade.engine

import java.util.Locale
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
        val host = sourceHost.lowercase(Locale.ROOT).trim().ifEmpty { "_global" }
        if (timestampsByHost.size >= MAX_TRACKED_HOSTS && !timestampsByHost.containsKey(host)) {
            pruneExpired(nowMs)
            if (timestampsByHost.size >= MAX_TRACKED_HOSTS) {
                timestampsByHost.keys().takeIf { it.hasMoreElements() }?.nextElement()?.let {
                    timestampsByHost.remove(it)
                }
            }
        }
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
        timestampsByHost.remove(host.lowercase(Locale.ROOT).trim())
    }

    private fun pruneExpired(nowMs: Long) {
        val iterator = timestampsByHost.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val deque = entry.value
            val isEmpty = synchronized(deque) {
                while (deque.isNotEmpty() && nowMs - deque.first() > windowMs) {
                    deque.removeFirst()
                }
                deque.isEmpty()
            }
            if (isEmpty) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 5_000L
        const val DEFAULT_MAX_POPUPS = 2
        private const val MAX_TRACKED_HOSTS = 256
    }
}
