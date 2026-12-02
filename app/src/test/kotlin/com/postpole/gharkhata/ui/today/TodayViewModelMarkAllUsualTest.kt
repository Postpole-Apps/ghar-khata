package com.postpole.gharkhata.ui.today

import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TodayViewModelMarkAllUsualTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val dataStoreScope = CoroutineScope(mainRule.dispatcher + SupervisorJob())
    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val settings = SettingsRepository(
        androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = dataStoreScope) {
            java.io.File.createTempFile("usual", ".preferences_pb").also { it.delete() }
        },
    )
    private val today = LocalDate.now().toEpochDay()
    private val vms = mutableListOf<TodayViewModel>()

    @After
    fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        dataStoreScope.cancel()
    }

    private fun vm() = TodayViewModel(db.repository, FakeProStatus(), analytics, settings) { 1L }.also { vms += it }

    private suspend fun add(name: String): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
                scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
            ),
        )
        return db.providers.getById(id)!!
    }

    private suspend fun awaitEvents(n: Int) {
        withTimeout(10_000) { while (analytics.events.size < n) yield() }
    }

    @Test
    fun markAllUsual_clearsEveryStoredMarkOnSelectedDay_only() = runTest {
        val a = add("A")
        val b = add("B")
        db.marks.upsert(DayMarkEntity(a.id, today, DayStatus.ABSENT, updatedAt = 1))
        db.marks.upsert(DayMarkEntity(b.id, today, DayStatus.HALF, updatedAt = 1))
        val vm = vm()
        vm.markAllUsual()
        awaitEvents(1)
        assertTrue(db.marks.all.value.isEmpty())
        assertEquals(2, vm.pendingUsualUndo.value.size)
    }

    @Test
    fun markAllUsual_doesNotTouchOtherDays() = runTest {
        val a = add("A")
        val other = DayMarkEntity(a.id, today - 1, DayStatus.ABSENT, updatedAt = 1)
        db.marks.upsert(other)
        db.marks.upsert(DayMarkEntity(a.id, today, DayStatus.ABSENT, updatedAt = 1))
        val vm = vm()
        vm.markAllUsual()
        awaitEvents(1)
        assertEquals(listOf(other), db.marks.all.value)
    }

    @Test
    fun markAllUsual_noopWhenNoMarks_noEvent() = runTest {
        add("A")
        val vm = vm()
        vm.markAllUsual()
        repeat(50) { yield() }
        assertTrue(analytics.events.isEmpty())
        assertTrue(vm.pendingUsualUndo.value.isEmpty())
    }

    @Test
    fun undo_restoresPreviousMarksIncludingQtyAndNote() = runTest {
        val a = add("A")
        val b = add("B")
        val ma = DayMarkEntity(a.id, today, DayStatus.EXTRA, qty = 2.5, note = "guests", updatedAt = 7)
        val mb = DayMarkEntity(b.id, today, DayStatus.ABSENT, updatedAt = 9)
        db.marks.upsert(ma)
        db.marks.upsert(mb)
        val vm = vm()
        vm.markAllUsual()
        awaitEvents(1)
        vm.undoAllUsual()
        awaitEvents(2)
        assertEquals(setOf(ma, mb), db.marks.all.value.toSet())
        assertTrue(vm.pendingUsualUndo.value.isEmpty())
    }

    @Test
    fun selectDate_clearsPendingBatch() = runTest {
        val a = add("A")
        db.marks.upsert(DayMarkEntity(a.id, today, DayStatus.ABSENT, updatedAt = 1))
        val vm = vm()
        vm.markAllUsual()
        awaitEvents(1)
        vm.selectDate(today - 1)
        assertTrue(vm.pendingUsualUndo.value.isEmpty())
    }

    @Test
    fun logsTodayMarkedAllUsual_noParams_once() = runTest {
        val a = add("A")
        val b = add("B")
        db.marks.upsert(DayMarkEntity(a.id, today, DayStatus.ABSENT, updatedAt = 1))
        db.marks.upsert(DayMarkEntity(b.id, today, DayStatus.ABSENT, updatedAt = 1))
        val vm = vm()
        vm.markAllUsual()
        awaitEvents(1)
        repeat(50) { yield() }
        assertEquals(listOf(AnalyticsEvents.TODAY_MARKED_ALL_USUAL), analytics.events.toList())
        assertTrue(analytics.params.single().second.isEmpty())
    }
}
