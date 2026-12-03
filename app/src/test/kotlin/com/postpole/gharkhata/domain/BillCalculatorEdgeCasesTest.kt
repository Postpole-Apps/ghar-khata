package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.AdjustmentKind
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthAdjustmentEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * Edge cases of the month total: month lengths (28/29/30/31 days), a rate change mid-month, Saturday/Sunday
 * usual quantities, skipped/holiday days, a provider added mid-month and an amount already given.
 * Amounts are in paise (5000 = ₹50). Every month is billed in full (today is far in the future).
 */
class BillCalculatorEdgeCasesTest {
    private val today = LocalDate.of(2030, 1, 1).toEpochDay()
    private val longAgo = LocalDate.of(2020, 1, 1).toEpochDay()

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    private fun provider(
        mode: BillingMode,
        mask: Int = Schedule.ALL_DAYS,
        defaultQty: Double = 1.0,
        weekendQty: Double? = null,
        leaves: Int = 0,
        start: Long = longAgo,
    ) = ProviderEntity(
        id = 1, name = "P", type = ProviderType.OTHER, billingMode = mode, unitLabel = "u",
        defaultQty = defaultQty, weekendQty = weekendQty, scheduleMask = mask, paidLeavesPerMonth = leaves,
        startEpochDay = start, createdAt = 0,
    )

    private fun rate(from: Long, paise: Long) = RateChangeEntity(providerId = 1, effectiveFromEpochDay = from, amountPaise = paise)
    private fun mark(d: Long, s: DayStatus, qty: Double? = null) = DayMarkEntity(1, d, s, qty, null, 0)

    private fun given(ym: Int, paise: Long) = MonthAdjustmentEntity(
        providerId = 1, yearMonth = ym, kind = AdjustmentKind.ALREADY_GIVEN, amountPaise = paise, recordedOnEpochDay = 0,
    )

    private fun total(
        p: ProviderEntity,
        paise: Long,
        ym: Int,
        marks: List<DayMarkEntity> = emptyList(),
        adjustments: List<MonthAdjustmentEntity> = emptyList(),
        inactive: List<ProviderInactivePeriodEntity> = emptyList(),
    ) = BillCalculator.compute(p, listOf(rate(longAgo, paise)), marks, ym, today, emptyList(), adjustments, inactive)

    // ---- month lengths ----

    // Daily milk 1 unit × 5000 paise for every day of the month.
    @Test fun perUnit_monthLengths() {
        val p = provider(BillingMode.PER_UNIT)
        assertEquals(28 * 5000L, total(p, 5000, 202702).totalPaise) // Feb 2027, non-leap
        assertEquals(29 * 5000L, total(p, 5000, 202802).totalPaise) // Feb 2028, leap
        assertEquals(30 * 5000L, total(p, 5000, 202604).totalPaise) // April
        assertEquals(31 * 5000L, total(p, 5000, 202701).totalPaise) // January
    }

    // 1900 is not a leap year, 2000 is: Feb has 28 and 29 days.
    @Test fun perUnit_februaryCenturyRule() {
        val p = provider(BillingMode.PER_UNIT, start = day(1900, 2, 1))
        val feb1900 = BillCalculator.compute(p, listOf(rate(day(1900, 2, 1), 100)), emptyList(), 190002, day(2100, 1, 1), emptyList())
        assertEquals(28 * 100L, feb1900.totalPaise)
        val p2 = provider(BillingMode.PER_UNIT, start = day(2000, 2, 1))
        val feb2000 = BillCalculator.compute(p2, listOf(rate(day(2000, 2, 1), 100)), emptyList(), 200002, day(2100, 1, 1), emptyList())
        assertEquals(29 * 100L, feb2000.totalPaise)
    }

    // A fixed salary is the same in every month length; one absent day costs salary / days-in-month.
    @Test fun monthlyFixed_fullMonthIsSalary_inAnyMonthLength() {
        val p = provider(BillingMode.MONTHLY_FIXED)
        listOf(202702, 202802, 202604, 202701).forEach { assertEquals(300_000L, total(p, 300_000, it).totalPaise) }
    }

    @Test fun monthlyFixed_oneAbsence_dividesByMonthLength() {
        val p = provider(BillingMode.MONTHLY_FIXED)
        // 300000 - 300000/28 = 289285.71 → 289286
        assertEquals(289_286L, total(p, 300_000, 202702, listOf(mark(day(2027, 2, 10), DayStatus.ABSENT))).totalPaise)
        // 300000 - 300000/29 = 289655.17 → 289655
        assertEquals(289_655L, total(p, 300_000, 202802, listOf(mark(day(2028, 2, 10), DayStatus.ABSENT))).totalPaise)
        // 300000 - 10000 = 290000
        assertEquals(290_000L, total(p, 300_000, 202604, listOf(mark(day(2026, 4, 10), DayStatus.ABSENT))).totalPaise)
        // 300000 - 300000/31 = 290322.58 → 290323
        assertEquals(290_323L, total(p, 300_000, 202701, listOf(mark(day(2027, 1, 10), DayStatus.ABSENT))).totalPaise)
    }

    // Feb 2027 starts on a Monday: exactly 20 Mon–Fri days; Feb 2028 (leap) has 21 (Tue 1st … Tue 29th).
    @Test fun perVisit_weekdaysInFebruary() {
        val p = provider(BillingMode.PER_VISIT, Schedule.WEEKDAYS)
        assertEquals(20 * 20_000L, total(p, 20_000, 202702).totalPaise)
        assertEquals(21 * 20_000L, total(p, 20_000, 202802).totalPaise)
    }

    // ---- rate change mid-month ----

    // Feb 2027: 14 days at 5000 (1–14), 14 days at 6000 (15–28) = 70000 + 84000.
    @Test fun perUnit_rateChangeMidMonth_nonLeapFebruary() {
        val p = provider(BillingMode.PER_UNIT)
        val bill = BillCalculator.compute(
            p, listOf(rate(longAgo, 5000), rate(day(2027, 2, 15), 6000)), emptyList(), 202702, today, emptyList(),
        )
        assertEquals(154_000L, bill.totalPaise)
    }

    // Rate change on the 1st of the month applies to the whole month; on the last day only to that day.
    @Test fun perUnit_rateChangeOnFirstAndLastDay() {
        val p = provider(BillingMode.PER_UNIT)
        val first = BillCalculator.compute(
            p, listOf(rate(longAgo, 5000), rate(day(2026, 12, 1), 6000)), emptyList(), 202612, today, emptyList(),
        )
        assertEquals(31 * 6000L, first.totalPaise)
        val last = BillCalculator.compute(
            p, listOf(rate(longAgo, 5000), rate(day(2026, 12, 31), 6000)), emptyList(), 202612, today, emptyList(),
        )
        assertEquals(30 * 5000L + 6000L, last.totalPaise)
    }

    // A rate that changes in the next month does not touch this one.
    @Test fun perUnit_rateChangeNextMonth_notApplied() {
        val p = provider(BillingMode.PER_UNIT)
        val bill = BillCalculator.compute(
            p, listOf(rate(longAgo, 5000), rate(day(2028, 3, 1), 9000)), emptyList(), 202802, today, emptyList(),
        )
        assertEquals(29 * 5000L, bill.totalPaise)
    }

    // ---- Saturday/Sunday usual quantities ----

    // Nov 2026: 9 weekend days, 21 weekdays. 21 × 1 + 9 × 1.5 = 34.5 units × 5000.
    @Test fun weekendQty_appliesToSaturdayAndSunday() {
        val p = provider(BillingMode.PER_UNIT, weekendQty = 1.5)
        assertEquals(172_500L, total(p, 5000, 202611).totalPaise)
    }

    // Feb 2027 has exactly 4 Saturdays and 4 Sundays: 20 × 1 + 8 × 2 = 36 units.
    @Test fun weekendQty_februaryHasFourWeekends() {
        val p = provider(BillingMode.PER_UNIT, weekendQty = 2.0)
        assertEquals(36 * 5000L, total(p, 5000, 202702).totalPaise)
    }

    // Weekend quantity of 0 means no delivery on Saturday and Sunday.
    @Test fun weekendQty_zero_billsNothingOnWeekends() {
        val p = provider(BillingMode.PER_UNIT, weekendQty = 0.0)
        assertEquals(20 * 5000L, total(p, 5000, 202702).totalPaise)
    }

    // An explicit quantity on a weekend day overrides the weekend usual quantity.
    // Nov 2026: 21 + 8 × 1.5 + 3 (Sat 7th marked qty 3) = 36 units.
    @Test fun weekendQty_explicitMarkOverrides_andAbsentRemovesIt() {
        val p = provider(BillingMode.PER_UNIT, weekendQty = 1.5)
        val sat = day(2026, 11, 7)
        assertEquals(180_000L, total(p, 5000, 202611, listOf(mark(sat, DayStatus.PRESENT, 3.0))).totalPaise)
        // Absent on that Saturday: 21 + 8 × 1.5 = 33 units.
        assertEquals(165_000L, total(p, 5000, 202611, listOf(mark(sat, DayStatus.ABSENT))).totalPaise)
    }

    // An EXTRA mark without a quantity on an unscheduled Saturday uses the weekend usual quantity.
    @Test fun weekendQty_extraWithoutQty_onUnscheduledSaturday() {
        val p = provider(BillingMode.PER_UNIT, Schedule.WEEKDAYS, weekendQty = 1.5)
        val sat = day(2026, 11, 7)
        assertEquals((21 + 1.5).times(5000).toLong(), total(p, 5000, 202611, listOf(mark(sat, DayStatus.EXTRA))).totalPaise)
    }

    // ---- skipped / holiday days ----

    // Days marked absent (skipped / holiday) are not billed in PER_UNIT.
    @Test fun perUnit_skippedDays_notBilled() {
        val p = provider(BillingMode.PER_UNIT)
        val marks = (1..3).map { mark(day(2028, 2, it), DayStatus.ABSENT) }
        assertEquals(26 * 5000L, total(p, 5000, 202802, marks).totalPaise)
    }

    // Skipping the whole month bills nothing.
    @Test fun perUnit_everyDaySkipped_isZero() {
        val p = provider(BillingMode.PER_UNIT)
        val marks = (1..28).map { mark(day(2027, 2, it), DayStatus.ABSENT) }
        assertEquals(0L, total(p, 5000, 202702, marks).totalPaise)
    }

    // A holiday on a day that is not scheduled is not an absence and changes nothing.
    @Test fun perVisit_absenceOnUnscheduledDay_changesNothing() {
        val p = provider(BillingMode.PER_VISIT, Schedule.WEEKDAYS)
        val sunday = day(2027, 2, 7)
        assertEquals(20 * 20_000L, total(p, 20_000, 202702, listOf(mark(sunday, DayStatus.ABSENT))).totalPaise)
    }

    // Paid leaves cover the first holidays of a month, the rest are deducted (leap Feb: 300000/29 per day).
    // 3 absences, 1 paid leave → 2 deducted: 300000 - 2 × 300000/29 = 279310.34 → 279310.
    @Test fun monthlyFixed_holidaysBeyondPaidLeave_leapFebruary() {
        val p = provider(BillingMode.MONTHLY_FIXED, leaves = 1)
        val marks = (10..12).map { mark(day(2028, 2, it), DayStatus.ABSENT) }
        assertEquals(279_310L, total(p, 300_000, 202802, marks).totalPaise)
    }

    // Days in an archive gap are not billed, whatever mark they carry (Feb 2027: 10th archived, 15th restored → 11–14 skipped).
    @Test fun perUnit_inactiveGap_notBilled() {
        val p = provider(BillingMode.PER_UNIT)
        val gap = listOf(ProviderInactivePeriodEntity(1, 1, day(2027, 2, 10), day(2027, 2, 15)))
        val marks = listOf(mark(day(2027, 2, 12), DayStatus.PRESENT, 5.0))
        assertEquals(24 * 5000L, total(p, 5000, 202702, marks, inactive = gap).totalPaise)
    }

    // ---- provider added mid-month ----

    // Starts 21 Jan 2027 (31-day month): 11 days.
    @Test fun perUnit_startMidMonth_31DayMonth() {
        val p = provider(BillingMode.PER_UNIT, start = day(2027, 1, 21))
        assertEquals(11 * 5000L, total(p, 5000, 202701).totalPaise)
    }

    // 300000 × 11/31 = 106451.61 → 106452.
    @Test fun monthlyFixed_startMidMonth_31DayMonth() {
        val p = provider(BillingMode.MONTHLY_FIXED, start = day(2027, 1, 21))
        assertEquals(106_452L, total(p, 300_000, 202701).totalPaise)
    }

    // Starts 15 Feb 2028 (leap): 15 days of 29 → 300000 × 15/29 = 155172.41 → 155172.
    @Test fun monthlyFixed_startMidMonth_leapFebruary() {
        val p = provider(BillingMode.MONTHLY_FIXED, start = day(2028, 2, 15))
        assertEquals(155_172L, total(p, 300_000, 202802).totalPaise)
    }

    // Starting on the last day bills one day; starting on the 1st bills the whole month; a month before the start bills nothing.
    @Test fun startOnLastDay_firstDay_andBeforeStart() {
        val last = provider(BillingMode.PER_UNIT, start = day(2027, 2, 28))
        assertEquals(5000L, total(last, 5000, 202702).totalPaise)
        val first = provider(BillingMode.PER_UNIT, start = day(2027, 2, 1))
        assertEquals(28 * 5000L, total(first, 5000, 202702).totalPaise)
        assertEquals(0L, total(first, 5000, 202701).totalPaise)
    }

    // ---- amount already given ----

    @Test fun alreadyGiven_reducesDue_inEveryMonthLength() {
        listOf(202702 to 28, 202802 to 29, 202604 to 30, 202701 to 31).forEach { (ym, days) ->
            // Starts on the 1st so no earlier unsettled month is carried in.
            val p = provider(BillingMode.PER_UNIT, start = day(ym / 100, ym % 100, 1))
            val bill = total(p, 5000, ym, adjustments = listOf(given(ym, 20_000)))
            assertEquals(days * 5000L - 20_000L, bill.totalPaise)
            assertEquals(days * 5000L - 20_000L, bill.duePaise)
        }
    }

    // Combined with an absence and a paid-in-part start: 300000 − 300000/29 (one absence) − 50000 given.
    @Test fun alreadyGiven_withAbsence_leapFebruary() {
        val p = provider(BillingMode.MONTHLY_FIXED, start = day(2028, 2, 1))
        val bill = total(
            p, 300_000, 202802, listOf(mark(day(2028, 2, 10), DayStatus.ABSENT)), listOf(given(202802, 50_000)),
        )
        // 289655.17 − 50000 = 239655.17 → the exact total is rounded once (289655 − 50000).
        assertEquals(239_655L, bill.duePaise)
    }

    // Given amount on a provider that started mid-month reduces the prorated total.
    @Test fun alreadyGiven_withMidMonthStart() {
        val p = provider(BillingMode.PER_UNIT, start = day(2027, 1, 21))
        val bill = total(p, 5000, 202701, adjustments = listOf(given(202701, 10_000)))
        assertEquals(11 * 5000L - 10_000L, bill.duePaise)
    }

    // A given amount for another month does not touch this one.
    @Test fun alreadyGiven_otherMonth_isIgnored() {
        val p = provider(BillingMode.PER_UNIT, start = day(2027, 2, 1))
        assertEquals(28 * 5000L, total(p, 5000, 202702, adjustments = listOf(given(202701, 10_000))).duePaise)
    }
}
