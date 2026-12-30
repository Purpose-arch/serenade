package dev.purpose.serenade.data.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElementRuleManagerTest {

    @Test
    fun `supports crud search and ublock format import export`() {
        val manager = ElementRuleManager()
        assertNull(manager.add("site.test", ".bad { display: none }"))
        val r = manager.add("site.test", ".banner")
        assertNotNull(r)
        assertTrue(manager.updateSelector(r!!.id, ".promo-banner"))
        assertEquals(1, manager.list("promo").size)

        val imported = manager.importText(
            """
            ! comment line
            news.test##.cookie-wall
            blog.test##aside.sticky
            """.trimIndent(),
        )
        assertEquals(2, imported)
        assertEquals(3, manager.groupedByDomain().size)
        assertTrue(manager.setEnabled(r.id, false))
        val exported = manager.exportText()
        assertTrue(exported.contains("news.test##.cookie-wall"))
        assertTrue(!exported.contains(".promo-banner"))
    }
}
