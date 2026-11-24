package com.example.dentalonemovil.ui.payments

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.Payment
import com.example.dentalonemovil.databinding.ItemPaymentBinding
import com.example.dentalonemovil.ui.toDisplayText
import com.example.dentalonemovil.ui.toMoneyText
import com.example.dentalonemovil.ui.toTimestampText

/** Historial de pagos realizados. */
class PaymentAdapter : ListAdapter<Payment, PaymentAdapter.ViewHolder>(PaymentDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return ViewHolder(ItemPaymentBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemPaymentBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(payment: Payment) {
            val context = binding.root.context
            binding.concept.text = payment.concept
            binding.amount.text = payment.amount.toMoneyText()
            binding.appointment.text = context.getString(
                R.string.date_time,
                payment.appointmentDate.toDisplayText(),
                payment.appointmentTime.toDisplayText(),
            )
            binding.details.text = context.getString(
                R.string.payment_details,
                payment.paidAt.toTimestampText(),
                payment.paymentMethod,
            )
            binding.folio.text = context.getString(R.string.payment_folio, payment.id)
        }
    }
}

private object PaymentDiff : DiffUtil.ItemCallback<Payment>() {
    override fun areItemsTheSame(oldItem: Payment, newItem: Payment) = oldItem.id == newItem.id

    override fun areContentsTheSame(oldItem: Payment, newItem: Payment) = oldItem == newItem
}
