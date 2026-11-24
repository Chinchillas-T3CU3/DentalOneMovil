package com.example.dentalonemovil.data.payments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MercadoPagoClientTest {

    @Test
    fun usesExactLiteralProcessPayEndpointPath() {
        assertEquals("/mercado-pago/proccesPay", MercadoPagoClient.PROCESS_PAY_PATH)
    }

    @Test
    fun buildsExactPreferencePayloadForBackend() {
        val payload = MercadoPagoClient.buildPreferencePayload(
            title = "Cita de valoración",
            price = 950.0,
            name = "Juan",
            lastname = "Pérez López",
            email = "juan@dentalone.mx",
            idUser = "507f1f77bcf86cd799439011",
            appointmentId = "6743abc1234567890abcdef1",
        )

        assertEquals("Cita de valoración", payload.getString("title"))
        assertEquals(950.0, payload.getDouble("price"), 0.001)
        assertEquals("Juan", payload.getString("name"))
        assertEquals("Pérez López", payload.getString("lastname"))
        assertEquals("juan@dentalone.mx", payload.getString("email"))
        assertEquals("507f1f77bcf86cd799439011", payload.getString("idUser"))
        assertEquals("6743abc1234567890abcdef1", payload.getString("appointmentId"))
    }

    @Test
    fun splitsFullNameCleanlyIntoNameAndLastname() {
        assertEquals("" to "", MercadoPagoClient.splitName("   "))
        assertEquals("Juan" to "", MercadoPagoClient.splitName("Juan"))
        assertEquals("Juan" to "Pérez López", MercadoPagoClient.splitName("  Juan   Pérez  López "))
    }

    @Test
    fun parsesValidPreferenceResponse() {
        val response = """{
            "id": "3387439025-pref-1234",
            "init_point": "https://www.mercadopago.com.mx/checkout/v1/redirect?pref_id=3387439025-pref-1234"
        }"""

        val preference = MercadoPagoClient.parsePreferenceResponse(response)

        assertEquals("3387439025-pref-1234", preference.id)
        assertEquals(
            "https://www.mercadopago.com.mx/checkout/v1/redirect?pref_id=3387439025-pref-1234",
            preference.initPoint,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHttpsInitPoint() {
        val response = """{
            "id": "3387439025-pref-1234",
            "init_point": "http://www.mercadopago.com.mx/checkout/v1/redirect?pref_id=1234"
        }"""
        MercadoPagoClient.parsePreferenceResponse(response)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingPreferenceId() {
        val response = """{
            "init_point": "https://www.mercadopago.com.mx/checkout/v1/redirect?pref_id=1234"
        }"""
        MercadoPagoClient.parsePreferenceResponse(response)
    }

    @Test
    fun handlesHttp400AlreadyPaidOrCanceledError() {
        val ex = MercadoPagoClient.buildHttpException(
            code = 400,
            errorBody = """{"msg":"Esta cita ya fue pagada o cancelada."}""",
        )

        assertEquals(400, ex.code)
        assertEquals("Esta cita ya fue pagada o cancelada.", ex.serverMessage)
        assertEquals("Esta cita ya fue pagada o cancelada.", ex.message)
    }

    @Test
    fun handlesHttp403UnauthorizedAppointmentError() {
        val ex = MercadoPagoClient.buildHttpException(
            code = 403,
            errorBody = """{"msg":"No tienes permiso para pagar esta cita."}""",
        )

        assertEquals(403, ex.code)
        assertEquals("No tienes permiso para pagar esta cita.", ex.serverMessage)
    }

    @Test
    fun handlesHttp500PlainTextServerErrorAndIgnoresHtmlErrorPages() {
        val plain = MercadoPagoClient.buildHttpException(
            code = 500,
            errorBody = "Error al crear preferencia",
        )
        assertEquals(500, plain.code)
        assertEquals("Error al crear preferencia", plain.serverMessage)

        val html = MercadoPagoClient.buildHttpException(
            code = 500,
            errorBody = "<html><body>502 Bad Gateway</body></html>",
        )
        assertEquals(500, html.code)
        assertNull(html.serverMessage)
        assertEquals("Error HTTP 500 al generar preferencia.", html.message)
    }
}
