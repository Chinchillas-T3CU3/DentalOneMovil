package com.example.dentalonemovil.data

import java.time.LocalTime

/**
 * Catálogo local y configuración de horarios.
 * SERVICES es idéntico a TREATMENTS del backend (el backend valida por el texto
 * exacto de "reason", así que no cambies nombres, doctores ni precios aquí
 * sin cambiarlos también en el backend).
 */
object Clinic {

    val SERVICES: List<DentalService> = listOf(
        DentalService(
            id = "t_0",
            name = "Cita de valoración",
            price = 950.0,
            doctor = "Dra. Elena Sonrisa",
            durationMinutes = 30,
            description = "Incluye: valoración del estado de salud bucal general, toma de imágenes en zonas problema y toma radiográfica de ser necesario."
        ),
        DentalService("t_1", "Restauraciones", 950.0, "Dr. Roberto Molar", 60, ""),
        DentalService("t_2", "Limpieza Dental y Revisión General", 600.0, "Dra. Elena Sonrisa", 45, ""),
        DentalService("t_3", "Resina (Empaste por caries)", 850.0, "Dr. Roberto Molar", 60, ""),
        DentalService("t_4", "Ajuste de Brackets (Ortodoncia)", 500.0, "Dra. Sofía Frenillos", 20, ""),
        DentalService("t_5", "Extracción Simple / Muela", 1200.0, "Dr. Roberto Molar", 45, ""),
        DentalService("t_6", "Blanqueamiento Dental", 2500.0, "Dra. Elena Sonrisa", 60, ""),
        DentalService("t_7", "Endodoncia (Tratamiento de conducto)", 3800.0, "Dr. Carlos Raíz", 90, ""),
        DentalService("t_8", "Valoración para Implante", 300.0, "Dr. Javier Cirujano", 30, ""),
        DentalService("t_9", "Urgencia Dental (Dolor agudo)", 500.0, "Dra. Elena Sonrisa", 30, ""),
    )

    /** Horarios disponibles en el día (cada 1 hora de 9:00 a 18:00). */
    val TIME_SLOTS: List<LocalTime> = buildList {
        var t = LocalTime.of(8, 0)
        val end = LocalTime.of(15, 30)
        while (!t.isAfter(end)) {
            add(t)
            t = t.plusMinutes(30)
        }
    }

    /** Busca un servicio por id (para restaurar estado tras rotación). */
    fun service(id: String?): DentalService? =
        SERVICES.firstOrNull { it.id == id }
}