package dev.purpose.serenade.data.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserProfileTest {
    @Test
    fun mapsProfilesToStableWebViewNames() {
        assertEquals("Default", BrowserProfile.DEFAULT.webViewProfileName)
        assertEquals(BrowserProfile.PRIVATE_PROFILE_NAME, BrowserProfile.PRIVATE.webViewProfileName)
        val work = BrowserProfile.PRESETS.first { it.id == "work" }
        assertTrue(work.webViewProfileName.startsWith("serenade_profile_"))
    }
}
