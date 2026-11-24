package com.example.dentalonemovil.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AppointmentClientTest {

    @Test
    fun parsesAppointmentStatusProperly() {
        assertEquals(AppointmentStatus.PAYMENT_PENDING, AppointmentStatus.fromApi("Scheduled"))
        assertEquals(AppointmentStatus.PAYMENT_PENDING, AppointmentStatus.fromApi("Payment_Pending"))
        assertEquals(AppointmentStatus.PENDING_CLINIC_PAYMENT, AppointmentStatus.fromApi("Pending_Clinic_Payment"))
        assertEquals(AppointmentStatus.CONFIRMED, AppointmentStatus.fromApi("Confirmed"))
        assertEquals(AppointmentStatus.CANCELED, AppointmentStatus.fromApi("Canceled"))
        assertEquals(AppointmentStatus.PAYMENT_PENDING, AppointmentStatus.fromApi("Unknown"))
    }
}
