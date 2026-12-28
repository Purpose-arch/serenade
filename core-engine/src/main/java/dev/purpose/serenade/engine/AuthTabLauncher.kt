package dev.purpose.serenade.engine

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Launches Google OAuth flows inside a system Auth Tab / Custom Tab (`androidx.browser:1.10.0`).
 */
object AuthTabLauncher {
    private const val TAG = "serenade.auth"

    fun isGoogleOAuthUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("https://accounts.google.com/o/oauth2") ||
            lower.startsWith("https://accounts.google.com/signin/oauth")
    }

    fun launch(context: Context, url: String) {
        runCatching {
            val intent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            intent.launchUrl(context, Uri.parse(url))
        }.onFailure { err ->
            Log.w(TAG, "Auth Tab launch failed: ${err.message}")
        }
    }
}
