package dev.purpose.serenade.engine

import android.net.Uri
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class SerenadeWebChromeClient(
    private val onProgressChangedCallback: (progress: Int) -> Unit,
    private val onTitleChangedCallback: (title: String) -> Unit,
    private val onShowCustomViewCallback: (view: View, callback: CustomViewCallback) -> Unit,
    private val onHideCustomViewCallback: () -> Unit,
    private val onShowFileChooserCallback: (
        filePathCallback: ValueCallback<Array<Uri>>,
        params: FileChooserParams,
    ) -> Boolean,
    private val onPermissionPrompt: (PendingPermissionPrompt) -> Unit,
    private val onJsDialog: (PendingJsDialog) -> Unit,
    private val onOpenNewTabUrl: (url: String) -> Unit,
) : WebChromeClient() {

    private fun extractOrigin(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return runCatching { Uri.parse(url).host?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: url.substringAfter("://", "").substringBefore('/')
    }

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        onProgressChangedCallback(newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        onTitleChangedCallback(title?.trim().orEmpty())
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
        val level = consoleMessage.messageLevel()
        if (level == ConsoleMessage.MessageLevel.ERROR || level == ConsoleMessage.MessageLevel.WARNING) {
            val tag = "serenade.js"
            val msg = "[${level.name}] ${consoleMessage.sourceId()}:${consoleMessage.lineNumber()} ${consoleMessage.message()}"
            if (level == ConsoleMessage.MessageLevel.ERROR) Log.e(tag, msg) else Log.w(tag, msg)
        }
        return false
    }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        onShowCustomViewCallback(view, callback)
    }

    override fun onHideCustomView() {
        onHideCustomViewCallback()
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean = onShowFileChooserCallback(filePathCallback, fileChooserParams)

    override fun onPermissionRequest(request: PermissionRequest) {
        val resources = request.resources ?: run {
            runCatching { request.deny() }
            return
        }
        val origin = request.origin?.host?.takeIf { it.isNotBlank() }
            ?: request.origin?.toString().orEmpty()
        val labels = resources.map {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "camera"
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "microphone"
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "protected media"
                else -> it.substringAfterLast('.')
            }
        }.distinct().joinToString(", ")

        onPermissionPrompt(
            PendingPermissionPrompt(
                origin = origin,
                message = "$origin requests access: $labels",
                onAllow = { runCatching { request.grant(resources) } },
                onDeny = { runCatching { request.deny() } },
            ),
        )
    }

    override fun onGeolocationPermissionsShowPrompt(
        origin: String,
        callback: GeolocationPermissions.Callback,
    ) {
        onPermissionPrompt(
            PendingPermissionPrompt(
                origin = origin,
                message = "$origin requests location",
                onAllow = { runCatching { callback.invoke(origin, true, false) } },
                onDeny = { runCatching { callback.invoke(origin, false, false) } },
            ),
        )
    }

    override fun onJsAlert(
        view: WebView,
        url: String,
        message: String,
        result: JsResult,
    ): Boolean {
        onJsDialog(
            PendingJsDialog.Alert(
                origin = extractOrigin(url),
                message = message,
                onDismiss = { runCatching { result.confirm() } },
            ),
        )
        return true
    }

    override fun onJsConfirm(
        view: WebView,
        url: String,
        message: String,
        result: JsResult,
    ): Boolean {
        onJsDialog(
            PendingJsDialog.Confirm(
                origin = extractOrigin(url),
                message = message,
                onResult = { ok -> runCatching { if (ok) result.confirm() else result.cancel() } },
            ),
        )
        return true
    }

    override fun onJsPrompt(
        view: WebView,
        url: String,
        message: String,
        defaultValue: String,
        result: JsPromptResult,
    ): Boolean {
        onJsDialog(
            PendingJsDialog.Prompt(
                origin = extractOrigin(url),
                message = message,
                defaultValue = defaultValue,
                onResult = { value ->
                    runCatching {
                        if (value != null) result.confirm(value) else result.cancel()
                    }
                },
            ),
        )
        return true
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message,
    ): Boolean {
        // Block unsolicited popup spam from background scripts.
        if (!isUserGesture) return false

        val hitResult = view.hitTestResult
        val isLinkHit = hitResult.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
            hitResult.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
        val hit = if (isLinkHit) hitResult.extra else null
        if (!hit.isNullOrBlank() && (hit.startsWith("https://", ignoreCase = true) || hit.startsWith("http://", ignoreCase = true))) {
            onOpenNewTabUrl(hit)
            return false
        }

        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        val temp = WebView(view.context.applicationContext)
        temp.settings.apply {
            javaScriptEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            domStorageEnabled = false
            setSupportMultipleWindows(false)
        }
        var handled = false
        val cleanupTemp: () -> Unit = {
            runCatching {
                temp.stopLoading()
                (temp.parent as? android.view.ViewGroup)?.removeView(temp)
                temp.webViewClient = WebViewClient()
                temp.destroy()
            }
        }
        val destroyLater = Runnable {
            if (!handled) {
                handled = true
                cleanupTemp()
            }
        }
        temp.postDelayed(destroyLater, 6_000L)
        temp.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: WebResourceRequest): Boolean {
                val targetUrl = req.url?.toString().orEmpty()
                if (!handled && (targetUrl.startsWith("https://", ignoreCase = true) || targetUrl.startsWith("http://", ignoreCase = true))) {
                    handled = true
                    temp.removeCallbacks(destroyLater)
                    onOpenNewTabUrl(targetUrl)
                    temp.post(cleanupTemp)
                }
                return true
            }

            override fun onPageStarted(v: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (!handled && (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))) {
                    handled = true
                    temp.removeCallbacks(destroyLater)
                    onOpenNewTabUrl(url)
                    temp.post(cleanupTemp)
                }
            }
        }
        transport.webView = temp
        resultMsg.sendToTarget()
        return true
    }
}
