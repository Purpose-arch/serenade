package dev.purpose.serenade.data.policy

import java.util.Locale

/**
 * Descriptor for an isolated browser container/profile backed by `androidx.webkit`
 * `MULTI_PROFILE`. Each profile gets its own cookies, WebStorage, and session state.
 */
data class BrowserProfile(
    val id: String,
    val name: String,
    val colorHex: String,
    val isPrivate: Boolean = false,
) {
    val webViewProfileName: String
        get() = when {
            id == DEFAULT_PROFILE_ID -> "Default"
            isPrivate -> PRIVATE_PROFILE_NAME
            else -> "serenade_profile_${id.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '_' }}"
        }

    companion object {
        const val DEFAULT_PROFILE_ID = "default"
        const val PRIVATE_PROFILE_ID = "private"
        const val PRIVATE_PROFILE_NAME = "serenade_private_tab"

        val DEFAULT = BrowserProfile(
            id = DEFAULT_PROFILE_ID,
            name = "default",
            colorHex = "#0A84FF",
            isPrivate = false,
        )
        val PRIVATE = BrowserProfile(
            id = PRIVATE_PROFILE_ID,
            name = "private",
            colorHex = "#8E8E93",
            isPrivate = true,
        )
        val PRESETS = listOf(
            DEFAULT,
            BrowserProfile(id = "work", name = "work", colorHex = "#30D158"),
            BrowserProfile(id = "personal", name = "personal", colorHex = "#FF9F0A"),
            BrowserProfile(id = "shopping", name = "shopping", colorHex = "#BF5AF2"),
            PRIVATE,
        )
    }
}
