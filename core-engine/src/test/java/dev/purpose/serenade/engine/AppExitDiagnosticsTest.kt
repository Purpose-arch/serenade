package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppExitDiagnosticsTest {
    @Test
    fun sanitizeText_redactsUrlsAndSensitiveTokens() {
        val raw = "Crash while loading https://example.com/path?token=abc123 Cookie: sid=xyz Authorization=Bearer99"
        val cleaned = AppExitDiagnostics.sanitizeText(raw)
        assertFalse(cleaned.contains("example.com"))
        assertFalse(cleaned.contains("abc123"))
        assertFalse(cleaned.contains("xyz"))
        assertFalse(cleaned.contains("Bearer99"))
        assertTrue(cleaned.contains("[redacted-url]"))
        assertTrue(cleaned.contains("[redacted]"))
    }

    @Test
    fun sanitizeText_truncatesOverlongDescriptions() {
        val raw = "x".repeat(1200)
        assertEquals(512, AppExitDiagnostics.sanitizeText(raw).length)
    }

    @Test
    fun formatExportReport_handlesEmptyList() {
        val report = AppExitDiagnostics.formatExportReport(emptyList(), "0.1.0-beta.59")
        assertTrue(report.contains("app_version=0.1.0-beta.59"))
        assertTrue(report.contains("count=0"))
    }
}
