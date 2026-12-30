package dev.purpose.serenade.data.policy

/**
 * Autoconsent heuristic mode provider modeled on
 * `.ref/duckduckgo-android/autoconsent/.../AutoconsentHeuristicModeProvider.kt`.
 */
enum class AutoconsentMode {
    DISABLED,
    REJECT_ALL_HEURISTIC,
}

class AutoconsentHeuristicModeProvider(
    private val reloadLoopDetector: AutoconsentReloadLoopDetector = AutoconsentReloadLoopDetector(),
) {
    @Volatile
    var globalEnabled: Boolean = true

    fun modeForHost(host: String): AutoconsentMode {
        if (!globalEnabled) return AutoconsentMode.DISABLED
        val normalized = SitePolicy.normalizeHost(host)
        if (normalized.isEmpty()) return AutoconsentMode.DISABLED
        if (reloadLoopDetector.isBlocked(normalized)) return AutoconsentMode.DISABLED
        return AutoconsentMode.REJECT_ALL_HEURISTIC
    }

    fun recordPageReload(host: String): Boolean =
        reloadLoopDetector.recordAndShouldPause(SitePolicy.normalizeHost(host))
}
