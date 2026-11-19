package com.example.dentalonemovil.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionStoreTest {
    private val patient = "507f1f77bcf86cd799439011"
    private var now = 100L
    private val store = SessionStore { now }

    @Test fun newProcessRequiresLogin() {
        assertNull(store.accountId())
        assertEquals(0L, store.remainingMillis())
    }

    @Test fun sessionExpiresWithoutExtendingOnRead() {
        store.start(patient, 1000)
        now = 1099
        assertEquals(patient, store.accountId())
        assertEquals(1L, store.remainingMillis())
        now = 1100
        assertNull(store.accountId())
    }

    @Test fun logoutClearsThePreviousAccount() {
        store.start(patient, 1000)
        store.clear()
        assertNull(store.accountId())
        val anotherPatient = "507f1f77bcf86cd799439012"
        store.start(anotherPatient, 1000)
        assertEquals(anotherPatient, store.accountId())
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesInvalidAccountId() {
        store.start("invalid", 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesExcessiveLifetime() {
        store.start(patient, SessionStore.MAX_SESSION_MILLIS + 1)
    }
}
