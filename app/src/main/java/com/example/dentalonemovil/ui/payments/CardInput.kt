package com.example.dentalonemovil.ui.payments

import android.text.Editable
import android.text.TextWatcher
import java.time.YearMonth

/** Validaciones del formulario de tarjeta (sin Android, para poder probarlas con JUnit). */
object CardValidation {

    /** Algoritmo de Luhn: detecta números de tarjeta mal escritos. */
    fun isValidNumber(digits: String): Boolean {
        if (digits.length !in 13..16 || !digits.all(Char::isDigit)) return false
        val sum = digits.reversed().mapIndexed { index, char ->
            val digit = char.digitToInt()
            if (index % 2 == 1) (digit * 2).let { if (it > 9) it - 9 else it } else digit
        }.sum()
        return sum % 10 == 0
    }

    /** "MM/AA" con un mes válido y que no haya vencido. */
    fun isValidExpiry(text: String, today: YearMonth = YearMonth.now()): Boolean {
        val match = Regex("""(\d{2})/(\d{2})""").matchEntire(text) ?: return false
        val month = match.groupValues[1].toInt()
        val year = 2000 + match.groupValues[2].toInt()
        if (month !in 1..12) return false
        return !YearMonth.of(year, month).isBefore(today)
    }

    fun isValidCvv(text: String): Boolean = text.length in 3..4 && text.all(Char::isDigit)
}

/** Agrupa el número de tarjeta en bloques de 4: "4242 4242 4242 4242". */
class CardNumberFormatter : TextWatcher {
    private var formatting = false

    override fun afterTextChanged(text: Editable) {
        if (formatting) return
        formatting = true
        val digits = text.filter(Char::isDigit).take(16).toString()
        val formatted = digits.chunked(4).joinToString(" ")
        if (formatted != text.toString()) text.replace(0, text.length, formatted)
        formatting = false
    }

    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
}

/** Agrega la diagonal del vencimiento: "1228" -> "12/28". */
class ExpiryDateFormatter : TextWatcher {
    private var formatting = false

    override fun afterTextChanged(text: Editable) {
        if (formatting) return
        formatting = true
        val digits = text.filter(Char::isDigit).take(4).toString()
        val formatted = if (digits.length > 2) "${digits.take(2)}/${digits.drop(2)}" else digits
        if (formatted != text.toString()) text.replace(0, text.length, formatted)
        formatting = false
    }

    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
}
