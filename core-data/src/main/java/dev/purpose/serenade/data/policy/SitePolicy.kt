package dev.purpose.serenade.data.policy

import java.util.Locale

/**
 * Unified per-(profile, host) site policy model.
 * Single source of truth for shield, cookies, rendering, and media toggles.
 */
data class SitePolicy(
    val profileId: String = DEFAULT_PROFILE_ID,
    val host: String,
    val adblockEnabled: Boolean = true,
    val cosmeticFilteringEnabled: Boolean = true,
    val scriptletsEnabled: Boolean = true,
    val thirdPartyCookiesAllowed: Boolean = false,
    val cookieMode: CookieMode = CookieMode.DEFAULT,
    val darkModeOverride: Boolean? = null,
    val desktopMode: Boolean = false,
    val jsEnabled: Boolean = true,
    val autoplayAllowed: Boolean = true,
    val mediaBackgroundAllowed: Boolean = true,
    val zoomLevel: Int = 100,
) {
    val key: SitePolicyKey
        get() = SitePolicyKey(profileId = profileId, host = normalizeHost(host))

    companion object {
        const val DEFAULT_PROFILE_ID = "default"
        const val PRIVATE_PROFILE_ID = "private"

        fun normalizeHost(raw: String): String =
            raw.trim().lowercase(Locale.ROOT).trimEnd('.')
    }
}

data class SitePolicyKey(
    val profileId: String,
    val host: String,
)

enum class CookieMode {
    DEFAULT,
    ALLOW,
    BLOCK,
    SESSION_ONLY,
}
