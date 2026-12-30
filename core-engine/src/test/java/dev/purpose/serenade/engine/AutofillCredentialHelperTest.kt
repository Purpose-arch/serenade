package dev.purpose.serenade.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillCredentialHelperTest {

    @Test
    fun `allows autofill only on matching https origins`() {
        assertTrue(AutofillCredentialHelper.isSameOriginAllowed("https://auth.test/login", "https://auth.test"))
        assertFalse(AutofillCredentialHelper.isSameOriginAllowed("http://auth.test/login", "https://auth.test"))
        assertFalse(AutofillCredentialHelper.isSameOriginAllowed("https://evil.test/login", "https://auth.test"))
    }
}
