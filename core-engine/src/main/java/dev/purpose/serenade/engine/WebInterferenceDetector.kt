package dev.purpose.serenade.engine

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight conflict detector modeled on `duckduckgo-android/web-interference-detection/`.
 * Flags a host when it returns repeated HTTP 403/5xx responses or rapid redirect loops
 * while strict shielding is active, allowing the UI to offer a one-tap relaxation.
 */
class WebInterferenceDetector {
    private data class HostSignals(
        val errorTimestamps: ArrayDeque<Long> = ArrayDeque(),
        val redirectTimestamps: ArrayDeque<Long> = ArrayDeque(),
        var lastFlaggedAtMs: Long? = null,
    )

    private val signals = ConcurrentHashMap<String, HostSignals>()

    fun recordMainFrameHttpError(host: String, statusCode: Int, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (statusCode != 403 && statusCode != 429 && statusCode != 503) return false
        val h = host.lowercase(Locale.ROOT).trim()
        if (h.isEmpty()) return false
        ensureCapacity(h, nowMs)
        val state = signals.getOrPut(h) { HostSignals() }
        synchronized(state) {
            prune(state.errorTimestamps, nowMs, WINDOW_MS)
            state.errorTimestamps.addLast(nowMs)
            if (state.errorTimestamps.size >= ERROR_THRESHOLD && shouldNotify(state, nowMs)) {
                state.lastFlaggedAtMs = nowMs
                return true
            }
            return false
        }
    }

    fun recordRedirect(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val h = host.lowercase(Locale.ROOT).trim()
        if (h.isEmpty()) return false
        ensureCapacity(h, nowMs)
        val state = signals.getOrPut(h) { HostSignals() }
        synchronized(state) {
            prune(state.redirectTimestamps, nowMs, REDIRECT_WINDOW_MS)
            state.redirectTimestamps.addLast(nowMs)
            if (state.redirectTimestamps.size >= REDIRECT_THRESHOLD && shouldNotify(state, nowMs)) {
                state.lastFlaggedAtMs = nowMs
                return true
            }
            return false
        }
    }

    fun clearHost(host: String) {
        signals.remove(host.lowercase(Locale.ROOT).trim())
    }

    private fun ensureCapacity(host: String, nowMs: Long) {
        if (signals.size < MAX_TRACKED_HOSTS || signals.containsKey(host)) return
        val iterator = signals.entries.iterator()
        while (iterator.hasNext()) {
            val state = iterator.next().value
            val isStale = synchronized(state) {
                prune(state.errorTimestamps, nowMs, WINDOW_MS)
                prune(state.redirectTimestamps, nowMs, REDIRECT_WINDOW_MS)
                val cooldownExpired = state.lastFlaggedAtMs?.let { nowMs - it > COOLDOWN_MS } ?: true
                state.errorTimestamps.isEmpty() && state.redirectTimestamps.isEmpty() && cooldownExpired
            }
            if (isStale) iterator.remove()
        }
        if (signals.size >= MAX_TRACKED_HOSTS) {
            signals.keys().takeIf { it.hasMoreElements() }?.nextElement()?.let { signals.remove(it) }
        }
    }

    private fun shouldNotify(state: HostSignals, nowMs: Long): Boolean =
        state.lastFlaggedAtMs?.let { nowMs - it > COOLDOWN_MS } ?: true

    private fun prune(queue: ArrayDeque<Long>, nowMs: Long, windowMs: Long) {
        while (queue.isNotEmpty() && nowMs - queue.first() > windowMs) {
            queue.removeFirst()
        }
    }

    companion object {
        private const val WINDOW_MS = 20_000L
        private const val REDIRECT_WINDOW_MS = 8_000L
        private const val COOLDOWN_MS = 60_000L
        private const val ERROR_THRESHOLD = 2
        private const val REDIRECT_THRESHOLD = 4
        private const val MAX_TRACKED_HOSTS = 256
    }
}
