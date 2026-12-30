package dev.purpose.serenade

import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsSessionToken
import dev.purpose.serenade.engine.EngineBootstrap
import java.util.concurrent.ConcurrentHashMap

/**
 * Exported CustomTabsService with session tracking and `mayLaunchUrl` engine pre-warming
 * so links opened from messengers start instantaneously.
 */
class SerenadeCustomTabsService : CustomTabsService() {
    private val sessions = ConcurrentHashMap<CustomTabsSessionToken, Uri?>()

    override fun warmup(flags: Long): Boolean {
        runCatching { EngineBootstrap.warmUp(applicationContext) }
        return true
    }

    override fun newSession(sessionToken: CustomTabsSessionToken): Boolean {
        sessions[sessionToken] = null
        return true
    }

    override fun mayLaunchUrl(
        sessionToken: CustomTabsSessionToken,
        url: Uri?,
        extras: Bundle?,
        otherLikelyBundles: List<Bundle>?,
    ): Boolean {
        if (url != null) {
            sessions[sessionToken] = url
            runCatching { EngineBootstrap.warmUp(applicationContext) }
        }
        return true
    }

    override fun extraCommand(commandName: String, args: Bundle?): Bundle? = null

    override fun updateVisuals(
        sessionToken: CustomTabsSessionToken,
        bundle: Bundle?,
    ): Boolean = false

    override fun requestPostMessageChannel(
        sessionToken: CustomTabsSessionToken,
        postMessageOrigin: Uri,
    ): Boolean = false

    override fun postMessage(
        sessionToken: CustomTabsSessionToken,
        message: String,
        extras: Bundle?,
    ): Int = RESULT_FAILURE_DISALLOWED

    override fun validateRelationship(
        sessionToken: CustomTabsSessionToken,
        relation: Int,
        origin: Uri,
        extras: Bundle?,
    ): Boolean = false

    override fun receiveFile(
        sessionToken: CustomTabsSessionToken,
        uri: Uri,
        purpose: Int,
        extras: Bundle?,
    ): Boolean = false
}
