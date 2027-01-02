package dev.purpose.serenade.ui.controllers

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import dev.purpose.serenade.R
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.media.download.ImageActionHelper
import dev.purpose.serenade.ui.BrowserFeatureActions
import dev.purpose.serenade.ui.components.ExtractedTextBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Isolated controller for page tools: element picker/zapper/unpicker,
 * text extraction, clipboard, and image actions.
 */
class PageToolsController(
    private val app: Application,
    private val repository: BrowserRepository,
    private val scope: CoroutineScope,
    private val onToast: (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    private val onOpenDownload: (localUri: String?, mimeType: String?, fileName: String?) -> Unit,
) {
    private val _extractedBlocks = MutableStateFlow<List<ExtractedTextBlock>>(emptyList())
    val extractedBlocks: StateFlow<List<ExtractedTextBlock>> = _extractedBlocks.asStateFlow()

    private val _isExtracting = MutableStateFlow(false)
    val isExtracting: StateFlow<Boolean> = _isExtracting.asStateFlow()

    fun extractTextBlocks(webView: WebView) {
        _isExtracting.value = true
        _extractedBlocks.value = emptyList()
        BrowserFeatureActions.evaluatePageTextExtractor(app, webView) { blocks ->
            _extractedBlocks.value = blocks
            _isExtracting.value = false
        }
    }

    fun copyToClipboard(text: String, toastMessage: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("text", text))
        onToast(toastMessage, null, null)
    }

    fun saveExtractedText(titleOrDomain: String, text: String, blockCount: Int) {
        scope.launch {
            val saved = BrowserFeatureActions.saveTextBlocksAndRecord(app, repository, titleOrDomain, text)
            if (saved != null) {
                onToast(
                    "saved ($blockCount): ${saved.fileName}",
                    app.getString(R.string.open),
                ) { onOpenDownload(saved.uri, "text/plain", saved.fileName) }
            } else {
                onToast("could not save file", null, null)
            }
        }
    }

    fun shareImage(imageUrl: String, userAgent: String?) {
        scope.launch {
            if (!ImageActionHelper.shareImage(app, imageUrl, userAgent)) {
                onToast("could not share", null, null)
            }
        }
    }

    fun copyImage(imageUrl: String, userAgent: String?) {
        scope.launch {
            val message = when (ImageActionHelper.copyImage(app, imageUrl, userAgent)) {
                ImageActionHelper.CopyImageResult.IMAGE -> "image copied"
                ImageActionHelper.CopyImageResult.URL -> "link copied"
                ImageActionHelper.CopyImageResult.FAILED -> "could not copy image"
            }
            onToast(message, null, null)
        }
    }

    fun startElementPicker(webView: WebView) {
        BrowserFeatureActions.startElementPicker(app, webView)
    }

    fun startElementZapper(webView: WebView) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val script = dev.purpose.serenade.engine.EngineBootstrap.loadJsAsset(app, "element_picker.js")
            webView.post {
                if (script.isNotBlank()) {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementZapper!=='function'){$script};if(typeof window.__serenadeStartElementZapper==='function'){window.__serenadeStartElementZapper();}",
                        null,
                    )
                } else {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementZapper==='function'){window.__serenadeStartElementZapper();}",
                        null,
                    )
                }
            }
        }
    }

    fun startElementUnpicker(webView: WebView, host: String, selectors: List<String>) {
        val arr = org.json.JSONArray(selectors).toString()
        val qHost = org.json.JSONObject.quote(host)
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val script = dev.purpose.serenade.engine.EngineBootstrap.loadJsAsset(app, "unpicker.js")
            webView.post {
                if (script.isNotBlank()) {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementUnpicker!=='function'){$script};if(typeof window.__serenadeStartElementUnpicker==='function'){window.__serenadeStartElementUnpicker($qHost,$arr);}",
                        null,
                    )
                } else {
                    webView.evaluateJavascript(
                        "if(typeof window.__serenadeStartElementUnpicker==='function'){window.__serenadeStartElementUnpicker($qHost,$arr);}",
                        null,
                    )
                }
            }
        }
    }
}
