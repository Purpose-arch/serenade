package dev.purpose.serenade.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.serenadeDataStore: DataStore<Preferences> by preferencesDataStore(name = "serenade_prefs")

enum class AddressBarPosition { TOP, BOTTOM }

data class BrowserSettings(
    val themePreset: String = "GRAPHITE",
    val animationPreset: String = "FULL",
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val autoHideBarOnScroll: Boolean = true,
    val suggestionsEnabled: Boolean = false,
    val httpsOnlyEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val adblockEnabled: Boolean = true,
    val prefetchEnabled: Boolean = false,
    val quicEnabled: Boolean = true,
    val bfCacheEnabled: Boolean = true,
    val appLanguage: String = "en",
    val lastUpdateCheckAt: Long = 0L,
    val lastFilterUpdateAt: Long = 0L,
    val includeBetaUpdates: Boolean = true,
) {
    val isDarkTheme: Boolean get() = themePreset != "GLASS"
}

class BrowserPreferences(private val context: Context) {
    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ANIMATION_PRESET = stringPreferencesKey("animation_preset")
        val BAR_POSITION = stringPreferencesKey("address_bar_position")
        val AUTO_HIDE_BAR = booleanPreferencesKey("auto_hide_bar")
        val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
        val HTTPS_ONLY = booleanPreferencesKey("https_only_enabled")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val ADBLOCK_ENABLED = booleanPreferencesKey("adblock_enabled")
        val PREFETCH_ENABLED = booleanPreferencesKey("prefetch_enabled")
        val QUIC_ENABLED = booleanPreferencesKey("quic_enabled")
        val BFCACHE_ENABLED = booleanPreferencesKey("bfcache_enabled")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_at")
        val LAST_FILTER_UPDATE = longPreferencesKey("last_filter_update_at")
        val INCLUDE_BETA_UPDATES = booleanPreferencesKey("include_beta_updates")
    }

    private fun normalizeThemePreset(rawPreset: String?, rawMode: String?): String = when {
        rawPreset == "GLASS" -> "GLASS"
        rawPreset == "GRAPHITE" -> "GRAPHITE"
        rawMode == "LIGHT" -> "GLASS"
        else -> "GRAPHITE"
    }

    private fun readSettings(prefs: Preferences): BrowserSettings = BrowserSettings(
        themePreset = normalizeThemePreset(prefs[Keys.THEME_PRESET], prefs[Keys.THEME_MODE]),
        animationPreset = prefs[Keys.ANIMATION_PRESET] ?: "FULL",
        addressBarPosition = when (prefs[Keys.BAR_POSITION]) {
            "BOTTOM" -> AddressBarPosition.BOTTOM
            else -> AddressBarPosition.TOP
        },
        autoHideBarOnScroll = prefs[Keys.AUTO_HIDE_BAR] ?: true,
        suggestionsEnabled = prefs[Keys.SUGGESTIONS_ENABLED] ?: false,
        httpsOnlyEnabled = prefs[Keys.HTTPS_ONLY] ?: true,
        blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: false,
        adblockEnabled = prefs[Keys.ADBLOCK_ENABLED] ?: true,
        prefetchEnabled = prefs[Keys.PREFETCH_ENABLED] ?: false,
        quicEnabled = prefs[Keys.QUIC_ENABLED] ?: true,
        bfCacheEnabled = prefs[Keys.BFCACHE_ENABLED] ?: true,
        appLanguage = prefs[Keys.APP_LANGUAGE] ?: "ru",
        lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
        lastFilterUpdateAt = prefs[Keys.LAST_FILTER_UPDATE] ?: 0L,
        includeBetaUpdates = prefs[Keys.INCLUDE_BETA_UPDATES] ?: true,
    )

    val settings: Flow<BrowserSettings> = context.serenadeDataStore.data.map(::readSettings)

    suspend fun update(transform: (BrowserSettings) -> BrowserSettings) {
        context.serenadeDataStore.edit { prefs ->
            val current = readSettings(prefs)
            val next = transform(current)
            val normalizedPreset = if (next.themePreset == "GLASS") "GLASS" else "GRAPHITE"
            prefs[Keys.THEME_PRESET] = normalizedPreset
            prefs[Keys.THEME_MODE] = if (normalizedPreset == "GLASS") "LIGHT" else "DARK"
            prefs[Keys.ANIMATION_PRESET] = next.animationPreset
            prefs[Keys.BAR_POSITION] = next.addressBarPosition.name
            prefs[Keys.AUTO_HIDE_BAR] = next.autoHideBarOnScroll
            prefs[Keys.SUGGESTIONS_ENABLED] = next.suggestionsEnabled
            prefs[Keys.HTTPS_ONLY] = next.httpsOnlyEnabled
            prefs[Keys.BLOCK_3P_COOKIES] = next.blockThirdPartyCookies
            prefs[Keys.ADBLOCK_ENABLED] = next.adblockEnabled
            prefs[Keys.PREFETCH_ENABLED] = next.prefetchEnabled
            prefs[Keys.QUIC_ENABLED] = next.quicEnabled
            prefs[Keys.BFCACHE_ENABLED] = next.bfCacheEnabled
            prefs[Keys.APP_LANGUAGE] = next.appLanguage
            prefs[Keys.LAST_UPDATE_CHECK] = next.lastUpdateCheckAt
            prefs[Keys.LAST_FILTER_UPDATE] = next.lastFilterUpdateAt
            prefs[Keys.INCLUDE_BETA_UPDATES] = next.includeBetaUpdates
        }
    }
}
