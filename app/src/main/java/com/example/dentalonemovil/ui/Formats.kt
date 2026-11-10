package com.example.dentalonemovil.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MEXICO: Locale = Locale.forLanguageTag("es-MX")
private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d MMM yyyy", MEXICO)
private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", MEXICO)
private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val TIMESTAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", MEXICO)

/** "Lun 12 nov 2026" */
fun LocalDate.toDisplayText(): String = format(SHORT_DATE).replaceFirstChar { it.uppercase() }

/** "lunes 12 de noviembre" (para usar dentro de una frase) */
fun LocalDate.toSentenceText(): String = format(LONG_DATE)

/** "09:30" */
fun LocalTime.toDisplayText(): String = format(TIME)

/** "12 nov 2026, 18:05" a partir de milisegundos */
fun Long.toTimestampText(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(TIMESTAMP)

/** "$1,500.00" */
fun Double.toMoneyText(): String = NumberFormat.getCurrencyInstance(MEXICO).format(this)
