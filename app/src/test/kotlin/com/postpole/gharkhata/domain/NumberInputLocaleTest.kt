package com.postpole.gharkhata.domain

import com.postpole.gharkhata.ui.month.BillTextFormatter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.Locale

/** The parser and bill formatter give identical results whatever the default locale. */
@RunWith(Parameterized::class)
class NumberInputLocaleTest(private val locale: Locale) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun locales(): List<Locale> = listOf(
            Locale.forLanguageTag("en-IN"),
            Locale.forLanguageTag("hi-IN"),
            Locale.forLanguageTag("de-DE"),
            Locale.forLanguageTag("ar"),
        )
    }

    private lateinit var saved: Locale

    @Before fun setLocale() {
        saved = Locale.getDefault()
        Locale.setDefault(locale)
    }

    @After fun restoreLocale() {
        Locale.setDefault(saved)
    }

    @Test fun money_formatsIdentically() {
        assertEquals("₹12,34,567", Money.format(123_456_700))
        assertEquals("₹870", BillTextFormatter.money(87_000))
        assertEquals("₹870.50", BillTextFormatter.money(87_050))
        assertEquals("-₹50", BillTextFormatter.money(-5_000))
    }

    @Test fun qty_formatsIdentically() {
        assertEquals("14", BillTextFormatter.qty(14.0))
        assertEquals("1.5", BillTextFormatter.qty(1.5))
        assertEquals("0.000001", BillTextFormatter.qty(0.000001))
    }

    @Test fun parsing_acceptsDotCommaAndNativeDigits() {
        assertEquals(1.5, NumberInput.parseQty("1.5")!!, 0.0)
        assertEquals(1.5, NumberInput.parseQty("1,5")!!, 0.0)
        assertEquals(1.5, NumberInput.parseQty("१.५")!!, 0.0)
        assertEquals(1.5, NumberInput.parseQty("١٫٥")!!, 0.0)
        assertEquals(1250L, NumberInput.parseAmountPaise("12,50"))
        assertEquals(12_345_600L, NumberInput.parseAmountPaise("1,23,456"))
        assertEquals(12_345_600L, NumberInput.parseAmountPaise("१,२३,४५६"))
        assertEquals(1250L, NumberInput.parseAmountPaise("١٢٫٥٠"))
    }

    @Test fun parsing_neverThrows() {
        listOf("", "abc", "१२abc", "९".repeat(40), "-१", "٠", "1٫2٫3").forEach {
            assertNull("'$it'", NumberInput.parseAmountPaise(it))
            assertNull("'$it'", NumberInput.parseQty(it))
        }
    }

    @Test fun formattedMoney_roundTripsThroughParser() {
        listOf(0L, 5_000L, 87_050L, 123_456_700L).forEach {
            assertEquals(it, Money.parse(BillTextFormatter.money(it)))
        }
    }
}
