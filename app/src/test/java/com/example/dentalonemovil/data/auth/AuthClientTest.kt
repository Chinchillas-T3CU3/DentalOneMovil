package com.example.dentalonemovil.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AuthClientTest {
    private val account = "507f1f77bcf86cd799439011"
    private val anotherAccount = "507f1f77bcf86cd799439012"

    private fun tokenFor(expires: Long, subject: String = account, email: String? = null): String {
        val emailField = if (email != null) ""","email":"$email"""" else ""
        val body = """{"exp":$expires,"user":{"id":"$subject"$emailField}}"""
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString(body.toByteArray())
        return "header.$claims.signature"
    }

    private fun reply(
        expires: Long,
        subject: String = account,
        nombre: String? = "Juan",
        email: String? = "juan@dentalone.mx",
        numcel: String? = "5512345678",
        patientType: String? = "returning",
        canPayAtClinic: Boolean = true,
    ): String {
        val token = tokenFor(expires, subject)
        val nombreJson = if (nombre == null) "null" else "\"$nombre\""
        val emailJson = if (email == null) "null" else "\"$email\""
        val numcelJson = if (numcel == null) "null" else "\"$numcel\""
        val patientTypeJson = if (patientType == null) "null" else "\"$patientType\""
        return """{
            "userId":"$account",
            "token":"$token",
            "nombre":$nombreJson,
            "email":$emailJson,
            "numcel":$numcelJson,
            "patientType":$patientTypeJson,
            "canPayAtClinic":$canPayAtClinic
        }"""
    }

    @Test fun decodesAccountTokenAndProfileFields() {
        val expectedToken = tokenFor(130)
        val decoded = decodeLoginResponse(reply(130), 100)

        assertEquals(
            LoginAccount(
                id = account,
                token = expectedToken,
                validForMillis = 30_000L,
                nombre = "Juan",
                email = "juan@dentalone.mx",
                numcel = "5512345678",
                patientType = "returning",
                canPayAtClinic = true,
            ),
            decoded,
        )
    }

    @Test fun handlesNullNumcelAndPatientTypeWithoutLiteralNull() {
        val decoded = decodeLoginResponse(
            reply(130, numcel = null, patientType = null, canPayAtClinic = false),
            100,
        )

        assertNull(decoded.numcel)
        assertNull(decoded.patientType)
        assertFalse(decoded.canPayAtClinic)
    }

    @Test fun fallsBackToClaimEmailWhenPayloadOmitsEmail() {
        val token = tokenFor(130, email = "claim@dentalone.mx")
        val json = """{"userId":"$account","token":"$token","canPayAtClinic":true}"""

        val decoded = decodeLoginResponse(json, 100)

        assertEquals("claim@dentalone.mx", decoded.email)
        assertTrue(decoded.canPayAtClinic)
    }

    @Test fun clipsLifetimeToOneHour() {
        assertEquals(SessionStore.MAX_SESSION_MILLIS, decodeLoginResponse(reply(10_000), 100).validForMillis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsExpiredResponse() {
        decodeLoginResponse(reply(100), 100)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMismatchedAccount() {
        decodeLoginResponse(reply(130, anotherAccount), 100)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBrokenToken() {
        decodeLoginResponse("""{"userId":"$account","token":"broken"}""", 100)
    }
}
