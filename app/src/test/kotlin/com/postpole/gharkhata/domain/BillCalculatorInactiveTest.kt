package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Archive gaps in the bill. November 2026 has 30 days. Amounts are in paise (5000 = ₹50). */
class BillCalculatorInactiveTest {
    private val nov = 202611
    private fun day(d: Int, month: Int = 11) = LocalDate.of(2026, month, d).toEpochDay()
    private val afterNov = day(15, 12)
    private val longAgo = day(1, 1)

    private fun provider(
        mode: BillingMode = BillingMode.PER_UNIT,
        leaves: Int = 0,
        start: Long = day(1),
    ) = ProviderEntity(
        id = 1, name = "P", type = ProviderType.OTHER, billingMode = mode, unitLabel = "u",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, paidLeavesPerMonth = leaves,
        startEpochDay = start, createdAt = 0,
    )

    private fun rate(from: Long, paise: Long) = RateChangeEntity(providerId = 1, effectiveFromEpochDay = from, amountPaise = paise)
    private fun mark(d: Long, s: DayStatus, qty: Double? = null) = DayMarkEntity(1, d, s, qty, null, 0)
    private fun period(archivedOn: Long, restoredOn: Long? = null) =
        ProviderInactivePeriodEntity(providerId = 1, archivedOnEpochDay = archivedOn, restoredOnEpochDay = restoredOn)

    private fun compute(
        p: ProviderEntity,
        rates: List<RateChangeEntity>,
        periods: List<ProviderInactivePeriodEntity>,
        marks: List<DayMarkEntity> = emptyList(),
        today: Long = afterNov,
        settlements: List<MonthSettlementEntity> = emptyList(),
        ym: Int = nov,
    ) = BillCalculator.compute(p, rates, marks, ym, today, settlements, emptyList(), periods)

    private val r5000 = listOf(rate(longAgo, 5000))

    @Test fun inactive_archiveDayIsBilled_daysAfterAreNot() {
        assertEquals(50_000L, compute(provider(), r5000, listOf(period(day(10)))).totalPaise)
    }

    @Test fun inactive_archiveDayMinusOne_isBilledToo() {
        assertEquals(45_000L, compute(provider(), r5000, listOf(period(day(9)))).totalPaise)
        assertEquals(55_000L, compute(provider(), r5000, listOf(period(day(11)))).totalPaise)
    }

    @Test fun inactive_restoreDayIsBilled_gapIsNot() {
        val periods = listOf(period(day(10), day(20)))
        assertEquals(105_000L, compute(provider(), r5000, periods).totalPaise)
        val withMark = compute(provider(), r5000, periods, listOf(mark(day(15), DayStatus.PRESENT, 9.0)))
        assertEquals(105_000L, withMark.totalPaise)
    }

    @Test fun inactive_restoreDayMinusOne_isNotBilled() {
        // Gap is 11..19 (9 days) when restored on 20; restoring on 19 leaves 11..18 (8 days).
        assertEquals(105_000L, compute(provider(), r5000, listOf(period(day(10), day(20)))).totalPaise)
        assertEquals(110_000L, compute(provider(), r5000, listOf(period(day(10), day(19)))).totalPaise)
    }

    @Test fun inactive_archiveDayPlusOne_restore_noGap() {
        assertEquals(150_000L, compute(provider(), r5000, listOf(period(day(10), day(11)))).totalPaise)
    }

    @Test fun inactive_sameDayArchiveAndRestore_billsEveryDay() {
        assertEquals(150_000L, compute(provider(), r5000, listOf(period(day(10), day(10)))).totalPaise)
    }

    @Test fun inactive_multipleCycles_gapsStayUnbilled() {
        val periods = listOf(period(day(5), day(10)), period(day(20)))
        assertEquals(80_000L, compute(provider(), r5000, periods).totalPaise)
    }

    @Test fun inactive_rateChangeInsideGap_appliesOnlyOnAndAfterRestore() {
        val rates = listOf(rate(longAgo, 5000), rate(day(15), 6000))
        val bill = compute(provider(), rates, listOf(period(day(10), day(20))))
        assertEquals(116_000L, bill.totalPaise)
    }

    @Test fun inactive_wholeMonthInGap_isZeroWithNoRateLines() {
        val bill = compute(provider(), r5000, listOf(period(day(31, 10))))
        assertEquals(0L, bill.totalPaise)
        assertTrue(bill.lines.none { it.kind == BillLineKind.RATE_SEGMENT })
    }

    @Test fun inactive_monthBoundary_archiveLastDayOfOctober_restoreNov2() {
        val p = provider(start = day(1, 10))
        val periods = listOf(period(day(31, 10), day(2)))
        assertEquals(155_000L, compute(p, r5000, periods, ym = 202610).totalPaise)
        assertEquals(145_000L, compute(p, r5000, periods, ym = nov).totalPaise)
    }

    @Test fun inactive_monthlyFixed_proratesAgainstWholeMonthDivisor() {
        val p = provider(BillingMode.MONTHLY_FIXED)
        assertEquals(100_000L, compute(p, listOf(rate(longAgo, 300_000)), listOf(period(day(10)))).totalPaise)
    }

    @Test fun inactive_monthlyFixed_absenceInGap_doesNotDeductOrUseLeave() {
        val p = provider(BillingMode.MONTHLY_FIXED, leaves = 1)
        val rates = listOf(rate(longAgo, 300_000))
        val periods = listOf(period(day(10)))

        val both = compute(p, rates, periods, listOf(mark(day(8), DayStatus.ABSENT), mark(day(12), DayStatus.ABSENT)))
        assertEquals(100_000L, both.totalPaise)
        assertTrue(both.lines.none { it.kind == BillLineKind.DEDUCTION })

        val gapOnly = compute(p, rates, periods, listOf(mark(day(12), DayStatus.ABSENT)))
        assertEquals(100_000L, gapOnly.totalPaise)
        assertTrue(gapOnly.lines.none { it.kind == BillLineKind.PAID_LEAVES })
    }

    @Test fun inactive_previousBalance_unsettledArchivedMonth_usesRecomputedTotal() {
        val p = provider(start = day(1, 10))
        val bill = compute(p, r5000, listOf(period(day(15, 10))))
        assertEquals(0L, bill.totalPaise)
        assertEquals(75_000L, bill.previousBalancePaise)
        assertEquals(75_000L, bill.duePaise)
    }

    @Test fun inactive_previousBalance_settledSnapshot_notRecomputed() {
        val p = provider(start = day(1, 10))
        val settled = MonthSettlementEntity(1, 202610, 155_000, 155_000, day(31, 10))
        val bill = compute(p, r5000, listOf(period(day(15, 10))), settlements = listOf(settled))
        assertEquals(0L, bill.previousBalancePaise)
    }

    @Test fun inactive_currentMonth_onlyUpToToday_andArchive() {
        val bill = compute(provider(), r5000, listOf(period(day(10))), today = day(20))
        assertEquals(50_000L, bill.totalPaise)
    }

    @Test fun inactive_noPeriods_billsFullMonth() {
        assertEquals(150_000L, compute(provider(), r5000, emptyList()).totalPaise)
    }
}
