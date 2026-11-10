package com.example.dentalonemovil.data

import java.time.LocalDate
import java.time.LocalTime

/**
 * Comprobante de un pago con tarjeta. Guarda una copia de los datos de la cita
 * para que el historial no cambie aunque la cita se modifique después.
 * Solo se guardan los últimos 4 dígitos de la tarjeta.
 */
data class Payment(
    val id: String,
    val appointmentId: String,
    val concept: String,
    val appointmentDate: LocalDate,
    val appointmentTime: LocalTime,
    val amount: Double,
    val cardLast4: String,
    val paidAt: Long,
)
