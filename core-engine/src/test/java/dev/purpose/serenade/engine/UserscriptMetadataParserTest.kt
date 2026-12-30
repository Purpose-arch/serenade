package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class UserscriptMetadataParserTest {

    @Test
    fun parsesStandardUserscriptHeader() {
        val source = """
            // ==UserScript==
            // @name        Clean UI
            // @version     1.2.3
            // @run-at      document-start
            // @match       *://*.site.invalid/*
            // @exclude     *://admin.site.invalid/*
            // @grant       GM_addStyle
            // @connect     api.site.invalid
            // ==/UserScript==
            console.log('hi');
        """.trimIndent()
        val meta = UserscriptMetadataParser.parse(source)
        assertEquals("Clean UI", meta.name)
        assertEquals("1.2.3", meta.version)
        assertEquals("document-start", meta.runAt)
        assertEquals(listOf("*://*.site.invalid/*"), meta.matches)
        assertEquals(listOf("*://admin.site.invalid/*"), meta.excludes)
        assertEquals(listOf("GM_addStyle"), meta.grants)
        assertEquals(listOf("api.site.invalid"), meta.connects)
    }
}
