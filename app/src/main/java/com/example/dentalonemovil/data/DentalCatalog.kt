package com.example.dentalonemovil.data



/**
 * Catálogo idéntico a TREATMENTS del backend. El backend valida por el texto
 * exacto de "reason", así que NO cambies nombres, doctores ni precios aquí
 * sin cambiarlos también en el backend.
 */
object DentalCatalog {

    val treatments: List<DentalService> = listOf(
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
}