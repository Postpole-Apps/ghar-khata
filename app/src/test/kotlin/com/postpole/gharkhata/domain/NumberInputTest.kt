package com.postpole.gharkhata.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberInputTest {

    // ---- quantity ----

    @Test
    fun quantity_acceptsDotAndCommaDecimals() {
        assertEquals(1.5, NumberInput.parseQuantity("1.5")!!, 0.0)
        assertEquals(1.5, NumberInput.parseQuantity("1,5")!!, 0.0)
        assertEquals(2.0, NumberInput.parseQuantity(" 2 ")!!, 0.0)
        assertEquals(999.0, NumberInput.parseQuantity("999")!!, 0.0)
    }

    @Test
    fun quantity_rejectsBadInputWithoutThrowing() {
        for (bad in listOf("", " ", "0", "0.0", "-1", "-1,5", "abc", "1a", "1.2.3", "1,2,3", "999.01", "1000", ".", ",", "NaN", "Infinity", "1e3")) {
            assertNull("qty '$bad'", NumberInput.parseQuantity(bad))
        }
        assertNull(NumberInput.parseQuantity("9".repeat(400)))
    }

    // ---- amount ----

    @Test
    fun amount_acceptsDotCommaAndGrouping() {
        assertEquals(150L, NumberInput.parseAmountPaise("1.5"))
        assertEquals(150L, NumberInput.parseAmountPaise("1,5"))
        assertEquals(6_050L, NumberInput.parseAmountPaise("60.50"))
        assertEquals(123_450L, NumberInput.parseAmountPaise("₹1,234.5"))
        assertEquals(12_345_600L, NumberInput.parseAmountPaise("1,23,456"))
        assertEquals(123_400L, NumberInput.parseAmountPaise("1,234"))
        assertEquals(0L, NumberInput.parseAmountPaise("0"))
    }

    @Test
    fun amount_rejectsNegativeEmptyLettersAndOverflow() {
        for (bad in listOf("", " ", "-5", "-0.5", "abc", "12abc", "1.234", "99999999.01", "100000000")) {
            assertNull("amount '$bad'", NumberInput.parseAmountPaise(bad))
        }
        assertNull(NumberInput.parseAmountPaise("9".repeat(30)))
        assertNull(NumberInput.parseAmountPaise("99999999999999999999"))
    }

    @Test
    fun amount_acceptsTheCap() {
        assertEquals(9_999_999_900L, NumberInput.parseAmountPaise("99999999"))
        assertEquals(9_999_999_900L, NumberInput.parseAmountPaise("9,99,99,999"))
    }

    @Test
    fun moneyParse_neverThrowsOnHugeDigits() {
        assertNull(Money.parse("9".repeat(40)))
        assertEquals(150L, Money.parse("1,5"))
    }
}
