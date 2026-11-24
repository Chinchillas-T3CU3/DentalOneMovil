package com.example.dentalonemovil.data

import com.example.dentalonemovil.data.auth.session
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

/**
 * Cliente HTTP para comunicar los pagos y su estado con el backend en Render.
 */
class PaymentClient(
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    /**
     * Envía un registro de pago al backend mediante POST.
     * También actualiza el estado de la cita correspondiente a 'Confirmed'.
     */
    fun recordPayment(
        appointment: Appointment,
        cardLast4: String,
        amount: Double = appointment.price
    ): Payment {
        val accountId = session.accountId()
        val token = session.token()
        val now = System.currentTimeMillis()

        val jsonBody = JSONObject().apply {
            if (accountId != null) put("userId", accountId)
            put("appointmentId", appointment.id)
            put("concept", appointment.service)
            put("appointmentDate", appointment.date.toString())
            put("appointmentTime", appointment.time.toString())
            put("amount", amount)
            put("cardLast4", cardLast4)
            put("paidAt", now)
        }

        val responseString = executePostWithFallback(
            paths = listOf(
                "/api/user/payment",
                "/api/user/payments",
                "/api/payments",
                "/api/payment",
                "/api/appointments/${appointment.id}/pay"
            ),
            body = jsonBody,
            token = token
        )

        // Intenta actualizar el estado de la cita en el backend a Confirmed
        updateAppointmentStatus(appointment.id, AppointmentStatus.CONFIRMED, token)

        return parsePayment(
            if (responseString != null) JSONObject(responseString) else JSONObject(),
            fallbackAppointmentId = appointment.id,
            fallbackConcept = appointment.service,
            fallbackDate = appointment.date,
            fallbackTime = appointment.time,
            fallbackAmount = amount,
            fallbackCardLast4 = cardLast4,
            fallbackPaidAt = now
        )
    }

    /**
     * Notifica al backend que el paciente eligió pagar en la clínica.
     * Actualiza el estado de la cita a 'Pending_Clinic_Payment'.
     */
    fun recordPayAtClinic(appointmentId: String): Boolean {
        val token = session.token()
        return updateAppointmentStatus(appointmentId, AppointmentStatus.PENDING_CLINIC_PAYMENT, token)
    }

    /**
     * Obtiene el historial de pagos del usuario desde el backend.
     */
    fun getPayments(): List<Payment> {
        val token = session.token()
        val accountId = session.accountId() ?: return emptyList()

        return try {
            val responseString = executeGetWithFallback(
                paths = listOf(
                    "/api/user/payment",
                    "/api/user/payments",
                    "/api/payments?userId=$accountId",
                    "/api/payments/user/$accountId",
                    "/api/payments",
                    "/api/payment"
                ),
                token = token
            ) ?: return emptyList()

            parsePaymentsList(responseString)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun updateAppointmentStatus(
        appointmentId: String,
        status: AppointmentStatus,
        token: String?
    ): Boolean {
        val endpoints = listOf(
            Pair("PUT", "/api/appointments/$appointmentId"),
            Pair("PATCH", "/api/appointments/$appointmentId"),
            Pair("PUT", "/api/appointment/$appointmentId")
        )

        for ((method, path) in endpoints) {
            try {
                val connection = URL("$baseUrl$path").openConnection() as HttpsURLConnection
                connection.requestMethod = method
                connection.connectTimeout = 8_000
                connection.readTimeout = 15_000
                connection.useCaches = false
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (!token.isNullOrBlank()) {
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("x-auth-token", token)
                }
                val body = JSONObject().put("status", status.apiValue)
                    .toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }

                val code = connection.responseCode
                connection.disconnect()
                if (code in 200..299) return true
            } catch (_: Exception) {
                // Siguiente intento
            }
        }
        return false
    }

    private fun executePostWithFallback(
        paths: List<String>,
        body: JSONObject,
        token: String?
    ): String? {
        for (path in paths) {
            try {
                val connection = URL("$baseUrl$path").openConnection() as HttpsURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 25_000
                connection.useCaches = false
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                if (!token.isNullOrBlank()) {
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("x-auth-token", token)
                }

                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }

                val responseCode = connection.responseCode
                if (responseCode in 200..299) {
                    val result = readResponseBody(connection)
                    connection.disconnect()
                    return result
                }
                connection.disconnect()
            } catch (_: Exception) {
                // Siguiente intento
            }
        }
        return null
    }

    private fun executeGetWithFallback(paths: List<String>, token: String?): String? {
        for (path in paths) {
            try {
                val connection = URL("$baseUrl$path").openConnection() as HttpsURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json")
                if (!token.isNullOrBlank()) {
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("x-auth-token", token)
                }
                val code = connection.responseCode
                if (code in 200..299) {
                    val result = readResponseBody(connection)
                    connection.disconnect()
                    return result
                }
                connection.disconnect()
            } catch (_: Exception) {
                // Intenta con la siguiente ruta
            }
        }
        return null
    }

    private fun readResponseBody(connection: HttpsURLConnection): String {
        val input = connection.inputStream
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(1024)
        while (true) {
            val count = input.read(chunk)
            if (count == -1) break
            output.write(chunk, 0, count)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun parsePayment(
        json: JSONObject,
        fallbackAppointmentId: String = "",
        fallbackConcept: String = "",
        fallbackDate: LocalDate = LocalDate.now(),
        fallbackTime: LocalTime = LocalTime.of(9, 0),
        fallbackAmount: Double = 0.0,
        fallbackCardLast4: String = "****",
        fallbackPaidAt: Long = System.currentTimeMillis()
    ): Payment {
        val target = when {
            json.has("payment") -> json.getJSONObject("payment")
            json.has("pago") -> json.getJSONObject("pago")
            json.has("data") -> json.getJSONObject("data")
            else -> json
        }

        val id = target.optString("_id").ifEmpty {
            target.optString("id", "DO-" + UUID.randomUUID().toString().take(8).uppercase())
        }

        val dateStr = target.optString("appointmentDate")
        val timeStr = target.optString("appointmentTime")

        val date: LocalDate = runCatching { LocalDate.parse(dateStr.take(10)) }
            .getOrNull() ?: fallbackDate

        val time: LocalTime = runCatching { LocalTime.parse(timeStr.take(5)) }
            .getOrNull() ?: fallbackTime

        return Payment(
            id = id,
            appointmentId = target.optString("appointmentId", fallbackAppointmentId),
            concept = target.optString("concept", fallbackConcept),
            appointmentDate = date,
            appointmentTime = time,
            amount = target.optDouble("amount", fallbackAmount),
            paidAt = target.optLong("paidAt", fallbackPaidAt),
            paymentMethod = target.optString("paymentMethod").ifBlank { Payment.DEFAULT_METHOD },
        )
    }

    private fun parsePaymentsList(responseText: String): List<Payment> {
        val trimmed = responseText.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            when {
                obj.has("payments") -> obj.getJSONArray("payments")
                obj.has("pagos") -> obj.getJSONArray("pagos")
                obj.has("data") -> obj.getJSONArray("data")
                else -> return emptyList()
            }
        }

        val list = mutableListOf<Payment>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            list.add(parsePayment(item))
        }
        return list
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://fp-seminario-sc-i-and-ii.onrender.com"
    }
}
