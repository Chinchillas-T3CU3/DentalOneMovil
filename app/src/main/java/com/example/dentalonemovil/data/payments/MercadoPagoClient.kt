package com.example.dentalonemovil.data.payments

import com.example.dentalonemovil.BuildConfig
import com.example.dentalonemovil.data.Appointment
import com.example.dentalonemovil.data.auth.session
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class CheckoutPreference(
    val id: String,
    val initPoint: String,
)

class MercadoPagoException(
    message: String,
    val code: Int,
    val serverMessage: String? = null,
) : Exception(message)

/**
 * Cliente HTTPS para generar preferencias de Checkout Pro en el backend de Dental One
 * mediante POST /mercado-pago/proccesPay.
 */
class MercadoPagoClient(
    private val baseUrl: String = BuildConfig.API_BASE_URL.trimEnd('/'),
) {

    fun createPreference(appointment: Appointment): CheckoutPreference {
        val token = requireNotNull(session.token()?.takeIf { it.isNotBlank() }) {
            "La sesión expiró. Inicia sesión nuevamente."
        }
        val userId = requireNotNull(session.userId()?.takeIf { it.isNotBlank() }) {
            "No se encontró el identificador de cuenta."
        }
        val fullName = session.nombre()?.trim().orEmpty()
        val (firstName, lastName) = splitName(fullName)
        val email = session.email()?.trim().orEmpty()

        val payload = buildPreferencePayload(
            title = appointment.service.ifBlank { appointment.reason },
            price = appointment.amountExpected.takeIf { it > 0.0 } ?: appointment.price,
            name = firstName,
            lastname = lastName,
            email = email,
            idUser = userId,
            appointmentId = appointment.id,
        )

        val connection = URL("$baseUrl$PROCESS_PAY_PATH").openConnection() as HttpsURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 45_000
            connection.useCaches = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            connection.setRequestProperty("Authorization", "Bearer $token")

            val body = payload.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw buildHttpException(responseCode, errorBody)
            }

            val responseText = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val chunk = ByteArray(1024)
                while (true) {
                    val count = input.read(chunk)
                    if (count == -1) break
                    require(output.size() + count <= MAX_RESPONSE_BYTES)
                    output.write(chunk, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }

            parsePreferenceResponse(responseText)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val PROCESS_PAY_PATH = "/mercado-pago/proccesPay"
        private const val MAX_RESPONSE_BYTES = 32_768

        internal fun splitName(fullName: String): Pair<String, String> {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "" to ""
                parts.size == 1 -> parts[0] to ""
                else -> parts.first() to parts.drop(1).joinToString(" ")
            }
        }

        internal fun buildPreferencePayload(
            title: String,
            price: Double,
            name: String,
            lastname: String,
            email: String,
            idUser: String,
            appointmentId: String,
        ): JSONObject {
            require(title.isNotBlank()) { "El concepto del pago es obligatorio." }
            require(price > 0.0) { "El monto a cobrar debe ser mayor a cero." }
            require(appointmentId.isNotBlank()) { "El identificador de la cita es obligatorio." }
            return JSONObject()
                .put("title", title)
                .put("price", price)
                .put("name", name)
                .put("lastname", lastname)
                .put("email", email)
                .put("idUser", idUser)
                .put("appointmentId", appointmentId)
        }

        internal fun parsePreferenceResponse(responseText: String): CheckoutPreference {
            val json = JSONObject(responseText)
            val id = json.optString("id").trim()
            val initPoint = json.optString("init_point").trim()
            require(id.isNotEmpty()) { "La respuesta no contiene preference id." }
            require(initPoint.startsWith("https://")) { "La respuesta no contiene un init_point HTTPS válido." }
            return CheckoutPreference(id = id, initPoint = initPoint)
        }

        internal fun extractErrorMessage(errorBody: String): String? {
            val trimmed = errorBody.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                JSONObject(trimmed).optString("msg").trim().takeIf { it.isNotEmpty() }
            }.getOrNull() ?: trimmed.takeIf { !it.startsWith("<") && it.length <= 200 }
        }

        internal fun buildHttpException(code: Int, errorBody: String): MercadoPagoException {
            val serverMessage = extractErrorMessage(errorBody)
            return MercadoPagoException(
                message = serverMessage ?: "Error HTTP $code al generar preferencia.",
                code = code,
                serverMessage = serverMessage,
            )
        }
    }
}
