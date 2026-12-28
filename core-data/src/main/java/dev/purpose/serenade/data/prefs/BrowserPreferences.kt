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
    val themePreset: String = "PURE_MONOCHROME",
    val themeMode: String = "DARK",
    val liquidGlassEnabled: Boolean = true,
    val animationPreset: String = "FULL",
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val autoHideBarOnScroll: Boolean = true,
    val suggestionsEnabled: Boolean = false,
    val httpsOnlyEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val algorithmicDarkeningDefault: Boolean = false,
    val adblockEnabled: Boolean = true,
    val prefetchEnabled: Boolean = false,
    val quicEnabled: Boolean = true,
    val bfCacheEnabled: Boolean = true,
    val appLanguage: String = "ru",
    val lastUpdateCheckAt: Long = 0L,
    val lastFilterUpdateAt: Long = 0L,
)

class BrowserPreferences(private val context: Context) {
    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass_enabled")
        val ANIMATION_PRESET = stringPreferencesKey("animation_preset")
        val BAR_POSITION = stringPreferencesKey("address_bar_position")
        val AUTO_HIDE_BAR = booleanPreferencesKey("auto_hide_bar")
        val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
        val HTTPS_ONLY = booleanPreferencesKey("https_only_enabled")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val ALGORITHMIC_DARKENING = booleanPreferencesKey("algorithmic_darkening_default")
        val ADBLOCK_ENABLED = booleanPreferencesKey("adblock_enabled")
        val PREFETCH_ENABLED = booleanPreferencesKey("prefetch_enabled")
        val QUIC_ENABLED = booleanPreferencesKey("quic_enabled")
        val BFCACHE_ENABLED = booleanPreferencesKey("bfcache_enabled")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_at")
        val LAST_FILTER_UPDATE = longPreferencesKey("last_filter_update_at")
    }

    val settings: Flow<BrowserSettings> = context.serenadeDataStore.data.map { prefs ->
        BrowserSettings(
            themePreset = prefs[Keys.THEME_PRESET] ?: "PURE_MONOCHROME",
            themeMode = prefs[Keys.THEME_MODE] ?: "DARK",
            liquidGlassEnabled = prefs[Keys.LIQUID_GLASS] ?: true,
            animationPreset = prefs[Keys.ANIMATION_PRESET] ?: "FULL",
            addressBarPosition = when (prefs[Keys.BAR_POSITION]) {
                "BOTTOM" -> AddressBarPosition.BOTTOM
                else -> AddressBarPosition.TOP
            },
            autoHideBarOnScroll = prefs[Keys.AUTO_HIDE_BAR] ?: true,
            suggestionsEnabled = prefs[Keys.SUGGESTIONS_ENABLED] ?: false,
            httpsOnlyEnabled = prefs[Keys.HTTPS_ONLY] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: false,
            algorithmicDarkeningDefault = prefs[Keys.ALGORITHMIC_DARKENING] ?: false,
            adblockEnabled = prefs[Keys.ADBLOCK_ENABLED] ?: true,
            prefetchEnabled = prefs[Keys.PREFETCH_ENABLED] ?: false,
            quicEnabled = prefs[Keys.QUIC_ENABLED] ?: true,
            bfCacheEnabled = prefs[Keys.BFCACHE_ENABLED] ?: true,
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "ru",
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            lastFilterUpdateAt = prefs[Keys.LAST_FILTER_UPDATE] ?: 0L,
        )
    }

    suspend fun update(transform: (BrowserSettings) -> BrowserSettings) {
        context.serenadeDataStore.edit { prefs ->
            val current = BrowserSettings(
                themePreset = prefs[Keys.THEME_PRESET] ?: "PURE_MONOCHROME",
                themeMode = prefs[Keys.THEME_MODE] ?: "DARK",
                liquidGlassEnabled = prefs[Keys.LIQUID_GLASS] ?: true,
                animationPreset = prefs[Keys.ANIMATION_PRESET] ?: "FULL",
                addressBarPosition = when (prefs[Keys.BAR_POSITION]) {
                    "BOTTOM" -> AddressBarPosition.BOTTOM
                    else -> AddressBarPosition.TOP
                },
                autoHideBarOnScroll = prefs[Keys.AUTO_HIDE_BAR] ?: true,
                suggestionsEnabled = prefs[Keys.SUGGESTIONS_ENABLED] ?: false,
                httpsOnlyEnabled = prefs[Keys.HTTPS_ONLY] ?: true,
                blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: false,
                algorithmicDarkeningDefault = prefs[Keys.ALGORITHMIC_DARKENING] ?: false,
                adblockEnabled = prefs[Keys.ADBLOCK_ENABLED] ?: true,
                prefetchEnabled = prefs[Keys.PREFETCH_ENABLED] ?: false,
                quicEnabled = prefs[Keys.QUIC_ENABLED] ?: true,
                bfCacheEnabled = prefs[Keys.BFCACHE_ENABLED] ?: true,
                appLanguage = prefs[Keys.APP_LANGUAGE] ?: "ru",
                lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
                lastFilterUpdateAt = prefs[Keys.LAST_FILTER_UPDATE] ?: 0L,
            )
            val next = transform(current)
            prefs[Keys.THEME_PRESET] = next.themePreset
            prefs[Keys.THEME_MODE] = next.themeMode
            prefs[Keys.LIQUID_GLASS] = next.liquidGlassEnabled
            prefs[Keys.ANIMATION_PRESET] = next.animationPreset
            prefs[Keys.BAR_POSITION] = next.addressBarPosition.name
            prefs[Keys.AUTO_HIDE_BAR] = next.autoHideBarOnScroll
            prefs[Keys.SUGGESTIONS_ENABLED] = next.suggestionsEnabled
            prefs[Keys.HTTPS_ONLY] = next.httpsOnlyEnabled
            prefs[Keys.BLOCK_3P_COOKIES] = next.blockThirdPartyCookies
            prefs[Keys.ALGORITHMIC_DARKENING] = next.algorithmicDarkeningDefault
            prefs[Keys.ADBLOCK_ENABLED] = next.adblockEnabled
            prefs[Keys.PREFETCH_ENABLED] = next.prefetchEnabled
            prefs[Keys.QUIC_ENABLED] = next.quicEnabled
            prefs[Keys.BFCACHE_ENABLED] = next.bfCacheEnabled
            prefs[Keys.APP_LANGUAGE] = next.appLanguage
            prefs[Keys.LAST_UPDATE_CHECK] = next.lastUpdateCheckAt
            prefs[Keys.LAST_FILTER_UPDATE] = next.lastFilterUpdateAt
        }
    }
}
