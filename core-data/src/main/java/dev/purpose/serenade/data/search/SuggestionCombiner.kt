package dev.purpose.serenade.data.search

import java.util.Locale

/**
 * Combines local history, bookmarks, and optional opt-in remote suggestions
 * with deterministic relevance ranking (modeled on `ClintBrowser/SuggestionFetcher.kt`).
 */
data class OmniboxSuggestion(
    val title: String,
    val url: String,
    val source: Source,
    val score: Int,
) {
    enum class Source { BOOKMARK, HISTORY, REMOTE }
}

object SuggestionCombiner {
    fun merge(
        query: String,
        bookmarks: List<Pair<String, String>>,
        history: List<Pair<String, String>>,
        remoteSuggestions: List<String> = emptyList(),
        remoteEnabled: Boolean = false,
        maxResults: Int = 8,
    ): List<OmniboxSuggestion> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()

        val seenUrls = HashSet<String>()
        val results = mutableListOf<OmniboxSuggestion>()

        fun scoreMatch(title: String, url: String, base: Int): Int {
            val t = title.lowercase(Locale.ROOT)
            val u = url.lowercase(Locale.ROOT)
            return when {
                u.startsWith(q) || u.contains("://$q") -> base + 40
                t.startsWith(q) -> base + 30
                u.contains(q) -> base + 15
                t.contains(q) -> base + 10
                else -> -1
            }
        }

        for ((title, url) in bookmarks) {
            if (url in seenUrls) continue
            val score = scoreMatch(title, url, base = 100)
            if (score > 0 && seenUrls.add(url)) {
                results.add(OmniboxSuggestion(title, url, OmniboxSuggestion.Source.BOOKMARK, score))
            }
        }
        for ((title, url) in history) {
            if (url in seenUrls) continue
            val score = scoreMatch(title, url, base = 60)
            if (score > 0 && seenUrls.add(url)) {
                results.add(OmniboxSuggestion(title, url, OmniboxSuggestion.Source.HISTORY, score))
            }
        }
        if (remoteEnabled) {
            for ((idx, text) in remoteSuggestions.withIndex()) {
                val clean = text.trim()
                if (clean.isEmpty() || !seenUrls.add("remote:$clean")) continue
                results.add(
                    OmniboxSuggestion(
                        title = clean,
                        url = clean,
                        source = OmniboxSuggestion.Source.REMOTE,
                        score = (40 - idx).coerceAtLeast(1),
                    ),
                )
            }
        }
        return results.sortedByDescending { it.score }.take(maxResults)
    }
}
