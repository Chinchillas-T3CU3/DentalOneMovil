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
    val doctor: String = "Dr. Asignado",
    val durationMinutes: Int = 30,
    val paymentMode: PaymentMode = PaymentMode.FULL,
    val amountExpected: Double = price,
)

/** Modalidad de pago, igual que "paymentMode" en el backend. */
enum class PaymentMode(val apiValue: String) {
    FULL("full"),
    PARTIAL("partial");

    /** Pago completo = precio, parcial = 50% (950 -> 475). */
    fun amountFor(price: Double): Double =
        if (this == PARTIAL) price / 2 else price

    companion object {
        fun fromApi(value: String?): PaymentMode =
            if (value == "partial") PARTIAL else FULL
    }
}

/**
 * Estados de una cita. [apiValue] es el mismo texto que usa el backend del web.
 */
enum class AppointmentStatus(val apiValue: String) {
    PAYMENT_PENDING("Scheduled"),
    PENDING_CLINIC_PAYMENT("Pending_Clinic_Payment"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELED("Canceled");

    /** Solo las citas sin pagar se pueden pagar o cancelar. */
    val isAwaitingPayment: Boolean
        get() = this == PAYMENT_PENDING || this == PENDING_CLINIC_PAYMENT

    companion object {
        fun fromApi(value: String?): AppointmentStatus = when (value) {
            "Scheduled", "Payment_Pending" -> PAYMENT_PENDING
            "Pending_Clinic_Payment" -> PENDING_CLINIC_PAYMENT
            "Confirmed" -> CONFIRMED
            "Completed" -> COMPLETED
            "Canceled" -> CANCELED
            else -> PAYMENT_PENDING
        }
    }
}
