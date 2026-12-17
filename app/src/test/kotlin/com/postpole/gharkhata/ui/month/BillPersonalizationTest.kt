package com.postpole.gharkhata.ui.month

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.BillCalculator
import com.postpole.gharkhata.domain.BillPersonalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class BillPersonalizationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val strings = StringSource { id, args -> context.getString(id, *args) }
    private val single = BillTextFormatter(strings, Locale.ENGLISH)
    private val household = HouseholdBillTextFormatter(strings, Locale.ENGLISH)
    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()

    private val maid = ProviderEntity(
        id = 1, name = "Sunita", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = 0x7F, startEpochDay = day(10, 1), createdAt = 0,
    )
    private val bill = BillCalculator.compute(
        maid, listOf(RateChangeEntity(providerId = 1, effectiveFromEpochDay = day(10, 1), amountPaise = 300_000)),
        emptyList(), 202610, day(11, 5), emptyList(),
    )
    private val items = listOf(HouseholdBillItem(maid, bill, null))
    private val plain = single.format(maid, bill)

    @Test fun none_isByteIdenticalToToday() {
        assertEquals(plain, single.format(maid, bill, personal = BillPersonalization.NONE))
        assertEquals(household.format(202610, items), household.format(202610, items, BillPersonalization.NONE))
    }

    @Test fun greetingOnly_isPrepended() {
        val text = single.format(maid, bill, personal = BillPersonalization("Namaste Sunita ji", null))
        assertEquals("Namaste Sunita ji\n\n$plain", text)
    }

    @Test fun footerOnly_isAppendedAfterTheBrandFooter() {
        val text = single.format(maid, bill, personal = BillPersonalization(null, "Thank you"))
        assertEquals("$plain\n\nThank you", text)
    }

    @Test fun both() {
        val text = single.format(maid, bill, personal = BillPersonalization("Hello", "Bye"))
        assertEquals("Hello\n\n$plain\n\nBye", text)
    }

    @Test fun household_greetingAndFooter() {
        val base = household.format(202610, items)!!
        val text = household.format(202610, items, BillPersonalization("Hello", "Bye"))!!
        assertEquals("Hello\n\n$base\n\nBye", text)
    }

    @Test fun hindiLocale_keepsHindiGreetingAndFooterVerbatim() {
        val hi = BillTextFormatter(strings, Locale("hi", "IN"))
        val text = hi.format(maid, bill, personal = BillPersonalization("नमस्ते सुनीता जी", "धन्यवाद"))
        assertTrue(text, text.startsWith("नमस्ते सुनीता जी\n\n"))
        assertTrue(text, text.endsWith("\n\nधन्यवाद"))
    }

    @Test fun cards_carryTheValues_andDefaultToNull() {
        val builder = BillCardBuilder(strings, Locale.ENGLISH)
        val off = builder.build(maid, bill, null)
        assertNull(off.greeting)
        assertNull(off.personalFooter)
        val on = builder.build(maid, bill, null, BillPersonalization("Hello", "Bye"))
        assertEquals("Hello", on.greeting)
        assertEquals("Bye", on.personalFooter)

        val hb = HouseholdBillCardBuilder(strings, Locale.ENGLISH)
        assertNull(hb.build(202610, items)!!.greeting)
        val hOn = hb.build(202610, items, BillPersonalization("Hello", "Bye"))!!
        assertEquals("Hello", hOn.greeting)
        assertEquals("Bye", hOn.personalFooter)
    }

    @Test fun paginate_reservesRoomOnlyWhenSet() {
        assertEquals(HouseholdBillImageRenderer.paginate(5), HouseholdBillImageRenderer.paginate(5, 0f, 0f))
        val total = { n: Int, g: Float, f: Float -> HouseholdBillImageRenderer.paginate(n, g, f).sum() }
        for (n in 1..40) assertEquals(n, total(n, BillImageRenderer.GREETING_H, BillImageRenderer.PERSONAL_FOOTER_H))
    }

    @Test fun blankAndWhitespace_areUnset_andCapsApply() {
        assertNull(BillPersonalization.clean("   \n ", 60))
        assertNull(BillPersonalization.clean(null, 60))
        assertEquals("a b", BillPersonalization.clean("  a \n b ", 60))
        assertEquals(60, BillPersonalization.clean("x".repeat(100), BillPersonalization.GREETING_MAX)!!.length)
        assertEquals(80, BillPersonalization.clean("x".repeat(100), BillPersonalization.FOOTER_MAX)!!.length)
    }

    @Test fun nonPro_getsNothing() {
        assertEquals(BillPersonalization.NONE, BillPersonalization.of(false, "Hello", "Bye"))
        assertEquals(BillPersonalization("Hello", "Bye"), BillPersonalization.of(true, " Hello ", "Bye"))
        assertEquals(BillPersonalization.NONE, BillPersonalization.of(true, " ", ""))
    }
}
