package dev.purpose.serenade.data.policy

/**
 * Granular and automatic data-clearing configuration modeled on
 * `.ref/duckduckgo-android/data-clearing/`.
 */
enum class ClearableDataType {
    COOKIES,
    CACHE,
    WEB_STORAGE,
    HISTORY,
    DOWNLOADS,
    CLOSED_TABS,
    USER_ELEMENT_RULES,
}

data class AutoDataClearingPolicy(
    val clearOnExit: Boolean = false,
    val selectedTypes: Set<ClearableDataType> = setOf(
        ClearableDataType.COOKIES,
        ClearableDataType.CACHE,
        ClearableDataType.WEB_STORAGE,
    ),
    val preservedHosts: Set<String> = emptySet(),
    val scheduleIntervalHours: Int = 0,
) {
    fun shouldClearHost(host: String): Boolean {
        val normalized = SitePolicy.normalizeHost(host)
        if (normalized.isEmpty()) return true
        return preservedHosts.none { kept ->
            val k = SitePolicy.normalizeHost(kept)
            normalized == k || normalized.endsWith(".$k")
        }
    }

    fun shouldRunScheduled(lastClearedAtMs: Long, nowMs: Long): Boolean {
        if (scheduleIntervalHours <= 0) return false
        val intervalMs = scheduleIntervalHours * 60L * 60L * 1000L
        return (nowMs - lastClearedAtMs) >= intervalMs
    }
}
