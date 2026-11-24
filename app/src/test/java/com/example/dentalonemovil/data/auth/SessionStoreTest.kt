package com.example.dentalonemovil.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStoreTest {
    private val patient = "507f1f77bcf86cd799439011"
    private val jwt = "header.payload.signature"
    private var now = 100L
    private val store = SessionStore { now }

    @Test fun newProcessRequiresLogin() {
        assertNull(store.accountId())
        assertNull(store.token())
        assertNull(store.user())
        assertFalse(store.canPayAtClinic())
        assertEquals(0L, store.remainingMillis())
    }

    @Test fun storesProfileAndTokenInMemoryUntilExpiry() {
        store.start(
            accountId = patient.uppercase(),
            token = jwt,
            validForMillis = 1000,
            nombre = "Ana",
            email = "ana@dentalone.mx",
            numcel = "5511223344",
            patientType = "new",
            canPayAtClinic = false,
        )

        now = 1099
        assertEquals(patient, store.accountId())
        assertEquals(patient, store.userId())
        assertEquals(jwt, store.token())
        assertEquals("Ana", store.nombre())
        assertEquals("Ana", store.patientName())
        assertEquals("ana@dentalone.mx", store.email())
        assertEquals("5511223344", store.numcel())
        assertEquals("new", store.patientType())
        assertFalse(store.canPayAtClinic())
        assertEquals(1L, store.remainingMillis())

        store.updateNumcel("5599887766")
        assertEquals("5599887766", store.numcel())

        now = 1100
        assertNull(store.accountId())
        assertNull(store.token())
        assertNull(store.nombre())
        assertNull(store.email())
        assertNull(store.numcel())
        assertNull(store.patientType())
        assertFalse(store.canPayAtClinic())
    }

    @Test fun logoutClearsAllSessionFields() {
        store.start(
            accountId = patient,
            token = jwt,
            validForMillis = 1000,
            nombre = "Ana",
            email = "ana@dentalone.mx",
            numcel = "5511223344",
            patientType = "returning",
            canPayAtClinic = true,
        )
        assertTrue(store.canPayAtClinic())

        store.clear()
        assertNull(store.accountId())
        assertNull(store.token())
        assertNull(store.user())
        assertFalse(store.canPayAtClinic())

        val anotherPatient = "507f1f77bcf86cd799439012"
        store.start(anotherPatient, "other.jwt.token", 1000)
        assertEquals(anotherPatient, store.accountId())
        assertEquals("other.jwt.token", store.token())
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesInvalidAccountId() {
        store.start("invalid", jwt, 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesBlankToken() {
        store.start(patient, "   ", 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesExcessiveLifetime() {
        store.start(patient, jwt, SessionStore.MAX_SESSION_MILLIS + 1)
    }
}
