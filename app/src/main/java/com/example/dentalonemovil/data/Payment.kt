package com.example.dentalonemovil.data

import java.time.LocalDate
import java.time.LocalTime

/**
 * Comprobante de un pago confirmado. Guarda una copia de los datos de la cita
 * para que el historial no cambie aunque la cita se modifique después.
 */
data class Payment(
    val id: String,
    val appointmentId: String,
    val concept: String,
    val appointmentDate: LocalDate,
    val appointmentTime: LocalTime,
    val amount: Double,
    val paidAt: Long,
    val paymentMethod: String = DEFAULT_METHOD,
    val preferenceId: String? = null,
) {
    companion object {
        const val DEFAULT_METHOD = "Mercado Pago"
    }
}
