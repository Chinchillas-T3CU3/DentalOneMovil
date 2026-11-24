package com.example.dentalonemovil.ui

import android.content.res.ColorStateList
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.AppointmentStatus

/** Pinta la etiqueta de estado con los mismos colores que la agenda del web. */
fun TextView.showStatus(status: AppointmentStatus) {
    val (label, background, foreground) = when (status) {
        AppointmentStatus.SCHEDULED ->
            Triple(R.string.status_scheduled, R.color.status_pending_bg, R.color.status_pending_fg)
        AppointmentStatus.PAYMENT_PENDING ->
            Triple(R.string.status_payment_pending, R.color.status_pending_bg, R.color.status_pending_fg)
        AppointmentStatus.PAYMENT_FAILED ->
            Triple(R.string.status_payment_failed, R.color.status_canceled_bg, R.color.status_canceled_fg)
        AppointmentStatus.PENDING_CLINIC_PAYMENT ->
            Triple(R.string.status_clinic_payment, R.color.status_clinic_bg, R.color.status_clinic_fg)
        AppointmentStatus.CONFIRMED ->
            Triple(R.string.status_confirmed, R.color.status_confirmed_bg, R.color.status_confirmed_fg)
        AppointmentStatus.COMPLETED ->
            Triple(R.string.status_completed, R.color.status_completed_bg, R.color.status_completed_fg)
        AppointmentStatus.CANCELED ->
            Triple(R.string.status_canceled, R.color.status_canceled_bg, R.color.status_canceled_fg)
    }
    setText(label)
    setTextColor(ContextCompat.getColor(context, foreground))
    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, background))
}
