package com.example.dentalonemovil.data.auth

import com.example.dentalonemovil.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

internal data class LoginAccount(
    val id: String,
    val token: String,
    val validForMillis: Long,
    val nombre: String,
    val email: String,
    val numcel: String?,
    val patientType: String?,
    val canPayAtClinic: Boolean,
)

internal class LoginRejected(val throttled: Boolean = false) : Exception()

/** El servidor Dental One verifica el correo, la contraseña y el estado de la cuenta. */
internal class AuthClient(private val baseUrl: String = BuildConfig.API_BASE_URL) {
    fun login(email: String, password: String): LoginAccount {
        val connection = URL("${baseUrl.trimEnd('/')}/api/user/login")
            .openConnection() as HttpsURLConnection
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
            val body = JSONObject().put("email", email).put("password", password)
                .toString().toByteArray(Charsets.UTF_8)
            try {
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            } finally {
                body.fill(0)
            }
            when (connection.responseCode) {
                200 -> Unit
                400, 401, 403 -> throw LoginRejected()
                429 -> throw LoginRejected(throttled = true)
                else -> error("El servicio de acceso no está disponible.")
            }
            val response = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val chunk = ByteArray(1024)
                while (true) {
                    val count = input.read(chunk)
                    if (count == -1) break
                    require(output.size() + count <= 16_384)
                    output.write(chunk, 0, count)
                }
                output.toByteArray()
            }
            decodeLoginResponse(response.toString(Charsets.UTF_8), System.currentTimeMillis() / 1000)
        } finally {
            connection.disconnect()
        }
    }
}

// Solo se usa tras un 200 por HTTPS. La verificación de la firma corresponde al servidor.
internal fun decodeLoginResponse(response: String, now: Long): LoginAccount {
    val payload = JSONObject(response)
    val id = payload.getString("userId")
    require(id.matches(Regex("[0-9a-fA-F]{24}")))
    val token = payload.getString("token")
    val parts = token.split('.')
    require(parts.size == 3 && parts.all { it.isNotEmpty() })
    val claims = JSONObject(Base64.getUrlDecoder().decode(parts[1]).toString(Charsets.UTF_8))
    val userObj = claims.getJSONObject("user")
    require(userObj.getString("id") == id)
    val expires = claims.getLong("exp")
    require(expires > now)
    return LoginAccount(
        id = id,
        token = token,
        validForMillis = (expires - now).coerceAtMost(SessionStore.MAX_SESSION_MILLIS / 1000) * 1000,
        nombre = payload.optNullableString("nombre") ?: userObj.optNullableString("name").orEmpty(),
        email = payload.optNullableString("email") ?: userObj.optNullableString("email").orEmpty(),
        numcel = payload.optNullableString("numcel"),
        patientType = payload.optNullableString("patientType"),
        canPayAtClinic = payload.optBoolean("canPayAtClinic", false),
    )
}

private fun JSONObject.optNullableString(key: String): String? {
    if (isNull(key)) return null
    return optString(key).trim().takeIf { it.isNotEmpty() }
}
