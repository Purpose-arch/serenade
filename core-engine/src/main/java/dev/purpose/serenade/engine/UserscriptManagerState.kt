package dev.purpose.serenade.engine

import java.util.concurrent.ConcurrentHashMap

/**
 * Runtime state and log ring buffer for managing installed userscripts:
 * per-host quick disable toggles and bounded try/catch execution log history.
 */
data class UserscriptLogEntry(
    val scriptName: String,
    val host: String,
    val message: String,
    val isError: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

class UserscriptManagerState(
    private val maxLogEntries: Int = 100,
) {
    private val disabledOnHost = ConcurrentHashMap<String, MutableSet<String>>()
    private val logs = ArrayDeque<UserscriptLogEntry>()

    fun setDisabledForHost(scriptId: String, host: String, disabled: Boolean) {
        val h = host.lowercase().trim()
        if (h.isEmpty()) return
        val set = disabledOnHost.getOrPut(h) { ConcurrentHashMap.newKeySet() }
        if (disabled) set.add(scriptId) else set.remove(scriptId)
    }

    fun isDisabledForHost(scriptId: String, host: String): Boolean {
        val h = host.lowercase().trim()
        return disabledOnHost[h]?.contains(scriptId) == true
    }

    @Synchronized
    fun recordLog(entry: UserscriptLogEntry) {
        if (logs.size >= maxLogEntries) {
            logs.removeFirst()
        }
        logs.addLast(entry)
    }

    @Synchronized
    fun recentLogs(errorsOnly: Boolean = false): List<UserscriptLogEntry> =
        if (errorsOnly) logs.filter { it.isError }.reversed() else logs.toList().reversed()

    @Synchronized
    fun clearLogs() {
        logs.clear()
    }
}
