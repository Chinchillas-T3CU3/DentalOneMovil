package com.example.dentalonemovil.ui.payments

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.StringRes
import com.example.dentalonemovil.ui.auth.ProtectedActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.Appointment
import com.example.dentalonemovil.data.DentalRepository
import com.example.dentalonemovil.data.Payment
import com.example.dentalonemovil.databinding.ActivityCheckoutBinding
import com.example.dentalonemovil.databinding.ItemReceiptRowBinding
import com.example.dentalonemovil.ui.applySystemBarsPadding
import com.example.dentalonemovil.ui.enableLightEdgeToEdge
import com.example.dentalonemovil.ui.hideKeyboard
import com.example.dentalonemovil.ui.showStatus
import com.example.dentalonemovil.ui.toDisplayText
import com.example.dentalonemovil.ui.toMoneyText
import com.example.dentalonemovil.ui.toSentenceText
import com.example.dentalonemovil.ui.toTimestampText

/**
 * Pago de una cita: con tarjeta (simulado, no hace cargos reales) o en la clínica.
 * Al terminar muestra el comprobante.
 */
class CheckoutActivity : ProtectedActivity() {

    private lateinit var binding: ActivityCheckoutBinding
    private lateinit var repository: DentalRepository
    private lateinit var appointment: Appointment
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var isProcessing = false

    // Resultado ya mostrado; se guarda para no perderlo al rotar la pantalla.
    private var paymentId: String? = null
    private var choseClinic = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        enableLightEdgeToEdge()
        binding = ActivityCheckoutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarsPadding()
        binding.toolbar.setNavigationOnClickListener { finish() }
        repository = DentalRepository(this)

        val found = intent.getStringExtra(EXTRA_APPOINTMENT_ID)?.let(repository::appointment)
        if (found == null) {
            finish()
            return
        }
        appointment = found
        paymentId = savedInstanceState?.getString(STATE_PAYMENT_ID)
        choseClinic = savedInstanceState?.getBoolean(STATE_CHOSE_CLINIC) ?: false

        renderSummary()
        binding.methodToggle.addOnButtonCheckedListener { _, _, _ -> renderMethod() }
        renderMethod()
        setUpCardForm()
        binding.clinicButton.setOnClickListener { payAtClinic() }
        binding.doneButton.setOnClickListener { finish() }

        val payment = paymentId?.let(repository::payment)
        when {
            payment != null -> showReceipt(payment)
            choseClinic -> showClinicResult()
            // Ya estaba pagada o cancelada: no hay nada que cobrar.
            !appointment.status.isAwaitingPayment -> finish()
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        renderMethod()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PAYMENT_ID, paymentId)
        outState.putBoolean(STATE_CHOSE_CLINIC, choseClinic)
    }

    private fun renderSummary() {
        binding.summaryService.text = appointment.service
        binding.summaryStatus.showStatus(appointment.status)
        binding.summaryDateTime.text = getString(
            R.string.date_time,
            appointment.date.toDisplayText(),
            appointment.time.toDisplayText(),
        )
        binding.summaryAmount.text = appointment.price.toMoneyText()
        binding.payButton.text = getString(R.string.checkout_pay, appointment.price.toMoneyText())
    }

    private fun renderMethod() {
        val payWithCard = binding.methodToggle.checkedButtonId == R.id.method_card
        binding.cardForm.isVisible = payWithCard
        binding.clinicForm.isVisible = !payWithCard
    }

    // ===== Tarjeta =====

    private fun setUpCardForm() {
        binding.cardNumberInput.addTextChangedListener(CardNumberFormatter())
        binding.expiryInput.addTextChangedListener(ExpiryDateFormatter())
        listOf(binding.cardNameLayout, binding.cardNumberLayout, binding.expiryLayout, binding.cvvLayout)
            .forEach { layout -> layout.editText?.doAfterTextChanged { layout.error = null } }
        binding.payButton.setOnClickListener { payWithCard() }
    }

    private fun payWithCard() {
        if (isProcessing) return
        val name = binding.cardNameInput.text?.toString()?.trim().orEmpty()
        val number = binding.cardNumberInput.text?.filter(Char::isDigit)?.toString().orEmpty()
        val expiry = binding.expiryInput.text?.toString().orEmpty()
        val cvv = binding.cvvInput.text?.toString().orEmpty()

        val nameIsValid = name.length >= MIN_NAME_LENGTH
        val numberIsValid = CardValidation.isValidNumber(number)
        val expiryIsValid = CardValidation.isValidExpiry(expiry)
        val cvvIsValid = CardValidation.isValidCvv(cvv)

        binding.cardNameLayout.error = if (nameIsValid) null else getString(R.string.error_card_name)
        binding.cardNumberLayout.error = if (numberIsValid) null else getString(R.string.error_card_number)
        binding.expiryLayout.error = if (expiryIsValid) null else getString(R.string.error_card_expiry)
        binding.cvvLayout.error = if (cvvIsValid) null else getString(R.string.error_card_cvv)
        if (!nameIsValid || !numberIsValid || !expiryIsValid || !cvvIsValid) return

        isProcessing = true
        binding.payButton.isEnabled = false

        executor.execute {
            val payment = repository.payAppointment(appointment.id, number.takeLast(4))
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isProcessing = false
                binding.payButton.isEnabled = true
                paymentId = payment.id
                showReceipt(payment)
            }
        }
    }

    // ===== En clínica =====

    private fun payAtClinic() {
        if (isProcessing) return
        isProcessing = true
        binding.clinicButton.isEnabled = false

        executor.execute {
            repository.choosePayAtClinic(appointment.id)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isProcessing = false
                binding.clinicButton.isEnabled = true
                choseClinic = true
                showClinicResult()
            }
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    // ===== Resultado =====

    private fun showReceipt(payment: Payment) {
        showResult(R.string.receipt_eyebrow, R.string.receipt_title, getString(R.string.receipt_message))
        addReceiptRow(R.string.receipt_folio, payment.id)
        addReceiptRow(R.string.receipt_concept, payment.concept)
        addReceiptRow(
            R.string.receipt_appointment,
            getString(
                R.string.date_time,
                payment.appointmentDate.toDisplayText(),
                payment.appointmentTime.toDisplayText(),
            ),
        )
        addReceiptRow(R.string.receipt_method, getString(R.string.receipt_card, payment.cardLast4))
        addReceiptRow(R.string.receipt_paid_at, payment.paidAt.toTimestampText())
        addReceiptRow(R.string.receipt_total, payment.amount.toMoneyText())
    }

    private fun showClinicResult() {
        showResult(
            R.string.clinic_eyebrow,
            R.string.clinic_title,
            getString(
                R.string.clinic_message,
                appointment.date.toSentenceText(),
                appointment.time.toDisplayText(),
                appointment.price.toMoneyText(),
            ),
        )
    }

    private fun showResult(@StringRes eyebrow: Int, @StringRes title: Int, message: String) {
        hideKeyboard()
        binding.checkoutContent.isVisible = false
        binding.resultCard.isVisible = true
        binding.resultEyebrow.setText(eyebrow)
        binding.resultTitle.setText(title)
        binding.resultMessage.text = message
        binding.receiptRows.removeAllViews()
        binding.scroll.scrollTo(0, 0)
    }

    private fun addReceiptRow(@StringRes label: Int, value: String) {
        val row = ItemReceiptRowBinding.inflate(layoutInflater, binding.receiptRows, true)
        row.label.setText(label)
        row.value.text = value
    }

    companion object {
        private const val EXTRA_APPOINTMENT_ID = "appointment_id"
        private const val STATE_PAYMENT_ID = "payment_id"
        private const val STATE_CHOSE_CLINIC = "chose_clinic"
        private const val MIN_NAME_LENGTH = 3

        fun intent(context: Context, appointmentId: String): Intent =
            Intent(context, CheckoutActivity::class.java)
                .putExtra(EXTRA_APPOINTMENT_ID, appointmentId)
    }
}
