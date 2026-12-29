package dev.purpose.serenade.ui.components

import android.app.Activity
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.engine.AuthTabLauncher
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.HardenedWebSettings
import dev.purpose.serenade.engine.SerenadeWebChromeClient
import dev.purpose.serenade.engine.SerenadeWebViewClient
import dev.purpose.serenade.engine.UserscriptInjector
import dev.purpose.serenade.ui.BrowserViewModel
import org.json.JSONObject

@Composable
fun SerenadeWebViewHost(
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    darkeningActive: Boolean,
    blockThirdPartyCookies: Boolean,
    bfCacheEnabled: Boolean,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
    onRequestFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    key(activeTab.id, activeTab.crashCount) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { _ ->
                val wv = viewModel.webViewPool.getOrCreate(
                    tabId = activeTab.id,
                    isPrivate = activeTab.isPrivate,
                ) { webView ->
                    HardenedWebSettings.apply(
                        webView = webView,
                        darkeningEnabled = darkeningActive,
                        blockThirdPartyCookies = blockThirdPartyCookies || activeTab.isPrivate,
                        desktopMode = activeTab.isDesktopMode,
                        bfCacheEnabled = bfCacheEnabled,
                    )
                    if (activeTab.isPrivate) {
                        HardenedWebSettings.applyPrivateHardening(webView)
                    }
                    UserscriptInjector.installDocumentStartPolyfill(
                        context = context,
                        webView = webView,
                        hasEnabledScripts = viewModel.userscripts.value.any { it.enabled },
                    )
                    webView.addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun postMessage(payload: String) {
                                runCatching {
                                    val obj = JSONObject(payload)
                                    val name = obj.optString("name", "download.bin")
                                    val mime = obj.optString("mime", "application/octet-stream")
                                    val dataUrl = obj.optString("dataUrl", "")
                                    if (dataUrl.isNotBlank()) {
                                        viewModel.saveBlobDownload(name, mime, dataUrl)
                                    }
                                }
                            }
                        },
                        "SerenadeBlobBridge",
                    )
                    webView.addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun postMessage(payload: String) {
                                if (payload.length > 65_536) return
                                runCatching {
                                    val obj = JSONObject(payload)
                                    when (obj.optString("type")) {
                                        "spa_route" -> {
                                            val url = obj.optString("url", "")
                                            val color = obj.optString("color", "")
                                            webView.post {
                                                viewModel.onSpaRoute(activeTab.id, url, color)
                                            }
                                        }
                                        "edge_color" -> {
                                            val color = obj.optString("color", "").lowercase()
                                            if (color.startsWith("#") && color.length == 7) {
                                                webView.post {
                                                    viewModel.onDominantColor(activeTab.id, color)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        "SerenadePageBridge",
                    )
                    webView.webViewClient = SerenadeWebViewClient(
                        context = context,
                        tabId = activeTab.id,
                        adblockManager = viewModel.adblockManager,
                        isHttpsOnlyEnabled = { viewModel.settings.value.httpsOnlyEnabled },
                        isBarAtBottom = {
                            viewModel.settings.value.addressBarPosition == AddressBarPosition.BOTTOM
                        },
                        isDarkeningEnabled = {
                            viewModel.settings.value.isDarkTheme
                        },
                        onPageStartedCallback = { u -> viewModel.onPageStarted(activeTab.id, u) },
                        onPageFinishedCallback = { u, t ->
                            viewModel.onPageFinished(activeTab.id, u, t)
                            UserscriptInjector.injectMatching(
                                context,
                                webView,
                                u,
                                viewModel.userscripts.value,
                            )
                        },
                        onDominantColorSampled = { c -> viewModel.onDominantColor(activeTab.id, c) },
                        onHistoryStateChanged = { b, f -> viewModel.onHistoryState(activeTab.id, b, f) },
                        onHttpsUpgradeFailed = { httpUrl ->
                            viewModel.showToast(
                                message = "сайт не поддерживает https",
                                actionLabel = "открыть http?",
                                onAction = { viewModel.webViewPool.getExisting(activeTab.id)?.loadUrl(httpUrl) },
                            )
                        },
                        onExternalAppIntent = { label, intent ->
                            viewModel.offerExternalApp(label, intent)
                        },
                        onOAuthDetected = { oauthUrl ->
                            AuthTabLauncher.launch(context, oauthUrl)
                        },
                        onSslErrorPrompt = { err -> viewModel.setSslError(err) },
                        onRenderCrash = { id -> viewModel.onRenderProcessCrash(id) },
                    )
                    webView.webChromeClient = SerenadeWebChromeClient(
                        onProgressChangedCallback = {},
                        onTitleChangedCallback = { t ->
                            viewModel.onTitleChanged(activeTab.id, t)
                        },
                        onShowCustomViewCallback = onShowCustomView,
                        onHideCustomViewCallback = onHideCustomView,
                        onShowFileChooserCallback = onRequestFileChooser,
                        onPermissionPrompt = { p -> viewModel.setPermissionPrompt(p) },
                        onJsDialog = { d -> viewModel.setJsDialog(d) },
                        onOpenNewTabUrl = { u -> viewModel.openNewTab(u) },
                    )
                    webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                        if (url.startsWith("blob:") || url.startsWith("data:")) {
                            val qUrl = JSONObject.quote(url)
                            val qName = JSONObject.quote(fileName)
                            val qMime = JSONObject.quote(mimeType)
                            webView.evaluateJavascript(
                                "if(window.__serenadeFetchBlob){window.__serenadeFetchBlob($qUrl,$qName,$qMime);}",
                                null,
                            )
                        } else {
                            viewModel.enqueueDownload(url, fileName, mimeType, userAgent)
                        }
                    }
                    val saved = activeTab.savedState
                    if (saved != null) {
                        webView.restoreState(saved)
                        viewModel.clearTabSavedState(activeTab.id)
                    } else {
                        webView.loadUrl(activeTab.url)
                    }
                }
                if (activity != null) {
                    viewModel.webViewPool.attachToActivity(activeTab.id, activity)
                }
                (wv.parent as? ViewGroup)?.removeView(wv)
                if (activeTab.url.startsWith("http://", ignoreCase = true) ||
                    activeTab.url.startsWith("https://", ignoreCase = true)
                ) {
                    wv.post {
                        wv.evaluateJavascript(
                            "if(window.__serenadeScheduleViewportSync)window.__serenadeScheduleViewportSync();",
                            null,
                        )
                    }
                }
                wv
            },
        )
    }
}
