package dev.purpose.serenade.adblock

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.Locale

/**
 * Lightweight, privacy-preserving in-memory ring buffer of blocked requests per tab.
 * Never persisted to disk; automatically cleared on navigation or tab close.
 */
data class BlockedEvent(
    val host: String,
    val requestType: String,
    val isRedirect: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

class TabBlockStats(private val maxRecent: Int = DEFAULT_MAX_RECENT) {
    private val totalCount = AtomicInteger(0)
    private val recentByHost = LinkedHashMap<String, BlockedEvent>(maxRecent + 1, 0.75f, true)

    fun record(host: String, requestType: String, isRedirect: Boolean) {
        val h = host.lowercase(Locale.ROOT).trim()
        if (h.isEmpty()) return
        totalCount.incrementAndGet()
        synchronized(recentByHost) {
            recentByHost[h] = BlockedEvent(
                host = h,
                requestType = requestType,
                isRedirect = isRedirect,
            )
            while (recentByHost.size > maxRecent) {
                val it = recentByHost.entries.iterator()
                if (!it.hasNext()) break
                it.next()
                it.remove()
            }
        }
    }

    fun totalBlocked(): Int = totalCount.get()

    fun recentEvents(): List<BlockedEvent> = synchronized(recentByHost) {
        recentByHost.values.toList().asReversed()
    }

    fun reset() {
        totalCount.set(0)
        synchronized(recentByHost) { recentByHost.clear() }
    }

    companion object {
        const val DEFAULT_MAX_RECENT = 32
    }
}

class BlockedEventLog {
    private val perTab = ConcurrentHashMap<String, TabBlockStats>()

    fun record(tabId: String, host: String, requestType: String, isRedirect: Boolean) {
        if (tabId.isEmpty() || host.isBlank()) return
        perTab.getOrPut(tabId) { TabBlockStats() }.record(host, requestType, isRedirect)
    }

    fun countForTab(tabId: String): Int = perTab[tabId]?.totalBlocked() ?: 0

    fun recentForTab(tabId: String): List<BlockedEvent> = perTab[tabId]?.recentEvents().orEmpty()

    fun resetTab(tabId: String) {
        perTab[tabId]?.reset()
    }

    fun removeTab(tabId: String) {
        perTab.remove(tabId)
    }
}
