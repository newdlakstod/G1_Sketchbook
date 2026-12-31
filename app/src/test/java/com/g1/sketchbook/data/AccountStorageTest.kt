package com.g1.sketchbook.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AccountStorageTest {
    @Test
    fun existingAccountKeepsTheOriginalLocation() {
        assertEquals(AccountStorage.LEGACY, AccountStorage.scopeFor("a", legacyOwner = "a"))
    }

    @Test
    fun otherAccountsGetTheirOwnLocation() {
        val b = AccountStorage.scopeFor("b", legacyOwner = "a")
        assertNotEquals(AccountStorage.LEGACY, b)
        assertNotEquals(b, AccountStorage.scopeFor("c", legacyOwner = "a"))
    }

    @Test
    fun beforeAnyAccountIsKnownTheOriginalLocationIsUsed() {
        assertEquals(AccountStorage.LEGACY, AccountStorage.scopeFor(null, null))
    }
}
