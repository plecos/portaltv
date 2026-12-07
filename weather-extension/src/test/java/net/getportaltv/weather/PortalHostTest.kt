package net.getportaltv.weather

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalHostTest {

    @Test
    fun theRealPortalIsTrusted() {
        assertTrue(PortalHost.trusted(listOf("com.portal.tv")) { it == "com.portal.tv" })
    }

    @Test
    fun aCopySignedWithAnotherKeyIsNot() {
        // Same package name, different key: what decides is the signer, never the name.
        assertFalse(PortalHost.trusted(listOf("com.portal.tv")) { false })
    }

    @Test
    fun aSharedUidCountsIfAnyOfItsPackagesIsPortal() {
        assertTrue(PortalHost.trusted(listOf("other.app", "com.portal.tv")) { it == "com.portal.tv" })
    }

    @Test
    fun noPackagesIsNotPortal() {
        assertFalse(PortalHost.trusted(emptyList()) { true })
    }
}
