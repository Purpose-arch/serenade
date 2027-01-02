package dev.purpose.serenade.engine

import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * LRU-4 live WebView pool with strict leak-free `MutableContextWrapper` context swapping.
 * - Never holds an Activity reference inside pooled/hibernated WebViews.
 * - Never calls process-wide `pauseTimers()` (would freeze active Media3 / PiP tabs!).
 * - Supports 1 simple private tab via `androidx.webkit` `MULTI_PROFILE` with full wipe on close.
 */
class WebViewPool(
    context: Context,
    private val maxLiveCount: Int = MAX_LIVE_WEBVIEWS,
) {
    private val appContext = context.applicationContext
    private val pool = LinkedHashMap<String, Entry>(maxLiveCount + 1, 0.75f, true)

    private data class Entry(
        val wrapper: MutableContextWrapper,
        val webView: WebView,
        val isPrivate: Boolean,
    )

    fun getExisting(tabId: String): WebView? = pool[tabId]?.webView

    fun getOrCreate(
        tabId: String,
        isPrivate: Boolean,
        initialContext: Context = appContext,
        configure: (WebView) -> Unit,
    ): WebView {
        pool[tabId]?.let { return it.webView }

        // Start with Activity context (like Fulguris/Lightning) so WebView initializes with real
        // window/display metrics; detachFromActivity swaps baseContext back to appContext to avoid leaks.
        val wrapper = MutableContextWrapper(initialContext)
        val webView = WebView(wrapper)
        if (isPrivate && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching {
                WebViewCompat.setProfile(webView, PRIVATE_PROFILE_NAME)
            }.onFailure { err ->
                Log.w(TAG, "MULTI_PROFILE setProfile warning: ${err.message}")
            }
        }
        configure(webView)
        pool[tabId] = Entry(wrapper, webView, isPrivate)
        return webView
    }

    fun attachToActivity(tabId: String, activity: Activity) {
        val entry = pool[tabId] ?: return
        if (entry.wrapper.baseContext !== activity) {
            entry.wrapper.baseContext = activity
        }
        runCatching { entry.webView.onResume() }
    }

    fun detachFromActivity(tabId: String, keepAliveForMedia: Boolean) {
        val entry = pool[tabId] ?: return
        if (entry.wrapper.baseContext !== appContext) {
            entry.wrapper.baseContext = appContext
        }
        if (!keepAliveForMedia) {
            runCatching { entry.webView.onPause() }
        }
    }

    /**
     * Hibernates least-recently-used tabs beyond [maxLiveCount], returning saved state Bundles.
     */
    fun trimToLru(activeTabId: String, protectTabIds: Set<String>): Map<String, Bundle> {
        val saved = mutableMapOf<String, Bundle>()
        val iterator = pool.entries.iterator()
        while (pool.size > maxLiveCount && iterator.hasNext()) {
            val (id, entry) = iterator.next()
            if (id == activeTabId || id in protectTabIds) continue
            val bundle = Bundle()
            var stateSaved = false
            runCatching {
                stateSaved = entry.webView.saveState(bundle) != null
            }.onFailure { err ->
                Log.w(TAG, "Error saving state for tab $id: ${err.message}")
            }
            destroyWebViewSafely(entry)
            if (stateSaved && !bundle.isEmpty) {
                saved[id] = bundle
            }
            iterator.remove()
        }
        return saved
    }

    fun trimUnderMemoryPressure(activeTabId: String, protectTabIds: Set<String>): Map<String, Bundle> {
        val saved = mutableMapOf<String, Bundle>()
        val iterator = pool.entries.iterator()
        while (pool.size > 1 && iterator.hasNext()) {
            val (id, entry) = iterator.next()
            if (id == activeTabId || id in protectTabIds) continue
            val bundle = Bundle()
            var stateSaved = false
            runCatching {
                stateSaved = entry.webView.saveState(bundle) != null
            }.onFailure { err ->
                Log.w(TAG, "Error saving state during trim for tab $id: ${err.message}")
            }
            destroyWebViewSafely(entry)
            if (stateSaved && !bundle.isEmpty) {
                saved[id] = bundle
            }
            iterator.remove()
        }
        return saved
    }

    fun destroyTab(tabId: String, isPrivate: Boolean) {
        val entry = pool.remove(tabId)
        if (entry != null) {
            destroyWebViewSafely(entry)
        }
        if (isPrivate && pool.values.none { it.isPrivate }) {
            wipePrivateProfile()
        }
    }

    private fun destroyWebViewSafely(entry: Entry) {
        runCatching {
            (entry.webView.parent as? ViewGroup)?.removeView(entry.webView)
            entry.wrapper.baseContext = appContext
            entry.webView.stopLoading()
            entry.webView.onPause()
            (entry.webView.webViewClient as? SerenadeWebViewClient)?.onDestroy(entry.webView)
            if (entry.isPrivate) {
                entry.webView.clearHistory()
                entry.webView.clearCache(true)
                entry.webView.clearFormData()
            }
            entry.webView.setDownloadListener(null)
            entry.webView.removeJavascriptInterface("SerenadeBlobBridge")
            entry.webView.removeJavascriptInterface("SerenadePageBridge")
            entry.webView.removeJavascriptInterface("SerenadeShieldBridge")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                runCatching {
                    WebViewCompat.removeWebMessageListener(entry.webView, ContentBridge.BRIDGE_NAME)
                }
            }
            entry.webView.webChromeClient = WebChromeClient()
            entry.webView.webViewClient = WebViewClient()
            entry.webView.destroy()
        }.onFailure { err ->
            Log.w(TAG, "Error destroying WebView: ${err.message}")
        }
    }

    fun wipePrivateProfile() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        runCatching {
            val store = ProfileStore.getInstance()
            val profile = store.getProfile(PRIVATE_PROFILE_NAME) ?: return
            profile.webStorage.deleteAllData()
            profile.cookieManager.removeAllCookies {
                runCatching {
                    profile.cookieManager.flush()
                    if (pool.values.none { it.isPrivate }) {
                        store.deleteProfile(PRIVATE_PROFILE_NAME)
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed deleting private profile after wipe: ${err.message}")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed wiping private profile: ${err.message}")
        }
    }

    fun liveCount(): Int = pool.size

    fun setAudioMuted(tabId: String, muted: Boolean) {
        val webView = pool[tabId]?.webView ?: return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) {
            runCatching {
                WebViewCompat.setAudioMuted(webView, muted)
            }
        }
    }

    companion object {
        private const val TAG = "serenade.pool"
        const val MAX_LIVE_WEBVIEWS = 4
        const val PRIVATE_PROFILE_NAME = "serenade_private_tab"
    }
}
