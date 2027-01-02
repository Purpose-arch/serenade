package dev.purpose.serenade.data.search

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Resolves user omnibox input into a navigable URL.
 * - Default search: Google without AI blocks (`udm=14`)
 * - Built-in bangs: `!g`, `!yt`, `!gh`, `!w`
 * - HTTPS-Only upgrade for non-LAN HTTP hosts
 */
object SearchResolver {
    const val NEW_TAB_URL = "serenade://newtab"
    const val FLAGS_URL = "serenade://flags"

    private const val GOOGLE_SEARCH = "https://www.google.com/search?q=%s&udm=14"
    private const val YOUTUBE_SEARCH = "https://www.youtube.com/results?search_query=%s"
    private const val GITHUB_SEARCH = "https://github.com/search?q=%s"
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun resolve(rawInput: String, appLanguage: String = "ru", httpsOnly: Boolean = true): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return NEW_TAB_URL
        if (trimmed.startsWith("serenade://", ignoreCase = true)) return trimmed.lowercase(Locale.ROOT)

        // Built-in bangs
        if (trimmed.startsWith("!")) {
            val parts = trimmed.split(WHITESPACE_REGEX, limit = 2)
            val bang = parts[0].lowercase(Locale.ROOT)
            val query = parts.getOrNull(1).orEmpty().trim()
            if (query.isNotEmpty()) {
                val encoded = encode(query)
                return when (bang) {
                    "!g" -> GOOGLE_SEARCH.format(encoded)
                    "!yt" -> YOUTUBE_SEARCH.format(encoded)
                    "!gh" -> GITHUB_SEARCH.format(encoded)
                    "!w" -> {
                        val wikiLang = if (appLanguage.startsWith("ru", ignoreCase = true)) "ru" else "en"
                        "https://$wikiLang.wikipedia.org/w/index.php?search=$encoded"
                    }
                    else -> GOOGLE_SEARCH.format(encode(trimmed))
                }
            }
        }

        // Explicit scheme
        if (trimmed.startsWith("https://", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            return if (httpsOnly) maybeUpgradeHttps(trimmed) else trimmed
        }
        if (trimmed.equals("about:blank", ignoreCase = true)) return "about:blank"

        // Hostname / IP heuristic
        val hasSpaces = trimmed.any { it.isWhitespace() }
        val hostPart = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostOnly = if (hostPart.startsWith("[")) {
            hostPart.substringBefore(']') + "]"
        } else {
            hostPart.substringBefore(':')
        }
        val looksLikeHost = !hasSpaces && (
            trimmed.startsWith("localhost", ignoreCase = true) ||
                isIpAddress(hostOnly) ||
                (hostOnly.contains('.') && !hostOnly.startsWith('.') && !hostOnly.endsWith('.'))
            )
        if (looksLikeHost) {
            val scheme = if (!httpsOnly || isLocalOrLanHost(hostOnly)) "http://" else "https://"
            return scheme + trimmed
        }

        return GOOGLE_SEARCH.format(encode(trimmed))
    }

    fun maybeUpgradeHttps(url: String): String {
        if (!url.startsWith("http://", ignoreCase = true)) return url
        val host = extractHost(url) ?: return url
        if (isLocalOrLanHost(host)) return url
        return "https://" + url.substring(7)
    }

    fun extractHost(url: String): String? {
        val parsed = runCatching { URI(url).host }.getOrNull()
        if (!parsed.isNullOrBlank()) {
            return parsed.lowercase(Locale.ROOT).removePrefix("www.")
        }
        // Fallback for URLs with unencoded characters where URI() throws.
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val rawHost = if (authority.startsWith("[")) {
            authority.substringBefore(']') + "]"
        } else {
            authority.substringBefore(':')
        }
        return rawHost.takeIf { it.isNotBlank() }?.lowercase(Locale.ROOT)?.removePrefix("www.")
    }

    fun extractDisplayDomain(url: String): String {
        if (url == NEW_TAB_URL || url.isBlank()) return ""
        if (url == FLAGS_URL) return "serenade://flags"
        return extractHost(url) ?: url.removePrefix("https://").removePrefix("http://").substringBefore('/')
    }

    fun isLocalOrLanHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removeSurrounding("[", "]")
        if (h == "localhost" || h == "127.0.0.1" || h == "0.0.0.0" || h == "::1" || h.endsWith(".local")) return true
        // IPv6 link-local (fe80::/10) and unique local addresses (fc00::/7)
        if (h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) {
            if (h.contains(':')) return true
        }
        val octets = h.split('.')
        if (octets.size == 4) {
            val a = octets[0].toIntOrNull() ?: return false
            val b = octets[1].toIntOrNull() ?: return false
            if (a == 10 || a == 127 || a == 0) return true
            if (a == 192 && b == 168) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
        }
        return false
    }

    private fun isIpAddress(candidate: String): Boolean {
        val parts = candidate.split('.')
        if (parts.size != 4) return false
        return parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    }

    private fun encode(text: String): String =
        URLEncoder.encode(text, StandardCharsets.UTF_8.name())
}
