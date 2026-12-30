package dev.purpose.serenade.data.search

import dev.purpose.serenade.data.db.BookmarkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkHtmlCodecTest {

    @Test
    fun roundTripsBookmarksThroughNetscapeHtml() {
        val items = listOf(
            BookmarkEntity(url = "https://site.invalid/docs", title = "Docs & Guides", host = "site.invalid", createdAt = 1_700_000_000_000L),
            BookmarkEntity(url = "https://news.invalid/feed", title = "Daily News", host = "news.invalid", createdAt = 1_700_000_100_000L),
        )
        val html = BookmarkHtmlCodec.export(items)
        assertTrue(html.contains("NETSCAPE-Bookmark-file-1"))
        val parsed = BookmarkHtmlCodec.import(html)
        assertEquals(2, parsed.size)
        assertEquals("https://site.invalid/docs" to "Docs & Guides", parsed[0])
        assertEquals("https://news.invalid/feed" to "Daily News", parsed[1])
    }

    @Test
    fun ignoresUnsafeSchemesOnImport() {
        val html = """
            <DL><p>
              <DT><A HREF="javascript:alert(1)">Bad</A>
              <DT><A HREF="https://safe.invalid/">Safe</A>
            </DL><p>
        """.trimIndent()
        val parsed = BookmarkHtmlCodec.import(html)
        assertEquals(1, parsed.size)
        assertEquals("https://safe.invalid/" to "Safe", parsed[0])
    }
}
