package com.example.dentalonemovil.ui.appointments

import android.os.Bundle
import android.view.View
import com.example.dentalonemovil.ui.auth.ProtectedActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.ApiException
import com.example.dentalonemovil.data.Appointment
import com.example.dentalonemovil.data.Clinic
import com.example.dentalonemovil.data.DentalService
import com.example.dentalonemovil.data.DentalRepository
import com.example.dentalonemovil.data.auth.session
import com.example.dentalonemovil.databinding.ActivityNewAppointmentBinding
import com.example.dentalonemovil.ui.applySystemBarsPadding
import com.example.dentalonemovil.ui.enableLightEdgeToEdge
import com.example.dentalonemovil.ui.hideKeyboard
import com.example.dentalonemovil.ui.payments.CheckoutActivity
import com.example.dentalonemovil.ui.toDisplayText
import com.example.dentalonemovil.ui.toMoneyText
import com.example.dentalonemovil.ui.toSentenceText
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** Formulario para agendar una cita: servicio, fecha, hora y motivo. */
class NewAppointmentActivity : ProtectedActivity() {

    private lateinit var binding: ActivityNewAppointmentBinding
    private lateinit var repository: DentalRepository
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var isSubmitting = false

    private var selectedService: DentalService? = null
    private var selectedDate: LocalDate? = null
    private var selectedTime: LocalTime? = null
    private var createdAppointmentId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        enableLightEdgeToEdge()
        binding = ActivityNewAppointmentBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarsPadding()
        repository = DentalRepository(this)

        savedInstanceState?.let { state ->
            selectedService = Clinic.service(state.getString(STATE_SERVICE))
            selectedDate = state.getString(STATE_DATE)?.let { LocalDate.parse(it) }
            selectedTime = state.getString(STATE_TIME)?.let { LocalTime.parse(it) }
            createdAppointmentId = state.getString(STATE_CREATED_ID)
        }

        binding.toolbar.setNavigationOnClickListener { finish() }
        setUpServicePicker()
        setUpDatePicker()
        binding.timeSlots.setOnCheckedStateChangeListener { group, checkedIds ->
            selectedTime = checkedIds.firstOrNull()?.let { group.findViewById<Chip>(it).tag as LocalTime }
            if (selectedTime != null) binding.timeError.isVisible = false
        }
        binding.reasonInput.doAfterTextChanged { binding.reasonLayout.error = null }
        binding.contactPhoneGroup.isVisible = session.numcel().isNullOrBlank()
        binding.contactPhoneInput.doAfterTextChanged { binding.contactPhoneLayout.error = null }
        binding.confirmButton.setOnClickListener { schedule() }

        renderDate()
        renderTimeSlots()
        renderPrice()
        renderDoctorInfo()
        createdAppointmentId?.let(repository::appointment)?.let(::showConfirmation)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SERVICE, selectedService?.id)
        outState.putString(STATE_DATE, selectedDate?.toString())
        outState.putString(STATE_TIME, selectedTime?.toString())
        outState.putString(STATE_CREATED_ID, createdAppointmentId)
    }

    // ===== Servicio =====

    private fun setUpServicePicker() {
        val options = Clinic.SERVICES.map(::serviceLabel).toTypedArray()
        binding.serviceInput.setSimpleItems(options)
        binding.serviceInput.setOnItemClickListener { _, _, position, _ ->
            selectedService = Clinic.SERVICES[position]
            binding.serviceLayout.error = null
            renderPrice()
            renderDoctorInfo()
        }
        // El texto no se guarda solo (saveEnabled=false) para que la lista no quede filtrada al rotar.
        selectedService?.let { binding.serviceInput.setText(serviceLabel(it), false) }
    }

    private fun serviceLabel(service: DentalService) =
        getString(R.string.service_option, service.name, service.price.toMoneyText())

    private fun renderPrice() {
        binding.totalAmount.text =
            selectedService?.price?.toMoneyText() ?: getString(R.string.no_amount)
    }

    private fun renderDoctorInfo() {
        val service = selectedService
        if (service != null) {
            binding.doctorInfo.text = "Especialista: ${service.doctor} · Duración: ${service.durationMinutes} min"
            binding.doctorInfo.isVisible = true
        } else {
            binding.doctorInfo.isVisible = false
        }
    }

    // ===== Fecha =====

    private fun setUpDatePicker() {
        binding.dateInput.setOnClickListener { openDatePicker() }
        binding.dateLayout.setEndIconOnClickListener { openDatePicker() }

        // Si se rotó la pantalla con el calendario abierto, se vuelve a escuchar su resultado.
        @Suppress("UNCHECKED_CAST")
        (supportFragmentManager.findFragmentByTag(DATE_PICKER_TAG) as? MaterialDatePicker<Long>)
            ?.let(::listenToDatePicker)
    }

    private fun openDatePicker() {
        if (supportFragmentManager.findFragmentByTag(DATE_PICKER_TAG) != null) return

        val today = LocalDate.now().toUtcMillis()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.date_picker_title)
            .setSelection(selectedDate?.toUtcMillis() ?: today)
            .setCalendarConstraints(
                CalendarConstraints.Builder()
                    .setStart(today)
                    .setValidator(DateValidatorPointForward.from(today))
                    .build()
            )
            .build()
        listenToDatePicker(picker)
        picker.show(supportFragmentManager, DATE_PICKER_TAG)
    }

    private fun listenToDatePicker(picker: MaterialDatePicker<Long>) {
        picker.addOnPositiveButtonClickListener { millis ->
            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
            selectedTime = null
            binding.dateLayout.error = null
            renderDate()
            renderTimeSlots()
        }
    }

    private fun renderDate() {
        binding.dateInput.setText(selectedDate?.toDisplayText().orEmpty())
    }

    // ===== Hora =====

    /** Muestra los horarios del día; los ocupados o ya pasados aparecen deshabilitados. */
    private fun renderTimeSlots() {
        binding.timeSlots.removeAllViews()
        val date = selectedDate
        binding.timeHint.isVisible = date == null
        binding.timeLegend.isVisible = date != null
        if (date == null) return

        val taken = repository.takenTimes(date)
        val now = LocalDateTime.now()
        selectedTime?.let { if (it in taken) selectedTime = null }

        for (slot in Clinic.TIME_SLOTS) {
            val chip = layoutInflater.inflate(R.layout.item_time_chip, binding.timeSlots, false) as Chip
            chip.id = View.generateViewId()
            chip.tag = slot
            chip.text = slot.toDisplayText()
            chip.isEnabled = slot !in taken && LocalDateTime.of(date, slot).isAfter(now)
            chip.isChecked = chip.isEnabled && slot == selectedTime
            binding.timeSlots.addView(chip)
        }
    }

    // ===== Confirmar =====

    private fun schedule() {
        if (isSubmitting) return
        val service = selectedService
        val date = selectedDate
        val time = selectedTime
        val reason = binding.reasonInput.text?.toString()?.trim().orEmpty()
        val reasonIsValid = reason.length >= MIN_REASON_LENGTH

        val needsPhone = session.numcel().isNullOrBlank()
        val contactPhone = if (needsPhone) {
            binding.contactPhoneInput.text?.toString()?.trim().orEmpty()
        } else {
            session.numcel().orEmpty()
        }
        val phoneDigits = contactPhone.filter(Char::isDigit)
        val phoneIsValid = !needsPhone || phoneDigits.length >= MIN_PHONE_DIGITS

        binding.serviceLayout.error = if (service == null) getString(R.string.error_service) else null
        binding.dateLayout.error = if (date == null) getString(R.string.error_date) else null
        binding.timeError.isVisible = date != null && time == null
        binding.reasonLayout.error = if (reasonIsValid) null else getString(R.string.error_reason)
        binding.contactPhoneLayout.error = if (phoneIsValid) null else getString(R.string.error_contact_phone)
        if (service == null || date == null || time == null || !reasonIsValid || !phoneIsValid) return

        if (needsPhone) {
            session.updateNumcel(contactPhone)
        }

        isSubmitting = true
        binding.confirmButton.isEnabled = false

        executor.execute {
            val result = runCatching {
                repository.createAppointment(date, time, service, reason, contactPhone)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isSubmitting = false
                binding.confirmButton.isEnabled = true
                result.onSuccess { appointment ->
                    createdAppointmentId = appointment.id
                    showConfirmation(appointment)
                }.onFailure { error ->
                    val message = (error as? ApiException)?.serverMessage
                        ?: getString(R.string.appointment_save_error_generic)
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.appointment_save_error_title)
                        .setMessage(message)
                        .setPositiveButton(R.string.done, null)
                        .show()
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun showConfirmation(appointment: Appointment) {
        hideKeyboard()
        binding.scroll.scrollTo(0, 0)
        binding.formCard.isVisible = false
        binding.confirmationCard.isVisible = true
        binding.confirmationMessage.text = getString(
            R.string.confirmation_message,
            appointment.date.toSentenceText(),
            appointment.time.toDisplayText(),
        )
        binding.payNowButton.setOnClickListener {
            startActivity(CheckoutActivity.intent(this, appointment.id))
            finish()
        }
        binding.backToListButton.setOnClickListener { finish() }
    }

    private fun LocalDate.toUtcMillis(): Long =
        atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private companion object {
        const val MIN_REASON_LENGTH = 5
        const val MIN_PHONE_DIGITS = 7
        const val DATE_PICKER_TAG = "date_picker"
        const val STATE_SERVICE = "service"
        const val STATE_DATE = "date"
        const val STATE_TIME = "time"
        const val STATE_CREATED_ID = "created_appointment_id"

        /**
         * 👈 CAMBIO: catálogo EXACTO de `reason` del backend (TREATMENTS).
         * Debe coincidir carácter por carácter con el array del servidor.
         */
        val BACKEND_TREATMENT_REASONS: Set<String> = setOf(
            "Cita de valoración",
            "Restauraciones",
            "Limpieza Dental y Revisión General",
            "Resina (Empaste por caries)",
            "Ajuste de Brackets (Ortodoncia)",
            "Extracción Simple / Muela",
            "Blanqueamiento Dental",
            "Endodoncia (Tratamiento de conducto)",
            "Valoración para Implante",
            "Urgencia Dental (Dolor agudo)"
        )
    }
}