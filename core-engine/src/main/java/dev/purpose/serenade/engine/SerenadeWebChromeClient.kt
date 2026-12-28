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
import android.webkit.WebView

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

    private fun extractOrigin(url: String): String =
        runCatching { Uri.parse(url).host?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: url.substringAfter("://").substringBefore('/')

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        onProgressChangedCallback(newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        if (!title.isNullOrBlank()) {
            onTitleChangedCallback(title)
        }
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
        val origin = request.origin?.host ?: request.origin?.toString().orEmpty()
        val labels = request.resources.map {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "камеру"
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "микрофон"
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "защищённое медиа"
                else -> it.substringAfterLast('.')
            }
        }.distinct().joinToString(", ")

        onPermissionPrompt(
            PendingPermissionPrompt(
                origin = origin,
                message = "$origin запрашивает доступ: $labels",
                onAllow = { request.grant(request.resources) },
                onDeny = { request.deny() },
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
                message = "$origin запрашивает геолокацию",
                onAllow = { callback.invoke(origin, true, false) },
                onDeny = { callback.invoke(origin, false, false) },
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
                onDismiss = { result.confirm() },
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
                onResult = { ok -> if (ok) result.confirm() else result.cancel() },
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
                    if (value != null) result.confirm(value) else result.cancel()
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
        val hit = view.hitTestResult.extra
        if (!hit.isNullOrBlank()) {
            onOpenNewTabUrl(hit)
            return false
        }
        val temp = WebView(view.context.applicationContext)
        var handled = false
        val destroyLater = Runnable {
            if (!handled) {
                handled = true
                runCatching {
                    temp.stopLoading()
                    temp.destroy()
                }
            }
        }
        temp.postDelayed(destroyLater, 8_000L)
        temp.webViewClient = object : android.webkit.WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, req: android.webkit.WebResourceRequest): Boolean {
                if (!handled) {
                    handled = true
                    temp.removeCallbacks(destroyLater)
                    onOpenNewTabUrl(req.url.toString())
                    temp.post { runCatching { temp.stopLoading(); temp.destroy() } }
                }
                return true
            }

            override fun onPageStarted(v: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (!handled && (url.startsWith("http://") || url.startsWith("https://"))) {
                    handled = true
                    temp.removeCallbacks(destroyLater)
                    onOpenNewTabUrl(url)
                    temp.post { runCatching { temp.stopLoading(); temp.destroy() } }
                }
            }
        }
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: run {
            temp.removeCallbacks(destroyLater)
            runCatching { temp.destroy() }
            return false
        }
        transport.webView = temp
        resultMsg.sendToTarget()
        return true
    }
}
