package dev.purpose.serenade.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.purpose.serenade.BuildConfig
import dev.purpose.serenade.R
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.SereneGlassToastHost
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.engine.HardenedWebSettings
import dev.purpose.serenade.engine.SerenadeWebViewClient
import dev.purpose.serenade.media.pip.PipController
import dev.purpose.serenade.ui.components.AdaptiveAddressBar
import dev.purpose.serenade.ui.components.ArchiveSheet
import dev.purpose.serenade.ui.components.BookmarksSheet
import dev.purpose.serenade.ui.components.BottomOmniboxSheet
import dev.purpose.serenade.ui.components.BrowserDialogsHost
import dev.purpose.serenade.ui.components.CrashRecoveryOverlay
import dev.purpose.serenade.ui.components.DepthStackTabSwitcher
import dev.purpose.serenade.ui.components.DownloadProgressPillHost
import dev.purpose.serenade.ui.components.DownloadsSheet
import dev.purpose.serenade.ui.components.EdgeSwipeNavigator
import dev.purpose.serenade.ui.components.FlagsDebugScreen
import dev.purpose.serenade.ui.components.HistorySheet
import dev.purpose.serenade.ui.components.ImageContextMenu
import dev.purpose.serenade.ui.components.InAppUpdateDialogHost
import dev.purpose.serenade.ui.components.NewTabScreen
import dev.purpose.serenade.ui.components.PageTextExtractorSheet
import dev.purpose.serenade.ui.components.PrismMorphMenu
import dev.purpose.serenade.ui.components.SerenadeWebViewHost
import dev.purpose.serenade.ui.components.SettingsScreen
import dev.purpose.serenade.ui.components.SheetNavigationHost
import dev.purpose.serenade.ui.components.SiteInfoSheet
import dev.purpose.serenade.data.search.UrlTrackingCleaner
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    predictiveBack: dev.purpose.serenade.ui.controllers.PredictiveBackState = remember {
        dev.purpose.serenade.ui.controllers.PredictiveBackState()
    },
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
    onRequestFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
) {
    val state by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()
    val closedTabs by viewModel.closedTabs.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val filterLists by viewModel.filterLists.collectAsState()
    val userscripts by viewModel.userscripts.collectAsState()

    val palette = LocalSerenePalette.current
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.toPx().coerceAtLeast(1f)
    }
    val tabSlideOffsetX = remember { Animatable(0f) }
    val heroZoomProgress = remember { Animatable(1f) }
    val sheetParallaxProgress = remember { Animatable(0f) }
    val archiveParallaxProgress = remember { Animatable(0f) }
    val barDragX = remember { Animatable(0f) }
    val barDragY = remember { Animatable(0f) }
    val spaceTabs = state.visibleTabs
    val tabCount = spaceTabs.size
    var outgoingTab by remember { mutableStateOf<dev.purpose.serenade.engine.BrowserTab?>(null) }
    var outgoingDelta by remember { mutableStateOf(0) }
    val spaceTransition = remember { Animatable(if (state.isPrivateMode) 1f else 0f) }
    LaunchedEffect(state.isPrivateMode, reducedMotion) {
        val target = if (state.isPrivateMode) 1f else 0f
        if (reducedMotion) {
            spaceTransition.snapTo(target)
        } else {
            spaceTransition.animateTo(target, SereneMotion.SpaceTransitionSpring)
        }
    }
    val spaceBg by animateColorAsState(
        targetValue = if (state.isPrivateMode) Color(0xFF0D0D14) else palette.background,
        animationSpec = SereneMotion.modeAwareFade(motionMode, 260),
        label = "spaceBg",
    )
    val onBarDragPreview: (Float, Float) -> Unit = { dxFrac, dyFrac ->
        if (!reducedMotion) {
            val effectiveDx = if (tabCount > 1) dxFrac.coerceIn(-1f, 1f) else (dxFrac * 0.14f).coerceIn(-0.14f, 0.14f)
            if (abs(effectiveDx) > 0.005f && outgoingTab != null) {
                outgoingTab = null
                outgoingDelta = 0
            }
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                barDragX.snapTo(effectiveDx)
                barDragY.snapTo(dyFrac.coerceIn(0f, 1.15f))
            }
        }
    }
    val onBarDragRelease: (Boolean) -> Unit = { committed ->
        if (reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragX.snapTo(0f); barDragY.snapTo(0f) }
        } else if (committed) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragY.snapTo(0f) }
            if (tabCount <= 1) scope.launch { barDragX.animateTo(0f, SereneMotion.SettleSpring) }
        } else {
            scope.launch { barDragX.animateTo(0f, SereneMotion.SettleSpring) }
            scope.launch { barDragY.animateTo(0f, SereneMotion.SettleSpring) }
        }
    }
    val activeTab = state.activeTab
    val activeIdx = spaceTabs.indexOfFirst { it.id == activeTab.id }.coerceAtLeast(0)
    val prevTab = if (tabCount > 1) spaceTabs[(activeIdx - 1 + tabCount) % tabCount] else null
    val nextTab = if (tabCount > 1) spaceTabs[(activeIdx + 1) % tabCount] else null
    // Keep forced algorithmic darkening off by default (matching Fulguris) so dark sites and
    // embedded widgets (e.g. Cloudflare Turnstile) are never inverted by Chromium AutoDark.
    val darkeningActive = false

    val isMainSheetOpen = when (state.overlay) {
        ActiveOverlay.BOOKMARKS,
        ActiveOverlay.HISTORY,
        ActiveOverlay.DOWNLOADS,
        ActiveOverlay.TEXT_BLOCKS,
        ActiveOverlay.SETTINGS,
        ActiveOverlay.FLAGS,
        -> true
        else -> false
    }
    val isArchiveOpen = state.overlay == ActiveOverlay.ARCHIVE

    // Spring-smoothed Predictive Back progress so cancelling or committing never hard-snaps
    val pbAnim = remember { Animatable(0f) }
    LaunchedEffect(predictiveBack, motionMode) {
        androidx.compose.runtime.snapshotFlow {
            predictiveBack.isActive to predictiveBack.progress
        }.collect { (active, rawProgress) ->
            if (motionMode == dev.purpose.serenade.design.theme.SereneMotionMode.OFF) {
                pbAnim.snapTo(0f)
            } else if (active) {
                pbAnim.snapTo(rawProgress.coerceIn(0f, 1f))
            } else if (pbAnim.value > 0.001f) {
                pbAnim.animateTo(0f, SereneMotion.SettleSpring)
            }
        }
    }

    // Drive underlying iOS parallax push/pop continuously in sync with sheet state
    LaunchedEffect(isMainSheetOpen, reducedMotion) {
        val target = if (isMainSheetOpen) 1f else 0f
        if (abs(sheetParallaxProgress.value - target) < 0.001f) return@LaunchedEffect
        if (reducedMotion) {
            sheetParallaxProgress.snapTo(target)
        } else {
            sheetParallaxProgress.animateTo(
                targetValue = target,
                animationSpec = if (isMainSheetOpen) {
                    SereneMotion.IosSheetParallaxPushSpring
                } else {
                    SereneMotion.IosSheetParallaxPopSpring
                },
            )
        }
    }
    LaunchedEffect(isArchiveOpen, reducedMotion) {
        val target = if (isArchiveOpen) 1f else 0f
        if (abs(archiveParallaxProgress.value - target) < 0.001f) return@LaunchedEffect
        if (reducedMotion) {
            archiveParallaxProgress.snapTo(target)
        } else {
            archiveParallaxProgress.animateTo(
                targetValue = target,
                animationSpec = if (isArchiveOpen) {
                    SereneMotion.IosSheetParallaxPushSpring
                } else {
                    SereneMotion.IosSheetParallaxPopSpring
                },
            )
        }
    }

    // Seamless 120Hz drag-to-settle tab switch (zero jump, zero blank frame, critically damped spring)
    val triggerCycleTab: (Int, Boolean) -> Unit = { delta, _ ->
        if (!activeTab.isNewTab) {
            viewModel.captureThumbnail(activeTab.id, viewModel.webViewPool.getExisting(activeTab.id))
        }
        if (!reducedMotion && spaceTabs.size > 1) {
            val prevActive = activeTab
            val carriedFrac = barDragX.value
            val startFrac = (delta.toFloat() + carriedFrac).coerceIn(-1f, 1f)
            outgoingTab = prevActive
            outgoingDelta = delta
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                heroZoomProgress.snapTo(1f)
                tabSlideOffsetX.snapTo(startFrac)
                barDragX.snapTo(0f)
                barDragY.snapTo(0f)
                tabSlideOffsetX.animateTo(
                    targetValue = 0f,
                    animationSpec = SereneMotion.TabSwitchSpring,
                )
                outgoingTab = null
                outgoingDelta = 0
            }
        } else {
            outgoingTab = null
            outgoingDelta = 0
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragY.snapTo(0f) }
            scope.launch { barDragX.animateTo(0f, tween(120, easing = SereneMotion.EaseOutCubic)) }
        }
        viewModel.cycleTab(delta)
    }
    var heroOriginX by remember { mutableStateOf(0.5f) }
    var heroOriginY by remember { mutableStateOf(0.5f) }
    val triggerSelectTab: (String) -> Unit = { id ->
        heroOriginX = 0.5f
        heroOriginY = 0.5f
        if (!reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                tabSlideOffsetX.snapTo(0f)
                heroZoomProgress.snapTo(0f)
                heroZoomProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = SereneMotion.HeroZoomEnterSpring,
                )
            }
        }
        viewModel.selectTab(id)
    }
    val triggerNewTab: () -> Unit = {
        heroOriginX = 0.86f
        heroOriginY = 0.94f
        if (!reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                tabSlideOffsetX.snapTo(0f)
                barDragX.snapTo(0f)
                barDragY.snapTo(0f)
                heroZoomProgress.snapTo(0f)
                heroZoomProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = SereneMotion.MorphSpring,
                )
            }
        }
        viewModel.openNewTab()
    }

    // Ensure horizontal drag/slide offsets can never stay stuck when any overlay opens or PiP starts
    LaunchedEffect(state.overlay, state.isInPipMode) {
        if (state.overlay != ActiveOverlay.NONE || state.isInPipMode) {
            barDragX.snapTo(0f); barDragY.snapTo(0f); tabSlideOffsetX.snapTo(0f)
            outgoingTab = null
            outgoingDelta = 0
        }
        if (state.isInPipMode) {
            heroZoomProgress.snapTo(1f)
            sheetParallaxProgress.snapTo(0f)
            archiveParallaxProgress.snapTo(0f)
        }
    }

    // Single owner for system status/nav bar icon polarity so closing overlays always restores site polarity.
    var barUsesLightIcons by remember { mutableStateOf(!palette.isDark) }
    val overlayOverridesBars = state.overlay != ActiveOverlay.NONE || activeTab.isNewTab || activeTab.isCrashed
    LaunchedEffect(overlayOverridesBars, palette.isDark, state.overlay, settings.addressBarPosition, barUsesLightIcons) {
        val act = activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, view)
        if (overlayOverridesBars) {
            val useLightIcons = when (state.overlay) {
                ActiveOverlay.TABS, ActiveOverlay.OMNIBOX -> false
                else -> !palette.isDark
            }
            controller.isAppearanceLightStatusBars = useLightIcons
            controller.isAppearanceLightNavigationBars = useLightIcons
        } else if (settings.addressBarPosition == AddressBarPosition.TOP) {
            controller.isAppearanceLightStatusBars = barUsesLightIcons
            controller.isAppearanceLightNavigationBars = !palette.isDark
        } else {
            controller.isAppearanceLightStatusBars = !palette.isDark
            controller.isAppearanceLightNavigationBars = barUsesLightIcons
        }
    }

    LaunchedEffect(settings.addressBarPosition, activeTab.id, activeTab.isNewTab) {
        if (activeTab.isNewTab) return@LaunchedEffect
        val wv = viewModel.webViewPool.getExisting(activeTab.id) ?: return@LaunchedEffect
        val edge = if (settings.addressBarPosition == AddressBarPosition.BOTTOM) "bottom" else "top"
        wv.evaluateJavascript(
            "(function(){window.__serenadeBarEdge='$edge';return typeof window.__serenadeSampleEdgeColor==='function'?window.__serenadeSampleEdgeColor('$edge'):'';})()",
        ) { raw ->
            val cleaned = raw?.trim()?.trim('"')?.lowercase(java.util.Locale.ROOT).orEmpty()
            if (cleaned.startsWith("#") && cleaned.length == 7) {
                viewModel.onDominantColor(activeTab.id, cleaned)
            }
        }
    }


    // Apply theme-linked site darkening only when theme or active tab changes (avoids recomposition churn).
    val effectiveDarkening = activeTab.darkModeOverride ?: darkeningActive
    LaunchedEffect(effectiveDarkening, activeTab.id, activeTab.isNewTab) {
        if (activeTab.isNewTab) return@LaunchedEffect
        val wv = viewModel.webViewPool.getExisting(activeTab.id) ?: return@LaunchedEffect
        val wvcChallenge = (wv.webViewClient as? SerenadeWebViewClient)?.hasActiveChallenge == true
        val isChallenge = wvcChallenge || HardenedWebSettings.isAuthOrChallengeUrl(wv.url)
        HardenedWebSettings.applyDarkening(
            webView = wv,
            enabled = if (isChallenge) false else effectiveDarkening,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(spaceBg),
    ) {
        // Underlying browser layer: receives iOS push-back (scale 1.0 -> 0.94, corner 0 -> 24.dp, dim 0 -> 0.38)
        // plus 1:1 Android Predictive Back preview when no overlay is open.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val sp = sheetParallaxProgress.value
                    val pbP = pbAnim.value
                    val pbActive = state.overlay == ActiveOverlay.NONE && pbP > 0.001f
                    val pbScale = if (pbActive) predictiveBack.layerScale(motionMode, pbP) else 1f
                    val pbTx = if (pbActive) predictiveBack.layerTranslationX(screenWidthPx, motionMode, pbP) else 0f
                    val pbCorner = if (pbActive) predictiveBack.layerCornerRadiusDp(motionMode, pbP) else 0f
                    translationX = -sp * screenWidthPx * 0.10f + pbTx
                    val s = (1f - sp * 0.06f) * pbScale
                    scaleX = s
                    scaleY = s
                    val corner = maxOf(sp * 24f, pbCorner)
                    if (corner > 0.1f) {
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(corner.dp)
                        clip = true
                    } else {
                        clip = false
                    }
                }
                .drawWithContent {
                    drawContent()
                    val sp = sheetParallaxProgress.value
                    val pbP = pbAnim.value
                    val pbDim = if (state.overlay == ActiveOverlay.NONE && pbP > 0.001f) {
                        (pbP * 0.14f).coerceIn(0f, 0.14f)
                    } else {
                        0f
                    }
                    val dimAlpha = maxOf((sp * 0.38f).coerceIn(0f, 0.38f), pbDim)
                    if (dimAlpha > 0.005f) {
                        drawRect(color = Color.Black.copy(alpha = dimAlpha))
                    }
                },
        ) {
            val isBarBottom = settings.addressBarPosition == AddressBarPosition.BOTTOM
            val addressBarContent: @Composable () -> Unit = {
                AdaptiveAddressBar(
                    domain = activeTab.displayDomain,
                    isSecure = activeTab.isSecure,
                    isLoading = activeTab.isLoading,
                    sampledColorHex = if (activeTab.isNewTab) "" else activeTab.dominantColorHex,
                    darkeningActive = darkeningActive,
                    position = settings.addressBarPosition,
                    isNewTab = activeTab.isNewTab,
                    isPrivate = activeTab.isPrivate,
                    onBarClick = { viewModel.setOverlay(ActiveOverlay.OMNIBOX) },
                    onBarLongClick = {
                        if (!activeTab.isNewTab) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("url", activeTab.url))
                            viewModel.showToast("copied")
                        }
                    },
                    onSwipeTab = triggerCycleTab,
                    onSwipeToTabs = {
                        val wv = viewModel.webViewPool.getExisting(activeTab.id)
                        viewModel.captureThumbnail(activeTab.id, wv)
                        viewModel.setOverlay(ActiveOverlay.TABS)
                    },
                    onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
                    onDragPreview = onBarDragPreview,
                    onDragRelease = onBarDragRelease,
                    onLockClick = { viewModel.setOverlay(ActiveOverlay.SITE_INFO) },
                    onBarIconPolarityChanged = { barUsesLightIcons = it },
                )
            }

            // Honest WebView bounds: never overlap the address bar (eliminates CSS hacks,
            // clipped headers, blank screens, and stray selection handles over the toolbar).
            val webViewContent: @Composable (Modifier) -> Unit = { layerMod ->
                Box(
                    modifier = layerMod
                        .fillMaxWidth()
                        .then(
                            if (state.isInPipMode) {
                                Modifier
                            } else if (isBarBottom) {
                                Modifier.statusBarsPadding()
                            } else {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                            },
                        )
                        .clipToBounds(),
                ) {
                    val previewTab by remember(nextTab, prevTab, outgoingTab) {
                        androidx.compose.runtime.derivedStateOf {
                            val dragXNow = barDragX.value
                            val slideXNow = tabSlideOffsetX.value
                            when {
                                dragXNow < -0.005f -> nextTab
                                dragXNow > 0.005f -> prevTab
                                outgoingTab != null && abs(slideXNow) > 0.001f -> outgoingTab
                                else -> null
                            }
                        }
                    }
                    val currentPreviewTab = previewTab
                    if (currentPreviewTab != null && !reducedMotion) {
                        val previewThumb = remember(currentPreviewTab.id, currentPreviewTab.url, outgoingTab?.id) {
                            viewModel.getThumbnail(currentPreviewTab.id)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val dragXNow = barDragX.value
                                    val slideXNow = tabSlideOffsetX.value
                                    if (outgoingTab != null && abs(slideXNow) > 0.001f) {
                                        val dir = if (outgoingDelta >= 0) -1f else 1f
                                        translationX = (slideXNow + dir) * screenWidthPx + (if (outgoingDelta >= 0) 2f else -2f)
                                    } else {
                                        val side = if (dragXNow < 0f) 1f else -1f
                                        translationX = (side + dragXNow) * screenWidthPx + (if (dragXNow < 0f) -2f else 2f)
                                    }
                                }
                                .background(if (currentPreviewTab.isPrivate) Color(0xFF0D0D14) else palette.background),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (previewThumb != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = previewThumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                androidx.compose.material3.Text(
                                    text = if (currentPreviewTab.isNewTab) "new tab" else currentPreviewTab.displayDomain.lowercase(java.util.Locale.ROOT),
                                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                    color = palette.textSecondary.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val slideX = tabSlideOffsetX.value
                                val hz = heroZoomProgress.value
                                val dx = barDragX.value
                                translationX = (slideX + dx) * screenWidthPx
                                translationY = (1f - hz) * 24f * density.density
                                val s = 0.90f + 0.10f * hz
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(heroOriginX, heroOriginY)
                                scaleX = s
                                scaleY = s
                                alpha = (0.86f + 0.14f * hz).coerceIn(0f, 1f)
                                if (hz < 0.999f) {
                                    val cornerDp = ((1f - hz) * 24f).coerceAtLeast(0f)
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerDp.dp)
                                    clip = true
                                } else {
                                    clip = false
                                }
                            },
                    ) {
                        if (activeTab.isNewTab) {
                            NewTabScreen(
                                isPrivate = activeTab.isPrivate,
                                favorites = bookmarks,
                                onOpenFavorite = { url -> viewModel.navigateActive(url) },
                                onRemoveFavorite = { url -> viewModel.removeBookmark(url, showFeedback = true) },
                            )
                        } else if (activeTab.isCrashed) {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(SereneMotion.modeAwareFade(motionMode, 200)),
                                exit = fadeOut(SereneMotion.modeAwareFade(motionMode, 140)),
                            ) {
                                CrashRecoveryOverlay(
                                    onReload = { viewModel.navigateActive(activeTab.url) },
                                )
                            }
                        } else {
                            // Backing thumbnail prevents a 1-3 frame blank flash while a pooled WebView
                            // resumes and paints its first surface frame during the slide animation.
                            if (outgoingTab != null && !reducedMotion) {
                                val incomingThumb = remember(activeTab.id, activeTab.url, outgoingTab?.id) {
                                    viewModel.getThumbnail(activeTab.id)
                                }
                                if (incomingThumb != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = incomingThumb.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            // Leave left edge to system Predictive Back (enableOnBackInvokedCallback);
                            // handle right-edge forward swipe smoothly with glass chevron.
                            EdgeSwipeNavigator(
                                canGoBack = false,
                                canGoForward = activeTab.canGoForward,
                                onGoBack = { viewModel.webViewPool.getExisting(activeTab.id)?.goBack() },
                                onGoForward = { viewModel.webViewPool.getExisting(activeTab.id)?.goForward() },
                            ) { edgeTranslationX ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { translationX = edgeTranslationX() },
                                ) {
                                    SerenadeWebViewHost(
                                        viewModel = viewModel,
                                        activeTab = activeTab,
                                        darkeningActive = darkeningActive,
                                        blockThirdPartyCookies = settings.blockThirdPartyCookies,
                                        bfCacheEnabled = settings.bfCacheEnabled,
                                        onShowCustomView = onShowCustomView,
                                        onHideCustomView = onHideCustomView,
                                        onRequestFileChooser = onRequestFileChooser,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Single unified Box keeps webViewContent in the exact same Compose slot when
            // toggling TOP ↔ BOTTOM so AndroidView is never disposed/re-attached (fixes the
            // permanent gray WebView surface bug on bar position change).
            var topBarHeightPx by remember { mutableIntStateOf(0) }
            var bottomBarHeightPx by remember { mutableIntStateOf(0) }
            val barInsetSpec: androidx.compose.animation.core.AnimationSpec<androidx.compose.ui.unit.Dp> =
                if (motionMode == dev.purpose.serenade.design.theme.SereneMotionMode.OFF) {
                    androidx.compose.animation.core.snap()
                } else {
                    androidx.compose.animation.core.spring(
                        dampingRatio = SereneMotion.SettleSpring.dampingRatio,
                        stiffness = SereneMotion.SettleSpring.stiffness,
                    )
                }
            val topBarInsetDp by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (!isBarBottom && !state.isInPipMode) {
                    with(density) { topBarHeightPx.toDp() }
                } else {
                    0.dp
                },
                animationSpec = barInsetSpec,
                label = "topBarInsetDp",
            )
            val bottomBarInsetDp by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (isBarBottom && !state.isInPipMode) {
                    with(density) { bottomBarHeightPx.toDp() }
                } else {
                    0.dp
                },
                animationSpec = barInsetSpec,
                label = "bottomBarInsetDp",
            )
            Box(modifier = Modifier.fillMaxSize()) {
                webViewContent(
                    Modifier
                        .fillMaxSize()
                        .padding(top = topBarInsetDp, bottom = bottomBarInsetDp),
                )
                if (!state.isInPipMode) {
                    Box(
                        modifier = Modifier
                            .align(if (isBarBottom) Alignment.BottomCenter else Alignment.TopCenter)
                            .onSizeChanged { size ->
                                if (size.height > 0) {
                                    if (isBarBottom) bottomBarHeightPx = size.height
                                    else topBarHeightPx = size.height
                                }
                            },
                    ) {
                        addressBarContent()
                    }
                }
            }
        }

        // Animated iOS 15 context menu (`⋯`)
        PrismMorphMenu(
            visible = state.overlay == ActiveOverlay.PRISM_MENU,
            canGoBack = activeTab.canGoBack,
            canGoForward = activeTab.canGoForward,
            isBookmarked = state.isCurrentBookmarked,
            isDesktopMode = activeTab.isDesktopMode,
            isNewTab = activeTab.isNewTab,
            onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
            onBack = { viewModel.webViewPool.getExisting(activeTab.id)?.goBack() },
            onForward = { viewModel.webViewPool.getExisting(activeTab.id)?.goForward() },
            onReload = { viewModel.webViewPool.getExisting(activeTab.id)?.reload() },
            onToggleBookmark = { viewModel.toggleBookmarkCurrent() },
            onShare = {
                if (!activeTab.isNewTab && activeTab.url.isNotBlank()) {
                    val cleanUrl = UrlTrackingCleaner.clean(activeTab.url)
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, cleanUrl)
                    }
                    runCatching { context.startActivity(Intent.createChooser(share, "share")) }
                }
            },
            onToggleDesktop = { viewModel.toggleDesktopMode() },
            onEnterPip = {
                val act = activity ?: return@PrismMorphMenu
                val wv = viewModel.webViewPool.getExisting(activeTab.id)
                if (wv == null || activeTab.isNewTab) {
                    viewModel.showToast(context.getString(R.string.pip_no_video))
                } else {
                    PipController.enterPip(act, wv) {
                        viewModel.showToast(context.getString(R.string.pip_no_video))
                    }
                }
            },
            onStartElementPicker = { viewModel.startElementPicker() },
            onClearElementRules = { viewModel.clearElementRulesForCurrentSite() },
            onOpenTabs = {
                val wv = viewModel.webViewPool.getExisting(activeTab.id)
                viewModel.captureThumbnail(activeTab.id, wv)
                viewModel.setOverlay(ActiveOverlay.TABS)
            },
            onOpenTextBlocks = { viewModel.openTextBlocks() },
            onOpenBookmarks = { viewModel.setOverlay(ActiveOverlay.BOOKMARKS) },
            onOpenHistory = { viewModel.setOverlay(ActiveOverlay.HISTORY) },
            onOpenDownloads = { viewModel.setOverlay(ActiveOverlay.DOWNLOADS) },
            onOpenSettings = { viewModel.setOverlay(ActiveOverlay.SETTINGS) },
            onOpenSiteInfo = { viewModel.setOverlay(ActiveOverlay.SITE_INFO) },
        )

        // Animated keyboard-anchored Omnibox with single-back dismissal
        BottomOmniboxSheet(
            visible = state.overlay == ActiveOverlay.OMNIBOX,
            initialText = if (activeTab.isNewTab) "" else activeTab.url,
            suggestionsEnabled = settings.suggestionsEnabled,
            suggestions = state.suggestions,
            onQueryChanged = { viewModel.updateSuggestions(it) },
            onSubmit = { viewModel.navigateActive(it) },
            onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
        )

        // Smooth scale + vertical glide transition for the Depth Stack Tab Switcher
        AnimatedVisibility(
            visible = state.overlay == ActiveOverlay.TABS || state.overlay == ActiveOverlay.ARCHIVE,
            enter = if (reducedMotion) {
                fadeIn(tween(100))
            } else {
                fadeIn(tween(220, easing = SereneMotion.EaseOutCubic)) +
                    scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.TabStackEnterSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.TabStackEnterOffsetSpring,
                        initialOffsetY = { (it * 0.08f).toInt() },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(tween(80))
            } else {
                fadeOut(tween(180, easing = SereneMotion.EaseInCubic)) +
                    scaleOut(targetScale = 1.04f, animationSpec = SereneMotion.TabStackExitSpring)
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val ap = archiveParallaxProgress.value
                        translationX = -ap * screenWidthPx * 0.28f
                    }
                    .drawWithContent {
                        drawContent()
                        val ap = archiveParallaxProgress.value
                        if (ap > 0.005f) {
                            drawRect(color = Color.Black.copy(alpha = (ap * 0.26f).coerceIn(0f, 0.26f)))
                        }
                    },
            ) {
                DepthStackTabSwitcher(
                    tabs = spaceTabs,
                    allTabs = state.tabs,
                    activeTabId = state.activeTabId,
                    closedCount = closedTabs.size,
                    thumbnailProvider = { id -> viewModel.getThumbnail(id) },
                    onSelectTab = triggerSelectTab,
                    onCloseTab = { id -> viewModel.closeTab(id) },
                    onToggleMute = { id -> viewModel.toggleAudioMute(id) },
                    onOpenArchive = { viewModel.setOverlay(ActiveOverlay.ARCHIVE) },
                    isPrivateMode = state.isPrivateMode,
                    onTogglePrivate = { viewModel.togglePrivateTab() },
                    onCloseAllPrivate = { viewModel.closeAllPrivateTabs() },
                    onNewTab = triggerNewTab,
                    onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
            }
        }

        // Authentic iOS navigation push/pop full-screen sheets (full 100% slide + edge shadow + parallax)
        val sheetOverlay = when (state.overlay) {
            ActiveOverlay.ARCHIVE,
            ActiveOverlay.BOOKMARKS,
            ActiveOverlay.HISTORY,
            ActiveOverlay.DOWNLOADS,
            ActiveOverlay.TEXT_BLOCKS,
            ActiveOverlay.SETTINGS,
            ActiveOverlay.FLAGS,
            -> state.overlay
            else -> null
        }
        SheetNavigationHost(
            sheetOverlay = sheetOverlay,
            screenWidthPx = screenWidthPx,
            reducedMotion = reducedMotion,
            sheetParallax = sheetParallaxProgress,
            archiveParallax = archiveParallaxProgress,
            onNavigateBack = { target -> viewModel.setOverlay(target) },
        ) { overlay ->
            when (overlay) {
                ActiveOverlay.ARCHIVE -> ArchiveSheet(
                    items = closedTabs,
                    onRestore = { entry -> viewModel.restoreClosedTab(entry) },
                    onClearAll = { viewModel.clearClosedTabs() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.TABS) },
                )
                ActiveOverlay.BOOKMARKS -> BookmarksSheet(
                    items = bookmarks,
                    onOpenUrl = { u -> viewModel.navigateActive(u) },
                    onDelete = { u -> viewModel.removeBookmark(u) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.HISTORY -> HistorySheet(
                    items = history,
                    onOpenUrl = { u -> viewModel.navigateActive(u) },
                    onClearAll = { viewModel.clearHistory() },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.DOWNLOADS -> DownloadsSheet(
                    items = downloads,
                    onOpen = { item ->
                        viewModel.openDownload(item.localUri, item.mimeType, item.fileName)
                    },
                    onDelete = { id -> viewModel.deleteDownload(id) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.TEXT_BLOCKS -> PageTextExtractorSheet(
                    blocks = state.extractedTextBlocks,
                    isLoading = state.isExtractingTextBlocks,
                    onCopySelected = { text, count -> viewModel.copyTextToClipboard(text, "copied $count blocks") },
                    onSaveSelected = { text, count -> viewModel.saveExtractedTextBlocks(text, count) },
                    onCopySingle = { text -> viewModel.copyTextToClipboard(text, "copied") },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.SETTINGS -> SettingsScreen(
                    settings = settings,
                    filterLists = filterLists,
                    userscripts = userscripts,
                    onUpdateSettings = { t -> viewModel.updateSettings(t) },
                    onToggleFilterList = { id, en -> viewModel.setFilterListEnabled(id, en) },
                    onAddCustomFilterList = { url -> viewModel.addCustomFilterList(url) },
                    onDeleteCustomFilterList = { id -> viewModel.deleteCustomFilterList(id) },
                    onRefreshFiltersNow = { viewModel.refreshFiltersNow() },
                    isRefreshingFilters = state.isRefreshingFilters,
                    onToggleUserscript = { id, en -> viewModel.setUserscriptEnabled(id, en) },
                    onDeleteUserscript = { id -> viewModel.deleteUserscript(id) },
                    onCheckUpdates = { viewModel.checkForUpdates(BuildConfig.GITHUB_REPO_SLUG, BuildConfig.VERSION_NAME) },
                    isCheckingUpdates = state.isCheckingUpdates,
                    onOpenFlags = { viewModel.setOverlay(ActiveOverlay.FLAGS) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.FLAGS -> FlagsDebugScreen(
                    settings = settings,
                    liveWebViews = viewModel.webViewPool.liveCount(),
                    adblockManager = viewModel.adblockManager,
                    onUpdateSettings = { t -> viewModel.updateSettings(t) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.SETTINGS) },
                )
                else -> Unit
            }
        }

        val siteInfoHost = activeTab.displayDomain
        val siteInfoVisible = state.overlay == ActiveOverlay.SITE_INFO
        val siteInfoBlockedCount = if (siteInfoVisible) {
            remember(activeTab.id, siteInfoVisible) { viewModel.blockedCountForActiveTab() }
        } else 0
        val siteInfoRecentBlocked = if (siteInfoVisible) {
            remember(activeTab.id, siteInfoVisible) { viewModel.recentBlockedForActiveTab() }
        } else emptyList()
        val siteInfoRuleCount = if (siteInfoVisible) {
            remember(siteInfoHost, siteInfoVisible) { viewModel.getElementRulesForHostSync(siteInfoHost).size }
        } else 0
        val siteInfoRelaxed = if (siteInfoVisible) {
            remember(siteInfoHost, siteInfoVisible) { viewModel.isCurrentSiteRelaxed() }
        } else false
        SiteInfoSheet(
            visible = siteInfoVisible,
            host = siteInfoHost,
            isHttps = activeTab.isSecure,
            blockedCount = siteInfoBlockedCount,
            recentBlocked = siteInfoRecentBlocked,
            userRuleCount = siteInfoRuleCount,
            isRelaxed = siteInfoRelaxed,
            onToggleRelaxation = { viewModel.toggleSiteRelaxationForCurrentSite() },
            onOpenPicker = { viewModel.setOverlay(ActiveOverlay.NONE); viewModel.startElementPicker() },
            onOpenZapper = { viewModel.setOverlay(ActiveOverlay.NONE); viewModel.startElementZapper() },
            onOpenUnpicker = { viewModel.setOverlay(ActiveOverlay.NONE); viewModel.startElementUnpicker() },
            onClearUserRules = { viewModel.clearElementRulesForCurrentSite() },
            onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
        )

        BrowserDialogsHost(
            permission = state.pendingPermission,
            jsDialog = state.pendingJsDialog,
            sslError = state.pendingSslError,
            externalApp = state.pendingExternalApp,
            onClearPermission = { viewModel.setPermissionPrompt(null) },
            onClearJsDialog = { viewModel.setJsDialog(null) },
            onClearSslError = { viewModel.setSslError(null) },
            onClearExternalApp = { viewModel.setExternalAppPrompt(null) },
        )

        ImageContextMenu(
            imageUrl = state.pendingImageContextUrl,
            onDismiss = { viewModel.dismissImageContextMenu() },
            onShare = { url -> viewModel.shareImage(url) },
            onCopy = { url -> viewModel.copyImage(url) },
            onDownload = { url -> viewModel.downloadImage(url) },
        )

        InAppUpdateDialogHost(
            updateState = state.updateState,
            onStartDownload = { viewModel.startInAppUpdateDownload() },
            onInstallReady = { viewModel.installReadyUpdate() },
            onOpenReleasePage = { url ->
                viewModel.dismissUpdateDialog()
                viewModel.openNewTab(url)
            },
            onDismiss = { viewModel.dismissUpdateDialog() },
        )

        var inFlightDownloadIds by remember { mutableStateOf(emptySet<Long>()) }
        var lingeringDownloadIds by remember { mutableStateOf(emptySet<Long>()) }
        LaunchedEffect(downloads) {
            val currentInFlight = downloads
                .filter { it.status == "downloading" || it.status == "queued" }
                .map { it.id }
                .toSet()
            val newlyFinished = downloads
                .filter { it.id in inFlightDownloadIds && it.status != "downloading" && it.status != "queued" }
                .map { it.id }
                .toSet()
            inFlightDownloadIds = currentInFlight
            if (newlyFinished.isNotEmpty()) {
                lingeringDownloadIds = lingeringDownloadIds + newlyFinished
                scope.launch {
                    kotlinx.coroutines.delay(1800L)
                    lingeringDownloadIds = lingeringDownloadIds - newlyFinished
                }
            }
        }
        val activeDownloads = remember(downloads, lingeringDownloadIds) {
            downloads.filter {
                it.status == "downloading" || it.status == "queued" || it.id in lingeringDownloadIds
            }
        }
        val baseLiftBottom = if (activeTab.isNewTab || settings.addressBarPosition == AddressBarPosition.BOTTOM || state.overlay == ActiveOverlay.TABS) 72.dp else 0.dp
        if (!state.isInPipMode) {
            DownloadProgressPillHost(
                activeDownloads = activeDownloads,
                onClick = { viewModel.setOverlay(ActiveOverlay.DOWNLOADS) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = baseLiftBottom),
            )

            val toastLiftBottom = if (activeDownloads.isNotEmpty()) baseLiftBottom + 66.dp else baseLiftBottom
            SereneGlassToastHost(
                toast = state.toast,
                onDismiss = { viewModel.dismissToast() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = toastLiftBottom),
            )
        }
    }
}
