package com.postpole.gharkhata.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberInputTest {

    @Test
    fun qty_acceptsDotAndComma() {
        assertEquals(1.5, NumberInput.parseQty("1.5")!!, 0.0)
        assertEquals(1.5, NumberInput.parseQty("1,5")!!, 0.0)
        assertEquals(2.0, NumberInput.parseQty(" 2 ")!!, 0.0)
    }

    @Test
    fun qty_rejectsNegativeZeroEmptyLettersAndHuge() {
        listOf("-1", "0", "0.0", "", "  ", "abc", "1a", "1.2.3", "1,2,3", "999.5", "1000", "99999999999999999999", "NaN", "1e3", "Infinity")
            .forEach { assertNull("'$it'", NumberInput.parseQty(it)) }
    }

    @Test
    fun qty_capIsInclusive() {
        assertEquals(999.0, NumberInput.parseQty("999")!!, 0.0)
    }

    @Test
    fun amount_acceptsDotCommaAndGrouping() {
        assertEquals(150L, NumberInput.parseAmountPaise("1.5"))
        assertEquals(150L, NumberInput.parseAmountPaise("1,5"))
        assertEquals(1250L, NumberInput.parseAmountPaise("12,50"))
        assertEquals(123_456_00L, NumberInput.parseAmountPaise("1,23,456"))
        assertEquals(1_234_00L, NumberInput.parseAmountPaise("1,234"))
    }

    @Test
    fun amount_rejectsNegativeZeroEmptyLettersAndOverflow() {
        listOf("-5", "0", "", "abc", "₹", "5x", "100000000", "99999999999999999999", "9999999999999999999999999", " ", "₹")
            .forEach { assertNull("'$it'", NumberInput.parseAmountPaise(it)) }
    }

    @Test
    fun blankInput_isInvalidForRequiredFields() {
        listOf("", " ", "\t").forEach {
            assertNull("qty '$it'", NumberInput.parseQty(it))
            assertNull("amount '$it'", NumberInput.parseAmountPaise(it))
            assertNull("amountOrZero '$it'", NumberInput.parseAmountPaiseOrZero(it))
        }
    }

    @Test
    fun amount_capIsInclusive() {
        assertEquals(99_999_999L * 100, NumberInput.parseAmountPaise("9,99,99,999"))
    }

    @Test
    fun amountOrZero_allowsZeroButNotNegative() {
        assertEquals(0L, NumberInput.parseAmountPaiseOrZero("0"))
        assertNull(NumberInput.parseAmountPaiseOrZero("-1"))
        assertNull(NumberInput.parseAmountPaiseOrZero("99999999999999999999"))
    }

    @Test
    fun moneyParse_neverThrowsOnHugeDigits() {
        assertNull(Money.parse("9".repeat(40)))
        assertEquals(150L, Money.parse("1,5"))
    }
}
