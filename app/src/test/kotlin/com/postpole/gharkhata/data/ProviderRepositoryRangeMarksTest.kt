package com.postpole.gharkhata.data

import com.postpole.gharkhata.ui.provider.TestDb
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Repository-level batch mark writes behind "Mark days off" and its Undo. */
class ProviderRepositoryRangeMarksTest {
    private val db = TestDb()
    private fun mark(provider: Long, day: Long, status: DayStatus, qty: Double? = null, note: String? = null) =
        DayMarkEntity(provider, day, status, qty, note, 1L)

    @Test fun setMarks_overwritesExistingDays_andLeavesOthersAlone() = runTest {
        db.marks.upsert(mark(1, 10, DayStatus.PRESENT, 3.0, "n"))
        db.marks.upsert(mark(1, 20, DayStatus.HALF, 0.5))
        db.marks.upsert(mark(2, 10, DayStatus.PRESENT, 2.0))
        db.repository.setMarks((9L..11L).map { mark(1, it, DayStatus.ABSENT) })
        val all = db.marks.all.value
        assertEquals(5, all.size)
        assertEquals(DayStatus.ABSENT, all.single { it.providerId == 1L && it.epochDay == 10L }.status)
        assertEquals(DayStatus.HALF, all.single { it.epochDay == 20L }.status)
        assertEquals(2.0, all.single { it.providerId == 2L }.qty!!, 0.0)
    }

    @Test fun setMarks_thenRestore_returnsOriginalState() = runTest {
        val original = mark(1, 10, DayStatus.PRESENT, 3.0, "n")
        db.marks.upsert(original)
        db.repository.setMarks(listOf(mark(1, 10, DayStatus.ABSENT), mark(1, 11, DayStatus.ABSENT)))
        db.repository.setMarks(listOf(original))
        db.repository.clearMarks(listOf(1L to 11L))
        assertEquals(listOf(original), db.marks.all.value)
    }

    @Test fun emptyBatches_areNoOps() = runTest {
        db.marks.upsert(mark(1, 10, DayStatus.ABSENT))
        db.repository.clearMarks(emptyList())
        db.repository.setMarks(emptyList())
        assertEquals(1, db.marks.all.value.size)
    }
}
