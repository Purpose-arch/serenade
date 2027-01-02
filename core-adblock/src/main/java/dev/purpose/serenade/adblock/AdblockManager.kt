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
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CosmeticResources(
    @SerialName("hide_selectors") val hideSelectors: List<String> = emptyList(),
    @SerialName("injected_script") val injectedScript: String = "",
    val generichide: Boolean = false,
)

@Serializable
private data class BundleMeta(
    val sha256: String = "",
    @SerialName("resources_sha256") val resourcesSha256: String = "",
)


/**
 * 100% silent 4-layer adblocker powered by `brave/adblock-rust`:
 * 1. `shouldInterceptRequest` (network blocking & `data:` redirects)
 * 2. `ServiceWorkerControllerCompat` (Service Worker requests)
 * 3. Cosmetic CSS injection (pre-warmed + per-origin `DOCUMENT_START_SCRIPT` when available)
 * 4. uBO scriptlets & redirects via `resources.json` (`resource-assembler`)
 *
 * Pre-compiled `assets/adblock/engine.dat` and `assets/adblock/resources.json` are seeded
 * atomically on first launch (and upgraded whenever a newer APK ships a fresh snapshot).
 */
class AdblockManager(context: Context) {
    private val appContext = context.applicationContext
    private val snapshotDir = File(appContext.filesDir, "adblock")
    private val snapshotFile = File(snapshotDir, "engine.dat")
    private val resourcesFile = File(snapshotDir, "resources.json")
    private val bundledHashFile = File(snapshotDir, "bundled_sha256.txt")
    private val initialized = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true }
    private val debugLog = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private val cosmeticCache = LruCache<String, CosmeticResources>(96)
    val eventLog = BlockedEventLog()

    @Volatile
    var enabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                if (!value) cosmeticCache.evictAll()
            }
        }

    val phishingCache = PhishingDomainCache()

    private val emptyBytes = ByteArray(0)

    private val lastObservedRevision = AtomicLong(snapshotRevision.get())

    fun snapshotPath(): String = snapshotFile.absolutePath

    fun readResourcesJson(): String? = readResourcesJsonFromDisk(resourcesFile)

    fun invalidateCaches() {
        cosmeticCache.evictAll()
    }

    private fun syncSnapshotIfUpdated() {
        val rev = snapshotRevision.get()
        val observed = lastObservedRevision.get()
        if (rev != observed && lastObservedRevision.compareAndSet(observed, rev)) {
            cosmeticCache.evictAll()
            if (AdblockNativeBridge.isLibraryLoaded && snapshotFile.exists() && snapshotFile.length() > 0L) {
                initialized.set(false)
                initialize()
            } else {
                initialized.set(false)
            }
        } else if (!initialized.get() && AdblockNativeBridge.isLibraryLoaded && snapshotFile.exists() && snapshotFile.length() > 0L) {
            initialize()
        }
    }

    private fun seedAssetAtomically(assetPath: String, target: File, tmpName: String): Boolean {
        val tmpFile = File(snapshotDir, tmpName)
        return runCatching {
            appContext.assets.open(assetPath).use { input ->
                tmpFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                    output.fd.sync()
                }
            }
            if (tmpFile.length() == 0L) error("bundled $assetPath is empty")
            if (!tmpFile.renameTo(target)) {
                val moved = runCatching {
                    java.nio.file.Files.move(
                        tmpFile.toPath(),
                        target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    )
                }.isSuccess
                if (!moved) {
                    java.nio.file.Files.move(
                        tmpFile.toPath(),
                        target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    )
                }
            }
            true
        }.onFailure { err ->
            Log.e(TAG, "Failed seeding bundled $assetPath: ${err.message}")
            runCatching { tmpFile.delete() }
        }.getOrDefault(false)
    }

    private fun seedBundledSnapshotIfNeeded(force: Boolean = false): Boolean {
        val meta = runCatching {
            appContext.assets.open(BUNDLED_META_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.mapCatching { json.decodeFromString<BundleMeta>(it) }
            .getOrDefault(BundleMeta())

        val combinedMarker = if (meta.sha256.isNotEmpty() || meta.resourcesSha256.isNotEmpty()) {
            "${meta.sha256}:${meta.resourcesSha256}"
        } else {
            ""
        }

        val savedMarker = if (bundledHashFile.isFile) {
            runCatching { bundledHashFile.readText(Charsets.UTF_8).trim() }.getOrDefault("")
        } else {
            ""
        }

        val engineMissing = !snapshotFile.exists() || snapshotFile.length() == 0L
        val resourcesMissing = !resourcesFile.exists() || resourcesFile.length() == 0L
        val hashChanged = combinedMarker.isNotEmpty() && combinedMarker != savedMarker

        if (!force && !engineMissing && !resourcesMissing && !hashChanged) return false

        snapshotDir.mkdirs()
        var seededAny = false
        if (force || engineMissing || hashChanged) {
            seededAny = seedAssetAtomically(BUNDLED_ENGINE_ASSET, snapshotFile, "engine.dat.seed.tmp") || seededAny
        }
        if (force || resourcesMissing || hashChanged) {
            // resources.json may be optional in older dev builds; warn cleanly without blocking engine init.
            runCatching {
                appContext.assets.open(BUNDLED_RESOURCES_ASSET).close()
                seedAssetAtomically(BUNDLED_RESOURCES_ASSET, resourcesFile, "resources.json.seed.tmp")
            }.onSuccess { copied ->
                if (copied) seededAny = true
            }.onFailure {
                if (debugLog) Log.w(TAG, "Bundled $BUNDLED_RESOURCES_ASSET not present")
            }
        }
        if (seededAny && combinedMarker.isNotEmpty()) {
            runCatching { bundledHashFile.writeText(combinedMarker, Charsets.UTF_8) }
        }
        return seededAny
    }

    @Synchronized
    fun initialize(): Boolean {
        if (initialized.get()) return true
        if (!AdblockNativeBridge.isLibraryLoaded) return false

        // Ensure bundled snapshot & resources.json are seeded on fresh install or upgraded on new APK version.
        seedBundledSnapshotIfNeeded(force = false)

        var ok = tryInitSnapshot()
        if (!ok) {
            // Existing on-disk snapshot may be corrupt or from an older engine format — fall back to bundled asset.
            if (seedBundledSnapshotIfNeeded(force = true)) {
                ok = tryInitSnapshot()
            }
        }
        if (ok) {
            cosmeticCache.evictAll()
            lastObservedRevision.set(snapshotRevision.get())
            initialized.set(true)
        }
        return ok
    }

    private fun tryInitSnapshot(): Boolean {
        if (!snapshotFile.exists() || snapshotFile.length() == 0L) {
            Log.w(TAG, "Snapshot missing or empty: ${snapshotFile.absolutePath}")
            return false
        }
        val resourcesJson = readResourcesJson()
        val ok = runCatching {
            AdblockNativeBridge.nativeInitFromSnapshot(snapshotFile.absolutePath, resourcesJson)
        }.onFailure { err ->
            Log.e(TAG, "Failed to init snapshot: ${err.message}")
        }.getOrDefault(false)
        Log.i(
            TAG,
            "Init snapshot ok=$ok engineBytes=${snapshotFile.length()} resourcesBytes=${resourcesJson?.length ?: 0}",
        )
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

    fun isPhishingDomain(host: String?): Boolean = phishingCache.isBlocked(host)

    /**
     * Evaluates a WebSocket URL (`ws://` or `wss://`) against the Rust engine using
     * the `"websocket"` request type so `$websocket` rules work even though Android
     * WebView's `shouldInterceptRequest` never receives WebSocket handshakes.
     */
    fun shouldBlockWebSocket(wsUrl: String, sourceUrl: String): Boolean {
        if (!enabled || !AdblockNativeBridge.isLibraryLoaded) return false
        syncSnapshotIfUpdated()
        if (!initialized.get()) return false
        if (!wsUrl.startsWith("ws://", ignoreCase = true) && !wsUrl.startsWith("wss://", ignoreCase = true)) {
            return false
        }
        val verdict = try {
            AdblockNativeBridge.nativeShouldBlock(
                url = wsUrl,
                sourceUrl = sourceUrl,
                requestType = "websocket",
            )
        } catch (err: Throwable) {
            Log.w(TAG, "shouldBlockWebSocket failed: ${err.message}")
            null
        } ?: return false
        val blocked = verdict == "__BLOCK__"
        if (debugLog && blocked) {
            Log.w(TAG, "BLOCK type=websocket url=$wsUrl source=$sourceUrl")
        }
        return blocked
    }

    fun intercept(request: WebResourceRequest, sourceUrl: String, tabId: String = ""): WebResourceResponse? {
        if (!enabled || !AdblockNativeBridge.isLibraryLoaded) return null
        syncSnapshotIfUpdated()
        if (!initialized.get()) return null
        val url = request.url?.toString() ?: return null
        if (!isHttpUrl(url)) return null

        // Check GET/HEAD and subresource POST (e.g. sendBeacon trackers); skip main-frame forms & other methods.
        val rawMethod = request.method?.trim()?.uppercase(Locale.ROOT).orEmpty().ifEmpty { "GET" }
        val method = rawMethod
        val isAllowedMethod = rawMethod == "GET" || rawMethod == "HEAD" || (rawMethod == "POST" && !request.isForMainFrame)
        if (!isAllowedMethod) {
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
            AdblockNativeBridge.nativeShouldBlockWithMethod(
                url = url,
                sourceUrl = sourceUrl,
                requestType = type,
                method = rawMethod,
            )
        } catch (_: UnsatisfiedLinkError) {
            try {
                AdblockNativeBridge.nativeShouldBlock(
                    url = url,
                    sourceUrl = sourceUrl,
                    requestType = type,
                )
            } catch (err: Throwable) {
                Log.w(TAG, "nativeShouldBlock failed: ${err.message}")
                null
            }
        } catch (err: Throwable) {
            Log.w(TAG, "nativeShouldBlockWithMethod failed: ${err.message}")
            null
        } ?: return null

        val isRedirect = verdict.startsWith("data:")
        if (tabId.isNotEmpty()) {
            request.url?.host?.let { host -> eventLog.record(tabId, host, type, isRedirect) }
        }
        if (debugLog) {
            val kind = if (isRedirect) "REDIRECT" else "BLOCK"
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
            else -> BlockedResponse.forResourceType(type)
        }
    }

    fun getCosmeticResources(url: String): CosmeticResources {
        if (!enabled || !AdblockNativeBridge.isLibraryLoaded) return CosmeticResources()
        syncSnapshotIfUpdated()
        if (!initialized.get()) return CosmeticResources()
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
        private const val BUNDLED_ENGINE_ASSET = "adblock/engine.dat"
        internal const val BUNDLED_RESOURCES_ASSET = "adblock/resources.json"
        private const val BUNDLED_META_ASSET = "adblock/bundle_meta.json"
        private const val MAX_RESOURCES_BYTES = 16L * 1024L * 1024L
        private val snapshotRevision = AtomicLong(0L)

        fun notifySnapshotUpdated() {
            snapshotRevision.incrementAndGet()
        }

        internal fun readResourcesJsonFromDisk(file: File): String? {
            if (!file.isFile || file.length() == 0L || file.length() > MAX_RESOURCES_BYTES) {
                return null
            }
            return runCatching { file.readText(Charsets.UTF_8) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }

        private val REDIRECT_HEADERS = mapOf(
            "Access-Control-Allow-Origin" to "*",
        )
    }
}
