package dev.purpose.serenade.data.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SitePermissionStoreTest {
    @Test
    fun storesAndRevokesPerHostPermissions() {
        val store = SitePermissionStore()
        store.set("Example.COM", SitePermissionType.CAMERA, SitePermissionDecision.ALLOW)
        store.set("example.com", SitePermissionType.GEOLOCATION, SitePermissionDecision.DENY)
        assertEquals(SitePermissionDecision.ALLOW, store.get("example.com", SitePermissionType.CAMERA))
        assertEquals(2, store.listForHost("example.com").size)
        store.revokeAllForHost("example.com")
        assertTrue(store.listForHost("example.com").isEmpty())
        assertEquals(SitePermissionDecision.ASK, store.get("example.com", SitePermissionType.CAMERA))
    }
}
