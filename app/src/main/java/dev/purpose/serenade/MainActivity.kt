package dev.purpose.serenade

import android.app.SearchManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import dev.purpose.serenade.design.theme.AnimationPreset
import dev.purpose.serenade.design.theme.SerenadeTheme
import dev.purpose.serenade.design.theme.ThemeMode
import dev.purpose.serenade.design.theme.ThemePreset
import dev.purpose.serenade.media.pip.PipController
import dev.purpose.serenade.ui.ActiveOverlay
import dev.purpose.serenade.ui.BrowserScreen
import dev.purpose.serenade.ui.BrowserViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    private lateinit var rootFrame: FrameLayout
    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (viewModel.closeTopOverlay()) return
            if (customVideoView != null) {
                hideFullscreenVideo()
                return
            }
            val activeId = viewModel.uiState.value.activeTabId
            val webView = viewModel.webViewPool.getExisting(activeId)
            if (webView != null && webView.canGoBack()) {
                webView.goBack()
                viewModel.onHistoryState(activeId, webView.canGoBack(), webView.canGoForward())
                updateBackEnabled()
                return
            }
            isEnabled = false
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        fileUploadCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        fileUploadCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isForceDarkAllowed = false
            }
        }

        val composeView = ComposeView(this).apply {
            setContent {
                val settings by viewModel.settings.collectAsState()
                val preset = runCatching { ThemePreset.valueOf(settings.themePreset) }
                    .getOrDefault(ThemePreset.PURE_MONOCHROME)
                val mode = runCatching { ThemeMode.valueOf(settings.themeMode) }
                    .getOrDefault(ThemeMode.DARK)
                val anim = runCatching { AnimationPreset.valueOf(settings.animationPreset) }
                    .getOrDefault(AnimationPreset.FULL)

                SerenadeTheme(
                    themeMode = mode,
                    themePreset = preset,
                    liquidGlassEnabled = settings.liquidGlassEnabled,
                    animationPreset = anim,
                ) {
                    BrowserScreen(
                        viewModel = viewModel,
                        onShowCustomView = ::showFullscreenVideo,
                        onHideCustomView = ::hideFullscreenVideo,
                        onRequestFileChooser = { callback, _ ->
                            fileUploadCallback?.onReceiveValue(null)
                            fileUploadCallback = callback
                            runCatching {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            }.onFailure {
                                fileUploadCallback?.onReceiveValue(null)
                                fileUploadCallback = null
                                return@BrowserScreen false
                            }
                            true
                        },
                    )
                }
            }
        }
        rootFrame.addView(composeView)
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, backCallback)
        lifecycleScope.launch {
            viewModel.uiState.collect { updateBackEnabled() }
        }
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!isInPictureInPictureMode) {
            val activeId = viewModel.uiState.value.activeTabId
            PipController.restorePip(viewModel.webViewPool.getExisting(activeId))
        }
    }

    override fun onDestroy() {
        val activeId = viewModel.uiState.value.activeTabId
        val isMedia = viewModel.uiState.value.activeTab.isAudioPlaying
        viewModel.webViewPool.detachFromActivity(activeId, keepAliveForMedia = isMedia)
        fileUploadCallback?.onReceiveValue(null)
        fileUploadCallback = null
        super.onDestroy()
    }

    private fun updateBackEnabled() {
        val state = viewModel.uiState.value
        val webViewCanGoBack = viewModel.webViewPool.getExisting(state.activeTabId)?.canGoBack() == true
        backCallback.isEnabled =
            state.overlay != ActiveOverlay.NONE ||
            customVideoView != null ||
            state.activeTab.canGoBack ||
            webViewCanGoBack
    }

    private fun showFullscreenVideo(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customVideoView != null) {
            callback.onCustomViewHidden()
            return
        }
        customVideoView = view
        customViewCallback = callback
        rootFrame.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = WindowInsetsControllerCompat(window, rootFrame)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        updateBackEnabled()
    }

    private fun hideFullscreenVideo() {
        val view = customVideoView ?: return
        rootFrame.removeView(view)
        customVideoView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowInsetsControllerCompat(window, rootFrame).show(WindowInsetsCompat.Type.systemBars())
        updateBackEnabled()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.dataString?.let { url -> viewModel.navigateActive(url) }
            }
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text -> viewModel.navigateActive(text) }
            }
            Intent.ACTION_WEB_SEARCH -> {
                intent.getStringExtra(SearchManager.QUERY)?.let { query -> viewModel.navigateActive(query) }
            }
        }
    }
}
