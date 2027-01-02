package dev.purpose.serenade.ui

import android.app.Application
import android.webkit.URLUtil
import android.webkit.WebView
import dev.purpose.serenade.adblock.FilterUpdateWorker
import dev.purpose.serenade.data.db.OpenTabEntity
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.EngineBootstrap
import dev.purpose.serenade.media.download.ImageActionHelper
import dev.purpose.serenade.media.download.TextFileSaver
import dev.purpose.serenade.media.update.GitHubUpdateChecker
import dev.purpose.serenade.ui.components.ExtractedTextBlock
import dev.purpose.serenade.ui.components.InAppUpdateState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Focused helpers for page text extraction, image context actions, and text file export,
 * keeping BrowserViewModel well under the 800-line project limit.
 */
object BrowserFeatureActions {

    fun parseExtractedBlocks(rawJsonResult: String?): List<ExtractedTextBlock> {
        if (rawJsonResult.isNullOrBlank() || rawJsonResult == "null") return emptyList()
        return runCatching {
            // evaluateJavascript returns a JSON-encoded string literal; decode outer quotes first.
            val unquoted = if (rawJsonResult.startsWith("\"") && rawJsonResult.endsWith("\"")) {
                org.json.JSONTokener(rawJsonResult).nextValue()?.toString().orEmpty()
            } else {
                rawJsonResult
            }
            if (unquoted.isBlank() || unquoted == "[]") return@runCatching emptyList()
            val arr = JSONArray(unquoted)
            val result = ArrayList<ExtractedTextBlock>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("t", "").trim()
                val kind = obj.optString("k", "text").ifBlank { "text" }
                if (text.length >= 2) {
                    result.add(ExtractedTextBlock(id = i, text = text, kind = kind))
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private val assetExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "serenade-asset-loader").apply { isDaemon = true }
    }

    fun evaluatePageTextExtractor(
        app: Application,
        webView: WebView,
        onResult: (List<ExtractedTextBlock>) -> Unit,
    ) {
        assetExecutor.execute {
            val script = EngineBootstrap.loadJsAsset(app, "page_text_extractor.js")
            if (script.isBlank()) {
                android.util.Log.w("serenade.text", "page_text_extractor.js asset is missing or empty")
                webView.post { onResult(emptyList()) }
                return@execute
            }
            webView.post {
                val expectedUrl = webView.url
                webView.evaluateJavascript(script) { raw ->
                    if (webView.url != expectedUrl) return@evaluateJavascript
                    if (raw.isNullOrBlank() || raw == "null") {
                        android.util.Log.w("serenade.text", "evaluateJavascript returned null/empty")
                    }
                    onResult(parseExtractedBlocks(raw))
                }
            }
        }
    }

    suspend fun saveTextBlocksAndRecord(
        app: Application,
        repository: BrowserRepository,
        titleOrDomain: String,
        text: String,
    ) = withContext(Dispatchers.IO) {
        val saved = TextFileSaver.saveText(app, titleOrDomain, text) ?: return@withContext null
        val id = repository.recordDownload("text://extracted", saved.fileName, "text/plain")
        repository.updateDownload(id, saved.byteCount, saved.byteCount, "completed", saved.uri)
        saved
    }

    fun handleImageDownload(
        imageUrl: String,
        webView: WebView?,
        onEnqueue: (url: String, fileName: String, mimeType: String, userAgent: String?) -> Unit,
        onSaveDataUrl: (fileName: String, mimeType: String, dataUrl: String) -> Unit,
    ) {
        val userAgent = webView?.settings?.userAgentString
        val fileName = ImageActionHelper.guessImageFileName(imageUrl)
        when {
            imageUrl.startsWith("data:", ignoreCase = true) -> {
                val mime = imageUrl.substringAfter("data:").substringBefore(";").ifBlank { "image/png" }
                onSaveDataUrl(fileName, mime, imageUrl)
            }
            imageUrl.startsWith("blob:", ignoreCase = true) -> {
                val qUrl = JSONObject.quote(imageUrl)
                val qName = JSONObject.quote(fileName)
                webView?.evaluateJavascript(
                    "if(window.__serenadeFetchBlob){window.__serenadeFetchBlob($qUrl,$qName,'image/png');}",
                    null,
                )
            }
            else -> {
                val guessed = URLUtil.guessFileName(imageUrl, null, null).ifBlank { fileName }
                val mime = when (guessed.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "gif" -> "image/gif"
                    "avif" -> "image/avif"
                    else -> "image/jpeg"
                }
                onEnqueue(imageUrl, guessed, mime, userAgent)
            }
        }
    }

    suspend fun downloadUpdateApk(
        app: Application,
        currentState: InAppUpdateState,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File? {
        val url = currentState.release.apkDownloadUrl ?: return null
        return GitHubUpdateChecker.downloadApk(
            context = app,
            downloadUrl = url,
            tagName = currentState.release.tagName,
            currentVersion = currentState.currentVersion,
            onProgress = onProgress,
        )
    }

    fun formatFilterSuccessMessage(lists: Int, rules: Int, keptBundled: Boolean): String {
        val rulesLabel = when {
            rules >= 1000 -> "${rules / 1000}k"
            rules > 0 -> "$rules"
            else -> ""
        }
        return when {
            keptBundled -> "filters up to date ($lists lists)"
            rulesLabel.isNotEmpty() -> "filters updated ($lists, $rulesLabel rules)"
            else -> "filters updated ($lists)"
        }
    }

    fun extractFilterResult(output: androidx.work.Data): Triple<Int, Int, Boolean> = Triple(
        output.getInt(FilterUpdateWorker.KEY_RESULT_LISTS, 0),
        output.getInt(FilterUpdateWorker.KEY_RESULT_RULES, 0),
        output.getBoolean(FilterUpdateWorker.KEY_KEPT_BUNDLED, false),
    )

    fun buildOpenTabEntities(tabs: List<BrowserTab>, activeTabId: String): List<OpenTabEntity> =
        tabs.filterNot { it.isPrivate }.mapIndexed { index, tab ->
            OpenTabEntity(
                id = tab.id,
                url = tab.url,
                title = tab.title,
                isDesktopMode = tab.isDesktopMode,
                isActive = tab.id == activeTabId,
                sortOrder = index,
                lastActiveAtMs = tab.lastActiveAtMs,
            )
        }

    fun restoreBrowserTabs(entities: List<OpenTabEntity>): Pair<List<BrowserTab>, String>? {
        if (entities.isEmpty()) return null
        val sorted = entities.sortedBy { it.sortOrder }
        val restored = sorted.map { e ->
            BrowserTab(
                id = e.id,
                url = e.url,
                title = e.title,
                isPrivate = false,
                isDesktopMode = e.isDesktopMode,
                lastActiveAtMs = e.lastActiveAtMs,
            )
        }
        val activeId = sorted.firstOrNull { it.isActive }?.id ?: restored.last().id
        return restored to activeId
    }

    fun applyElementRulesToWebView(webView: WebView?, rules: List<String>) {
        if (webView == null) return
        val script = dev.purpose.serenade.engine.CosmeticScriptInstaller.buildUserRulesScript(rules)
        webView.post {
            webView.evaluateJavascript(script, null)
        }
    }

    fun startElementPicker(app: Application, webView: WebView) {
        assetExecutor.execute {
            val script = EngineBootstrap.loadJsAsset(app, "element_picker.js")
            webView.post {
                if (script.isNotBlank()) {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementPicker!=='function'){$script};if(typeof window.__serenadeStartElementPicker==='function'){window.__serenadeStartElementPicker();}",
                        null,
                    )
                } else {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementPicker==='function'){window.__serenadeStartElementPicker();}",
                        null,
                    )
                }
            }
        }
    }
}
