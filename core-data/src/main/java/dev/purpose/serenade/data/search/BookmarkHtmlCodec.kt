package dev.purpose.serenade.data.search

import dev.purpose.serenade.data.db.BookmarkEntity

/**
 * Standard Netscape Bookmark HTML format importer/exporter (flat list, no folders).
 */
object BookmarkHtmlCodec {
    private val LINK_REGEX = Regex(
        """<A\s+[^>]*HREF="([^"]+)"[^>]*>(.*?)</A>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun export(bookmarks: List<BookmarkEntity>): String = buildString {
        appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
        appendLine("<!-- This is an automatically generated file. -->")
        appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
        appendLine("<TITLE>Bookmarks</TITLE>")
        appendLine("<H1>Bookmarks</H1>")
        appendLine("<DL><p>")
        for (b in bookmarks) {
            val safeUrl = escapeAttr(b.url)
            val safeTitle = escapeHtml(b.title.ifBlank { b.url })
            val addedSec = (b.createdAt / 1000L).coerceAtLeast(0L)
            appendLine("    <DT><A HREF=\"$safeUrl\" ADD_DATE=\"$addedSec\">$safeTitle</A>")
        }
        appendLine("</DL><p>")
    }

    fun import(html: String): List<Pair<String, String>> {
        val results = mutableListOf<Pair<String, String>>()
        val seen = HashSet<String>()
        for (match in LINK_REGEX.findAll(html)) {
            val url = unescapeHtml(match.groupValues[1]).trim()
            if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
                continue
            }
            if (!seen.add(url)) continue
            val title = unescapeHtml(match.groupValues[2].replace(Regex("<[^>]+>"), "")).trim()
                .ifBlank { url }
            results.add(url to title)
        }
        return results
    }

    private fun escapeAttr(s: String): String =
        s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun unescapeHtml(s: String): String =
        s.replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
}
