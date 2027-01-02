package dev.purpose.serenade.engine

import java.net.URI
import java.util.Locale

/**
 * Pure origin-matching helper for Android Autofill / Credential Manager integration.
 * Never persists raw credentials; matches HTTPS origins strictly before suggesting autofill.
 */
object AutofillCredentialHelper {
    fun normalizedOrigin(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        if (host.isEmpty()) return null
        val port = uri.port
        return if (port in listOf(-1, 443)) "https://$host" else "https://$host:$port"
    }

    fun isSameOriginAllowed(pageUrl: String?, credentialOrigin: String?): Boolean {
        val page = normalizedOrigin(pageUrl) ?: return false
        val cred = normalizedOrigin(credentialOrigin) ?: return false
        return page == cred
    }
}
