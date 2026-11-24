package com.example.dentalonemovil.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AppointmentClientTest {

    private val client = AppointmentClient(baseUrl = "https://example.test")

    @Test
    fun parsesAllSevenBackendAppointmentStatuses() {
        assertEquals(AppointmentStatus.SCHEDULED, AppointmentStatus.fromApi("Scheduled"))
        assertEquals(AppointmentStatus.PAYMENT_PENDING, AppointmentStatus.fromApi("Payment_Pending"))
        assertEquals(AppointmentStatus.PAYMENT_FAILED, AppointmentStatus.fromApi("Payment_Failed"))
        assertEquals(AppointmentStatus.PENDING_CLINIC_PAYMENT, AppointmentStatus.fromApi("Pending_Clinic_Payment"))
        assertEquals(AppointmentStatus.CONFIRMED, AppointmentStatus.fromApi("Confirmed"))
        assertEquals(AppointmentStatus.COMPLETED, AppointmentStatus.fromApi("Completed"))
        assertEquals(AppointmentStatus.CANCELED, AppointmentStatus.fromApi("Canceled"))
        assertEquals(AppointmentStatus.SCHEDULED, AppointmentStatus.fromApi("Unknown"))

        assertTrue(AppointmentStatus.SCHEDULED.isAwaitingPayment)
        assertTrue(AppointmentStatus.PAYMENT_PENDING.isAwaitingPayment)
        assertTrue(AppointmentStatus.PAYMENT_FAILED.isAwaitingPayment)
        assertTrue(AppointmentStatus.PENDING_CLINIC_PAYMENT.isAwaitingPayment)
        assertFalse(AppointmentStatus.CONFIRMED.isAwaitingPayment)
        assertFalse(AppointmentStatus.COMPLETED.isAwaitingPayment)
        assertFalse(AppointmentStatus.CANCELED.isAwaitingPayment)
    }

    @Test
    fun buildsRegisterAppointmentPayloadMatchingBackendSchema() {
        val service = DentalCatalog.treatments.first() // Cita de valoración, 950.0, 30 min
        val payload = AppointmentClient.buildCreateAppointmentPayload(
            date = LocalDate.of(2026, 11, 25),
            time = LocalTime.of(9, 30),
            service = service,
            notes = "Revisión general",
            patientName = "Juan Pérez",
            patientId = "507f1f77bcf86cd799439011",
            contactNumber = "5512345678",
            email = "juan@dentalone.mx",
        )

        assertEquals("2026-11-25", payload.getString("dateTime"))
        assertEquals("09:30", payload.getString("hour"))
        assertEquals(30, payload.getInt("durationMinutes"))
        assertEquals("Juan Pérez", payload.getString("patientName"))
        assertEquals("507f1f77bcf86cd799439011", payload.getString("patientId"))
        assertEquals("5512345678", payload.getString("contactNumber"))
        assertEquals("juan@dentalone.mx", payload.getString("email"))
        assertEquals("Cita de valoración", payload.getString("reason"))
        assertEquals("Dra. Elena Sonrisa", payload.getString("providerName"))
        assertEquals("Scheduled", payload.getString("status"))
        assertEquals("Revisión general", payload.getString("notes"))
    }

    @Test
    fun parsesCreatedAppointmentResponseAndResolvesCatalogPrice() {
        val response = """{
            "msg": "Cita registrada exitosamente.",
            "appointment": {
                "_id": "6743abc1234567890abcdef1",
                "user": "507f1f77bcf86cd799439011",
                "dateTime": "2026-11-25T00:00:00.000Z",
                "hour": "10:00",
                "durationMinutes": 45,
                "patientName": "Juan Pérez",
                "contactNumber": "5512345678",
                "email": "juan@dentalone.mx",
                "reason": "Limpieza Dental y Revisión General",
                "providerName": "Dra. Elena Sonrisa",
                "status": "Payment_Failed",
                "notes": "Sensibilidad en muela"
            }
        }"""

        val appointment = client.parseAppointment(JSONObject(response))

        assertEquals("6743abc1234567890abcdef1", appointment.id)
        assertEquals(LocalDate.of(2026, 11, 25), appointment.date)
        assertEquals(LocalTime.of(10, 0), appointment.time)
        assertEquals("Limpieza Dental y Revisión General", appointment.service)
        assertEquals(600.0, appointment.price, 0.001)
        assertEquals("Sensibilidad en muela", appointment.reason)
        assertEquals("Dra. Elena Sonrisa", appointment.doctor)
        assertEquals(45, appointment.durationMinutes)
        assertEquals(AppointmentStatus.PAYMENT_FAILED, appointment.status)
    }

    @Test
    fun parsesUserAppointmentsArrayFromGetEndpoint() {
        val response = """[
            {
                "_id": "6743abc1234567890abcdef1",
                "dateTime": "2026-11-25T00:00:00.000Z",
                "hour": "08:30",
                "durationMinutes": 30,
                "reason": "Cita de valoración",
                "providerName": "Dra. Elena Sonrisa",
                "status": "Confirmed",
                "notes": "Primera visita"
            },
            {
                "_id": "6743abc1234567890abcdef2",
                "dateTime": "2026-11-26T00:00:00.000Z",
                "hour": "14:00",
                "durationMinutes": 60,
                "reason": "Restauraciones",
                "providerName": "Dr. Roberto Molar",
                "status": "Pending_Clinic_Payment",
                "notes": "Pago en clínica"
            }
        ]"""

        val list = client.parseAppointmentsList(response)

        assertEquals(2, list.size)
        assertEquals("6743abc1234567890abcdef1", list[0].id)
        assertEquals(AppointmentStatus.CONFIRMED, list[0].status)
        assertEquals(950.0, list[0].price, 0.001)
        assertEquals("6743abc1234567890abcdef2", list[1].id)
        assertEquals(AppointmentStatus.PENDING_CLINIC_PAYMENT, list[1].status)
        assertEquals(950.0, list[1].price, 0.001)
    }

    @Test
    fun extractsServerErrorMessageFromJsonBody() {
        val msg = AppointmentClient.extractErrorMessage("""{"msg":"Ese horario no está disponible."}""")
        assertEquals("Ese horario no está disponible.", msg)
        assertNull(AppointmentClient.extractErrorMessage("Error plano"))
    }
}
