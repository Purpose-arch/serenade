package dev.purpose.serenade.engine

import android.net.http.SslError
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * SSL error classification and duplicate-prompt guard modeled on
 * `.ref/einkbro/.../WebViewSslHandler.kt`.
 *
 * - Never allows silent proceed on SSL errors.
 * - Immediately cancels subresource SSL errors whose host differs from the main frame.
 * - Suppresses duplicate prompts for the same host within the cooldown window.
 */
class WebViewSslPolicy(
    private val promptCooldownMs: Long = DEFAULT_COOLDOWN_MS,
) {
    private val lastPromptAtMs = ConcurrentHashMap<String, Long>()

    enum class Action {
        CANCEL_SUBRESOURCE,
        CANCEL_DUPLICATE,
        PROMPT_USER,
    }

    fun decide(
        errorHost: String,
        mainFrameHost: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Action {
        val err = errorHost.lowercase(Locale.ROOT).trim()
        val main = mainFrameHost.lowercase(Locale.ROOT).trim()
        if (err.isNotEmpty() && main.isNotEmpty() && err != main) {
            return Action.CANCEL_SUBRESOURCE
        }
        val key = err.ifEmpty { main }
        if (key.isNotEmpty()) {
            if (lastPromptAtMs.size > MAX_TRACKED_HOSTS) {
                lastPromptAtMs.entries.removeIf { nowMs - it.value >= promptCooldownMs }
                if (lastPromptAtMs.size > MAX_TRACKED_HOSTS) {
                    lastPromptAtMs.clear()
                }
            }
            var shouldPrompt = false
            lastPromptAtMs.compute(key) { _, prev ->
                if (prev != null && nowMs - prev < promptCooldownMs) {
                    shouldPrompt = false
                    prev
                } else {
                    shouldPrompt = true
                    nowMs
                }
            }
            if (!shouldPrompt) return Action.CANCEL_DUPLICATE
        }
        return Action.PROMPT_USER
    }

    fun clearHost(host: String) {
        lastPromptAtMs.remove(host.lowercase(Locale.ROOT).trim())
    }

    fun describeError(primaryError: Int): String = when (primaryError) {
        SslError.SSL_EXPIRED -> "certificate expired"
        SslError.SSL_IDMISMATCH -> "hostname mismatch"
        SslError.SSL_UNTRUSTED -> "untrusted certificate authority"
        SslError.SSL_NOTYETVALID -> "certificate not yet valid"
        SslError.SSL_DATE_INVALID -> "certificate date invalid"
        else -> "ssl connection error"
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 10_000L
        private const val MAX_TRACKED_HOSTS = 256
    }
}
