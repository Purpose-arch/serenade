package dev.purpose.serenade.adblock

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Base64
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CosmeticResources(
    @SerialName("hide_selectors") val hideSelectors: List<String> = emptyList(),
    @SerialName("injected_script") val injectedScript: String = "",
    val generichide: Boolean = false,
)

/**
 * 100% silent 4-layer adblocker powered by `brave/adblock-rust`:
 * 1. `shouldInterceptRequest` (network blocking & redirects)
 * 2. `ServiceWorkerControllerCompat` (Service Worker requests)
 * 3. Cosmetic CSS injection in `WORLD_ISOLATED`
 * 4. uBO scriptlets & redirects via `resource-assembler` in `WORLD_ISOLATED`
 *
 * ZERO counters, shields, or badges are ever exposed on the address bar.
 */
class AdblockManager(context: Context) {
    private val appContext = context.applicationContext
    private val snapshotFile = File(appContext.filesDir, "adblock/engine.dat")
    private val initialized = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true }
    private val debugLog = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    @Volatile
    var enabled: Boolean = true

    private val localPhishingDomains: Set<String> = setOf(
        "phishing-check.invalid",
        "malware-test.invalid",
    )

    private val emptyBytes = ByteArray(0)

    fun snapshotPath(): String = snapshotFile.absolutePath

    fun initialize(): Boolean {
        if (initialized.get()) return true
        if (!AdblockNativeBridge.isLibraryLoaded) return false
        val ok = if (snapshotFile.exists() && snapshotFile.length() > 0L) {
            runCatching {
                AdblockNativeBridge.nativeInitFromSnapshot(snapshotFile.absolutePath)
            }.onFailure { err ->
                Log.e(TAG, "Failed to init snapshot: ${err.message}")
            }.getOrDefault(false)
        } else {
            false
        }
        if (ok) initialized.set(true)
        return ok
    }

    fun installServiceWorkerInterceptor() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) return
        runCatching {
            val controller = ServiceWorkerControllerCompat.getInstance()
            controller.setServiceWorkerClient(
                object : ServiceWorkerClientCompat() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                        val referer = request.requestHeaders
                            ?.entries
                            ?.firstOrNull { it.key.equals("referer", ignoreCase = true) }
                            ?.value
                            .orEmpty()
                        return intercept(request, sourceUrl = referer)
                    }
                },
            )
        }.onFailure { err ->
            Log.w(TAG, "ServiceWorker interceptor unavailable: ${err.message}")
        }
    }

    fun isPhishingDomain(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return localPhishingDomains.any { h == it || h.endsWith(".$it") }
    }

    fun intercept(request: WebResourceRequest, sourceUrl: String): WebResourceResponse? {
        if (!enabled || !AdblockNativeBridge.isLibraryLoaded) return null
        val url = request.url?.toString() ?: return null
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null

        // Never block non-GET requests (POST/PUT/PATCH/DELETE/OPTIONS) — returning a synthetic
        // 204 without CORS headers breaks SPA chat/API fetches (e.g. Janitor AI, streaming APIs).
        val method = request.method?.uppercase().orEmpty()
        if (method.isNotEmpty() && method != "GET" && method != "HEAD") return null

        val type = RequestTypeMapper.resolve(
            url = url,
            isForMainFrame = request.isForMainFrame,
            headers = request.requestHeaders ?: emptyMap(),
        )

        // Never block XHR/fetch inside Service Workers without a Referer/source URL.
        if (sourceUrl.isBlank() && (type == "xmlhttprequest" || type == "other")) return null

        val verdict = AdblockNativeBridge.nativeShouldBlock(
            url = url,
            sourceUrl = sourceUrl,
            requestType = type,
        ) ?: return null

        if (debugLog) {
            val kind = if (verdict.startsWith("data:")) "REDIRECT" else "BLOCK"
            Log.w(TAG, "$kind type=$type method=${method.ifBlank { "GET" }} url=$url source=$sourceUrl")
        }

        return when {
            verdict.startsWith("data:") -> {
                val meta = verdict.substringAfter("data:").substringBefore(",")
                val mime = meta.substringBefore(";").ifBlank { "text/plain" }
                val rawData = verdict.substringAfter(",", "")
                val payload = if (meta.contains(";base64", ignoreCase = true)) {
                    runCatching { Base64.decode(rawData, Base64.DEFAULT) }
                        .getOrDefault(emptyBytes)
                } else {
                    rawData.toByteArray()
                }
                WebResourceResponse(mime, "utf-8", 200, "OK", emptyMap(), ByteArrayInputStream(payload))
            }
            type == "script" -> {
                WebResourceResponse(
                    "application/javascript",
                    "utf-8",
                    200,
                    "OK",
                    emptyMap(),
                    ByteArrayInputStream(emptyBytes),
                )
            }
            else -> {
                WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    204,
                    "No Content",
                    emptyMap(),
                    ByteArrayInputStream(emptyBytes),
                )
            }
        }
    }

    fun getCosmeticResources(url: String): CosmeticResources {
        if (!enabled || !AdblockNativeBridge.isLibraryLoaded) return CosmeticResources()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return CosmeticResources()
        val raw = AdblockNativeBridge.nativeCosmeticResources(url) ?: return CosmeticResources()
        val parsed = runCatching { json.decodeFromString<CosmeticResources>(raw) }
            .getOrDefault(CosmeticResources())
        if (debugLog && (parsed.hideSelectors.isNotEmpty() || parsed.injectedScript.isNotBlank())) {
            Log.i(
                TAG,
                "COSMETIC url=$url selectors=${parsed.hideSelectors.size} generichide=${parsed.generichide} scriptLen=${parsed.injectedScript.length}",
            )
        }
        return parsed
    }

    fun buildCosmeticCss(url: String): String {
        val resources = getCosmeticResources(url)
        if (resources.hideSelectors.isEmpty()) return ""
        return resources.hideSelectors.joinToString(separator = ",") + "{display:none!important;}"
    }

    fun getEngineStatsJson(): String {
        if (!AdblockNativeBridge.isLibraryLoaded) {
            return """{"loaded":false,"checked":0,"blocked":0}"""
        }
        return AdblockNativeBridge.nativeEngineStats()
            ?: """{"loaded":false,"checked":0,"blocked":0}"""
    }

    companion object {
        private const val TAG = "serenade.adblock"
    }
}
