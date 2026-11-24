package com.example.dentalonemovil.data.auth

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class AuthClientTest {
    private val account = "507f1f77bcf86cd799439011"
    private val anotherAccount = "507f1f77bcf86cd799439012"

    private fun reply(expires: Long, subject: String = account): String {
        val body = """{"exp":$expires,"user":{"id":"$subject"}}"""
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString(body.toByteArray())
        return """{"userId":"$account","token":"header.$claims.signature"}"""
    }

    @Test fun returnsOnlyAccountAndRemainingLifetime() {
        val result = decodeLoginResponse(reply(130), 100)
        assertEquals(account, result.id)
        assertEquals(30_000L, result.validForMillis)
        org.junit.Assert.assertTrue(result.token.startsWith("header."))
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
