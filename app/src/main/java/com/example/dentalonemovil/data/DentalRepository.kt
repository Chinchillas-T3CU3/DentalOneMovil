package com.example.dentalonemovil.data

import android.content.Context
import androidx.core.content.edit
import com.example.dentalonemovil.data.auth.session
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * Administra citas y pagos sincronizados con el backend de Dental One
 * y almacenados en preferencias privadas de la cuenta activa.
 */
class DentalRepository(
    context: Context,
    private val client: AppointmentClient = AppointmentClient(),
    private val paymentClient: PaymentClient = PaymentClient()
) {

    private val prefs = context.applicationContext
        .getSharedPreferences("${PREFS_NAME}_${checkNotNull(session.accountId())}", Context.MODE_PRIVATE)

    // ===== Citas =====

    fun appointments(): List<Appointment> =
        readAppointments().sortedWith(compareBy<Appointment>({ it.date }, { it.time }))

    fun appointment(id: String): Appointment? = readAppointments().firstOrNull { it.id == id }

    /** Sincroniza las citas con el backend y actualiza la caché local. */
    fun syncAppointments(): List<Appointment> {
        return try {
            val remote = client.getAppointments()
            if (remote.isNotEmpty()) {
                val current = readAppointments().associateBy { it.id }.toMutableMap()
                remote.forEach { current[it.id] = it }
                val merged = current.values.toList()
                saveAppointments(merged)
                merged.sortedWith(compareBy<Appointment>({ it.date }, { it.time }))
            } else {
                appointments()
            }
        } catch (_: Exception) {
            appointments()
        }
    }

    /** Horarios ya ocupados ese día. Las citas canceladas liberan su horario. */
    fun takenTimes(date: LocalDate): Set<LocalTime> =
        readAppointments()
            .filter { it.date == date && it.status != AppointmentStatus.CANCELED }
            .map { it.time }
            .toSet()

    /**
     * Envía la nueva cita al backend y la guarda en la caché local.
     */
    fun createAppointment(
        date: LocalDate,
        time: LocalTime,
        service: DentalService,
        reason: String,
    ): Appointment {
        val appointment = try {
            client.createAppointment(date, time, service, reason)
        } catch (e: Exception) {
            android.util.Log.e("DentalOneAPI", "No se pudo guardar la cita en el backend: ${e.message}. Guardando copia local de respaldo.")
            // Si la llamada al backend no responde, guardamos copia local temporal
            Appointment(
                id = UUID.randomUUID().toString(),
                date = date,
                time = time,
                service = service.name,
                price = service.price,
                reason = reason,
                status = AppointmentStatus.PAYMENT_PENDING,
                doctor = service.doctor,
            )
        }
        saveAppointments(readAppointments().filter { it.id != appointment.id } + appointment)
        return appointment
    }

    fun cancelAppointment(id: String) {
        updateStatus(id, AppointmentStatus.CANCELED)
        try {
            client.cancelAppointment(id)
        } catch (_: Exception) {}
    }

    fun choosePayAtClinic(id: String) {
        updateStatus(id, AppointmentStatus.PENDING_CLINIC_PAYMENT)
        try {
            paymentClient.recordPayAtClinic(id)
        } catch (_: Exception) {}
    }

    // ===== Pagos =====

    fun payments(): List<Payment> = readPayments().sortedByDescending { it.paidAt }

    fun payment(id: String): Payment? = readPayments().firstOrNull { it.id == id }

    /** Sincroniza el historial de pagos desde el backend y actualiza la caché local. */
    fun syncPayments(): List<Payment> {
        return try {
            val remote = paymentClient.getPayments()
            if (remote.isNotEmpty()) {
                val current = readPayments().associateBy { it.id }.toMutableMap()
                remote.forEach { current[it.id] = it }
                val merged = current.values.toList()
                savePayments(merged)
                merged.sortedByDescending { it.paidAt }
            } else {
                payments()
            }
        } catch (_: Exception) {
            payments()
        }
    }

    /** Registra el pago en el backend y con tarjeta, marcando la cita como pagada. */
    fun payAppointment(appointmentId: String, cardLast4: String): Payment {
        val appointment = requireNotNull(appointment(appointmentId)) {
            "No existe la cita $appointmentId"
        }
        val payment = try {
            paymentClient.recordPayment(appointment, cardLast4)
        } catch (_: Exception) {
            Payment(
                id = "DO-" + UUID.randomUUID().toString().take(8).uppercase(),
                appointmentId = appointment.id,
                concept = appointment.service,
                appointmentDate = appointment.date,
                appointmentTime = appointment.time,
                amount = appointment.price,
                cardLast4 = cardLast4,
                paidAt = System.currentTimeMillis(),
            )
        }
        savePayments(readPayments().filter { it.id != payment.id } + payment)
        updateStatus(appointmentId, AppointmentStatus.CONFIRMED)
        return payment
    }

    // ===== Lectura / escritura en JSON =====

    /** Obtiene el catálogo de tratamientos del backend o los predeterminados. */
    fun getTreatments(): List<DentalService> {
        return try {
            val remote = client.getTreatments()
            // 👈 CAMBIO: DentalCatalog.treatments es idéntico a TREATMENTS del backend
            if (remote.isNotEmpty()) remote else DentalCatalog.treatments
        } catch (_: Exception) {
            // 👈 CAMBIO: fallback local alineado al backend
            DentalCatalog.treatments
        }
    }

    private fun updateStatus(id: String, status: AppointmentStatus) {
        saveAppointments(readAppointments().map { if (it.id == id) it.copy(status = status) else it })
    }

    private fun readAppointments(): List<Appointment> =
        readArray(KEY_APPOINTMENTS).map { it.toAppointment() }

    private fun saveAppointments(appointments: List<Appointment>) =
        saveArray(KEY_APPOINTMENTS, appointments.map { it.toJson() })

    private fun readPayments(): List<Payment> =
        readArray(KEY_PAYMENTS).map { it.toPayment() }

    private fun savePayments(payments: List<Payment>) =
        saveArray(KEY_PAYMENTS, payments.map { it.toJson() })

    private fun readArray(key: String): List<JSONObject> {
        val array = JSONArray(prefs.getString(key, null) ?: return emptyList())
        return List(array.length()) { array.getJSONObject(it) }
    }

    private fun saveArray(key: String, items: List<JSONObject>) {
        prefs.edit { putString(key, JSONArray(items).toString()) }
    }

    private fun Appointment.toJson() = JSONObject()
        .put("id", id)
        .put("date", date.toString()) // YYYY-MM-DD, igual que el web
        .put("time", time.toString()) // HH:mm
        .put("service", service)
        .put("price", price)
        .put("reason", reason)
        .put("status", status.apiValue)
        .put("doctor", doctor)

    private fun JSONObject.toAppointment() = Appointment(
        id = getString("id"),
        date = LocalDate.parse(getString("date")),
        time = LocalTime.parse(getString("time")),
        service = getString("service"),
        price = getDouble("price"),
        reason = getString("reason"),
        status = AppointmentStatus.fromApi(optString("status")),
        doctor = optString("doctor", "Dr. Asignado"),
    )

    private fun Payment.toJson() = JSONObject()
        .put("id", id)
        .put("appointmentId", appointmentId)
        .put("concept", concept)
        .put("appointmentDate", appointmentDate.toString())
        .put("appointmentTime", appointmentTime.toString())
        .put("amount", amount)
        .put("cardLast4", cardLast4)
        .put("paidAt", paidAt)

    private fun JSONObject.toPayment() = Payment(
        id = getString("id"),
        appointmentId = getString("appointmentId"),
        concept = getString("concept"),
        appointmentDate = LocalDate.parse(getString("appointmentDate")),
        appointmentTime = LocalTime.parse(getString("appointmentTime")),
        amount = getDouble("amount"),
        cardLast4 = getString("cardLast4"),
        paidAt = getLong("paidAt"),
    )

    private companion object {
        const val PREFS_NAME = "dental-one"
        const val KEY_APPOINTMENTS = "dental-one-appointments"
        const val KEY_PAYMENTS = "dental-one-payments"
    }
}