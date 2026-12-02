package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.ComparisonReason
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.pro.NoProPrompts
import com.postpole.gharkhata.pro.ProPromptScreen
import com.postpole.gharkhata.pro.ProPromptTrigger
import com.postpole.gharkhata.pro.ProPrompts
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Milk, 1 L daily at ₹50 from 1 Oct 2026; "today" is 5 Dec 2026. October ₹1,550, November ₹1,500. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderMonthComparisonViewModelTest {
    private val db = TestDb()
    private val analytics = RecordingAnalytics()
    private val today = LocalDate.of(2026, 12, 5).toEpochDay()

    private class CountingPrompts : ProPrompts by NoProPrompts {
        var milestones = 0
        var reserved = 0
        override suspend fun recordBillMilestone() { milestones++ }
        override suspend fun reserve(trigger: ProPromptTrigger, screen: ProPromptScreen, freeLimitCardShowing: Boolean): Boolean {
            reserved++
            return false
        }
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ProviderMonthViewModel.resetComparisonMilestoneForTest()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun milk(): ProviderEntity {
        val id = db.providers.upsert(
            ProviderEntity(
                name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L", defaultQty = 1.0,
                scheduleMask = Schedule.ALL_DAYS, startEpochDay = LocalDate.of(2026, 10, 1).toEpochDay(), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = LocalDate.of(2026, 10, 1).toEpochDay(), amountPaise = 5000))
        return db.providers.getById(id)!!
    }

    private fun TestScope.vm(p: ProviderEntity, ym: Int, prompts: ProPrompts = NoProPrompts): ProviderMonthViewModel {
        val vm = ProviderMonthViewModel(
            SavedStateHandle(mapOf("id" to p.id, "yyyymm" to ym)), db.repository, analytics, { today }, prompts,
        )
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    @Test fun comparison_hiddenWhenNoLastMonth() = runTest {
        val p = milk()
        assertNull(vm(p, 202610).state.value.comparison)
    }

    @Test fun comparison_comparesAttendanceTotalOnly() = runTest {
        val p = milk()
        val c = vm(p, 202611).state.value.comparison!!
        assertEquals(-5_000L, c.deltaTotalPaise) // 30 days vs 31 days at ₹50
        assertEquals(-1.0, c.deltaQuantity, 0.0)
        assertEquals(listOf(ComparisonReason.QTY_DOWN), c.reasons)
        // An unpaid October is carried into November's due but never into the headline delta.
        assertEquals(155_000L, vm(p, 202611).state.value.bill!!.previousBalancePaise)
    }

    @Test fun comparison_shown_recordsMilestoneOncePerProcess() = runTest {
        val p = milk()
        val prompts = CountingPrompts()
        val first = vm(p, 202611, prompts)
        assertNotNull(first.state.value.comparison)
        first.onComparisonShown()
        first.onComparisonShown()
        vm(p, 202612, prompts).onComparisonShown() // reopening Bill in the same process
        assertEquals(1, prompts.milestones)
        assertEquals(0, prompts.reserved)
    }
}
