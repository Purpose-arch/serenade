package dev.purpose.serenade.data.policy

/**
 * User-Agent and Client Hints policy modeled on `.ref/duckduckgo-android/user-agent/`.
 */
enum class UserAgentProfile {
    DEFAULT_MOBILE,
    DESKTOP_LINUX,
    DESKTOP_MAC,
    PRIVACY_MINIMAL,
}

object UserAgentPolicy {
    private const val DESKTOP_LINUX_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val DESKTOP_MAC_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val PRIVACY_MINIMAL_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun resolveUserAgent(profile: UserAgentProfile, systemDefaultMobileUa: String): String =
        when (profile) {
            UserAgentProfile.DEFAULT_MOBILE -> systemDefaultMobileUa
            UserAgentProfile.DESKTOP_LINUX -> DESKTOP_LINUX_UA
            UserAgentProfile.DESKTOP_MAC -> DESKTOP_MAC_UA
            UserAgentProfile.PRIVACY_MINIMAL -> PRIVACY_MINIMAL_UA
        }

    fun minimizedClientHintsHeader(profile: UserAgentProfile): Map<String, String> =
        when (profile) {
            UserAgentProfile.PRIVACY_MINIMAL -> mapOf(
                "Sec-CH-UA-Mobile" to "?1",
                "Sec-CH-UA-Platform" to "\"Android\"",
            )
            UserAgentProfile.DESKTOP_LINUX -> mapOf(
                "Sec-CH-UA-Mobile" to "?0",
                "Sec-CH-UA-Platform" to "\"Linux\"",
            )
            UserAgentProfile.DESKTOP_MAC -> mapOf(
                "Sec-CH-UA-Mobile" to "?0",
                "Sec-CH-UA-Platform" to "\"macOS\"",
            )
            UserAgentProfile.DEFAULT_MOBILE -> emptyMap()
        }
}
