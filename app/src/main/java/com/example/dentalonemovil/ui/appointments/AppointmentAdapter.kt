package com.example.dentalonemovil.ui.appointments

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.Appointment
import com.example.dentalonemovil.databinding.ItemAppointmentBinding
import com.example.dentalonemovil.ui.showStatus
import com.example.dentalonemovil.ui.toDisplayText
import com.example.dentalonemovil.ui.toMoneyText

/**
 * Tarjetas de cita. Se usa en Citas (con botón Cancelar) y en Pagos
 * para los pendientes (sin [onCancel], solo con el botón Pagar).
 */
class AppointmentAdapter(
    private val onPay: (Appointment) -> Unit,
    private val onCancel: ((Appointment) -> Unit)? = null,
) : ListAdapter<Appointment, AppointmentAdapter.ViewHolder>(AppointmentDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return ViewHolder(ItemAppointmentBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemAppointmentBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(appointment: Appointment) {
            val context = binding.root.context
            binding.dateTime.text = context.getString(
                R.string.date_time,
                appointment.date.toDisplayText(),
                appointment.time.toDisplayText(),
            )
            binding.status.showStatus(appointment.status)
            binding.service.text = appointment.service
            binding.reason.text = appointment.reason
            binding.price.text = appointment.price.toMoneyText()

            val awaitingPayment = appointment.status.isAwaitingPayment
            binding.actions.isVisible = awaitingPayment
            binding.cancelButton.isVisible = awaitingPayment && onCancel != null
            binding.payButton.setOnClickListener { onPay(appointment) }
            binding.cancelButton.setOnClickListener { onCancel?.invoke(appointment) }
        }
    }
}

private object AppointmentDiff : DiffUtil.ItemCallback<Appointment>() {
    override fun areItemsTheSame(oldItem: Appointment, newItem: Appointment) = oldItem.id == newItem.id

    override fun areContentsTheSame(oldItem: Appointment, newItem: Appointment) = oldItem == newItem
}
