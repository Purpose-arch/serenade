package dev.purpose.serenade.engine

/**
 * Deterministic priority resolver for Android 14–16 Predictive Back gestures.
 * Orders overlays above navigation history so back gestures always dismiss the
 * topmost active UI layer before navigating WebView history or exiting.
 */
enum class BackTarget {
    EXIT_ELEMENT_PICKER,
    CLOSE_FIND_BAR,
    CLOSE_ACTIVE_SHEET,
    CLOSE_TAB_SWITCHER,
    WEBVIEW_GO_BACK,
    EXIT_APP,
}

data class BackNavigationSnapshot(
    val isPickerActive: Boolean = false,
    val isFindBarOpen: Boolean = false,
    val isSheetOpen: Boolean = false,
    val isTabSwitcherOpen: Boolean = false,
    val canWebViewGoBack: Boolean = false,
)

object PredictiveBackCoordinator {
    fun resolve(state: BackNavigationSnapshot): BackTarget = when {
        state.isPickerActive -> BackTarget.EXIT_ELEMENT_PICKER
        state.isFindBarOpen -> BackTarget.CLOSE_FIND_BAR
        state.isSheetOpen -> BackTarget.CLOSE_ACTIVE_SHEET
        state.isTabSwitcherOpen -> BackTarget.CLOSE_TAB_SWITCHER
        state.canWebViewGoBack -> BackTarget.WEBVIEW_GO_BACK
        else -> BackTarget.EXIT_APP
    }

    fun shouldShowExitPreview(state: BackNavigationSnapshot): Boolean =
        resolve(state) == BackTarget.EXIT_APP
}
