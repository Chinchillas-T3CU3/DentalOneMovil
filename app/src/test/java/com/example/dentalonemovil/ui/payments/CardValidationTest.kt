package com.example.dentalonemovil.ui.payments

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class CardValidationTest {

    @Test
    fun acceptsTestCardNumber() {
        assertTrue(CardValidation.isValidNumber("4242424242424242"))
    }

    @Test
    fun rejectsMistypedOrShortNumbers() {
        assertFalse(CardValidation.isValidNumber("4242424242424241"))
        assertFalse(CardValidation.isValidNumber("4242"))
        assertFalse(CardValidation.isValidNumber("4242 4242 4242 4242"))
    }

    @Test
    fun expiryMustBeCurrentOrFutureMonth() {
        val today = YearMonth.of(2026, 11)
        assertTrue(CardValidation.isValidExpiry("11/26", today))
        assertTrue(CardValidation.isValidExpiry("01/30", today))
        assertFalse(CardValidation.isValidExpiry("10/26", today))
        assertFalse(CardValidation.isValidExpiry("13/28", today))
        assertFalse(CardValidation.isValidExpiry("1228", today))
    }

    @Test
    fun cvvHasThreeOrFourDigits() {
        assertTrue(CardValidation.isValidCvv("123"))
        assertTrue(CardValidation.isValidCvv("1234"))
        assertFalse(CardValidation.isValidCvv("12"))
        assertFalse(CardValidation.isValidCvv("12a"))
    }
}
