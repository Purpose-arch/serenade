package dev.purpose.serenade.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionCombinerTest {

    @Test
    fun `ranks bookmarks ahead of history and deduplicates urls`() {
        val merged = SuggestionCombiner.merge(
            query = "notes",
            bookmarks = listOf("My Notes" to "https://notes.test/home"),
            history = listOf(
                "My Notes" to "https://notes.test/home",
                "Old Notes Archive" to "https://archive.test/notes",
            ),
            remoteSuggestions = listOf("notes app"),
            remoteEnabled = false,
        )
        assertEquals(2, merged.size)
        assertEquals(OmniboxSuggestion.Source.BOOKMARK, merged[0].source)
        assertEquals(OmniboxSuggestion.Source.HISTORY, merged[1].source)
    }

    @Test
    fun `includes remote suggestions only when opted in`() {
        val withRemote = SuggestionCombiner.merge(
            query = "kotlin",
            bookmarks = emptyList(),
            history = emptyList(),
            remoteSuggestions = listOf("kotlin coroutines"),
            remoteEnabled = true,
        )
        assertEquals(1, withRemote.size)
        assertEquals(OmniboxSuggestion.Source.REMOTE, withRemote[0].source)
        assertTrue(SuggestionCombiner.merge("  ", emptyList(), emptyList()).isEmpty())
    }
}
