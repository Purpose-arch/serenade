package dev.purpose.serenade.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CosmeticScriptInstallerTest {
    @Test
    fun rejectsUnsafeSelectors() {
        assertTrue(CosmeticScriptInstaller.isSafeSelector(".ad-banner"))
        assertTrue(CosmeticScriptInstaller.isSafeSelector("div[data-ad='1']"))
        assertFalse(CosmeticScriptInstaller.isSafeSelector(""))
        assertFalse(CosmeticScriptInstaller.isSafeSelector("body{display:none}"))
        assertFalse(CosmeticScriptInstaller.isSafeSelector(".x;color:red"))
        assertFalse(CosmeticScriptInstaller.isSafeSelector(".x/*comment*/"))
    }
}
