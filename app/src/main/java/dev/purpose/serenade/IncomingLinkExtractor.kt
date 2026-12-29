package dev.purpose.serenade

import android.app.SearchManager
import android.content.Intent

/**
 * Extracts a navigable URL or search query from any incoming Android intent:
 * ACTION_VIEW, ACTION_SEND (shared text from messengers/dictation),
 * ACTION_PROCESS_TEXT (selected text menu), and web/voice search intents.
 */
object IncomingLinkExtractor {
    private const val GMS_SEARCH_ACTION = "com.google.android.gms.actions.SEARCH_ACTION"
    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    fun extract(intent: Intent?): String? {
        if (intent == null) return null
        val raw = when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.dataString?.takeIf { it.isNotBlank() }
                    ?: firstClipText(intent)
            }
            Intent.ACTION_SEND -> {
                val shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    ?: firstClipText(intent)
                extractUrlOrTrimmed(shared)
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                extractUrlOrTrimmed(selected)
            }
            Intent.ACTION_WEB_SEARCH,
            GMS_SEARCH_ACTION,
            -> {
                intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() }
                    ?: extractUrlOrTrimmed(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            }
            else -> null
        }
        return raw?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun firstClipText(intent: Intent): String? {
        val clip = intent.clipData ?: return null
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri?.toString()?.takeIf { it.isNotBlank() }
            if (uri != null) return uri
            val text = item.text?.toString()?.takeIf { it.isNotBlank() }
            if (text != null) return extractUrlOrTrimmed(text)
        }
        return null
    }

    private fun extractUrlOrTrimmed(text: String?): String? {
        val cleaned = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = URL_REGEX.find(cleaned)?.value ?: return cleaned
        return match.trimEnd('.', ',', ';', ')', ']', '>', '\'', '"')
    }
}
