package com.postpole.gharkhata.ui.today

import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.domain.AwayInvalid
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

class TodayViewModelAwayTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val dataStoreScope = CoroutineScope(mainRule.dispatcher + SupervisorJob())
    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val settings = SettingsRepository(
        androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = dataStoreScope) {
            java.io.File.createTempFile("away", ".preferences_pb").also { it.delete() }
        },
    )
    private val today = LocalDate.now().toEpochDay()
    private var now = 5_000L
    private val vms = mutableListOf<TodayViewModel>()

    @After
    fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        dataStoreScope.cancel()
    }

    private fun vm() = TodayViewModel(db.repository, FakeProStatus(), analytics, settings) { now }.also { vms += it }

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

    private fun ready(p: AwayPreview) = p as AwayPreview.Ready

    @Test
    fun previewAway_excludesAlreadyMarkedDays() = runTest {
        val a = add("A")
        db.marks.upsert(DayMarkEntity(a.id, today - 1, DayStatus.HALF, updatedAt = 1))
        val preview = vm().previewAway(today - 3, today - 1, setOf(a.id))
        assertEquals(2, ready(preview).days)
    }

    @Test
    fun previewAway_flagsSettledMonth() = runTest {
        val a = add("A")
        val b = add("B")
        val d = LocalDate.ofEpochDay(today - 1)
        db.settlements.upsert(MonthSettlementEntity(b.id, d.year * 100 + d.monthValue, 100, 100, today))
        val vm = vm()
        assertEquals(false, ready(vm.previewAway(today - 1, today - 1, setOf(a.id))).settledAffected)
        assertEquals(true, ready(vm.previewAway(today - 1, today - 1, setOf(a.id, b.id))).settledAffected)
    }

    @Test
    fun previewAway_invalidRanges() = runTest {
        val a = add("A")
        val vm = vm()
        assertEquals(AwayPreview.Invalid(AwayInvalid.FUTURE), vm.previewAway(today, today + 1, setOf(a.id)))
        assertEquals(AwayPreview.Invalid(AwayInvalid.TOO_LONG), vm.previewAway(today - 40, today, setOf(a.id)))
        assertEquals(0, ready(vm.previewAway(today - 2, today - 1, emptySet())).days)
    }

    @Test
    fun applyAway_writesMarks_logsOneEvent_withBucket() = runTest {
        val a = add("A")
        now = 4_242L
        val vm = vm()
        vm.applyAway(today - 10, today - 1, setOf(a.id))
        awaitEvents(1)

        val marks = db.marks.all.value
        assertEquals(10, marks.size)
        assertTrue(marks.all { it.status == DayStatus.ABSENT && it.updatedAt == 4_242L })
        assertEquals(10, vm.pendingAwayUndo.value.size)
        assertEquals(listOf(AnalyticsEvents.AWAY_DAYS_MARKED), analytics.events.toList())
        assertEquals(mapOf<String, Any>(AnalyticsParams.RANGE_BUCKET to "d8_14"), analytics.params.single().second)
    }

    @Test
    fun applyAway_keepsExistingMark_andUndoRemovesOnlyInserted_logsUndone() = runTest {
        val a = add("A")
        val half = DayMarkEntity(a.id, today - 2, DayStatus.HALF, updatedAt = 1)
        db.marks.upsert(half)
        val vm = vm()
        vm.applyAway(today - 3, today - 1, setOf(a.id))
        awaitEvents(1)
        assertEquals(3, db.marks.all.value.size)
        assertEquals(2, vm.pendingAwayUndo.value.size)

        vm.undoAway()
        awaitEvents(2)

        assertEquals(listOf(half), db.marks.all.value)
        assertTrue(vm.pendingAwayUndo.value.isEmpty())
        assertEquals(listOf(AnalyticsEvents.AWAY_DAYS_MARKED, AnalyticsEvents.AWAY_DAYS_UNDONE), analytics.events.toList())
        assertTrue(analytics.params[1].second.isEmpty())
    }

    @Test
    fun undoAway_whenNothingPending_isNoOp() = runTest {
        add("A")
        vm().undoAway()
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun selectDate_clearsPendingAwayUndo() = runTest {
        val a = add("A")
        val vm = vm()
        vm.applyAway(today - 2, today - 1, setOf(a.id))
        awaitEvents(1)
        vm.selectDate(today - 5)
        assertTrue(vm.pendingAwayUndo.value.isEmpty())
    }
}
