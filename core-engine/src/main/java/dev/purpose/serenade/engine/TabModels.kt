package dev.purpose.serenade.engine

import android.os.Bundle
import dev.purpose.serenade.data.search.SearchResolver
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = SearchResolver.NEW_TAB_URL,
    val title: String = "",
    val dominantColorHex: String = "#000000",
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val isAudioPlaying: Boolean = false,
    val isAudioMuted: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val darkModeOverride: Boolean? = null,
    val isHibernated: Boolean = false,
    val isCrashed: Boolean = false,
    val crashCount: Int = 0,
    val firstCrashAtMs: Long = 0L,
    val savedState: Bundle? = null,
    val lastActiveAtMs: Long = System.currentTimeMillis(),
) {
    val isNewTab: Boolean get() = url == SearchResolver.NEW_TAB_URL || url.isBlank()
    val isFlagsPage: Boolean get() = url == SearchResolver.FLAGS_URL
    val isSecure: Boolean get() = url.startsWith("https://", ignoreCase = true)
    val displayDomain: String get() = SearchResolver.extractDisplayDomain(url)
}

data class PendingPermissionPrompt(
    val id: String = UUID.randomUUID().toString(),
    val origin: String,
    val message: String,
    val onAllow: () -> Unit,
    val onDeny: () -> Unit,
)

sealed interface PendingJsDialog {
    val origin: String

    data class Alert(
        override val origin: String,
        val message: String,
        val onDismiss: () -> Unit,
    ) : PendingJsDialog

    data class Confirm(
        override val origin: String,
        val message: String,
        val onResult: (Boolean) -> Unit,
    ) : PendingJsDialog

    data class Prompt(
        override val origin: String,
        val message: String,
        val defaultValue: String,
        val onResult: (String?) -> Unit,
    ) : PendingJsDialog
}

data class PendingSslError(
    val origin: String,
    val reason: String,
    val onBack: () -> Unit,
    val onProceedOnce: () -> Unit,
)
