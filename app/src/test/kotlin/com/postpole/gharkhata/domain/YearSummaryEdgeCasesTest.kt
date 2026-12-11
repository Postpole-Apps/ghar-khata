package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Edge cases for [YearSummaryBuilder]: empty months, rate changes, days off, archived providers, year boundary. */
class YearSummaryEdgeCasesTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    private fun milk(start: Long, mask: Int = Schedule.ALL_DAYS, archivedOn: Long? = null) = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        scheduleMask = mask, startEpochDay = start, archived = archivedOn != null, archivedOnEpochDay = archivedOn, createdAt = 0,
    )

    private fun rate(from: Long, paise: Long) = RateChangeEntity(providerId = 1, effectiveFromEpochDay = from, amountPaise = paise)

    @Test fun emptyMonthsAreListedWithZero() {
        val p = milk(day(2026, 1, 1), mask = 0) // on-demand only
        val marks = listOf(
            DayMarkEntity(1, day(2026, 3, 5), DayStatus.PRESENT, updatedAt = 0),
            DayMarkEntity(1, day(2026, 3, 6), DayStatus.PRESENT, updatedAt = 0),
        )
        val s = YearSummaryBuilder.build(p, listOf(rate(day(2026, 1, 1), 5000)), marks, emptyList(), 2026, day(2026, 4, 30))
        assertEquals(listOf(202601, 202602, 202603, 202604), s.months.map { it.yearMonth })
        assertEquals(listOf(0L, 0L, 10_000L, 0L), s.months.map { it.billedPaise })
        assertEquals(listOf(0, 0, 2, 0), s.months.map { it.deliveredDays })
        assertEquals(10_000L, s.totalBilledPaise)
        assertEquals(10_000L, s.outstandingPaise)
    }

    @Test fun rateChangeMidMonthAndMidYear() {
        val rates = listOf(rate(day(2026, 1, 1), 5000), rate(day(2026, 3, 16), 6000), rate(day(2026, 7, 1), 7000))
        val s = YearSummaryBuilder.build(milk(day(2026, 1, 1)), rates, emptyList(), emptyList(), 2026, day(2026, 8, 31))
        val billed = s.months.associate { it.yearMonth to it.billedPaise }
        assertEquals(31 * 5000L, billed[202601])
        assertEquals(15 * 5000L + 16 * 6000L, billed[202603]) // split at the change day
        assertEquals(30 * 6000L, billed[202604])
        assertEquals(30 * 6000L, billed[202606])
        assertEquals(31 * 7000L, billed[202607])
        assertEquals(31 * 7000L, billed[202608])
        assertEquals(billed.values.sum(), s.totalBilledPaise)
        assertEquals(s.totalBilledPaise, s.outstandingPaise)
    }

    @Test fun daysOffReduceBilledAndDeliveredCounts() {
        val marks = (3..5).map { DayMarkEntity(1, day(2026, 1, it), DayStatus.ABSENT, updatedAt = 0) }
        val s = YearSummaryBuilder.build(milk(day(2026, 1, 1)), listOf(rate(day(2026, 1, 1), 5000)), marks, emptyList(), 2026, day(2026, 1, 31))
        val jan = s.months.single()
        assertEquals(28, jan.deliveredDays)
        assertEquals(3, jan.absentDays)
        assertEquals(28 * 5000L, jan.billedPaise)
    }

    @Test fun inactiveRangeIsNeitherBilledNorCounted() {
        // Away after 10 Feb (last billed day), back on 20 Feb: 11..19 Feb excluded.
        val periods = listOf(ProviderInactivePeriodEntity(providerId = 1, archivedOnEpochDay = day(2026, 2, 10), restoredOnEpochDay = day(2026, 2, 20)))
        val s = YearSummaryBuilder.build(
            milk(day(2026, 1, 1)), listOf(rate(day(2026, 1, 1), 5000)), emptyList(), emptyList(), 2026, day(2026, 3, 31),
            inactivePeriods = periods,
        )
        val feb = s.months.single { it.yearMonth == 202602 }
        assertEquals(28 - 9, feb.deliveredDays)
        assertEquals(19 * 5000L, feb.billedPaise)
        assertEquals(31 * 5000L, s.months.single { it.yearMonth == 202603 }.billedPaise)
    }

    @Test fun archivedProviderStopsBillingButMonthsStayListed() {
        val archivedOn = day(2026, 2, 10)
        val periods = listOf(ProviderInactivePeriodEntity(providerId = 1, archivedOnEpochDay = archivedOn))
        val s = YearSummaryBuilder.build(
            milk(day(2026, 1, 1), archivedOn = archivedOn), listOf(rate(day(2026, 1, 1), 5000)), emptyList(), emptyList(), 2026, day(2026, 4, 30),
            inactivePeriods = periods,
        )
        assertEquals(listOf(31 * 5000L, 10 * 5000L, 0L, 0L), s.months.map { it.billedPaise })
        assertEquals(listOf(31, 10, 0, 0), s.months.map { it.deliveredDays })
        assertEquals(41 * 5000L, s.outstandingPaise)
    }

    @Test fun yearBoundaryDecemberToJanuary() {
        val p = milk(day(2025, 12, 1))
        val rates = listOf(rate(day(2025, 12, 1), 5000), rate(day(2026, 1, 1), 6000))
        val today = day(2026, 1, 10)
        val y2025 = YearSummaryBuilder.build(p, rates, emptyList(), emptyList(), 2025, today)
        val y2026 = YearSummaryBuilder.build(p, rates, emptyList(), emptyList(), 2026, today)
        assertEquals(listOf(202512), y2025.months.map { it.yearMonth })
        assertEquals(31 * 5000L, y2025.totalBilledPaise)
        assertEquals(listOf(202601), y2026.months.map { it.yearMonth })
        assertEquals(10 * 6000L, y2026.totalBilledPaise)
        // December's unpaid balance carries into January's outstanding.
        assertEquals(31 * 5000L + 10 * 6000L, y2026.outstandingPaise)
    }
}
