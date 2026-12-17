package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UsualMarksTest {
    // 2026-11-21 is a Saturday, 2026-11-22 a Sunday (bit0 = Mon … bit6 = Sun).
    private val saturday = LocalDate.of(2026, 11, 21).toEpochDay()
    private val sunday = saturday + 1
    private val monSat = 0b0111111

    private fun provider(
        id: Long,
        mask: Int = monSat,
        qty: Double = 1.0,
        archived: Boolean = false,
        start: Long = saturday - 100,
    ) = ProviderEntity(
        id = id, name = "P$id", type = ProviderType.MAID, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = qty, scheduleMask = mask, startEpochDay = start, sortOrder = id.toInt(), createdAt = 0,
        archived = archived,
    )

    private fun mark(p: ProviderEntity, day: Long, status: DayStatus, qty: Double? = null) =
        DayMarkEntity(p.id, day, status, qty, null, 0)

    @Test
    fun writesPresentAtUsualQtyForUnmarkedScheduled() {
        val m = UsualMarks.pending(listOf(provider(1, qty = 2.0)), emptyList(), saturday, 99).single()
        assertEquals(DayStatus.PRESENT, m.status)
        assertEquals(2.0, m.qty!!, 0.0)
        assertEquals(99L, m.updatedAt)
    }

    @Test
    fun skipsMarkedDaysOfAnyStatus() {
        val a = provider(1)
        val b = provider(2)
        val c = provider(3)
        val d = provider(4)
        val marks = listOf(
            mark(a, saturday, DayStatus.ABSENT),
            mark(b, saturday, DayStatus.HALF),
            mark(c, saturday, DayStatus.EXTRA, 3.0),
        )
        assertEquals(listOf(4L), UsualMarks.pending(listOf(a, b, c, d), marks, saturday, 0).map { it.providerId })
    }

    @Test
    fun marksOnOtherDaysDoNotCount() {
        val a = provider(1)
        val out = UsualMarks.pending(listOf(a), listOf(mark(a, saturday - 1, DayStatus.ABSENT)), saturday, 0)
        assertEquals(1, out.size)
    }

    @Test
    fun skipsUnscheduledProviders() {
        assertTrue(UsualMarks.pending(listOf(provider(1)), emptyList(), sunday, 0).isEmpty())
        assertTrue(UsualMarks.pending(listOf(provider(2, start = saturday + 3)), emptyList(), saturday, 0).isEmpty())
    }

    @Test
    fun skipsArchivedProviders() {
        assertTrue(UsualMarks.pending(listOf(provider(1, archived = true)), emptyList(), saturday, 0).isEmpty())
    }

    @Test
    fun usesWeekendQuantityOnWeekend() {
        val p = provider(1, mask = 0b1111111).copy(weekendQty = 5.0)
        assertEquals(5.0, UsualMarks.pending(listOf(p), emptyList(), saturday, 0).single().qty!!, 0.0)
    }
}
