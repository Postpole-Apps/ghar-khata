package com.postpole.gharkhata.ui.month

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.BillCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class HouseholdBillTextFormatterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val strings = StringSource { id, args -> context.getString(id, *args) }
    private val household = HouseholdBillTextFormatter(strings, Locale.ENGLISH)
    private val single = BillTextFormatter(strings, Locale.ENGLISH)
    private val playUrl = "https://play.google.com/store/apps/details?id=com.postpole.gharkhata"

    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()
    private val today = day(11, 5)

    private fun provider(id: Long, name: String, sortOrder: Int = 0) = ProviderEntity(
        id = id, name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = 0x7F, startEpochDay = day(10, 1), createdAt = 0, sortOrder = sortOrder,
    )

    private fun item(
        p: ProviderEntity,
        monthlyPaise: Long,
        settlements: List<MonthSettlementEntity> = emptyList(),
        ym: Int = 202610,
    ): HouseholdBillItem {
        val rates = listOf(RateChangeEntity(providerId = p.id, effectiveFromEpochDay = day(10, 1), amountPaise = monthlyPaise))
        val bill = BillCalculator.compute(p, rates, emptyList(), ym, today, settlements)
        return HouseholdBillItem(p, bill, settlements.firstOrNull { it.yearMonth == ym })
    }

    @Test fun format_twoProviders_sumsDue_andHasSingleFooterAndPlayLink() {
        val a = item(provider(1, "Sunita"), 300_000)
        val b = item(provider(2, "Raju"), 120_000)
        val text = household.format(202610, listOf(a, b))!!
        assertTrue(text.startsWith("Ghar Khata · October 2026"))
        assertTrue(text.contains("Sunita · October 2026"))
        assertTrue(text.contains("Raju · October 2026"))
        assertTrue(text.contains("All providers, total due: ₹4,200"))
        assertEquals(1, Regex("Made with Ghar Khata").findAll(text).count())
        assertEquals(1, Regex(Regex.escape(playUrl)).findAll(text).count())
        assertTrue(text.endsWith("Made with Ghar Khata\n$playUrl"))
        assertEquals(420_000L, HouseholdBillTextFormatter.grandDuePaise(listOf(a, b)))
    }

    @Test fun format_subtractsPayments_inGrandTotal() {
        val p = provider(1, "Sunita")
        val paid = item(p, 300_000, listOf(MonthSettlementEntity(1, 202610, 300_000, 100_000, day(11, 2))))
        val other = item(provider(2, "Raju"), 120_000)
        assertEquals(200_000L + 120_000L, HouseholdBillTextFormatter.grandDuePaise(listOf(paid, other)))
        val text = household.format(202610, listOf(paid, other))!!
        assertTrue(text.contains("total due: ₹3,200"))
    }

    @Test fun format_ordersBySortOrderThenId() {
        val late = item(provider(1, "Zed", sortOrder = 2), 100_000)
        val earlyB = item(provider(3, "Bee", sortOrder = 1), 100_000)
        val earlyA = item(provider(2, "Ann", sortOrder = 1), 100_000)
        val text = household.format(202610, listOf(late, earlyB, earlyA))!!
        assertTrue(text.indexOf("Ann ·") < text.indexOf("Bee ·"))
        assertTrue(text.indexOf("Bee ·") < text.indexOf("Zed ·"))
    }

    @Test fun format_skipsZeroBillProviders_butKeepsOneWithPreviousBalance() {
        val empty = item(provider(1, "Idle"), 0)
        // Unpaid September carries into October, though October itself bills nothing.
        val carry = provider(2, "Carry").copy(startEpochDay = day(9, 1))
        val carryRates = listOf(
            RateChangeEntity(providerId = 2, effectiveFromEpochDay = day(9, 1), amountPaise = 50_000),
            RateChangeEntity(providerId = 2, effectiveFromEpochDay = day(10, 1), amountPaise = 0),
        )
        val carried = HouseholdBillItem(carry, BillCalculator.compute(carry, carryRates, emptyList(), 202610, today, emptyList()), null)
        assertEquals(50_000L, carried.bill.previousBalancePaise)
        val withTotal = item(provider(3, "Busy"), 100_000)
        assertEquals(0L, empty.bill.totalPaise)
        val text = household.format(202610, listOf(empty, carried, withTotal))!!
        assertFalse(text.contains("Idle"))
        assertTrue(text.contains("Carry · October 2026"))
        assertTrue(text.contains("Busy · October 2026"))
    }

    @Test fun format_allEmpty_returnsNull() {
        assertNull(household.format(202610, listOf(item(provider(1, "Idle"), 0))))
        assertNull(household.format(202610, emptyList()))
    }

    @Test fun billTextFormatter_includeFooterFalse_omitsFooter_defaultKeepsIt() {
        val i = item(provider(1, "Sunita"), 300_000)
        val withFooter = single.format(i.provider, i.bill, i.settlement)
        val without = single.format(i.provider, i.bill, i.settlement, includeFooter = false)
        assertTrue(withFooter.endsWith("Made with Ghar Khata"))
        assertFalse(without.contains("Made with Ghar Khata"))
        assertTrue(withFooter.startsWith(without))
    }

    @Test fun sameHouseholdBill_inHindi_hasLocalizedLabelsAndIdenticalNumbers() {
        val hi = ShareLanguage.HINDI.locale
        val hindiFormatter = HouseholdBillTextFormatter(localizedStrings(context, hi), hi)
        val items = listOf(item(provider(1, "Sunita"), 300_000), item(provider(2, "Raju"), 120_000))
        val en = household.format(202610, items)!!
        val hindi = hindiFormatter.format(202610, items)!!
        assertTrue(en, en.contains("All providers, total due: ₹4,200"))
        assertTrue(hindi, hindi.startsWith("घर खाता · "))
        assertTrue(hindi, hindi.contains("₹4,200") && hindi.contains("₹3,000") && hindi.contains("₹1,200"))
        assertTrue(hindi, hindi.contains("कुल बकाया: ₹3,000"))
        assertFalse(hindi, hindi.contains("October") || hindi.contains("All providers"))
        assertTrue(hindi, hindi.contains("Ghar Khata से बनाया गया"))
    }
}
