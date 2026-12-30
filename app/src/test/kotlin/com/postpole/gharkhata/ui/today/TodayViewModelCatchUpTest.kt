package com.postpole.gharkhata.ui.today

import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.MainDispatcherRule
import com.postpole.gharkhata.ui.provider.FakeProStatus
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import com.postpole.gharkhata.ui.provider.TestDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TodayViewModelCatchUpTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val dataStoreScope = CoroutineScope(mainRule.dispatcher + SupervisorJob())
    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val settings = SettingsRepository(
        androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = dataStoreScope) {
            java.io.File.createTempFile("catchup", ".preferences_pb").also { it.delete() }
        },
    )
    private val today = LocalDate.now().toEpochDay()
    private val yesterday = today - 1
    private val vms = mutableListOf<TodayViewModel>()

    @After
    fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        dataStoreScope.cancel()
    }

    private fun vm() = TodayViewModel(db.repository, FakeProStatus(), analytics, settings) { 5L }.also { vms += it }

    private suspend fun add(
        name: String,
        start: Long = 0,
        mask: Int = Schedule.ALL_DAYS,
        archived: Boolean = false,
    ): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
                scheduleMask = mask, startEpochDay = start, createdAt = 0, archived = archived,
            ),
        )
        return db.providers.getById(id)!!
    }

    /** Waits for the combined state to load (the initial placeholder has no active providers), then reads it. */
    private suspend fun catchUp(vm: TodayViewModel, loaded: Int): List<String> {
        withTimeout(10_000) { vm.state.first { it.activeCount >= loaded } }
        repeat(20) { yield() }
        return vm.state.value.catchUp.map { it.name }
    }

    @Test
    fun missing_listsScheduledProvidersWithoutAMark() = runTest {
        add("A")
        val b = add("B")
        db.marks.upsert(DayMarkEntity(b.id, yesterday, DayStatus.PRESENT, updatedAt = 1))
        assertEquals(listOf("A"), catchUp(vm(), 2))
    }

    @Test
    fun allMarked_hidden() = runTest {
        val a = add("A")
        db.marks.upsert(DayMarkEntity(a.id, yesterday, DayStatus.ABSENT, updatedAt = 1))
        assertTrue(catchUp(vm(), 1).isEmpty())
    }

    @Test
    fun startedToday_hidden() = runTest {
        add("A", start = today)
        assertTrue(catchUp(vm(), 1).isEmpty())
    }

    @Test
    fun inactiveYesterday_hidden() = runTest {
        val a = add("A")
        db.periods.insert(ProviderInactivePeriodEntity(providerId = a.id, archivedOnEpochDay = today - 3, restoredOnEpochDay = today))
        assertTrue(catchUp(vm(), 1).isEmpty())
    }

    @Test
    fun archived_hidden() = runTest {
        add("Live")
        add("Gone", archived = true)
        assertEquals(listOf("Live"), catchUp(vm(), 1))
    }

    @Test
    fun notScheduledYesterday_hidden() = runTest {
        add("A", mask = Schedule.ALL_DAYS and (1 shl Schedule.weekdayIndex(yesterday)).inv())
        assertTrue(catchUp(vm(), 1).isEmpty())
    }

    @Test
    fun dismiss_hidesForTheDay() = runTest {
        add("A")
        val vm = vm()
        assertEquals(listOf("A"), catchUp(vm, 1))
        vm.dismissCatchUp()
        repeat(20) { yield() }
        assertTrue(vm.state.value.catchUp.isEmpty())
    }

    @Test
    fun saveYesterday_storesExplicitMarkAndClearsChip() = runTest {
        val a = add("A")
        val vm = vm()
        assertEquals(listOf("A"), catchUp(vm, 1))
        vm.saveYesterday(a, DayStatus.PRESENT, null, null)
        withTimeout(10_000) { vm.state.first { it.catchUp.isEmpty() } }
        val stored = db.marks.all.value.single()
        assertEquals(a.id, stored.providerId)
        assertEquals(yesterday, stored.epochDay)
        assertEquals(DayStatus.PRESENT, stored.status)
    }

    @Test
    fun saveYesterday_logsCatchUpMarkedWithCount() = runTest {
        val a = add("A")
        val vm = vm()
        catchUp(vm, 1)
        vm.saveYesterday(a, DayStatus.PRESENT, null, null)
        withTimeout(10_000) { vm.state.first { it.catchUp.isEmpty() } }
        assertEquals(1, analytics.events.count { it == AnalyticsEvents.CATCH_UP_MARKED })
        val params = analytics.params.single { it.first == AnalyticsEvents.CATCH_UP_MARKED }.second
        assertEquals(mapOf<String, Any>(AnalyticsParams.ITEM_COUNT to 1), params)
    }

    @Test
    fun dismiss_logsOnce() = runTest {
        add("A")
        val vm = vm()
        catchUp(vm, 1)
        vm.dismissCatchUp()
        vm.dismissCatchUp()
        assertEquals(1, analytics.events.count { it == AnalyticsEvents.CATCH_UP_DISMISSED })
        assertTrue(analytics.events.none { it == AnalyticsEvents.CATCH_UP_MARKED })
    }
}
