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
        val tabId: String?

        data class Permission(
            val prompt: PendingPermissionPrompt,
            override val tabId: String? = null,
        ) : Entry

        data class JsDialog(
            val dialog: PendingJsDialog,
            override val tabId: String? = null,
        ) : Entry

        data class SslError(
            val error: PendingSslError,
            override val tabId: String? = null,
        ) : Entry

        data class ExternalApp(
            val prompt: PendingExternalAppPrompt,
            override val tabId: String? = null,
        ) : Entry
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
    fun removeByTab(tabId: String): Entry? {
        val toCancel = mutableListOf<Entry>()
        queue.removeIf { entry ->
            val match = entry.tabId == tabId
            if (match) toCancel.add(entry)
            match
        }
        if (active?.tabId == tabId) {
            toCancel.add(active!!)
            active = if (queue.isNotEmpty()) queue.removeFirst() else null
        }
        toCancel.forEach(::cancelEntry)
        return active
    }

    @Synchronized
    fun clear() {
        active?.let(::cancelEntry)
        queue.forEach(::cancelEntry)
        queue.clear()
        active = null
    }

    private fun cancelEntry(entry: Entry) {
        runCatching {
            when (entry) {
                is Entry.Permission -> entry.prompt.onDeny()
                is Entry.JsDialog -> when (val d = entry.dialog) {
                    is PendingJsDialog.Alert -> d.onDismiss()
                    is PendingJsDialog.Confirm -> d.onResult(false)
                    is PendingJsDialog.Prompt -> d.onResult(null)
                }
                is Entry.SslError -> entry.error.onBack()
                is Entry.ExternalApp -> entry.prompt.onStay()
            }
        }
    }
}
