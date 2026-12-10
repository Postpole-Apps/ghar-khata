package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import com.postpole.gharkhata.ui.provider.TestDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** "Mark days off": milk 1 L daily at ₹50 from 1 Oct 2026; today is pinned to 5 Dec 2026. */
@OptIn(ExperimentalCoroutinesApi::class)
class MarkDaysOffViewModelTest {
    private val db = TestDb()
    private val today = LocalDate.of(2026, 12, 5).toEpochDay()
    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun milk(): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
                defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(10, 1), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = day(10, 1), amountPaise = 5000))
        return db.providers.getById(id)!!
    }

    private fun TestScope.vm(p: ProviderEntity, ym: Int, now: Long = today): ProviderMonthViewModel {
        val vm = ProviderMonthViewModel(
            SavedStateHandle(mapOf("id" to p.id, "yyyymm" to ym)), db.repository, RecordingAnalytics(), { now },
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    @Test fun apply_marksRangeAbsent_andTotalsUpdate() = runTest {
        val vm = vm(milk(), 202610)
        assertEquals(155_000L, vm.state.value.bill!!.totalPaise)
        assertEquals(5, vm.markRangeOff(day(10, 10), day(10, 14)))
        val s = vm.state.value
        (10..14).forEach { d -> assertEquals(DayCellKind.ABSENT, s.cells[d - 1].kind) }
        assertEquals(26, s.deliveredDays)
        assertEquals(130_000L, s.bill!!.totalPaise)
        assertEquals(5, db.marks.all.value.count { it.status == DayStatus.ABSENT })
    }

    @Test fun undo_restoresPreviousValuesExactly() = runTest {
        val p = milk()
        val half = DayMarkEntity(p.id, day(10, 11), DayStatus.HALF, 0.5, "half", 123L)
        val changed = DayMarkEntity(p.id, day(10, 12), DayStatus.PRESENT, 2.0, null, 456L)
        db.marks.upsert(half)
        db.marks.upsert(changed)
        val vm = vm(p, 202610)
        val before = vm.state.value.bill!!.totalPaise

        vm.markRangeOff(day(10, 10), day(10, 13))
        assertTrue(vm.state.value.bill!!.totalPaise < before)

        vm.undoRangeOff()
        assertEquals(setOf(half, changed), db.marks.all.value.toSet())
        assertEquals(before, vm.state.value.bill!!.totalPaise)
        assertNull(vm.rangeOffUndo.value)
    }

    @Test fun rangeIsClippedToMonthBoundsAndToday() = runTest {
        val p = milk()
        val nov = vm(p, 202611)
        // Spills into October and December: only November's 30 days are touched.
        assertEquals(30, nov.markRangeOff(day(10, 20), day(12, 3)))
        assertTrue(db.marks.all.value.all { it.epochDay in day(11, 1)..day(11, 30) })

        val dec = vm(p, 202612)
        assertEquals(day(12, 1)..today, dec.state.value.markableRange)
        // Future days (after 5 Dec) are never marked; a range wholly in the future marks nothing.
        assertEquals(2, dec.markRangeOff(day(12, 4), day(12, 28)))
        assertEquals(0, dec.markRangeOff(day(12, 20), day(12, 28)))
    }

    @Test fun rangeBeforeBillingStart_isClipped() = runTest {
        val p = milk()
        val oct = vm(p, 202610)
        assertEquals(day(10, 1)..day(10, 31), oct.state.value.markableRange)
        assertEquals(0, oct.markRangeOff(day(9, 1), day(9, 30)))
        assertTrue(db.marks.all.value.isEmpty())
    }

    @Test fun reversedRange_isNormalised() = runTest {
        val vm = vm(milk(), 202610)
        assertEquals(3, vm.markRangeOff(day(10, 7), day(10, 5)))
    }

    @Test fun paidMonth_exposesWarningFlag() = runTest {
        val p = milk()
        val oct = vm(p, 202610)
        assertFalse(oct.state.value.settled)
        oct.markPaid(155_000, day(11, 2), null)
        assertTrue(oct.state.value.settled)
        // Applying still works; the warning is shown by the UI before this call.
        assertEquals(2, oct.markRangeOff(day(10, 1), day(10, 2)))
    }

    private fun absentDays() = db.marks.all.value.filter { it.status == DayStatus.ABSENT }.map { it.epochDay }.sorted()

    @Test fun rangeAcrossMonthEnd_marksOnlyValidDaysInEachMonth() = runTest {
        val p = milk()
        val nov = vm(p, 202611)
        val dec = vm(p, 202612)
        assertEquals(3, nov.markRangeOff(day(11, 28), day(12, 3)))
        assertEquals(3, dec.markRangeOff(day(11, 28), day(12, 3)))
        assertEquals((28..30).map { day(11, it) } + (1..3).map { day(12, it) }, absentDays())
        assertEquals(27 * 5000L, nov.state.value.bill!!.totalPaise)
        assertEquals(2 * 5000L, dec.state.value.bill!!.totalPaise)
    }

    @Test fun rangeAcross31DayMonthEnd_marksOnlyValidDays() = runTest {
        val p = milk()
        assertEquals(4, vm(p, 202610).markRangeOff(day(10, 28), day(11, 3)))
        assertEquals(3, vm(p, 202611).markRangeOff(day(10, 28), day(11, 3)))
        assertEquals((28..31).map { day(10, it) } + (1..3).map { day(11, it) }, absentDays())
    }

    @Test fun existingQuantitiesAndNotes_areOverwrittenAsOff_andTotalDrops() = runTest {
        val p = milk()
        db.marks.upsert(DayMarkEntity(p.id, day(10, 12), DayStatus.PRESENT, 3.0, "extra", 1L))
        db.marks.upsert(DayMarkEntity(p.id, day(10, 13), DayStatus.HALF, 0.5, "half", 2L))
        val vm = vm(p, 202610)
        assertEquals((31 * 5000L) + 10_000L - 2_500L, vm.state.value.bill!!.totalPaise)

        assertEquals(5, vm.markRangeOff(day(10, 10), day(10, 14)))
        assertEquals(26 * 5000L, vm.state.value.bill!!.totalPaise)
        listOf(12, 13).forEach { d ->
            val m = db.marks.all.value.single { it.epochDay == day(10, d) }
            assertEquals(DayStatus.ABSENT, m.status)
            assertNull(m.qty)
            assertNull(m.note)
        }
    }

    @Test fun undo_afterWholeMonthOff_restoresNormalDeliveryAndTotal() = runTest {
        val vm = vm(milk(), 202610)
        val before = vm.state.value.bill!!.totalPaise
        vm.markRangeOff(day(10, 1), day(10, 31))
        assertEquals(0L, vm.state.value.bill!!.totalPaise)
        vm.undoRangeOff()
        assertTrue(db.marks.all.value.isEmpty())
        assertEquals(before, vm.state.value.bill!!.totalPaise)
        assertEquals(31, vm.state.value.deliveredDays)
    }

    @Test fun resettingEachDay_clearsTheRange() = runTest {
        val vm = vm(milk(), 202610)
        val before = vm.state.value.bill!!.totalPaise
        vm.markRangeOff(day(10, 5), day(10, 7))
        (5..7).forEach { vm.resetDay(day(10, it)) }
        assertTrue(db.marks.all.value.isEmpty())
        assertEquals(before, vm.state.value.bill!!.totalPaise)
    }

    @Test fun rateChangeInsideRange_billsOnlyDeliveredDaysAtTheirOwnRate() = runTest {
        val p = milk()
        db.rates.insert(RateChangeEntity(providerId = p.id, effectiveFromEpochDay = day(11, 15), amountPaise = 6000))
        val vm = vm(p, 202611)
        assertEquals(14 * 5000L + 16 * 6000L, vm.state.value.bill!!.totalPaise)
        assertEquals(11, vm.markRangeOff(day(11, 10), day(11, 20)))
        assertEquals(9 * 5000L + 10 * 6000L, vm.state.value.bill!!.totalPaise)
        vm.undoRangeOff()
        assertEquals(14 * 5000L + 16 * 6000L, vm.state.value.bill!!.totalPaise)
    }

    @Test fun feb29_leapYear_isMarked() = runTest {
        val p = milk()
        val now = LocalDate.of(2028, 3, 5).toEpochDay()
        val feb = vm(p, 202802, now)
        assertEquals(29 * 5000L, feb.state.value.bill!!.totalPaise)
        val f = { d: Int -> LocalDate.of(2028, 2, d).toEpochDay() }
        val mar2 = LocalDate.of(2028, 3, 2).toEpochDay()
        assertEquals(2, feb.markRangeOff(f(28), mar2))
        assertEquals(listOf(f(28), f(29)), absentDays())
        assertEquals(27 * 5000L, feb.state.value.bill!!.totalPaise)
        assertEquals(2, vm(p, 202803, now).markRangeOff(f(28), mar2))
    }

    @Test fun feb29_nonLeapYear_doesNotExist() = runTest {
        val p = milk()
        val now = LocalDate.of(2027, 3, 5).toEpochDay()
        val feb = vm(p, 202702, now)
        val f = { m: Int, d: Int -> LocalDate.of(2027, m, d).toEpochDay() }
        assertEquals(28 * 5000L, feb.state.value.bill!!.totalPaise)
        assertEquals(1, feb.markRangeOff(f(2, 28), f(3, 1)))
        assertEquals(1, vm(p, 202703, now).markRangeOff(f(2, 28), f(3, 1)))
        assertEquals(listOf(f(2, 28), f(3, 1)), absentDays())
    }

    @Test fun singleDayRange_marksExactlyOneDay_andUndoes() = runTest {
        val vm = vm(milk(), 202610)
        assertEquals(1, vm.markRangeOff(day(10, 15), day(10, 15)))
        assertEquals(listOf(day(10, 15)), absentDays())
        assertEquals(30 * 5000L, vm.state.value.bill!!.totalPaise)
        vm.undoRangeOff()
        assertTrue(db.marks.all.value.isEmpty())
    }
}
