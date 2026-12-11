package com.postpole.gharkhata.domain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.ui.month.BillTextFormatter
import com.postpole.gharkhata.ui.month.StringSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Locale

/** Bill text and number parsing must not depend on the device default locale (digits, separators). */
@RunWith(RobolectricTestRunner::class)
class LocaleSafetyTest {
    private val locales = listOf("en-IN", "hi-IN", "de-DE", "ar").map(Locale::forLanguageTag)
    private lateinit var saved: Locale

    @Before fun saveLocale() { saved = Locale.getDefault() }
    @After fun restoreLocale() { Locale.setDefault(saved) }

    private fun <T> inEachLocale(block: (Locale) -> T): Map<Locale, T> =
        locales.associateWith { l -> Locale.setDefault(l); block(l) }

    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()

    @Test fun billText_isIdenticalAcrossDefaultLocales() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val milk = ProviderEntity(
            id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = 0x7F, startEpochDay = day(1, 1), createdAt = 0,
        )
        val rates = listOf(RateChangeEntity(providerId = 1, effectiveFromEpochDay = day(1, 1), amountPaise = 5850))
        val marks = listOf(DayMarkEntity(1, day(10, 4), DayStatus.ABSENT, updatedAt = 0))
        val settled = (1..9).map { com.postpole.gharkhata.data.MonthSettlementEntity(1, 202600 + it, 0, 0, 0) }
        val bill = BillCalculator.compute(milk, rates, marks, 202610, day(11, 5), settled)
        // The formatter locale is pinned so only digits/separators (not month names) are under test.
        val texts = inEachLocale {
            BillTextFormatter(StringSource { id, args -> context.getString(id, *args) }, Locale.ENGLISH)
                .format(milk, bill, marks = marks)
        }
        assertEquals(1, texts.values.toSet().size)
        val text = texts.values.first()
        assert(text.contains("₹")) { text }
        assert(text.none { it.code > 127 && Character.isDigit(it) }) { "native digits in: $text" }
    }

    @Test fun moneyAndQty_formatWithWesternDigits_inEveryLocale() {
        val out = inEachLocale {
            listOf(Money.format(123_456_700), Money.formatWithPaise(-150_050), BillTextFormatter.money(5), BillTextFormatter.qty(1.5))
        }
        assertEquals(1, out.values.toSet().size)
        assertEquals(listOf("₹12,34,567", "-₹1,500.50", "₹0.05", "1.5"), out.values.first())
    }

    @Test fun parser_acceptsDotCommaAndNativeDigits_inEveryLocale() {
        val inputs = mapOf(
            "1234.5" to 123_450L, "1234,5" to 123_450L, "₹1,234" to 123_400L, "१२३४.५०" to 123_450L,
            "١٢٣٤٫٥" to 123_450L, "१२,३४,५६७" to 123_456_700L,
        )
        inEachLocale {
            for ((text, paise) in inputs) assertEquals(text, paise, Money.parse(text))
            assertEquals(1.5, NumberInput.parseQty("1,5")!!, 0.0)
            assertEquals(2.25, NumberInput.parseQty("२.२५")!!, 0.0)
            assertEquals(0.5, NumberInput.parseQty("٠٫٥")!!, 0.0)
        }
    }

    @Test fun parser_neverThrows_onGarbage() {
        val garbage = listOf("", " ", "abc", "1.2.3", "1,2,3,", "₹", "-", "९९९९९९९९९९९९९९९९९९९९", "1e5", "١٢٣abc", "NaN")
        inEachLocale {
            for (g in garbage) {
                NumberInput.parseAmountPaise(g)
                NumberInput.parseAmountPaiseOrZero(g)
                NumberInput.parseQty(g)
                Money.parse(g)
            }
        }
        assertNull(NumberInput.parseAmountPaise("abc"))
    }

    @Test fun plainAmount_roundTripsThroughParser_inEveryLocale() {
        inEachLocale {
            for (paise in listOf(100L, 170_050L, 170_005L, 99L, 123_456_789L)) {
                val text = com.postpole.gharkhata.ui.month.plainAmount(paise)
                assertEquals(text, paise, NumberInput.parseAmountPaise(text))
            }
        }
    }
}
