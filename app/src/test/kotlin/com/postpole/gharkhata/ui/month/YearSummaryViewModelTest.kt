package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsPrivacy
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class YearSummaryViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val vms = mutableListOf<YearSummaryViewModel>()

    /** Fixed "today" so the year and month counts never depend on the real clock. */
    private val today = LocalDate.of(2026, 6, 15)

    @After
    fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
    }

    private suspend fun addProvider(start: LocalDate): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = "Milk", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
                defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = start.toEpochDay(), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = start.toEpochDay(), amountPaise = 6000))
        return db.providers.getById(id)!!
    }

    private fun TestScope.vm(id: Long, year: Int? = null): YearSummaryViewModel {
        val args = buildMap<String, Any> {
            put("id", id)
            if (year != null) put("year", year)
        }
        val vm = YearSummaryViewModel(SavedStateHandle(args), db.repository, analytics) { today.toEpochDay() }
            .also { vms += it }
        backgroundScope.launch(mainRule.dispatcher) { vm.state.collect { } }
        return vm
    }

    @Test
    fun initialState_isNotLoaded_forTheCurrentYear() = runTest {
        val vm = YearSummaryViewModel(SavedStateHandle(mapOf<String, Any>("id" to 1L)), db.repository, analytics) {
            today.toEpochDay()
        }.also { vms += it }
        val initial = vm.state.value
        assertFalse(initial.loaded)
        assertEquals(2026, initial.year)
        assertNull(initial.provider)
        assertNull(initial.summary)
    }

    @Test
    fun unknownProvider_isLoadedWithNoSummary() = runTest {
        val vm = vm(id = 99L)
        val s = vm.state.value
        assertTrue(s.loaded)
        assertNull(s.provider)
        assertNull(s.summary)
        assertFalse(s.canGoPrevious)
        assertFalse(s.canGoNext)
    }

    @Test
    fun emptyYear_beforeProviderStarted_hasNoMonths() = runTest {
        val p = addProvider(LocalDate.of(2024, 3, 10))
        val vm = vm(p.id, year = 2023)
        val s = vm.state.value
        assertTrue(s.loaded)
        assertEquals(2023, s.year)
        assertNotNull(s.summary)
        assertTrue(s.summary!!.months.isEmpty())
        assertEquals(0L, s.summary!!.totalBilledPaise)
        assertEquals(0L, s.summary!!.outstandingPaise)
    }

    @Test
    fun partialYear_coversStartMonthUpToTodaysMonth() = runTest {
        val p = addProvider(LocalDate.of(2026, 4, 1))
        val vm = vm(p.id)
        val months = vm.state.value.summary!!.months
        assertEquals(listOf(202604, 202605, 202606), months.map { it.yearMonth })
        // April has 30 days at 60 per litre, every day scheduled and unmarked (counts as delivered).
        assertEquals(30, months[0].deliveredDays)
        assertEquals(30 * 6000L, months[0].billedPaise)
        assertNull(months[0].paidPaise)
    }

    @Test
    fun partialData_marksAndSettlementsShowInTheSummary() = runTest {
        val p = addProvider(LocalDate.of(2026, 4, 1))
        db.marks.upsert(DayMarkEntity(p.id, LocalDate.of(2026, 4, 2).toEpochDay(), DayStatus.ABSENT, qty = 0.0, updatedAt = 1))
        db.settlements.upsert(
            MonthSettlementEntity(
                providerId = p.id, yearMonth = 202604, billedPaise = 29 * 6000L, paidPaise = 29 * 6000L,
                paidOnEpochDay = LocalDate.of(2026, 5, 1).toEpochDay(),
            ),
        )
        val vm = vm(p.id)
        val april = vm.state.value.summary!!.months.first { it.yearMonth == 202604 }
        assertEquals(1, april.absentDays)
        assertEquals(29, april.deliveredDays)
        assertEquals(29 * 6000L, april.paidPaise)
    }

    @Test
    fun stateUpdates_whenAMarkIsAddedLater() = runTest {
        val p = addProvider(LocalDate.of(2026, 6, 1))
        val vm = vm(p.id)
        assertEquals(0, vm.state.value.summary!!.months.single().absentDays)
        db.marks.upsert(DayMarkEntity(p.id, LocalDate.of(2026, 6, 3).toEpochDay(), DayStatus.ABSENT, qty = 0.0, updatedAt = 1))
        assertEquals(1, vm.state.value.summary!!.months.single().absentDays)
    }

    @Test
    fun navigation_isBoundedByProviderStartYearAndCurrentYear() = runTest {
        val p = addProvider(LocalDate.of(2024, 3, 10))
        val vm = vm(p.id)
        assertEquals(2026, vm.state.value.year)
        assertTrue(vm.state.value.canGoPrevious)
        assertFalse(vm.state.value.canGoNext)

        vm.nextYear() // already at the current year: ignored
        assertEquals(2026, vm.state.value.year)

        vm.previousYear()
        vm.previousYear()
        assertEquals(2024, vm.state.value.year)
        assertFalse(vm.state.value.canGoPrevious)
        assertTrue(vm.state.value.canGoNext)

        vm.previousYear() // before the provider started: ignored
        assertEquals(2024, vm.state.value.year)

        vm.nextYear()
        assertEquals(2025, vm.state.value.year)
    }

    @Test
    fun savedYear_isUsed_andAnOutOfRangeOneFallsBackToCurrentYear() = runTest {
        val p = addProvider(LocalDate.of(2024, 3, 10))
        assertEquals(2025, vm(p.id, year = 2025).state.value.year)
        assertEquals(2026, vm(p.id, year = 1800).state.value.year)
    }

    @Test
    fun onShared_logsYearTextFormatWithMonthCount_andNothingElse() = runTest {
        val p = addProvider(LocalDate.of(2026, 4, 1))
        val vm = vm(p.id)
        vm.onShared(3)
        assertEquals(listOf(AnalyticsEvents.BILL_SHARED), analytics.events)
        val params = analytics.params.single().second
        assertEquals(mapOf<String, Any>(AnalyticsParams.FORMAT to "year_text", AnalyticsParams.ITEM_COUNT to 3), params)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
    }
}
