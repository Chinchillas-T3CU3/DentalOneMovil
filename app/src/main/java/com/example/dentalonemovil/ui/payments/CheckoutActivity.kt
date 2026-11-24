package com.example.dentalonemovil.ui.payments

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.Appointment
import com.example.dentalonemovil.data.AppointmentStatus
import com.example.dentalonemovil.data.DentalRepository
import com.example.dentalonemovil.data.Payment
import com.example.dentalonemovil.data.auth.session
import com.example.dentalonemovil.data.payments.MercadoPagoClient
import com.example.dentalonemovil.data.payments.MercadoPagoException
import com.example.dentalonemovil.databinding.ActivityCheckoutBinding
import com.example.dentalonemovil.databinding.ItemReceiptRowBinding
import com.example.dentalonemovil.ui.applySystemBarsPadding
import com.example.dentalonemovil.ui.auth.ProtectedActivity
import com.example.dentalonemovil.ui.enableLightEdgeToEdge
import com.example.dentalonemovil.ui.hideKeyboard
import com.example.dentalonemovil.ui.showStatus
import com.example.dentalonemovil.ui.toDisplayText
import com.example.dentalonemovil.ui.toMoneyText
import com.example.dentalonemovil.ui.toSentenceText
import com.example.dentalonemovil.ui.toTimestampText
import java.util.concurrent.Executors

/**
 * Pago de una cita mediante Mercado Pago (Checkout Pro en Custom Tabs) o en la clínica.
 * Al regresar de Mercado Pago consulta el estado real de la cita con short-polling ligero.
 */
class CheckoutActivity : ProtectedActivity() {

    private lateinit var binding: ActivityCheckoutBinding
    private lateinit var repository: DentalRepository
    private lateinit var appointment: Appointment
    private val mercadoPagoClient = MercadoPagoClient()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingPollRunnable: Runnable? = null

    private var isProcessing = false
    private var paymentId: String? = null
    private var choseClinic = false
    private var awaitingMercadoPagoReturn = false
    private var lastPreferenceId: String? = null
    private var showPendingBanner = false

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
        awaitingMercadoPagoReturn = savedInstanceState?.getBoolean(STATE_AWAITING_MP) ?: false
        lastPreferenceId = savedInstanceState?.getString(STATE_PREFERENCE_ID)
        showPendingBanner = savedInstanceState?.getBoolean(STATE_SHOW_PENDING) ?: false

        renderSummary()
        configurePaymentMethods()
        binding.payButton.setOnClickListener { startMercadoPagoCheckout() }
        binding.clinicButton.setOnClickListener { payAtClinic() }
        binding.doneButton.setOnClickListener { finish() }

        val payment = paymentId?.let(repository::payment)
        when {
            payment != null -> showReceipt(payment)
            choseClinic -> showClinicResult()
            showPendingBanner -> showPendingResult()
            !appointment.status.isAwaitingPayment -> finish()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        if (awaitingMercadoPagoReturn && paymentId == null && !choseClinic) {
            verifyMercadoPagoStatus(attempt = 1)
        }
    }

    override fun onPause() {
        cancelScheduledPoll()
        super.onPause()
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        renderMethod()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PAYMENT_ID, paymentId)
        outState.putBoolean(STATE_CHOSE_CLINIC, choseClinic)
        outState.putBoolean(STATE_AWAITING_MP, awaitingMercadoPagoReturn)
        outState.putString(STATE_PREFERENCE_ID, lastPreferenceId)
        outState.putBoolean(STATE_SHOW_PENDING, showPendingBanner)
    }

    override fun onDestroy() {
        cancelScheduledPoll()
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun configurePaymentMethods() {
        val canPayAtClinic = session.canPayAtClinic()
        binding.methodLabel.isVisible = canPayAtClinic
        binding.methodToggle.isVisible = canPayAtClinic
        binding.methodClinic.isVisible = canPayAtClinic
        if (!canPayAtClinic) {
            binding.methodToggle.check(R.id.method_mercado_pago)
        }
        binding.methodToggle.addOnButtonCheckedListener { _, _, _ -> renderMethod() }
        renderMethod()
    }

    private fun renderSummary() {
        val amount = appointment.amountExpected.takeIf { it > 0.0 } ?: appointment.price
        binding.summaryService.text = appointment.service
        binding.summaryStatus.showStatus(appointment.status)
        binding.summaryDateTime.text = getString(
            R.string.date_time,
            appointment.date.toDisplayText(),
            appointment.time.toDisplayText(),
        )
        binding.summaryAmount.text = amount.toMoneyText()
        binding.payButton.text = if (appointment.status == AppointmentStatus.PAYMENT_FAILED) {
            getString(R.string.checkout_mp_retry, amount.toMoneyText())
        } else {
            getString(R.string.checkout_mp_button, amount.toMoneyText())
        }
    }

    private fun renderMethod() {
        val payWithMercadoPago = !session.canPayAtClinic() ||
            binding.methodToggle.checkedButtonId == R.id.method_mercado_pago
        binding.mercadoPagoForm.isVisible = payWithMercadoPago
        binding.clinicForm.isVisible = !payWithMercadoPago
    }

    // ===== Mercado Pago (Checkout Pro en Custom Tabs) =====

    private fun startMercadoPagoCheckout() {
        if (isProcessing) return
        isProcessing = true
        binding.payButton.isEnabled = false
        showStatusBanner(getString(R.string.checkout_mp_loading), isError = false)

        executor.execute {
            val result = runCatching { mercadoPagoClient.createPreference(appointment) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isProcessing = false
                binding.payButton.isEnabled = true
                result.onSuccess { preference ->
                    lastPreferenceId = preference.id
                    awaitingMercadoPagoReturn = true
                    binding.mpStatusMessage.isVisible = false
                    openCustomTab(preference.initPoint)
                }.onFailure { error ->
                    val message = (error as? MercadoPagoException)?.serverMessage
                        ?: getString(R.string.checkout_mp_error_generic)
                    showStatusBanner(message, isError = true)
                }
            }
        }
    }

    private fun openCustomTab(url: String) {
        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        customTabsIntent.launchUrl(this, Uri.parse(url))
    }

    private fun verifyMercadoPagoStatus(attempt: Int) {
        if (isProcessing) return
        isProcessing = true
        binding.payButton.isEnabled = false
        showStatusBanner(getString(R.string.checkout_mp_verifying), isError = false)

        executor.execute {
            val synced = runCatching { repository.syncAppointments() }.getOrDefault(emptyList())
            val updated = synced.firstOrNull { it.id == appointment.id }
            val confirmedPayment = if (updated?.status == AppointmentStatus.CONFIRMED) {
                repository.recordMercadoPagoConfirmation(updated, lastPreferenceId)
            } else {
                null
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isProcessing = false
                if (updated != null) {
                    appointment = updated
                    renderSummary()
                }

                when (updated?.status) {
                    AppointmentStatus.CONFIRMED -> {
                        awaitingMercadoPagoReturn = false
                        binding.payButton.isEnabled = true
                        val receipt = confirmedPayment ?: repository.recordMercadoPagoConfirmation(
                            appointment,
                            lastPreferenceId,
                        )
                        paymentId = receipt.id
                        showReceipt(receipt)
                    }
                    AppointmentStatus.PAYMENT_PENDING -> {
                        awaitingMercadoPagoReturn = false
                        showPendingBanner = true
                        binding.payButton.isEnabled = true
                        showPendingResult()
                    }
                    AppointmentStatus.PAYMENT_FAILED -> {
                        awaitingMercadoPagoReturn = false
                        binding.payButton.isEnabled = true
                        showStatusBanner(getString(R.string.checkout_mp_failed_message), isError = true)
                    }
                    else -> {
                        if (attempt < MAX_POLL_ATTEMPTS) {
                            scheduleNextPoll(attempt + 1)
                        } else {
                            awaitingMercadoPagoReturn = false
                            binding.payButton.isEnabled = true
                            showStatusBanner(getString(R.string.checkout_mp_not_completed), isError = false)
                        }
                    }
                }
            }
        }
    }

    private fun scheduleNextPoll(nextAttempt: Int) {
        cancelScheduledPoll()
        val runnable = Runnable {
            if (!isFinishing && !isDestroyed && awaitingMercadoPagoReturn) {
                verifyMercadoPagoStatus(nextAttempt)
            }
        }
        pendingPollRunnable = runnable
        mainHandler.postDelayed(runnable, POLL_DELAY_MS)
    }

    private fun cancelScheduledPoll() {
        pendingPollRunnable?.let(mainHandler::removeCallbacks)
        pendingPollRunnable = null
    }

    private fun showStatusBanner(message: String, isError: Boolean) {
        binding.mpStatusMessage.isVisible = true
        binding.mpStatusMessage.text = message
        val bgColor = if (isError) R.color.status_canceled_bg else R.color.mint
        val textColor = if (isError) R.color.status_canceled_fg else R.color.teal
        binding.mpStatusMessage.setBackgroundColor(ContextCompat.getColor(this, bgColor))
        binding.mpStatusMessage.setTextColor(ContextCompat.getColor(this, textColor))
    }

    // ===== En clínica =====

    private fun payAtClinic() {
        if (isProcessing || !session.canPayAtClinic()) return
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
        addReceiptRow(R.string.receipt_method, payment.paymentMethod)
        addReceiptRow(R.string.receipt_paid_at, payment.paidAt.toTimestampText())
        addReceiptRow(R.string.receipt_total, payment.amount.toMoneyText())
    }

    private fun showPendingResult() {
        showResult(
            R.string.checkout_mp_pending_eyebrow,
            R.string.checkout_mp_pending_title,
            getString(R.string.checkout_mp_pending_message),
        )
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
        private const val STATE_AWAITING_MP = "awaiting_mp"
        private const val STATE_PREFERENCE_ID = "preference_id"
        private const val STATE_SHOW_PENDING = "show_pending"
        private const val MAX_POLL_ATTEMPTS = 3
        private const val POLL_DELAY_MS = 2_500L

        fun intent(context: Context, appointmentId: String): Intent =
            Intent(context, CheckoutActivity::class.java)
                .putExtra(EXTRA_APPOINTMENT_ID, appointmentId)
    }
}
