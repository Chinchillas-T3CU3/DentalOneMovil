package com.example.dentalonemovil.data

import java.time.LocalDate
import java.time.LocalTime

data class Appointment(
    val id: String,
    val date: LocalDate,
    val time: LocalTime,
    val service: String,
    val price: Double,
    val reason: String,
    val status: AppointmentStatus,
)

/**
 * Estados de una cita. [apiValue] es el mismo texto que usa el backend del web,
 * para que el día que se conecte la API no haya que traducir nada.
 */
enum class AppointmentStatus(val apiValue: String) {
    PAYMENT_PENDING("Payment_Pending"),
    PENDING_CLINIC_PAYMENT("Pending_Clinic_Payment"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELED("Canceled");

    /** Igual que isCancellable() del web: solo las citas sin pagar se pueden pagar o cancelar. */
    val isAwaitingPayment: Boolean
        get() = this == PAYMENT_PENDING || this == PENDING_CLINIC_PAYMENT

    companion object {
        fun fromApi(value: String?): AppointmentStatus =
            entries.firstOrNull { it.apiValue == value } ?: PAYMENT_PENDING
    }
}
