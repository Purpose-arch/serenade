package dev.purpose.serenade.adblock

/**
 * Optional category blocker flags modeled on `.ref/ClintBrowser/native/websiteblocker-cpp/`.
 */
enum class WebsiteBlockerCategory {
    MALWARE,
    SCAM_FAKE,
    GAMBLING,
    ADULT,
    PIRACY,
}

data class WebsiteBlockerConfig(
    val enabledCategories: Set<WebsiteBlockerCategory> = setOf(
        WebsiteBlockerCategory.MALWARE,
        WebsiteBlockerCategory.SCAM_FAKE,
    ),
) {
    fun isCategoryEnabled(category: WebsiteBlockerCategory): Boolean =
        category in enabledCategories
}
