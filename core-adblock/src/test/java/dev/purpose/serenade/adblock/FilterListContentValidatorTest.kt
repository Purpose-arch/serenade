package dev.purpose.serenade.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListContentValidatorTest {

    @Test
    fun rejectsHtmlErrorPage() {
        val html = "<!DOCTYPE html><html><head><title>404</title></head><body>Not Found</body></html>"
        val res = FilterListContentValidator.validate(html)
        assertFalse(res.valid)
        assertEquals(0, res.ruleCount)
    }

    @Test
    fun rejectsEmptyOrCommentOnlyList() {
        assertFalse(FilterListContentValidator.validate("   \n\n").valid)
        assertFalse(FilterListContentValidator.validate("! Just a comment\n[Adblock Plus 2.0]").valid)
    }

    @Test
    fun acceptsValidFilterListAndExtractsMetadata() {
        val list = listOf(
            "! Title: Local Test List",
            "! Version: 2026.12.30",
            "! Expires: 4 days",
            "[Adblock Plus 2.0]",
            "||ads.local.invalid^",
            "||tracker.local.invalid^",
            "site.invalid##.banner",
        ).joinToString("\n")
        val res = FilterListContentValidator.validate(list)
        assertTrue(res.valid)
        assertEquals(3, res.ruleCount)
        assertEquals("Local Test List", res.title)
        assertEquals("2026.12.30", res.version)
        assertEquals("4 days", res.expires)
    }
}
