package dev.purpose.serenade.engine

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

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

    fun warmUp(context: Context) {
        val appContext = context.applicationContext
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
        )
    }

    fun loadJsAsset(context: Context, name: String): String = runCatching {
        context.assets.open("js/$name").bufferedReader().use { it.readText() }
    }.onFailure { err ->
        Log.e(TAG, "Failed reading asset js/$name: ${err.message}")
    }.getOrDefault("")
}
