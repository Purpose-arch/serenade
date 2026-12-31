package dev.purpose.serenade.engine

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.concurrent.ConcurrentHashMap

data class EngineCapabilitySnapshot(
    val webViewVersion: String,
    val sdkInt: Int,
    val multiProfile: Boolean,
    val algorithmicDarkening: Boolean,
    val documentStartScript: Boolean,
    val webMessageListener: Boolean,
    val serviceWorkerCompat: Boolean,
    val audioMute: Boolean,
    val bfCache: Boolean,
    val startupAsync: Boolean,
)

object EngineBootstrap {
    private const val TAG = "serenade.engine"
    private val jsAssetCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedCapabilities: EngineCapabilitySnapshot? = null

    fun warmUp(context: Context) {
        val appContext = context.applicationContext
        // Pre-warm only always-on core JS assets; rarely used tools (picker, devtools, reader, pdf)
        // load lazily via loadJsAsset()'s ConcurrentHashMap cache on first use.
        loadJsAsset(appContext, "privacy_shield.js")
        loadJsAsset(appContext, "dominant_color.js")
        loadJsAsset(appContext, "spa_observer.js")
        loadJsAsset(appContext, "blob_download_hook.js")
        loadJsAsset(appContext, "pip_hook.js")
        loadJsAsset(appContext, "fullscreen_popup_guard.js")
        loadJsAsset(appContext, "background_playback.js")
        loadJsAsset(appContext, "floating_anchor.js")
        loadJsAsset(appContext, "top_bar_clearance.js")

        val startupSupported = runCatching {
            WebViewFeature.isStartupFeatureSupported(
                appContext,
                WebViewFeature.STARTUP_FEATURE_SET_DIRECTORY_BASE_PATHS,
            )
        }.getOrDefault(false)
        if (startupSupported ||
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        ) {
            runCatching {
                val pkg = WebViewCompat.getCurrentWebViewPackage(appContext)
                Log.i(TAG, "WebView package: ${pkg?.packageName} ${pkg?.versionName}")
            }.onFailure { err ->
                Log.w(TAG, "WebView warmUp warning: ${err.message}")
            }
        }
    }

    fun inspectCapabilities(context: Context): EngineCapabilitySnapshot {
        cachedCapabilities?.let { return it }
        val appContext = context.applicationContext
        val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(appContext) }.getOrNull()
        val startupAsync = runCatching {
            WebViewFeature.isStartupFeatureSupported(
                appContext,
                WebViewFeature.STARTUP_FEATURE_SET_DIRECTORY_BASE_PATHS,
            )
        }.getOrDefault(false)
        return EngineCapabilitySnapshot(
            webViewVersion = pkg?.versionName ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            multiProfile = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE),
            algorithmicDarkening = WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING),
            documentStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT),
            webMessageListener = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER),
            serviceWorkerCompat = WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE),
            audioMute = WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO),
            bfCache = WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE),
            startupAsync = startupAsync,
        ).also { cachedCapabilities = it }
    }

    fun loadJsAsset(context: Context, name: String): String {
        jsAssetCache[name]?.let { return it }
        val loaded = runCatching {
            context.applicationContext.assets.open("js/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.onFailure { err ->
            Log.e(TAG, "Failed reading asset js/$name: ${err.message}")
        }.getOrDefault("")
        if (loaded.isNotEmpty()) {
            jsAssetCache.putIfAbsent(name, loaded)
        }
        return loaded
    }
}
