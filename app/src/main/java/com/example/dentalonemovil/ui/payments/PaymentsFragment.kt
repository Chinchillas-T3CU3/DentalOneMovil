package com.example.dentalonemovil.ui.payments

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.DentalRepository
import com.example.dentalonemovil.databinding.FragmentPaymentsBinding
import com.example.dentalonemovil.ui.appointments.AppointmentAdapter
import com.example.dentalonemovil.ui.toMoneyText

/** Módulo Pagos: totales, citas por pagar e historial de pagos. */
class PaymentsFragment : Fragment(R.layout.fragment_payments) {

    private var _binding: FragmentPaymentsBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: DentalRepository
    private lateinit var pendingAdapter: AppointmentAdapter
    private lateinit var historyAdapter: PaymentAdapter
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPaymentsBinding.bind(view)
        repository = DentalRepository(requireContext())

        pendingAdapter = AppointmentAdapter(onPay = { appointment ->
            startActivity(CheckoutActivity.intent(requireContext(), appointment.id))
        })
        historyAdapter = PaymentAdapter()
        binding.pendingList.adapter = pendingAdapter
        binding.historyList.adapter = historyAdapter
    }

    // Se recarga al volver de la pantalla de pago.
    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun render() {
        val pending = repository.appointments().filter { it.status.isAwaitingPayment }
        val payments = repository.payments()

        binding.paidTotal.text = payments.sumOf { it.amount }.toMoneyText()
        binding.pendingTotal.text = pending.sumOf { it.price }.toMoneyText()

        pendingAdapter.submitList(pending)
        binding.pendingEmpty.isVisible = pending.isEmpty()

        historyAdapter.submitList(payments)
        binding.historyEmpty.isVisible = payments.isEmpty()

        executor.execute {
            val syncedPayments = repository.syncPayments()
            val syncedAppointments = repository.syncAppointments().filter { it.status.isAwaitingPayment }
            view?.post {
                if (_binding != null) {
                    binding.paidTotal.text = syncedPayments.sumOf { it.amount }.toMoneyText()
                    binding.pendingTotal.text = syncedAppointments.sumOf { it.price }.toMoneyText()
                    pendingAdapter.submitList(syncedAppointments)
                    binding.pendingEmpty.isVisible = syncedAppointments.isEmpty()
                    historyAdapter.submitList(syncedPayments)
                    binding.historyEmpty.isVisible = syncedPayments.isEmpty()
                }
            }
        }
    }
}
