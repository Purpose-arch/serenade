package dev.purpose.serenade.ui

import dev.purpose.serenade.data.repository.OmniboxSuggestion
import dev.purpose.serenade.design.components.SereneToastData
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError
import dev.purpose.serenade.ui.components.ExtractedTextBlock
import dev.purpose.serenade.ui.components.InAppUpdateState

enum class ActiveOverlay {
    NONE,
    PRISM_MENU,
    OMNIBOX,
    TABS,
    ARCHIVE,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    TEXT_BLOCKS,
    SETTINGS,
    FLAGS,
    SITE_INFO,
}

data class PendingExternalAppPrompt(
    val appLabel: String,
    val targetSummary: String,
    val onOpen: () -> Unit,
    val onStay: () -> Unit,
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val isPrivateMode: Boolean = false,
    val isInPipMode: Boolean = false,
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val isCurrentBookmarked: Boolean = false,
    val suggestions: List<OmniboxSuggestion> = emptyList(),
    val toast: SereneToastData? = null,
    val pendingPermission: PendingPermissionPrompt? = null,
    val pendingJsDialog: PendingJsDialog? = null,
    val pendingSslError: PendingSslError? = null,
    val pendingExternalApp: PendingExternalAppPrompt? = null,
    val pendingImageContextUrl: String? = null,
    val extractedTextBlocks: List<ExtractedTextBlock> = emptyList(),
    val isExtractingTextBlocks: Boolean = false,
    val isRefreshingFilters: Boolean = false,
    val isCheckingUpdates: Boolean = false,
    val updateState: InAppUpdateState? = null,
) {
    val visibleTabs: List<BrowserTab>
        get() = tabs.filter { it.isPrivate == isPrivateMode }

    val privateTabCount: Int
        get() = tabs.count { it.isPrivate }

    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId }
            ?: visibleTabs.firstOrNull()
            ?: tabs.firstOrNull()
            ?: BrowserTab()
}
