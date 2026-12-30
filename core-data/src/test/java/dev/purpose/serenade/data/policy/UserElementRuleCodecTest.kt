package dev.purpose.serenade.data.policy

import dev.purpose.serenade.data.db.UserElementRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class UserElementRuleCodecTest {
    @Test
    fun roundTripsUblockFormatAndSkipsUnsafeSelectors() {
        val exported = UserElementRuleCodec.export(
            listOf(
                UserElementRuleEntity(host = "Example.COM", selector = ".banner", createdAt = 1L),
            ),
        )
        val imported = UserElementRuleCodec.import(
            exported + "\n! comment\nbad.example##div{color:red}\n",
        )
        assertEquals(listOf("example.com" to ".banner"), imported)
    }
}
