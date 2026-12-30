package dev.purpose.serenade.data.search

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlTrackingCleanerTest {

    @Test
    fun stripsUtmAndClickIdParameters() {
        val input = "https://site.invalid/article?id=42&utm_source=feed&fbclid=abc123&page=2&yclid=xyz"
        val expected = "https://site.invalid/article?id=42&page=2"
        assertEquals(expected, UrlTrackingCleaner.clean(input))
    }

    @Test
    fun removesQuestionMarkWhenOnlyTrackingParamsPresent() {
        val input = "https://site.invalid/post?utm_medium=email&gclid=123#section"
        val expected = "https://site.invalid/post#section"
        assertEquals(expected, UrlTrackingCleaner.clean(input))
    }

    @Test
    fun leavesCleanAndNonHttpUrlsUnchanged() {
        val clean = "https://site.invalid/search?q=serenade&lang=en"
        assertEquals(clean, UrlTrackingCleaner.clean(clean))

        val about = "about:blank?utm_source=test"
        assertEquals(about, UrlTrackingCleaner.clean(about))
    }
}
