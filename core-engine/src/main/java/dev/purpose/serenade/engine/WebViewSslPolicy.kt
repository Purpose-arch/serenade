package dev.purpose.serenade.engine

import android.net.http.SslError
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
        val err = errorHost.lowercase().trim()
        val main = mainFrameHost.lowercase().trim()
        if (err.isNotEmpty() && main.isNotEmpty() && err != main) {
            return Action.CANCEL_SUBRESOURCE
        }
        val key = err.ifEmpty { main }
        if (key.isNotEmpty()) {
            val prev = lastPromptAtMs[key]
            if (prev != null && nowMs - prev < promptCooldownMs) {
                return Action.CANCEL_DUPLICATE
            }
            lastPromptAtMs[key] = nowMs
        }
        return Action.PROMPT_USER
    }

    fun clearHost(host: String) {
        lastPromptAtMs.remove(host.lowercase().trim())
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
    }
}
