package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.MainDispatcherRule
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import com.postpole.gharkhata.ui.provider.TestDb
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/**
 * Milk, 1 L daily at ₹50, billed from 1 Oct 2025. "Today" is pinned to 5 Dec 2026, so the
 * provider has two calendar years of history (2025: Oct-Dec, 2026: Jan-Dec up to the 5th).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class YearSummaryViewModelTest {
    @get:Rule val mainRule = MainDispatcherRule()

    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val today = LocalDate.of(2026, 12, 5).toEpochDay()
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    private suspend fun milk(start: Long = day(2025, 10, 1)): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
                defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = start, createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = start, amountPaise = 5000))
        return db.providers.getById(id)!!
    }

    private fun TestScope.vm(id: Long, year: Int? = null, subscribe: Boolean = true): YearSummaryViewModel {
        val args = buildMap<String, Any> {
            put("id", id)
            if (year != null) put("year", year)
        }
        val vm = YearSummaryViewModel(SavedStateHandle(args), db.repository, analytics) { today }
        if (subscribe) backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    @Test fun beforeSubscribing_isNotLoaded_andShowsCurrentYear() = runTest {
        val p = milk()
        val vm = vm(p.id, subscribe = false)
        val s = vm.state.value
        assertFalse(s.loaded)
        assertEquals(2026, s.year)
        assertNull(s.summary)
    }

    @Test fun afterSubscribing_isLoadedWithProviderAndSummary() = runTest {
        val p = milk()
        val s = vm(p.id).state.value
        assertTrue(s.loaded)
        assertEquals(p.id, s.provider!!.id)
        assertNotNull(s.summary)
        assertEquals(2026, s.summary!!.year)
    }

    @Test fun unknownProvider_isLoadedButEmpty() = runTest {
        val s = vm(id = 99L).state.value
        assertTrue(s.loaded)
        assertNull(s.provider)
        assertNull(s.summary)
        assertFalse(s.canGoPrevious)
        assertFalse(s.canGoNext)
    }

    @Test fun emptyYear_providerStartedAfterIt_hasNoMonths() = runTest {
        val p = milk(start = day(2026, 6, 1))
        val vm = vm(p.id, year = 2025)
        val s = vm.state.value
        assertTrue(s.loaded)
        assertTrue(s.summary!!.months.isEmpty())
        assertEquals(0L, s.summary!!.totalBilledPaise)
        assertEquals(0L, s.summary!!.outstandingPaise)
    }

    @Test fun currentYear_runsFromJanuaryUpToTodaysMonth() = runTest {
        val p = milk()
        val months = vm(p.id).state.value.summary!!.months
        assertEquals(12, months.size)
        assertEquals(202601, months.first().yearMonth)
        assertEquals(202612, months.last().yearMonth)
    }

    @Test fun firstYear_startsAtProviderStartMonth() = runTest {
        val p = milk()
        val months = vm(p.id, year = 2025).state.value.summary!!.months
        assertEquals(listOf(202510, 202511, 202512), months.map { it.yearMonth })
        assertEquals(155_000L, months.first().billedPaise)
    }

    @Test fun partialData_marksAndSettlementsAreReflected() = runTest {
        val p = milk()
        db.marks.upsert(DayMarkEntity(providerId = p.id, epochDay = day(2025, 10, 3), status = DayStatus.ABSENT, updatedAt = 0))
        db.marks.upsert(DayMarkEntity(providerId = p.id, epochDay = day(2025, 10, 4), status = DayStatus.ABSENT, updatedAt = 0))
        db.settlements.upsert(
            MonthSettlementEntity(
                providerId = p.id, yearMonth = 202510, billedPaise = 145_000L, paidPaise = 100_000L,
                paidOnEpochDay = day(2025, 11, 1),
            ),
        )
        val oct = vm(p.id, year = 2025).state.value.summary!!.months.first { it.yearMonth == 202510 }
        assertEquals(2, oct.absentDays)
        assertEquals(29, oct.deliveredDays)
        assertEquals(29 * 5000L, oct.billedPaise)
        assertEquals(100_000L, oct.paidPaise)
    }

    @Test fun summaryUpdatesWhenMarksChange() = runTest {
        val p = milk()
        val vm = vm(p.id, year = 2025)
        assertEquals(31, vm.state.value.summary!!.months.first().deliveredDays)
        db.marks.upsert(DayMarkEntity(providerId = p.id, epochDay = day(2025, 10, 10), status = DayStatus.ABSENT, updatedAt = 0))
        assertEquals(30, vm.state.value.summary!!.months.first().deliveredDays)
    }

    @Test fun navigation_previousStopsAtStartYear() = runTest {
        val p = milk()
        val vm = vm(p.id)
        assertTrue(vm.state.value.canGoPrevious)
        vm.previousYear()
        assertEquals(2025, vm.state.value.year)
        assertFalse(vm.state.value.canGoPrevious)
        vm.previousYear()
        assertEquals(2025, vm.state.value.year)
    }

    @Test fun navigation_nextStopsAtCurrentYear() = runTest {
        val p = milk()
        val vm = vm(p.id)
        assertFalse(vm.state.value.canGoNext)
        vm.nextYear()
        assertEquals(2026, vm.state.value.year)
        vm.previousYear()
        assertTrue(vm.state.value.canGoNext)
        vm.nextYear()
        assertEquals(2026, vm.state.value.year)
        assertFalse(vm.state.value.canGoNext)
    }

    @Test fun invalidYearArgument_fallsBackToCurrentYear() = runTest {
        val p = milk()
        assertEquals(2026, vm(p.id, year = 12).state.value.year)
    }

    @Test fun onShared_logsEnumFormatAndMonthCountOnly() = runTest {
        val p = milk()
        vm(p.id).onShared(monthCount = 12)
        assertEquals(listOf(AnalyticsEvents.BILL_SHARED), analytics.events)
        val params = analytics.params.single().second
        assertEquals("year_text", params[AnalyticsParams.FORMAT])
        assertEquals(12, params[AnalyticsParams.ITEM_COUNT])
        assertEquals(2, params.size)
    }
}
