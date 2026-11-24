package com.example.dentalonemovil.data

import android.util.Log
import com.example.dentalonemovil.BuildConfig
import com.example.dentalonemovil.data.auth.session
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

/**
 * Cliente HTTP para comunicar el módulo de citas con el backend en Render,
 * alineado con el esquema del sitio web de Dental One.
 */
class AppointmentClient(
    private val baseUrl: String = BuildConfig.API_BASE_URL.trimEnd('/')
) {

    /**
     * Registra una cita mediante POST /api/register/appointment.
     * [service] debe venir de getTreatments() o de DentalCatalog.
     */
    fun createAppointment(
        date: LocalDate,
        time: LocalTime,
        service: DentalService,
        reason: String,
        contactNumber: String? = null,
        paymentMode: PaymentMode = PaymentMode.FULL,
    ): Appointment {
        val accountId = session.accountId()
        val token = session.token()
        val resolvedContact = contactNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: session.numcel()?.trim()?.takeIf { it.isNotEmpty() }
        require(!resolvedContact.isNullOrBlank()) {
            "El teléfono de contacto es obligatorio para agendar la cita."
        }
        val userEmail = session.email()?.trim()?.takeIf { it.isNotEmpty() } ?: "paciente@dentalone.com"
        val userName = session.patientName()?.trim()?.takeIf { it.length >= 2 } ?: "Paciente Dental One"

        val jsonBody = buildCreateAppointmentPayload(
            date = date,
            time = time,
            service = service,
            notes = reason,
            patientName = userName,
            patientId = accountId.orEmpty(),
            contactNumber = resolvedContact,
            email = userEmail,
            paymentMode = paymentMode,
        )

        val responseString = executePost(
            path = "/api/register/appointment",
            body = jsonBody,
            token = token
        )

        return parseAppointment(
            JSONObject(responseString),
            fallbackDate = date,
            fallbackTime = time,
            fallbackService = service.name,
            fallbackPrice = service.price,
            fallbackReason = reason,
            fallbackDoctor = service.doctor
        )
    }

    /**
     * Obtiene las citas del usuario desde el backend (GET /api/user/appointment).
     */
    fun getAppointments(): List<Appointment> {
        val token = session.token()
        val accountId = session.accountId() ?: run {
            Log.e(TAG, "getAppointments: no hay accountId en la sesión")
            return emptyList()
        }

        return try {
            val responseString = executeGetWithFallback(
                paths = listOf("/api/user/appointment"),
                token = token
            ) ?: run {
                Log.e(TAG, "getAppointments: GET /api/user/appointment no respondió con éxito")
                return emptyList()
            }

            parseAppointmentsList(responseString)
        } catch (e: Exception) {
            Log.e(TAG, "Error en getAppointments ($accountId): ${e.message}")
            emptyList()
        }
    }

    /**
     * Notifica la cancelación de una cita al backend.
     */
    fun cancelAppointment(appointmentId: String): Boolean {
        val token = session.token()
        val endpoints = listOf(
            Pair("PATCH", "/api/user/appointment/$appointmentId/cancel"),
            Pair("PUT", "/api/user/appointment/$appointmentId"),
            Pair("DELETE", "/api/user/appointment/$appointmentId"),
            Pair("PATCH", "/api/register/appointment/$appointmentId/cancel"),
            Pair("PUT", "/api/appointments/$appointmentId")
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
                val body = JSONObject().put("status", AppointmentStatus.CANCELED.apiValue)
                    .toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }

                val code = connection.responseCode
                Log.i(TAG, "cancelAppointment $method $path -> HTTP $code")
                connection.disconnect()
                if (code in 200..299) return true
            } catch (e: Exception) {
                Log.e(TAG, "cancelAppointment $method $path falló: ${e.message}")
            }
        }
        return false
    }

    /**
     * Catálogo de tratamientos desde GET /api/treatments.
     * Si el backend falla o devuelve vacío, usa DentalCatalog (idéntico al backend).
     */
    fun getTreatments(): List<DentalService> {
        val remote = try {
            val connection = URL("$baseUrl/api/treatments").openConnection() as HttpsURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json, text/plain, */*")
            val token = session.token()
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("x-auth-token", token)
            }
            val code = connection.responseCode
            if (code in 200..299) {
                val text = readResponseBody(connection)
                connection.disconnect()
                Log.i(TAG, "getTreatments OK: $text")
                parseTreatmentsList(text)
            } else {
                Log.e(TAG, "getTreatments HTTP $code")
                connection.disconnect()
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error en getTreatments: ${e.message}")
            emptyList()
        }
        return remote.ifEmpty { DentalCatalog.treatments }
    }

    private fun parseTreatmentsList(text: String): List<DentalService> {
        return try {
            val array = JSONArray(text.trim())
            val list = mutableListOf<DentalService>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val reason = item.optString("reason")
                if (reason.isBlank()) continue
                val doctor = item.optString("assignDoctor").ifEmpty { "Dr. Asignado" }
                val duration = item.optInt("duration", 30)
                val price = item.optDouble("price", 0.0)
                val desc = item.optString("description", "")
                list.add(
                    DentalService(
                        id = item.optString("_id").ifEmpty { "t_$i" },
                        name = reason,
                        price = price,
                        doctor = doctor,
                        durationMinutes = duration,
                        description = desc
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Error parseando tratamientos: ${e.message}")
            emptyList()
        }
    }

    private fun executePostWithFallback(
        primaryPath: String,
        fallbackPath: String,
        body: JSONObject,
        token: String?
    ): String {
        return try {
            executePost(primaryPath, body, token)
        } catch (e: ApiException) {
            if (e.code == 404) {
                executePost(fallbackPath, body, token)
            } else {
                throw e
            }
        }
    }

    private fun executePost(path: String, body: JSONObject, token: String?): String {
        val fullUrl = "$baseUrl$path"
        Log.i(TAG, ">>> POST $fullUrl | Body: $body")
        val connection = URL(fullUrl).openConnection() as HttpsURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12_000
            connection.readTimeout = 45_000
            connection.useCaches = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json, text/plain, */*")
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("x-auth-token", token)
            }

            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val errorMsg = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                Log.e(TAG, "<<< ERROR HTTP $responseCode en $path: $errorMsg")
                throw ApiException(
                    message = "Error HTTP $responseCode en $path: $errorMsg",
                    code = responseCode,
                    serverMessage = extractErrorMessage(errorMsg),
                )
            }

            val responseText = readResponseBody(connection)
            Log.i(TAG, "<<< ÉXITO HTTP $responseCode en $path | Respuesta: $responseText")
            responseText
        } catch (e: Exception) {
            Log.e(TAG, "<<< Excepción al conectar con $fullUrl: ${e.message}")
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun executeGetWithFallback(paths: List<String>, token: String?): String? {
        for (path in paths) {
            try {
                val connection = URL("$baseUrl$path").openConnection() as HttpsURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json, text/plain, */*")
                if (!token.isNullOrBlank()) {
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("x-auth-token", token)
                }
                val code = connection.responseCode
                Log.i(TAG, "GET $path -> HTTP $code")
                if (code in 200..299) {
                    val result = readResponseBody(connection)
                    connection.disconnect()
                    return result
                }
                connection.disconnect()
            } catch (e: Exception) {
                Log.e(TAG, "Error en GET $path: ${e.message}")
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

    internal fun parseAppointment(
        json: JSONObject,
        fallbackDate: LocalDate? = null,
        fallbackTime: LocalTime? = null,
        fallbackService: String = "",
        fallbackPrice: Double = 0.0,
        fallbackReason: String = "",
        fallbackDoctor: String = "Dr. Asignado"
    ): Appointment {
        val target = when {
            json.has("appointment") -> json.getJSONObject("appointment")
            json.has("cita") -> json.getJSONObject("cita")
            json.has("data") -> json.getJSONObject("data")
            else -> json
        }

        val id = target.optString("_id").ifEmpty {
            target.optString("id", UUID.randomUUID().toString())
        }

        val rawDateTime = target.optString("_dateTime").ifEmpty {
            target.optString("dateTime").ifEmpty {
                target.optString("date")
            }
        }

        // El backend guarda la fecha a medianoche UTC; se lee en UTC para no
        // retroceder un día en zonas horarias negativas (México).
        val date: LocalDate = runCatching {
            if (rawDateTime.contains("T")) {
                Instant.parse(rawDateTime).atZone(ZoneId.of("UTC")).toLocalDate()
            } else if (rawDateTime.length >= 10) {
                LocalDate.parse(rawDateTime.take(10))
            } else {
                null
            }
        }.getOrNull() ?: fallbackDate ?: LocalDate.now()

        val rawHour = target.optString("_hour").ifEmpty {
            target.optString("hour").ifEmpty {
                target.optString("time")
            }
        }

        val time: LocalTime = runCatching {
            if (rawHour.isNotEmpty() && rawHour.contains(":")) {
                LocalTime.parse(rawHour.take(5))
            } else {
                null
            }
        }.getOrNull() ?: fallbackTime ?: LocalTime.of(9, 0)

        val serviceName = target.optString("_reason").ifEmpty {
            target.optString("reason").ifEmpty {
                target.optString("service", fallbackService)
            }
        }

        val doctor = target.optString("_providerName").ifEmpty {
            target.optString("providerName", fallbackDoctor)
        }

        val statusStr = target.optString("_status").ifEmpty {
            target.optString("status")
        }

        val catalogPrice = DentalCatalog.treatments
            .firstOrNull { it.name.equals(serviceName, ignoreCase = true) }
            ?.price
        val rawPrice = target.optDouble("price", Double.NaN)
        val price = when {
            !rawPrice.isNaN() && rawPrice > 0.0 -> rawPrice
            fallbackPrice > 0.0 -> fallbackPrice
            catalogPrice != null -> catalogPrice
            else -> 0.0
        }

        val notes = target.optString("_notes").ifEmpty {
            target.optString("notes", fallbackReason)
        }

        val amountExpected = target.optDouble("amountExpected", price)
            .takeIf { !it.isNaN() && it > 0.0 } ?: price

        return Appointment(
            id = id,
            date = date,
            time = time,
            service = serviceName,
            price = price,
            reason = notes,
            status = AppointmentStatus.fromApi(statusStr),
            doctor = doctor,
            durationMinutes = target.optInt("durationMinutes", 30),
            paymentMode = PaymentMode.fromApi(target.optString("paymentMode")),
            amountExpected = amountExpected,
        )
    }

    internal fun parseAppointmentsList(responseText: String): List<Appointment> {
        val trimmed = responseText.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            when {
                obj.has("appointments") -> obj.getJSONArray("appointments")
                obj.has("citas") -> obj.getJSONArray("citas")
                obj.has("data") -> obj.getJSONArray("data")
                else -> return emptyList()
            }
        }

        val list = mutableListOf<Appointment>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            list.add(parseAppointment(item))
        }
        return list
    }

    companion object {
        private const val TAG = "DentalOneAPI"

        internal fun buildCreateAppointmentPayload(
            date: LocalDate,
            time: LocalTime,
            service: DentalService,
            notes: String,
            patientName: String,
            patientId: String,
            contactNumber: String,
            email: String,
            paymentMode: PaymentMode = PaymentMode.FULL,
            status: AppointmentStatus = AppointmentStatus.SCHEDULED,
        ): JSONObject {
            val hourFormatted = String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
            return JSONObject().apply {
                put("dateTime", date.toString())
                put("hour", hourFormatted)
                put("durationMinutes", service.durationMinutes)
                put("patientName", patientName)
                put("patientId", patientId)
                put("contactNumber", contactNumber)
                put("email", email)
                put("reason", service.name)
                put("providerName", service.doctor)
                put("status", status.apiValue)
                put("notes", notes)
                put("price", service.price)
                put("paymentMode", paymentMode.apiValue)
                put("amountExpected", paymentMode.amountFor(service.price))
            }
        }

        internal fun extractErrorMessage(errorBody: String): String? {
            if (errorBody.isBlank()) return null
            return runCatching {
                val json = JSONObject(errorBody)
                json.optString("msg").trim().takeIf { it.isNotEmpty() }
            }.getOrNull()
        }
    }
}

class ApiException(
    message: String,
    val code: Int,
    val serverMessage: String? = null,
) : Exception(message)