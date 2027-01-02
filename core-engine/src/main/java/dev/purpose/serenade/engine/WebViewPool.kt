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
import java.util.concurrent.atomic.AtomicLong

/**
 * LRU-4 live WebView pool with strict leak-free `MutableContextWrapper` context swapping.
 * - Never holds an Activity reference inside pooled/hibernated WebViews.
 * - Never calls process-wide `pauseTimers()` (would freeze active Media3 / PiP tabs!).
 * - Supports private tabs via `androidx.webkit` `MULTI_PROFILE` with generation-guarded wipe on close.
 */
class WebViewPool(
    context: Context,
    private val maxLiveCount: Int = MAX_LIVE_WEBVIEWS,
) {
    private val appContext = context.applicationContext
    private val poolLock = Any()
    private val pool = LinkedHashMap<String, Entry>(maxLiveCount + 1, 0.75f, true)
    private val privateGeneration = AtomicLong(0L)

    private data class Entry(
        val wrapper: MutableContextWrapper,
        val webView: WebView,
        val isPrivate: Boolean,
    )

    fun getExisting(tabId: String): WebView? = synchronized(poolLock) { pool[tabId]?.webView }

    fun getOrCreate(
        tabId: String,
        isPrivate: Boolean,
        initialContext: Context = appContext,
        configure: (WebView) -> Unit,
    ): WebView {
        synchronized(poolLock) {
            pool[tabId]?.let { return it.webView }
        }

        val wrapper = MutableContextWrapper(initialContext)
        val webView = WebView(wrapper)
        if (isPrivate) {
            privateGeneration.incrementAndGet()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching {
                    WebViewCompat.setProfile(webView, PRIVATE_PROFILE_NAME)
                }.onFailure { err ->
                    Log.w(TAG, "MULTI_PROFILE setProfile warning: ${err.message}")
                }
            }
        }
        configure(webView)
        synchronized(poolLock) {
            pool[tabId] = Entry(wrapper, webView, isPrivate)
        }
        return webView
    }

    fun attachToActivity(tabId: String, activity: Activity) {
        val entry = synchronized(poolLock) { pool[tabId] } ?: return
        if (entry.wrapper.baseContext !== activity) {
            entry.wrapper.baseContext = activity
        }
        runCatching { entry.webView.onResume() }
    }

    fun detachFromActivity(tabId: String, keepAliveForMedia: Boolean) {
        val entry = synchronized(poolLock) { pool[tabId] } ?: return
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
        val toEvict = mutableListOf<Pair<String, Entry>>()
        synchronized(poolLock) {
            val iterator = pool.entries.iterator()
            while (pool.size > maxLiveCount && iterator.hasNext()) {
                val (id, entry) = iterator.next()
                if (id == activeTabId || id in protectTabIds) continue
                iterator.remove()
                toEvict.add(id to entry)
            }
        }
        return evictEntries(toEvict)
    }

    fun trimUnderMemoryPressure(activeTabId: String, protectTabIds: Set<String>): Map<String, Bundle> {
        val toEvict = mutableListOf<Pair<String, Entry>>()
        synchronized(poolLock) {
            val iterator = pool.entries.iterator()
            while (pool.size > 1 && iterator.hasNext()) {
                val (id, entry) = iterator.next()
                if (id == activeTabId || id in protectTabIds) continue
                iterator.remove()
                toEvict.add(id to entry)
            }
        }
        return evictEntries(toEvict)
    }

    private fun evictEntries(toEvict: List<Pair<String, Entry>>): Map<String, Bundle> {
        val saved = mutableMapOf<String, Bundle>()
        for ((id, entry) in toEvict) {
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
        }
        return saved
    }

    fun destroyTab(tabId: String, isPrivate: Boolean) {
        val (entry, shouldWipe) = synchronized(poolLock) {
            val removed = pool.remove(tabId)
            removed to (isPrivate && pool.values.none { it.isPrivate })
        }
        if (entry != null) {
            destroyWebViewSafely(entry)
        }
        if (shouldWipe) {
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
        val expectedGen = privateGeneration.get()
        runCatching {
            val store = ProfileStore.getInstance()
            val profile = store.getProfile(PRIVATE_PROFILE_NAME) ?: return
            val stillNoPrivate = synchronized(poolLock) { pool.values.none { it.isPrivate } }
            if (!stillNoPrivate || privateGeneration.get() != expectedGen) return
            profile.webStorage.deleteAllData()
            profile.cookieManager.removeAllCookies {
                runCatching {
                    if (privateGeneration.get() != expectedGen) return@removeAllCookies
                    profile.cookieManager.flush()
                    val canDelete = synchronized(poolLock) { pool.values.none { it.isPrivate } }
                    if (canDelete && privateGeneration.get() == expectedGen) {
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

    fun liveCount(): Int = synchronized(poolLock) { pool.size }

    fun forEachLiveWebView(action: (WebView) -> Unit) {
        val snapshot = synchronized(poolLock) { pool.values.map { it.webView } }
        for (wv in snapshot) {
            action(wv)
        }
    }

    fun setAudioMuted(tabId: String, muted: Boolean) {
        val webView = synchronized(poolLock) { pool[tabId]?.webView } ?: return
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
