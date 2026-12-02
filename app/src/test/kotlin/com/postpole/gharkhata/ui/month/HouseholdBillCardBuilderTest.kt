package com.postpole.gharkhata.ui.month

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.BillCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HouseholdBillCardBuilderTest {
    // PDF output (PdfDocument) is native-backed and does not run under Robolectric, so only its pagination is tested.
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val strings = StringSource { id, args -> context.getString(id, *args) }
    private val builder = HouseholdBillCardBuilder(strings, Locale.ENGLISH)
    private val text = HouseholdBillTextFormatter(strings, Locale.ENGLISH)
    private val playUrl = "https://play.google.com/store/apps/details?id=com.postpole.gharkhata"

    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()
    private val today = day(11, 5)

    private fun provider(id: Long, name: String, sortOrder: Int = 0) = ProviderEntity(
        id = id, name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = 0x7F, startEpochDay = day(10, 1), createdAt = 0, sortOrder = sortOrder,
    )

    private fun item(p: ProviderEntity, paise: Long, settlements: List<MonthSettlementEntity> = emptyList()): HouseholdBillItem {
        val rates = listOf(RateChangeEntity(providerId = p.id, effectiveFromEpochDay = day(10, 1), amountPaise = paise))
        val bill = BillCalculator.compute(p, rates, emptyList(), 202610, today, settlements)
        return HouseholdBillItem(p, bill, settlements.firstOrNull { it.yearMonth == 202610 })
    }

    @Test fun HouseholdBillCardBuilder_matchesTextFormatterProvidersAndGrandDue() {
        val late = item(provider(1, "Zed", sortOrder = 2), 100_000)
        val paid = item(provider(3, "Bee", 1), 300_000, listOf(MonthSettlementEntity(3, 202610, 300_000, 100_000, day(11, 2))))
        val early = item(provider(2, "Ann", 1), 120_000)
        val items = listOf(late, paid, early)
        val card = builder.build(202610, items)!!
        val msg = text.format(202610, items)!!
        assertEquals(listOf("Ann", "Bee", "Zed"), card.blocks.map { it.name })
        assertEquals("Ghar Khata · October 2026", card.title)
        assertNotNull(card.blocks[1].paidStamp)
        assertNull(card.blocks[0].paidStamp)
        // Same grand-total line as the text pack.
        assertTrue(msg.contains(card.grandTotal))
        assertEquals("All providers, total due: ₹4,200", card.grandTotal)
    }

    @Test fun HouseholdBillCardBuilder_skipsEmpty_keepsPreviousBalance() {
        val empty = item(provider(1, "Idle"), 0)
        val carry = provider(2, "Carry").copy(startEpochDay = day(9, 1))
        val rates = listOf(
            RateChangeEntity(providerId = 2, effectiveFromEpochDay = day(9, 1), amountPaise = 50_000),
            RateChangeEntity(providerId = 2, effectiveFromEpochDay = day(10, 1), amountPaise = 0),
        )
        val carried = HouseholdBillItem(carry, BillCalculator.compute(carry, rates, emptyList(), 202610, today, emptyList()), null)
        val card = builder.build(202610, listOf(empty, carried))!!
        assertEquals(listOf("Carry"), card.blocks.map { it.name })
        assertNull(builder.build(202610, listOf(empty)))
        assertNull(builder.build(202610, emptyList()))
    }

    @Test fun HouseholdBillCardBuilder_includesFooterAndPlayLink() {
        val card = builder.build(202610, listOf(item(provider(1, "Sunita"), 300_000)))!!
        assertEquals("Made with Ghar Khata", card.footer)
        assertEquals(playUrl, card.footerPlay)
        assertEquals("Ghar Khata · October 2026 · continued", card.continuedTitle)
    }

    private fun cardWith(n: Int) = HouseholdBillCardData(
        "T", "T · continued",
        (1..n).map { HouseholdCardBlock("P" + it, "Maid", "₹1,000", if (it == 1) "Paid on 2 Nov 2026 · ₹1,000" else null) },
        "Total", "Made with Ghar Khata", playUrl,
    )

    @Test fun png_oneAndFifteenProviders_widthAndHeightWithinCap() {
        for (n in listOf(1, 15, 30)) {
            val bmp = HouseholdBillImageRenderer.toBitmap(cardWith(n))!!
            assertEquals(1080, bmp.width)
            assertTrue("n=" + n + " h=" + bmp.height, bmp.height in 1..HouseholdBillImageRenderer.MAX_PNG_HEIGHT)
            // Hero is dark, the bottom is the light surface.
            assertTrue(Color.green(bmp.getPixel(10, 40)) < 100)
            assertTrue(Color.green(bmp.getPixel(10, bmp.height - 2)) > 200)
        }
    }

    @Test fun png_tooManyProviders_returnsNullSoCallerFallsBackToPdf() {
        assertNull(HouseholdBillImageRenderer.pngScale(200))
        assertNull(HouseholdBillImageRenderer.toBitmap(cardWith(200)))
    }

    @Test fun pdf_paginates_everyProviderOnSomePage_andAtLeastOnePage() {
        assertEquals(listOf(1), HouseholdBillImageRenderer.paginate(1))
        for (n in 1..40) {
            val pages = HouseholdBillImageRenderer.paginate(n)
            assertTrue(pages.isNotEmpty())
            assertEquals(n, pages.sum())
        }
        assertTrue(HouseholdBillImageRenderer.paginate(15).size > 1)
    }
}
