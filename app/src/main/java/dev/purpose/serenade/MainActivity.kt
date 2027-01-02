package dev.purpose.serenade

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import dev.purpose.serenade.design.theme.AnimationPreset
import dev.purpose.serenade.design.theme.SerenadeTheme
import dev.purpose.serenade.design.theme.ThemePreset
import dev.purpose.serenade.media.pip.PipController
import dev.purpose.serenade.ui.ActiveOverlay
import dev.purpose.serenade.ui.BrowserScreen
import dev.purpose.serenade.ui.BrowserViewModel
import java.util.Locale
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    private var appLanguageOverride: String? = null
    private var cachedLocaleTag: String? = null
    private var cachedLocalizedResources: android.content.res.Resources? = null

    override fun getResources(): android.content.res.Resources {
        val baseResources = super.getResources()
        val lang = appLanguageOverride ?: return baseResources
        val normalized = if (lang.equals("ru", ignoreCase = true)) "ru" else "en"
        val cached = cachedLocalizedResources
        if (cached != null && cachedLocaleTag == normalized) return cached
        val config = Configuration(baseResources.configuration).apply {
            setLocale(Locale.forLanguageTag(normalized))
        }
        return createConfigurationContext(config).resources.also {
            cachedLocaleTag = normalized
            cachedLocalizedResources = it
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        cachedLocalizedResources = null
        cachedLocaleTag = null
        super.onConfigurationChanged(newConfig)
    }

    private lateinit var rootFrame: FrameLayoutCompat
    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var pipTabId: String? = null
    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val activeId = pipTabId ?: viewModel.uiState.value.activeTabId
            val webView = viewModel.webViewPool.getExisting(activeId)
            when (intent?.action) {
                PipController.ACTION_PIP_PLAY_PAUSE -> PipController.togglePlayPause(this@MainActivity, webView)
                PipController.ACTION_PIP_SPEED -> PipController.cycleSpeed(this@MainActivity, webView)
            }
        }
    }

    private val predictiveBack = dev.purpose.serenade.ui.controllers.PredictiveBackState()

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackStarted(backEvent: androidx.activity.BackEventCompat) {
            predictiveBack.onBackStarted(backEvent.swipeEdge)
        }

        override fun handleOnBackProgressed(backEvent: androidx.activity.BackEventCompat) {
            val mode = when (dev.purpose.serenade.design.theme.SereneMotionState.preset) {
                AnimationPreset.OFF -> dev.purpose.serenade.design.theme.SereneMotionMode.OFF
                AnimationPreset.REDUCED -> dev.purpose.serenade.design.theme.SereneMotionMode.REDUCED
                AnimationPreset.FULL -> dev.purpose.serenade.design.theme.SereneMotionMode.FULL
            }
            predictiveBack.onBackProgressed(
                rawProgress = backEvent.progress,
                edge = backEvent.swipeEdge,
                mode = mode,
            )
        }

        override fun handleOnBackCancelled() {
            predictiveBack.onBackCancelled()
        }

        override fun handleOnBackPressed() {
            predictiveBack.onBackInvoked()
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
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        fileUploadCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        fileUploadCallback = null
    }

    private val singleFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        fileUploadCallback?.onReceiveValue(if (uri == null) null else arrayOf(uri))
        fileUploadCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                dev.purpose.serenade.design.theme.RuntimeShaderCache.shared.warmup()
            }
        }

        rootFrame = FrameLayoutCompat(this).apply {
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
                val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
                val preset = when (settings.themePreset) {
                    "GLASS" -> ThemePreset.GLASS
                    "GRAPHITE" -> ThemePreset.GRAPHITE
                    else -> if (systemDark) ThemePreset.GRAPHITE else ThemePreset.GLASS
                }
                val anim = runCatching { AnimationPreset.valueOf(settings.animationPreset) }
                    .getOrDefault(AnimationPreset.FULL)
                androidx.compose.runtime.LaunchedEffect(anim) {
                    val jsMode = anim.name.lowercase(Locale.ROOT)
                    viewModel.webViewPool.forEachLiveWebView { wv ->
                        wv.evaluateJavascript("window.__serenadeMotionMode='$jsMode';", null)
                    }
                }

                val normalizedLang = if (settings.appLanguage.equals("ru", ignoreCase = true)) "ru" else "en"
                appLanguageOverride = normalizedLang
                val baseConfig = androidx.compose.ui.platform.LocalConfiguration.current
                val localizedConfig = androidx.compose.runtime.remember(baseConfig, normalizedLang) {
                    Configuration(baseConfig).apply {
                        setLocale(Locale.forLanguageTag(normalizedLang))
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalConfiguration provides localizedConfig,
                ) {
                    SerenadeTheme(
                        themePreset = preset,
                        animationPreset = anim,
                    ) {
                        BrowserScreen(
                            viewModel = viewModel,
                            predictiveBack = predictiveBack,
                            onShowCustomView = ::showFullscreenVideo,
                            onHideCustomView = ::hideFullscreenVideo,
                            onRequestFileChooser = { callback, params ->
                                fileUploadCallback?.onReceiveValue(null)
                                fileUploadCallback = callback
                                val mimeTypes = params.acceptTypes
                                    ?.mapNotNull { it?.trim()?.takeIf { t -> t.isNotEmpty() && t.contains('/') } }
                                    ?.toTypedArray()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: arrayOf("*/*")
                                val isMultiple = params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
                                runCatching {
                                    if (isMultiple) {
                                        filePickerLauncher.launch(mimeTypes)
                                    } else {
                                        singleFilePickerLauncher.launch(mimeTypes)
                                    }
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
        }
        rootFrame.addView(composeView)
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, backCallback)
        lifecycleScope.launch {
            var lastPrivate: Boolean? = null
            viewModel.uiState.collect { state ->
                updateBackEnabled()
                if (lastPrivate != state.isPrivateMode) {
                    lastPrivate = state.isPrivateMode
                    if (state.isPrivateMode) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
        val pipFilter = IntentFilter().apply {
            addAction(PipController.ACTION_PIP_PLAY_PAUSE)
            addAction(PipController.ACTION_PIP_SPEED)
        }
        ContextCompat.registerReceiver(this, pipActionReceiver, pipFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setInPipMode(isInPictureInPictureMode)
        if (isInPictureInPictureMode) {
            val activeId = viewModel.uiState.value.activeTabId
            pipTabId = activeId
            viewModel.webViewPool.getExisting(activeId)?.requestLayout()
        } else {
            val targetTabId = pipTabId ?: viewModel.uiState.value.activeTabId
            pipTabId = null
            PipController.restorePip(viewModel.webViewPool.getExisting(targetTabId))
            rootFrame.requestLayout()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) return
        val custom = customVideoView
        if (custom != null) {
            val loc = IntArray(2)
            custom.getLocationInWindow(loc)
            val rect = if (custom.width > 0 && custom.height > 0) {
                android.graphics.Rect(loc[0], loc[1], loc[0] + custom.width, loc[1] + custom.height)
            } else {
                null
            }
            PipController.enterPipDirect(this, custom.width.coerceAtLeast(16), custom.height.coerceAtLeast(9), rect)
            return
        }
        val state = viewModel.uiState.value
        if (state.activeTab.isNewTab || state.activeTab.isCrashed) return
        val webView = viewModel.webViewPool.getExisting(state.activeTabId) ?: return
        PipController.enterPipIfPlaying(this, webView)
    }

    override fun onResume() {
        super.onResume()
        updateBackEnabled()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            viewModel.trimUnderMemoryPressure()
        }
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { dev.purpose.serenade.design.theme.RuntimeShaderCache.shared.clear() }
            }
        }
    }

    override fun onDestroy() {
        hideFullscreenVideo()
        val activeId = viewModel.uiState.value.activeTabId
        val isMedia = viewModel.uiState.value.activeTab.isAudioPlaying
        viewModel.webViewPool.detachFromActivity(activeId, keepAliveForMedia = isMedia)
        fileUploadCallback?.onReceiveValue(null)
        fileUploadCallback = null
        runCatching { unregisterReceiver(pipActionReceiver) }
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
            runCatching { callback.onCustomViewHidden() }
            return
        }
        customVideoView = view
        customViewCallback = callback
        rootFrame.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        runCatching {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val controller = WindowInsetsControllerCompat(window, rootFrame)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        updateBackEnabled()
    }

    private fun hideFullscreenVideo() {
        val view = customVideoView ?: return
        runCatching { rootFrame.removeView(view) }
        customVideoView = null
        runCatching { customViewCallback?.onCustomViewHidden() }
        customViewCallback = null
        runCatching {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(window, rootFrame).show(WindowInsetsCompat.Type.systemBars())
        }
        updateBackEnabled()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val target = IncomingLinkExtractor.extract(intent) ?: return
        viewModel.openExternalLink(target)
    }
}

private typealias FrameLayoutCompat = android.widget.FrameLayout
