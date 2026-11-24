package com.example.dentalonemovil.data

data class DentalService(
    val id: String,
    val name: String,
    val price: Double,
    val doctor: String,
    val durationMinutes: Int,
    val description: String = ""
)
