package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.RateChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RateHistoryTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun rate(id: Long, from: Long, paise: Long) = RateChangeEntity(id, 1, from, paise)
    private fun settled(ym: Int) = MonthSettlementEntity(1, ym, 100, 100, 0)

    private val r1 = rate(1, day(2026, 9, 1), 5000)
    private val r2 = rate(2, day(2026, 10, 1), 6000)
    private val r3 = rate(3, day(2026, 12, 1), 7000)

    @Test fun rows_newestFirst_withStatuses() {
        val rows = RateHistory.rows(listOf(r2, r3, r1), emptyList(), today = day(2026, 11, 20))
        assertEquals(listOf(3L, 2L, 1L), rows.map { it.id })
        assertEquals(listOf(RateStatus.SCHEDULED, RateStatus.CURRENT, RateStatus.PAST), rows.map { it.status })
    }

    @Test fun rows_earliestIsNotRemovable_othersAre() {
        val rows = RateHistory.rows(listOf(r1, r2, r3), emptyList(), today = day(2026, 11, 20))
        assertEquals(listOf(true, true, false), rows.map { it.removable })
    }

    @Test fun rows_previousAmount_isNextOlderRate() {
        val rows = RateHistory.rows(listOf(r1, r2, r3), emptyList(), today = day(2026, 11, 20))
        assertEquals(listOf(6000L, 5000L, null), rows.map { it.previousAmountPaise })
    }

    @Test fun rows_allRatesInFuture_earliestIsCurrent() {
        val rows = RateHistory.rows(listOf(r1, r2, r3), emptyList(), today = day(2026, 8, 1))
        assertEquals(listOf(RateStatus.SCHEDULED, RateStatus.SCHEDULED, RateStatus.CURRENT), rows.map { it.status })
    }

    @Test fun rows_rateDateIsToday_isCurrent_dayBeforeIsScheduled() {
        val at = r2.effectiveFromEpochDay
        assertEquals(RateStatus.CURRENT, RateHistory.rows(listOf(r1, r2), emptyList(), at).first().status)
        assertEquals(RateStatus.SCHEDULED, RateHistory.rows(listOf(r1, r2), emptyList(), at - 1).first().status)
        assertEquals(RateStatus.CURRENT, RateHistory.rows(listOf(r1, r2), emptyList(), at + 1).first().status)
    }

    @Test fun rows_settledFlag_boundaries() {
        val today = day(2026, 11, 20)
        val nov15 = rate(2, day(2026, 11, 15), 6000)
        fun flag(ym: Int) = RateHistory.rows(listOf(r1, nov15), listOf(settled(ym)), today).first().affectsSettledMonth
        assertFalse(flag(202610))
        assertTrue(flag(202611))
        assertTrue(flag(202612))
        assertFalse(RateHistory.rows(listOf(r1, nov15), emptyList(), today).first().affectsSettledMonth)

        val dec20 = rate(3, day(2026, 12, 20), 6000)
        assertTrue(RateHistory.rows(listOf(r1, dec20), listOf(settled(202701)), today).first().affectsSettledMonth)
        assertFalse(RateHistory.rows(listOf(r1, dec20), listOf(settled(202611)), today).first().affectsSettledMonth)
    }

    @Test fun currentRate_ignoresFutureRate() {
        assertEquals(6000L, RateHistory.currentRatePaise(listOf(r1, r2, r3), day(2026, 11, 20)))
        assertEquals(7000L, RateHistory.currentRatePaise(listOf(r1, r2, r3), r3.effectiveFromEpochDay))
        assertEquals(6000L, RateHistory.currentRatePaise(listOf(r1, r2, r3), r3.effectiveFromEpochDay - 1))
        assertEquals(5000L, RateHistory.currentRatePaise(listOf(r1, r2, r3), day(2026, 1, 1)))
    }

    @Test fun currentRate_noRates_isNull() {
        assertNull(RateHistory.currentRatePaise(emptyList(), day(2026, 11, 20)))
    }
}
