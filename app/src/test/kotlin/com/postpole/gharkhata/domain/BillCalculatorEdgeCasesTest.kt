package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.AdjustmentKind
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthAdjustmentEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * Edge cases for [BillCalculator]: month lengths, mid-month rate change, weekend usual quantities,
 * skipped days, a provider added mid-month and an amount already given. Amounts are in paise.
 * Providers start on the 1st of the tested month (unless stated) so no earlier month is carried in.
 */
class BillCalculatorEdgeCasesTest {
    private fun epoch(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private val today = epoch(2035, 1, 1)
    private fun ym(y: Int, m: Int) = y * 100 + m

    private fun provider(
        mode: BillingMode = BillingMode.PER_UNIT,
        start: Long,
        mask: Int = Schedule.ALL_DAYS,
        weekendQty: Double? = null,
        leaves: Int = 0,
    ) = ProviderEntity(
        id = 1, name = "P", type = ProviderType.OTHER, billingMode = mode, unitLabel = "u",
        defaultQty = 1.0, weekendQty = weekendQty, scheduleMask = mask, paidLeavesPerMonth = leaves,
        startEpochDay = start, createdAt = 0,
    )

    private fun rate(from: Long, paise: Long) = RateChangeEntity(providerId = 1, effectiveFromEpochDay = from, amountPaise = paise)
    private fun mark(d: Long, s: DayStatus, qty: Double? = null) = DayMarkEntity(1, d, s, qty, null, 0)
    private fun given(yearMonth: Int, paise: Long) = MonthAdjustmentEntity(
        providerId = 1, yearMonth = yearMonth, kind = AdjustmentKind.ALREADY_GIVEN, amountPaise = paise, recordedOnEpochDay = 0,
    )

    private fun bill(
        p: ProviderEntity,
        y: Int,
        m: Int,
        rates: List<RateChangeEntity>,
        marks: List<DayMarkEntity> = emptyList(),
        adjustments: List<MonthAdjustmentEntity> = emptyList(),
    ) = BillCalculator.compute(p, rates, marks, ym(y, m), today, emptyList(), adjustments)

    private fun fullMonth(mode: BillingMode, y: Int, m: Int, rate: Long): Long {
        val start = epoch(y, m, 1)
        return bill(provider(mode, start), y, m, listOf(rate(start, rate))).totalPaise
    }

    // ---- Month lengths ----

    @Test fun perUnit_monthLengths() {
        assertEquals(28_000L, fullMonth(BillingMode.PER_UNIT, 2027, 2, 1000)) // Feb, non-leap
        assertEquals(29_000L, fullMonth(BillingMode.PER_UNIT, 2028, 2, 1000)) // Feb, leap
        assertEquals(30_000L, fullMonth(BillingMode.PER_UNIT, 2027, 4, 1000))
        assertEquals(31_000L, fullMonth(BillingMode.PER_UNIT, 2027, 1, 1000))
    }

    @Test fun perVisit_monthLengths() {
        assertEquals(28_000L, fullMonth(BillingMode.PER_VISIT, 2027, 2, 1000))
        assertEquals(29_000L, fullMonth(BillingMode.PER_VISIT, 2028, 2, 1000))
        assertEquals(30_000L, fullMonth(BillingMode.PER_VISIT, 2027, 4, 1000))
        assertEquals(31_000L, fullMonth(BillingMode.PER_VISIT, 2027, 1, 1000))
    }

    @Test fun monthlyFixed_fullMonthIsTheSalaryWhateverTheLength() {
        assertEquals(60_000L, fullMonth(BillingMode.MONTHLY_FIXED, 2027, 2, 60_000))
        assertEquals(60_000L, fullMonth(BillingMode.MONTHLY_FIXED, 2028, 2, 60_000))
        assertEquals(60_000L, fullMonth(BillingMode.MONTHLY_FIXED, 2027, 4, 60_000))
        assertEquals(60_000L, fullMonth(BillingMode.MONTHLY_FIXED, 2027, 1, 60_000))
    }

    @Test fun monthlyFixed_oneAbsenceDeductsOneDayOfThatMonthLength() {
        // Salary 31000 over 31 days and 28000 over 28 days: both 1000/day, so one absence costs 1000.
        val jan = epoch(2027, 1, 1)
        val feb = epoch(2027, 2, 1)
        val janBill = bill(provider(BillingMode.MONTHLY_FIXED, jan), 2027, 1, listOf(rate(jan, 31_000)), listOf(mark(epoch(2027, 1, 5), DayStatus.ABSENT)))
        val febBill = bill(provider(BillingMode.MONTHLY_FIXED, feb), 2027, 2, listOf(rate(feb, 28_000)), listOf(mark(epoch(2027, 2, 5), DayStatus.ABSENT)))
        assertEquals(30_000L, janBill.totalPaise)
        assertEquals(27_000L, febBill.totalPaise)
    }

    @Test fun leapYearRules_1900NotLeap_2000Leap() {
        assertEquals(28_000L, fullMonth(BillingMode.PER_UNIT, 1900, 2, 1000))
        assertEquals(29_000L, fullMonth(BillingMode.PER_UNIT, 2000, 2, 1000))
    }

    // ---- Rate change mid-month ----

    @Test fun rateChange_midMonth_splitsTheMonthAtTheEffectiveDay() {
        val start = epoch(2027, 1, 1)
        val b = bill(
            provider(start = start), 2027, 1,
            listOf(rate(start, 1000), rate(epoch(2027, 1, 16), 2000)),
        )
        // 15 days at 1000 + 16 days at 2000.
        assertEquals(15_000L + 32_000L, b.totalPaise)
        assertEquals(2, b.lines.count { it.kind == BillLineKind.RATE_SEGMENT })
    }

    @Test fun rateChange_onFirstAndLastDayAndNextMonth() {
        val start = epoch(2028, 2, 1)
        val p = provider(start = start)
        val old = rate(epoch(2020, 1, 1), 1000)
        assertEquals(58_000L, bill(p, 2028, 2, listOf(old, rate(start, 2000))).totalPaise) // 29 × 2000
        assertEquals(28_000L + 2000L, bill(p, 2028, 2, listOf(old, rate(epoch(2028, 2, 29), 2000))).totalPaise)
        assertEquals(29_000L, bill(p, 2028, 2, listOf(old, rate(epoch(2028, 3, 1), 2000))).totalPaise)
    }

    // ---- Saturday/Sunday usual quantities ----

    // November 2026: 9 weekend days (Sat/Sun) and 21 weekdays.
    private val nov1 = epoch(2026, 11, 1)
    private fun nov(p: ProviderEntity, marks: List<DayMarkEntity> = emptyList()) =
        bill(p, 2026, 11, listOf(rate(nov1, 1000)), marks)

    @Test fun weekendQty_usedOnSaturdayAndSunday() {
        assertEquals(21_000L + 9 * 2000L, nov(provider(start = nov1, weekendQty = 2.0)).totalPaise)
    }

    @Test fun weekendQty_zeroMeansNothingOnWeekends() {
        assertEquals(21_000L, nov(provider(start = nov1, weekendQty = 0.0)).totalPaise)
    }

    @Test fun weekendQty_explicitMarkOverridesIt() {
        val sat = epoch(2026, 11, 7)
        val p = provider(start = nov1, weekendQty = 2.0)
        val base = 21_000L + 9 * 2000L
        assertEquals(base - 2000L + 3000L, nov(p, listOf(mark(sat, DayStatus.PRESENT, 3.0))).totalPaise)
        // A mark without a quantity falls back to the usual weekend quantity.
        assertEquals(base, nov(p, listOf(mark(sat, DayStatus.PRESENT))).totalPaise)
    }

    @Test fun weekendQty_absentWeekendDayBillsNothing() {
        val p = provider(start = nov1, weekendQty = 2.0)
        assertEquals(21_000L + 8 * 2000L, nov(p, listOf(mark(epoch(2026, 11, 8), DayStatus.ABSENT))).totalPaise)
    }

    @Test fun weekendQty_extraOnUnscheduledSaturdayUsesWeekendQty() {
        val p = provider(start = nov1, mask = Schedule.WEEKDAYS, weekendQty = 2.0)
        assertEquals(21_000L + 2000L, nov(p, listOf(mark(epoch(2026, 11, 7), DayStatus.EXTRA))).totalPaise)
    }

    // ---- Skipped / holiday days ----

    @Test fun skippedDays_perUnitBillsNothingForThem() {
        val start = epoch(2027, 1, 1)
        val marks = listOf(mark(epoch(2027, 1, 3), DayStatus.ABSENT), mark(epoch(2027, 1, 4), DayStatus.ABSENT))
        assertEquals(29_000L, bill(provider(start = start), 2027, 1, listOf(rate(start, 1000)), marks).totalPaise)
    }

    @Test fun skippedWholeMonth_isZero() {
        val start = epoch(2027, 2, 1)
        val marks = (1..28).map { mark(epoch(2027, 2, it), DayStatus.ABSENT) }
        assertEquals(0L, bill(provider(start = start), 2027, 2, listOf(rate(start, 1000)), marks).totalPaise)
    }

    @Test fun skippedUnscheduledDay_changesNothing() {
        val start = epoch(2026, 11, 1)
        val p = provider(start = start, mask = Schedule.WEEKDAYS)
        assertEquals(21_000L, nov(p, listOf(mark(epoch(2026, 11, 7), DayStatus.ABSENT))).totalPaise)
    }

    @Test fun paidLeave_coversSkippedDaysInLeapFebruary() {
        val start = epoch(2028, 2, 1)
        val marks = listOf(mark(epoch(2028, 2, 10), DayStatus.ABSENT), mark(epoch(2028, 2, 11), DayStatus.ABSENT))
        val rates = listOf(rate(start, 29_000))
        // Fixed salary 29000 over 29 days: one paid leave, one charged day → 29000 - 1000.
        val fixed = bill(provider(BillingMode.MONTHLY_FIXED, start, leaves = 1), 2028, 2, rates, marks)
        assertEquals(28_000L, fixed.totalPaise)
        // Per visit at 1000: 27 visits + 1 paid leave = 28 days.
        val visit = bill(provider(BillingMode.PER_VISIT, start, leaves = 1), 2028, 2, listOf(rate(start, 1000)), marks)
        assertEquals(28_000L, visit.totalPaise)
    }

    // ---- Provider added mid-month ----

    @Test fun providerAddedMidMonth_billsFromStartDay() {
        val start = epoch(2027, 1, 21)
        val rates = listOf(rate(start, 1000))
        assertEquals(11_000L, bill(provider(start = start), 2027, 1, rates).totalPaise)
        assertEquals(11_000L, bill(provider(BillingMode.PER_VISIT, start), 2027, 1, rates).totalPaise)
        // Fixed salary is prorated over the whole month's 31 scheduled days.
        assertEquals(11_000L, bill(provider(BillingMode.MONTHLY_FIXED, start), 2027, 1, listOf(rate(start, 31_000))).totalPaise)
    }

    @Test fun providerAddedMidMonth_inLeapFebruaryAndOnLastDayAndFirstDay() {
        val feb15 = epoch(2028, 2, 15)
        assertEquals(15_000L, bill(provider(start = feb15), 2028, 2, listOf(rate(feb15, 1000))).totalPaise)
        val last = epoch(2027, 4, 30)
        assertEquals(1_000L, bill(provider(start = last), 2027, 4, listOf(rate(last, 1000))).totalPaise)
        assertEquals(31_000L, fullMonth(BillingMode.PER_UNIT, 2027, 1, 1000))
    }

    @Test fun providerAddedMidMonth_nothingBilledForEarlierMonth() {
        val start = epoch(2027, 2, 10)
        assertEquals(0L, bill(provider(start = start), 2027, 1, listOf(rate(start, 1000))).totalPaise)
    }

    // ---- Amount already given ----

    @Test fun alreadyGiven_reducesTheDueInEveryMonthLength() {
        listOf(2027 to 2, 2028 to 2, 2027 to 4, 2027 to 1).forEach { (y, m) ->
            val start = epoch(y, m, 1)
            val days = java.time.YearMonth.of(y, m).lengthOfMonth()
            val b = bill(provider(start = start), y, m, listOf(rate(start, 1000)), adjustments = listOf(given(ym(y, m), 5000)))
            assertEquals("$y-$m", days * 1000L - 5000L, b.totalPaise)
            assertEquals("$y-$m", days * 1000L - 5000L, b.duePaise)
        }
    }

    @Test fun alreadyGiven_combinesWithAbsenceAndMidMonthStart() {
        val start = epoch(2027, 1, 21) // 11 days
        val marks = listOf(mark(epoch(2027, 1, 25), DayStatus.ABSENT))
        val b = bill(provider(start = start), 2027, 1, listOf(rate(start, 1000)), marks, listOf(given(ym(2027, 1), 4000)))
        assertEquals(10_000L - 4000L, b.totalPaise)
    }

    @Test fun alreadyGiven_moreThanTheTotalGivesACredit() {
        val start = epoch(2027, 2, 1)
        val b = bill(provider(start = start), 2027, 2, listOf(rate(start, 1000)), adjustments = listOf(given(ym(2027, 2), 30_000)))
        assertEquals(-2_000L, b.duePaise)
    }

    @Test fun alreadyGiven_forAnotherMonthIsIgnored() {
        val start = epoch(2027, 2, 1)
        val b = bill(provider(start = start), 2027, 2, listOf(rate(start, 1000)), adjustments = listOf(given(ym(2027, 3), 5000)))
        assertEquals(28_000L, b.duePaise)
    }
}
