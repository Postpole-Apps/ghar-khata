package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * November 2026: Nov 1 is a Sunday. Weekend days: 1, 7, 8, 14, 15, 21, 22, 28, 29 (9); weekdays: 21.
 */
class WeekendQtyTest {
    private fun day(d: Int, month: Int = 11) = LocalDate.of(2026, month, d).toEpochDay()
    private val saturday = day(21)
    private val sunday = day(22)
    private val monday = day(23)
    private val afterNov = day(15, 12)

    private fun provider(
        mode: BillingMode = BillingMode.PER_UNIT,
        defaultQty: Double = 1.0,
        weekendQty: Double? = 1.5,
    ) = ProviderEntity(
        id = 1, name = "P", type = ProviderType.MILK, billingMode = mode, unitLabel = "L",
        defaultQty = defaultQty, weekendQty = weekendQty, scheduleMask = Schedule.ALL_DAYS,
        startEpochDay = day(1), createdAt = 0,
    )

    private fun rate(paise: Long) = RateChangeEntity(providerId = 1, effectiveFromEpochDay = day(1, 1), amountPaise = paise)

    private fun bill(p: ProviderEntity, marks: List<DayMarkEntity> = emptyList()) =
        BillCalculator.compute(p, listOf(rate(5000)), marks, 202611, afterNov, emptyList())

    @Test fun usualQty_saturdaySunday_usesWeekendWhenSet() {
        val p = provider()
        assertEquals(1.5, Schedule.usualQty(p, saturday), 0.0)
        assertEquals(1.5, Schedule.usualQty(p, sunday), 0.0)
    }

    @Test fun usualQty_weekday_alwaysDefaultQty() {
        val p = provider()
        (0L..4L).forEach { assertEquals(1.0, Schedule.usualQty(p, monday + it), 0.0) }
    }

    @Test fun usualQty_nullWeekend_matchesDefault() {
        val p = provider(weekendQty = null)
        assertEquals(1.0, Schedule.usualQty(p, saturday), 0.0)
        assertEquals(1.0, Schedule.usualQty(p, sunday), 0.0)
    }

    // 21 weekdays x 1 L + 9 weekend days x 1.5 L = 34.5 L x 5000 = 172500
    @Test fun BillCalculator_weekendUsual_billsSaturdayAtWeekendQty_weekdayAtDefault() {
        assertEquals(172_500L, bill(provider()).totalPaise)
        assertEquals(150_000L, bill(provider(weekendQty = null)).totalPaise)
    }

    @Test fun BillCalculator_presentWithNullQty_usesUsualQtyForThatDay() {
        val marks = listOf(
            DayMarkEntity(1, saturday, DayStatus.PRESENT, null, null, 0),
            DayMarkEntity(1, monday, DayStatus.PRESENT, null, null, 0),
        )
        assertEquals(172_500L, bill(provider(), marks).totalPaise)
    }

    // Sunday Nov 1 stored at 2 L instead of 1.5 L: +0.5 L x 5000 = +2500
    @Test fun BillCalculator_explicitQty_winsOverWeekendUsual() {
        val marks = listOf(DayMarkEntity(1, day(1), DayStatus.PRESENT, 2.0, null, 0))
        assertEquals(175_000L, bill(provider(), marks).totalPaise)
    }

    @Test fun BillCalculator_perVisit_ignoresWeekendQty() {
        assertEquals(150_000L, bill(provider(mode = BillingMode.PER_VISIT)).totalPaise)
    }

    @Test fun BillCalculator_monthlyFixed_ignoresWeekendQty() {
        assertEquals(5_000L, bill(provider(mode = BillingMode.MONTHLY_FIXED)).totalPaise)
    }
}
