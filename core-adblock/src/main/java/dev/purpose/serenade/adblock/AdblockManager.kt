package dev.purpose.serenade.adblock

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.util.LruCache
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
    private val cosmeticCache = LruCache<String, CosmeticResources>(64)

    @Volatile
    var enabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                if (!value) cosmeticCache.evictAll()
            }
        }

    private val localPhishingDomains: Set<String> = setOf(
        "phishing-check.invalid",
        "malware-test.invalid",
    )

    private val emptyBytes = ByteArray(0)

    fun snapshotPath(): String = snapshotFile.absolutePath

    fun invalidateCaches() {
        cosmeticCache.evictAll()
    }

    @Synchronized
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
        if (ok) {
            cosmeticCache.evictAll()
            initialized.set(true)
        }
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
        if (host.isNullOrEmpty()) return false
        val h = host.lowercase()
        return localPhishingDomains.any { h == it || h.endsWith(".$it") }
    }

    fun intercept(request: WebResourceRequest, sourceUrl: String): WebResourceResponse? {
        if (!enabled || !initialized.get() || !AdblockNativeBridge.isLibraryLoaded) return null
        val url = request.url?.toString() ?: return null
        if (!isHttpUrl(url)) return null

        // Never block non-GET requests (POST/PUT/PATCH/DELETE/OPTIONS) — returning a synthetic
        // 204 without CORS headers breaks SPA chat/API fetches and streaming APIs.
        val method = request.method
        if (!method.isNullOrEmpty() && !method.equals("GET", ignoreCase = true) && !method.equals("HEAD", ignoreCase = true)) {
            return null
        }

        val headers = request.requestHeaders ?: emptyMap()
        val type = RequestTypeMapper.resolve(
            url = url,
            isForMainFrame = request.isForMainFrame,
            headers = headers,
        )

        // Never block XHR/fetch inside Service Workers without a Referer/source URL.
        if (sourceUrl.isBlank() && (type == "xmlhttprequest" || type == "other")) return null

        val verdict = try {
            AdblockNativeBridge.nativeShouldBlock(
                url = url,
                sourceUrl = sourceUrl,
                requestType = type,
            )
        } catch (err: Throwable) {
            Log.w(TAG, "nativeShouldBlock failed: ${err.message}")
            null
        } ?: return null

        if (debugLog) {
            val kind = if (verdict.startsWith("data:")) "REDIRECT" else "BLOCK"
            Log.w(TAG, "$kind type=$type method=${method?.ifBlank { "GET" } ?: "GET"} url=$url source=$sourceUrl")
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
                    runCatching { Uri.decode(rawData) }.getOrDefault(rawData)
                        .toByteArray(Charsets.UTF_8)
                }
                WebResourceResponse(mime, "utf-8", 200, "OK", REDIRECT_HEADERS, ByteArrayInputStream(payload))
            }
            type == "script" -> {
                WebResourceResponse(
                    "application/javascript",
                    "utf-8",
                    200,
                    "OK",
                    SCRIPT_STUB_HEADERS,
                    ByteArrayInputStream(emptyBytes),
                )
            }
            else -> {
                WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    204,
                    "No Content",
                    NO_CONTENT_HEADERS,
                    ByteArrayInputStream(emptyBytes),
                )
            }
        }
    }

    fun getCosmeticResources(url: String): CosmeticResources {
        if (!enabled || !initialized.get() || !AdblockNativeBridge.isLibraryLoaded) return CosmeticResources()
        if (!isHttpUrl(url)) return CosmeticResources()
        val cacheKey = url.substringBefore('#')
        cosmeticCache.get(cacheKey)?.let { return it }

        val raw = try {
            AdblockNativeBridge.nativeCosmeticResources(cacheKey)
        } catch (err: Throwable) {
            Log.w(TAG, "nativeCosmeticResources failed: ${err.message}")
            null
        } ?: return CosmeticResources()

        val parsed = runCatching { json.decodeFromString<CosmeticResources>(raw) }
            .getOrDefault(CosmeticResources())
        cosmeticCache.put(cacheKey, parsed)
        if (debugLog && (parsed.hideSelectors.isNotEmpty() || parsed.injectedScript.isNotBlank())) {
            Log.i(
                TAG,
                "COSMETIC url=$cacheKey selectors=${parsed.hideSelectors.size} generichide=${parsed.generichide} scriptLen=${parsed.injectedScript.length}",
            )
        }
        return parsed
    }

    fun buildCosmeticCss(url: String): String {
        val resources = getCosmeticResources(url)
        if (resources.hideSelectors.isEmpty()) return ""
        return resources.hideSelectors
            .asSequence()
            .filter { it.isNotBlank() && !it.contains('{') && !it.contains('}') }
            .joinToString(separator = ",")
            .let { if (it.isEmpty()) "" else "$it{display:none!important;}" }
    }

    fun getEngineStatsJson(): String {
        if (!AdblockNativeBridge.isLibraryLoaded) {
            return """{"loaded":false,"checked":0,"blocked":0}"""
        }
        return runCatching { AdblockNativeBridge.nativeEngineStats() }
            .getOrNull()
            ?: """{"loaded":false,"checked":0,"blocked":0}"""
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    companion object {
        private const val TAG = "serenade.adblock"
        private val SCRIPT_STUB_HEADERS = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "public, max-age=3600",
        )
        private val NO_CONTENT_HEADERS = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-store",
        )
        private val REDIRECT_HEADERS = mapOf(
            "Access-Control-Allow-Origin" to "*",
        )
    }
}
