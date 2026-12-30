package dev.purpose.serenade.ui.controllers

import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError
import dev.purpose.serenade.ui.PendingExternalAppPrompt
import java.util.ArrayDeque

/**
 * Serializes concurrent browser prompts (permissions, JS dialogs, SSL errors, external app offers)
 * so one prompt never silently overwrites another before the user answers it.
 */
class BrowserDialogQueue {
    sealed interface Entry {
        data class Permission(val prompt: PendingPermissionPrompt) : Entry
        data class JsDialog(val dialog: PendingJsDialog) : Entry
        data class SslError(val error: PendingSslError) : Entry
        data class ExternalApp(val prompt: PendingExternalAppPrompt) : Entry
    }

    private val queue = ArrayDeque<Entry>()
    private var active: Entry? = null

    @Synchronized
    fun enqueue(entry: Entry): Entry {
        if (active == null) {
            active = entry
        } else {
            queue.addLast(entry)
        }
        return active!!
    }

    @Synchronized
    fun current(): Entry? = active

    @Synchronized
    fun dismissActive(): Entry? {
        active = if (queue.isNotEmpty()) queue.removeFirst() else null
        return active
    }

    @Synchronized
    fun clear() {
        queue.clear()
        active = null
    }
}
