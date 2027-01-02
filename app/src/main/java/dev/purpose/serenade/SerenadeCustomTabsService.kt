package dev.purpose.serenade

import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsSessionToken

import dev.purpose.serenade.engine.EngineBootstrap

/**
 * Exported CustomTabsService with bounded LRU session tracking, cleanup on disconnect,
 * and `mayLaunchUrl` engine pre-warming so links opened from messengers start instantaneously.
 */
class SerenadeCustomTabsService : CustomTabsService() {
    private val sessions = object : LinkedHashMap<CustomTabsSessionToken, Uri?>(MAX_SESSIONS + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CustomTabsSessionToken, Uri?>?): Boolean =
            size > MAX_SESSIONS
    }

    override fun warmup(flags: Long): Boolean {
        runCatching { EngineBootstrap.warmUp(applicationContext) }
        return true
    }

    override fun newSession(sessionToken: CustomTabsSessionToken): Boolean {
        synchronized(sessions) {
            sessions[sessionToken] = null
        }
        return true
    }

    override fun cleanUpSession(sessionToken: CustomTabsSessionToken): Boolean {
        synchronized(sessions) {
            sessions.remove(sessionToken)
        }
        return super.cleanUpSession(sessionToken)
    }

    override fun mayLaunchUrl(
        sessionToken: CustomTabsSessionToken,
        url: Uri?,
        extras: Bundle?,
        otherLikelyBundles: List<Bundle>?,
    ): Boolean {
        if (url != null) {
            synchronized(sessions) {
                sessions[sessionToken] = url
            }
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

    companion object {
        private const val MAX_SESSIONS = 32
    }
}
