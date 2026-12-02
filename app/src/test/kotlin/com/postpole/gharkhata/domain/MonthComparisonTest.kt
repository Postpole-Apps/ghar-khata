package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class MonthComparisonTest {
    private fun provider(start: LocalDate = LocalDate.of(2026, 10, 1), mode: BillingMode = BillingMode.PER_UNIT) = ProviderEntity(
        name = "Raju", type = ProviderType.MILK, billingMode = mode, unitLabel = "L", defaultQty = 1.0,
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = start.toEpochDay(), createdAt = 0,
    )

    private fun bill(
        ym: Int, qty: Double, rate: Long = 6000, absences: Double = 0.0, prev: Long = 0, given: Long = 0,
        total: Long = (qty * rate).toLong(),
    ): MonthBill {
        val lines = mutableListOf(BillLine(BillLineKind.RATE_SEGMENT, ratePaise = rate, quantity = qty, amountPaise = total))
        if (absences > 0) lines += BillLine(BillLineKind.ABSENCES, quantity = absences)
        if (given > 0) lines += BillLine(BillLineKind.ALREADY_GIVEN, amountPaise = -given)
        val t = total - given
        return MonthBill(ym, lines, t, prev, t + prev)
    }

    @Test fun firstMonth_returnsNull() {
        assertNull(MonthComparison.compute(provider(LocalDate.of(2026, 11, 1)), bill(202611, 10.0), bill(202610, 0.0)))
        assertNull(MonthComparison.compute(provider(), bill(202610, 10.0), null))
    }

    @Test fun bothZero_returnsNull() {
        val empty = MonthBill(202610, emptyList(), 0, 0, 0)
        assertNull(MonthComparison.compute(provider(), empty.copy(yearMonth = 202611), empty))
    }

    @Test fun higherTotal_positiveDelta() {
        val c = MonthComparison.compute(provider(), bill(202611, 34.0, 6000), bill(202610, 30.0, 6000))!!
        assertEquals(24_000L, c.deltaTotalPaise)
        assertEquals(4.0, c.deltaQuantity, 0.0)
        assertEquals(202610, c.lastYearMonth)
    }

    @Test fun qtyUp_andAbsencesDown_reasons() {
        val c = MonthComparison.compute(provider(), bill(202611, 34.0, absences = 1.0), bill(202610, 30.0, absences = 3.0))!!
        assertEquals(listOf(ComparisonReason.QTY_UP, ComparisonReason.ABSENCES_DOWN), c.reasons)
        assertEquals(-2.0, c.deltaAbsences, 0.0)
    }

    @Test fun rateChanged_reason() {
        val c = MonthComparison.compute(provider(), bill(202611, 30.0, rate = 6800), bill(202610, 30.0, rate = 6000))!!
        assertEquals(listOf(ComparisonReason.RATE_CHANGED), c.reasons)
    }

    @Test fun deltaIgnoresPreviousBalance() {
        val c = MonthComparison.compute(provider(), bill(202611, 30.0, prev = 90_000), bill(202610, 30.0, prev = 0))!!
        assertEquals(0L, c.deltaTotalPaise)
        assertEquals(emptyList<ComparisonReason>(), c.reasons)
    }

    @Test fun deltaIgnoresAlreadyGiven() {
        val c = MonthComparison.compute(provider(), bill(202611, 30.0, given = 200_000), bill(202610, 30.0))!!
        assertEquals(0L, c.deltaTotalPaise)
    }

    @Test fun perVisit_skipsQuantityReasons() {
        val c = MonthComparison.compute(
            provider(mode = BillingMode.PER_VISIT), bill(202611, 20.0, absences = 2.0), bill(202610, 25.0, absences = 1.0),
        )!!
        assertEquals(listOf(ComparisonReason.ABSENCES_UP), c.reasons)
    }

    @Test fun sameTotalDifferentMix_isStillShown() {
        val c = MonthComparison.compute(provider(), bill(202611, 30.0, rate = 6000), bill(202610, 36.0, rate = 5000, total = 180_000))
        assertNotNull(c)
    }
}
