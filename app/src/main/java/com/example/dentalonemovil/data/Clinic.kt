package com.example.dentalonemovil.data

import java.time.LocalTime

data class DentalService(val id: String, val name: String, val price: Double)

/** Configuración de la clínica: servicios que se pueden agendar y horarios disponibles. */
object Clinic {

    // Mismos servicios que la sección "Servicios" del sitio web.
    // Precios de ejemplo: ajústalos a los reales de la clínica.
    val SERVICES = listOf(
        DentalService("integral", "Odontología Integral", 500.0),
        DentalService("estetica", "Odontología Estética", 900.0),
        DentalService("ortopedia", "Ortopedia Dentofacial", 800.0),
        DentalService("ortodoncia", "Ortodoncia", 800.0),
        DentalService("endodoncia", "Endodoncia", 1500.0),
        DentalService("protesis", "Prótesis", 1200.0),
        DentalService("implantes", "Implantes Dentales", 2500.0),
        DentalService("periodoncia", "Periodoncia", 900.0),
        DentalService("cirugia", "Cirugía Maxilofacial", 2000.0),
    )

    /** Bloques de 30 minutos de 08:00 a 15:30, igual que la agenda del web. */
    val TIME_SLOTS: List<LocalTime> =
        generateSequence(LocalTime.of(8, 0)) { it.plusMinutes(30) }
            .takeWhile { it <= LocalTime.of(15, 30) }
            .toList()

    fun service(id: String?): DentalService? = SERVICES.firstOrNull { it.id == id }
}
