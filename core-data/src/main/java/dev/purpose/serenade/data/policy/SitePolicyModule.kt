package dev.purpose.serenade.data.policy

/**
 * UI-free `core-site-policy` boundary facade inside `core-data`.
 * Centralizes per-site privacy, user-agent, ad-click allowlist, and data-clearing
 * policies with zero Android UI / Compose dependencies.
 */
class SitePolicyModule(
    val adClickAllowlist: AdClickAllowlistPolicy = AdClickAllowlistPolicy(),
    var autoDataClearing: AutoDataClearingPolicy = AutoDataClearingPolicy(),
    var defaultUserAgentProfile: UserAgentProfile = UserAgentProfile.DEFAULT_MOBILE,
) {
    fun shouldClearHostOnExit(host: String): Boolean =
        autoDataClearing.clearOnExit && autoDataClearing.shouldClearHost(host)

    fun resolveEffectiveUserAgent(
        desktopMode: Boolean,
        defaultMobileUa: String,
    ): String {
        val profile = if (desktopMode) UserAgentProfile.DESKTOP_LINUX else defaultUserAgentProfile
        return UserAgentPolicy.resolveUserAgent(profile, defaultMobileUa)
    }
}
