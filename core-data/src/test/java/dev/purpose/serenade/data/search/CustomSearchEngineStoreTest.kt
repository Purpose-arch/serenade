package dev.purpose.serenade.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomSearchEngineStoreTest {

    @Test
    fun `validates url template and resolves custom bangs`() {
        val store = CustomSearchEngineStore()
        assertFalse(store.addOrUpdateEngine(CustomSearchEngine("bad", "Bad", "https://no-placeholder.test/")))
        assertTrue(store.addOrUpdateEngine(CustomSearchEngine("custom", "Custom", "https://search.example.test/?q=%s")))
        store.activeEngineId = "custom"
        assertEquals("https://search.example.test/?q=hello", store.activeEngine()?.formatUrl("hello"))

        assertTrue(store.setBang("!docs", "https://docs.example.test/?q=%s"))
        assertEquals("https://docs.example.test/?q=flow%20api", store.resolveBang("!docs flow api") { it.replace(" ", "%20") })
        assertNull(store.resolveBang("!unknown query") { it })
    }
}
