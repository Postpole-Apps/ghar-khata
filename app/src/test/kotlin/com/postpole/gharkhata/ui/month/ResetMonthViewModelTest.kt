package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.analytics.AnalyticsPrivacy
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** "Reset month to usual": milk 1 L daily from 10 Oct 2026; today is pinned to 5 Dec 2026. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResetMonthViewModelTest {
    private val db = TestDb()
    private val today = LocalDate.of(2026, 12, 5).toEpochDay()
    private fun day(m: Int, d: Int) = LocalDate.of(2026, m, d).toEpochDay()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun milk(name: String = "Raju"): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = name, type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
                defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(10, 10), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = day(10, 10), amountPaise = 5000))
        return db.providers.getById(id)!!
    }

    private val analytics = RecordingAnalytics()

    private fun TestScope.vm(p: ProviderEntity, ym: Int): ProviderMonthViewModel {
        val vm = ProviderMonthViewModel(
            SavedStateHandle(mapOf("id" to p.id, "yyyymm" to ym)), db.repository, analytics, { today },
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    @Test fun nothingMarked_nothingEligible() = runTest {
        val vm = vm(milk(), 202611)
        assertTrue(vm.state.value.resetTargets.isEmpty())
        assertEquals(0, vm.resetMonthToUsual())
        assertNull(vm.resetUndo.value)
        assertTrue(db.marks.all.value.isEmpty())
    }

    @Test fun someMarked_clearsOnlyThose_noRowsCreated() = runTest {
        val p = milk()
        db.marks.upsert(DayMarkEntity(p.id, day(11, 3), DayStatus.ABSENT, null, "away", 1L))
        db.marks.upsert(DayMarkEntity(p.id, day(11, 4), DayStatus.PRESENT, 3.0, null, 2L))
        val vm = vm(p, 202611)
        val before = vm.state.value.bill!!.totalPaise
        assertEquals(2, vm.state.value.resetTargets.size)
        assertEquals(2, vm.resetMonthToUsual())
        assertTrue(db.marks.all.value.isEmpty())
        assertEquals(30 * 5000L, vm.state.value.bill!!.totalPaise)
        assertTrue(before != vm.state.value.bill!!.totalPaise)
        assertEquals(DayCellKind.PRESENT, vm.state.value.cells[2].kind)
    }

    @Test fun marksOutsideShownMonth_areKept() = runTest {
        val p = milk()
        val oct = DayMarkEntity(p.id, day(10, 20), DayStatus.ABSENT, null, null, 1L)
        val dec = DayMarkEntity(p.id, day(12, 2), DayStatus.ABSENT, null, null, 2L)
        val nov = DayMarkEntity(p.id, day(11, 9), DayStatus.ABSENT, null, null, 3L)
        listOf(oct, dec, nov).forEach { db.marks.upsert(it) }
        assertEquals(1, vm(p, 202611).resetMonthToUsual())
        assertEquals(setOf(oct, dec), db.marks.all.value.toSet())
    }

    @Test fun futureAndPreStartDays_areKept() = runTest {
        val p = milk()
        val preStart = DayMarkEntity(p.id, day(10, 5), DayStatus.ABSENT, null, null, 1L)
        val future = DayMarkEntity(p.id, day(12, 20), DayStatus.ABSENT, null, null, 2L)
        val inRange = DayMarkEntity(p.id, day(10, 12), DayStatus.ABSENT, null, null, 3L)
        listOf(preStart, future, inRange).forEach { db.marks.upsert(it) }
        assertEquals(1, vm(p, 202610).resetMonthToUsual())
        assertEquals(setOf(preStart, future), db.marks.all.value.toSet())
        assertTrue(vm(p, 202612).state.value.resetTargets.isEmpty())
    }

    @Test fun undo_restoresStatusQuantityAndNoteExactly() = runTest {
        val p = milk()
        val a = DayMarkEntity(p.id, day(11, 3), DayStatus.HALF, 0.5, "half", 123L)
        val b = DayMarkEntity(p.id, day(11, 4), DayStatus.PRESENT, 2.0, null, 456L)
        val c = DayMarkEntity(p.id, day(11, 5), DayStatus.ABSENT, null, "away", 789L)
        listOf(a, b, c).forEach { db.marks.upsert(it) }
        val vm = vm(p, 202611)
        val before = vm.state.value.bill!!.totalPaise
        vm.resetMonthToUsual()
        assertEquals(3, vm.resetUndo.value!!.previous.size)
        vm.undoResetMonth()
        assertEquals(setOf(a, b, c), db.marks.all.value.toSet())
        assertEquals(before, vm.state.value.bill!!.totalPaise)
        assertNull(vm.resetUndo.value)
    }

    @Test fun confirmedReset_logsOneEventWithDayCount_cancelAndNothingToResetLogNothing() = runTest {
        val p = milk()
        db.marks.upsert(DayMarkEntity(p.id, day(11, 3), DayStatus.ABSENT, null, "away", 1L))
        db.marks.upsert(DayMarkEntity(p.id, day(11, 4), DayStatus.PRESENT, 3.0, null, 2L))
        val vm = vm(p, 202611)
        // Cancelled dialog: the screen never calls resetMonthToUsual.
        assertTrue(analytics.events.isEmpty())

        vm.resetMonthToUsual()

        assertEquals(listOf(AnalyticsEvents.MONTH_RESET_TO_USUAL), analytics.events.toList())
        assertEquals(mapOf<String, Any>(AnalyticsParams.ITEM_COUNT to 2), analytics.params.single().second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)

        // Nothing left to reset: no second event.
        assertEquals(0, vm.resetMonthToUsual())
        assertEquals(1, analytics.events.size)
    }

    @Test fun undo_logsUndoEventOnce_noUndoNoEvent() = runTest {
        val p = milk()
        db.marks.upsert(DayMarkEntity(p.id, day(11, 3), DayStatus.ABSENT, null, null, 1L))
        val vm = vm(p, 202611)
        vm.undoResetMonth() // nothing to undo yet
        assertTrue(analytics.events.isEmpty())

        vm.resetMonthToUsual()
        vm.undoResetMonth()
        vm.undoResetMonth() // second call is a no-op

        assertEquals(listOf(AnalyticsEvents.MONTH_RESET_TO_USUAL, AnalyticsEvents.MONTH_RESET_UNDONE), analytics.events.toList())
        assertEquals(emptyMap<String, Any>(), analytics.params.last().second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
    }

    @Test fun otherProviders_areUnaffected() = runTest {
        val p = milk()
        val other = milk("Sita")
        val theirs = DayMarkEntity(other.id, day(11, 3), DayStatus.ABSENT, null, "x", 1L)
        db.marks.upsert(theirs)
        db.marks.upsert(DayMarkEntity(p.id, day(11, 3), DayStatus.ABSENT, null, null, 2L))
        assertEquals(1, vm(p, 202611).resetMonthToUsual())
        assertEquals(listOf(theirs), db.marks.all.value)
    }
}
