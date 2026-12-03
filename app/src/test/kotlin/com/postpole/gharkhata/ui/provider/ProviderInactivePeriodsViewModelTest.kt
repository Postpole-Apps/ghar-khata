package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.month.DayCellKind
import com.postpole.gharkhata.ui.month.ProviderMonthViewModel
import com.postpole.gharkhata.ui.month.UnbilledHint
import com.postpole.gharkhata.ui.today.TodayViewModel
import com.postpole.gharkhata.widget.TodayWidgetState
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
import java.util.Locale

/** Archive gaps seen from the ViewModels. "Today" is pinned to 5 Dec 2026 and the provider bills from 1 Oct 2026. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderInactivePeriodsViewModelTest {
    private val db = TestDb()
    private val analytics = RecordingAnalytics()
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

    private fun TestScope.monthVm(p: ProviderEntity, ym: Int): ProviderMonthViewModel {
        val vm = ProviderMonthViewModel(
            SavedStateHandle(mapOf("id" to p.id, "yyyymm" to ym)), db.repository, analytics, { today },
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    private fun period(archivedOn: Long, restoredOn: Long? = null) =
        ProviderInactivePeriodEntity(providerId = 1, archivedOnEpochDay = archivedOn, restoredOnEpochDay = restoredOn)

    // ---- Provider Month ----

    @Test fun cellFor_gapDay_isInactive_notTappable() {
        val p = ProviderEntity(
            id = 1, name = "R", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(10, 1), createdAt = 0,
        )
        val periods = listOf(period(day(11, 10), day(11, 20)))
        val mark = DayMarkEntity(1, day(11, 15), DayStatus.ABSENT, null, null, 0)

        val gap = ProviderMonthViewModel.cellFor(p, day(11, 15), mark, today, periods)
        assertEquals(DayCellKind.INACTIVE, gap.kind)
        assertFalse(gap.editable)
        assertEquals(DayCellKind.PRESENT, ProviderMonthViewModel.cellFor(p, day(11, 10), null, today, periods).kind)
        assertEquals(DayCellKind.PRESENT, ProviderMonthViewModel.cellFor(p, day(11, 20), null, today, periods).kind)
        assertEquals(DayCellKind.INACTIVE, ProviderMonthViewModel.cellFor(p, day(11, 11), null, today, periods).kind)
        assertEquals(DayCellKind.INACTIVE, ProviderMonthViewModel.cellFor(p, day(11, 19), null, today, periods).kind)
    }

    @Test fun cellFor_stillArchived_daysAfterTodayStayFuture() {
        val p = ProviderEntity(
            id = 1, name = "R", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(11, 1), createdAt = 0,
        )
        val periods = listOf(period(day(11, 10)))
        val now = day(11, 20)
        assertEquals(DayCellKind.INACTIVE, ProviderMonthViewModel.cellFor(p, day(11, 20), null, now, periods).kind)
        assertEquals(DayCellKind.FUTURE, ProviderMonthViewModel.cellFor(p, day(11, 21), null, now, periods).kind)
    }

    @Test fun countedDays_excludeInactive() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        val s = monthVm(p, 202611).state.value
        assertEquals(10, s.countedDays)
        assertEquals(10, s.deliveredDays)
        assertEquals(10.0, s.totalQty, 0.0)
        assertEquals(50_000L, s.bill!!.totalPaise)
        assertEquals(20, s.cells.count { it.kind == DayCellKind.INACTIVE })
    }

    @Test fun hint_present_whenMonthOverlapsGap() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        db.providers.restore(p.id, day(11, 20))
        val s = monthVm(p, 202611).state.value
        assertEquals(listOf(day(11, 11)..day(11, 19)), s.unbilledRanges)
        assertEquals("11–19 Nov 2026", UnbilledHint.format(s.unbilledRanges, Locale.UK).replace(" ", " "))
    }

    @Test fun hint_absent_whenNoGap() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        db.providers.restore(p.id, day(11, 20))
        assertTrue(monthVm(p, 202610).state.value.unbilledRanges.isEmpty())
    }

    @Test fun hint_singleDayAndTwoSpells() {
        val one = UnbilledHint.format(listOf(day(11, 11)..day(11, 11)), Locale.UK)
        assertEquals("11 Nov 2026", one)
        val two = UnbilledHint.format(listOf(day(11, 6)..day(11, 9), day(11, 21)..day(11, 30)), Locale.UK)
        assertEquals("6–9 Nov 2026, 21–30 Nov 2026", two)
        val us = UnbilledHint.format(listOf(day(11, 11)..day(11, 19)), Locale.US)
        assertEquals("Nov 11, 2026–Nov 19, 2026", us)
    }

    @Test fun saveDay_onGapDay_isIgnored() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        val vm = monthVm(p, 202611)
        vm.saveDay(day(11, 15), DayStatus.ABSENT, null, null)
        assertTrue(db.marks.all.value.isEmpty())
    }

    // ---- Providers list ----

    @Test fun strip_gapDaysAreNone() {
        val p = ProviderEntity(
            id = 1, name = "R", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
        )
        val now = 1_000L
        val strip = ProviderListViewModel.strip(p, emptyList(), now, listOf(period(now - 10, now - 5)))
        // Window is now-29..now; gap is now-9..now-6.
        assertEquals(30, strip.size)
        (now - 9..now - 6).forEach { assertEquals(StripDay.NONE, strip[(it - (now - 29)).toInt()]) }
        assertEquals(StripDay.DELIVERED, strip[(now - 10 - (now - 29)).toInt()])
        assertEquals(StripDay.DELIVERED, strip[(now - 5 - (now - 29)).toInt()])
    }

    @Test fun archive_usesInjectedToday_forColumnAndPeriod() = runTest {
        val p = milk()
        val vm = ProviderEditViewModel(SavedStateHandle(mapOf("id" to p.id)), db.repository, FakeProStatus(true), analytics) { day(11, 10) }
        backgroundScope.launch(UnconfinedTestDispatcher()) { }
        vm.archive()
        assertEquals(day(11, 10), db.providers.getById(p.id)!!.archivedOnEpochDay)
        assertEquals(day(11, 10), db.periods.openPeriod(p.id)!!.archivedOnEpochDay)
    }

    @Test fun unarchive_closesPeriod_withInjectedToday() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        val vm = ProviderEditViewModel(SavedStateHandle(mapOf("id" to p.id)), db.repository, FakeProStatus(true), analytics) { day(11, 20) }
        assertEquals(RestoreResult.RESTORED, vm.unarchive())
        val period = db.periods.getFor(p.id).single()
        assertEquals(day(11, 10), period.archivedOnEpochDay)
        assertEquals(day(11, 20), period.restoredOnEpochDay)
        assertNull(db.periods.openPeriod(p.id))
    }

    @Test fun listRestore_closesPeriod_withInjectedToday() = runTest {
        val p = milk()
        db.providers.archive(p.id, day(11, 10))
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), today = { day(11, 25) })
        assertEquals(RestoreResult.RESTORED, vm.restore(p.id))
        assertEquals(day(11, 25), db.periods.getFor(p.id).single().restoredOnEpochDay)
    }

    // ---- Today and widget ----

    @Test fun isScheduledOn_false_inGap() {
        val p = ProviderEntity(
            id = 1, name = "R", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(10, 1), createdAt = 0,
        )
        val periods = listOf(period(day(11, 10), day(11, 20)))
        assertTrue(TodayViewModel.isScheduledOn(p, day(11, 10), periods))
        assertFalse(TodayViewModel.isScheduledOn(p, day(11, 11), periods))
        assertFalse(TodayViewModel.isScheduledOn(p, day(11, 19), periods))
        assertTrue(TodayViewModel.isScheduledOn(p, day(11, 20), periods))
        assertTrue(TodayViewModel.isScheduledOn(p, day(11, 15)))
    }

    @Test fun gapDay_providerNotListed_afterRestore() {
        val p = ProviderEntity(
            id = 1, name = "R", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            scheduleMask = Schedule.ALL_DAYS, startEpochDay = day(10, 1), createdAt = 0,
        )
        val periods = listOf(period(day(11, 10), day(11, 20)))
        val markInGap = DayMarkEntity(1, day(11, 15), DayStatus.EXTRA, 1.0, null, 0)

        assertTrue(TodayWidgetState.build(listOf(p), listOf(markInGap), day(11, 15), periods).rows.isEmpty())
        assertEquals(1, TodayWidgetState.build(listOf(p), emptyList(), day(11, 20), periods).rows.size)
    }
}
