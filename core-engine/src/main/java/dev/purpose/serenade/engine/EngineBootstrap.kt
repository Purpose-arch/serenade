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
        // Pre-warm core JS assets on the caller thread/background so first page load hits RAM cache.
        loadJsAsset(appContext, "dominant_color.js")
        loadJsAsset(appContext, "spa_observer.js")
        loadJsAsset(appContext, "blob_download_hook.js")
        loadJsAsset(appContext, "pip_hook.js")
        loadJsAsset(appContext, "element_picker.js")
        loadJsAsset(appContext, "fullscreen_popup_guard.js")
        loadJsAsset(appContext, "webrtc_protection.js")
        loadJsAsset(appContext, "unpicker.js")
        loadJsAsset(appContext, "find_scan.js")
        loadJsAsset(appContext, "grabber_scan.js")
        loadJsAsset(appContext, "disable_autoplay.js")
        loadJsAsset(appContext, "background_playback.js")
        loadJsAsset(appContext, "devtools_network.js")
        loadJsAsset(appContext, "pdf_print_style.js")
        loadJsAsset(appContext, "pdf_print_cleanup.js")
        loadJsAsset(appContext, "text_node_monitor.js")
        loadJsAsset(appContext, "global_privacy_control.js")
        loadJsAsset(appContext, "do_not_track.js")
        loadJsAsset(appContext, "quiver_guard_cosmetic.js")
        loadJsAsset(appContext, "fix_dsd_pending.js")
        loadJsAsset(appContext, "dns_prefetch.js")
        loadJsAsset(appContext, "webapp_manifest_probe.js")
        loadJsAsset(appContext, "web_clipboard_bridge.js")
        loadJsAsset(appContext, "web_notification_bridge.js")
        loadJsAsset(appContext, "audio_only_mode.js")
        loadJsAsset(appContext, "color_filter.js")
        loadJsAsset(appContext, "force_zoom.js")
        loadJsAsset(appContext, "data_saver_media.js")
        loadJsAsset(appContext, "autoconsent_heuristic.js")
        loadJsAsset(appContext, "devtools_console.js")
        loadJsAsset(appContext, "devtools_dom.js")
        loadJsAsset(appContext, "devtools_storage.js")
        loadJsAsset(appContext, "image_alt_text.js")
        loadJsAsset(appContext, "zoom_text_wrap_reflow.js")
        loadJsAsset(appContext, "video_takeover.js")
        loadJsAsset(appContext, "stealth_closure.js")
        loadJsAsset(appContext, "iframe_cosmetic_bridge.js")
        loadJsAsset(appContext, "websocket_shield.js")
        loadJsAsset(appContext, "picker_specificity.js")
        loadJsAsset(appContext, "picker_swipe.js")
        loadJsAsset(appContext, "picker_iframe.js")
        loadJsAsset(appContext, "readability_heuristics.js")
        loadJsAsset(appContext, "smart_reader_candidates.js")
        loadJsAsset(appContext, "fingerprint_shield.js")
        loadJsAsset(appContext, "picker_procedural_preview.js")
        loadJsAsset(appContext, "gm_polyfill.js")
        loadJsAsset(appContext, "page_text_extractor.js")
        loadJsAsset(appContext, "privacy_shield.js")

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
