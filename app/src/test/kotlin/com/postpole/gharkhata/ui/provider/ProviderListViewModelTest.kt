package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.analytics.AnalyticsPrivacy
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Schedule
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderListViewModelTest {

    private val db = TestDb()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun add(name: String, pro: FakeProStatus) {
        val v = ProviderEditViewModel(SavedStateHandle(mapOf("id" to NEW_PROVIDER_ID)), db.repository, pro, RecordingAnalytics())
        v.selectType(ProviderType.MILK)
        v.update { it.copy(name = name, rate = "60", startEpochDay = LocalDate.now().withDayOfMonth(1).toEpochDay()) }
        v.save()
    }

    @Test
    fun activeListedWithMonthTotal_archivedSeparate_andAddGate() = runTest {
        val pro = FakeProStatus(false)
        add("A", pro)
        add("B", pro)
        add("C", pro)
        val vm = ProviderListViewModel(db.repository, pro)
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }

        var s = vm.state.value
        assertEquals(listOf("A", "B", "C"), s.active.map { it.provider.name }.sorted())
        // Daily milk at ₹60 from the 1st through today: at least one day billed.
        assertTrue(s.active.all { it.monthTotalPaise >= 6000L })
        assertEquals(STRIP_DAYS, s.active.first().strip.size)
        assertFalse(s.canAdd)

        db.providers.archive(s.active.first().provider.id, LocalDate.now().toEpochDay())
        s = vm.state.value
        assertEquals(2, s.active.size)
        assertEquals(1, s.archived.size)
        assertTrue(s.canAdd)

        pro.isPro.value = true
        assertTrue(vm.state.value.isPro)
    }

    private suspend fun addFixed(startsOn: LocalDate): Long {
        val id = db.providers.upsert(
            ProviderEntity(
                name = "Maid", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
                scheduleMask = Schedule.ALL_DAYS, startEpochDay = startsOn.toEpochDay(), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = startsOn.toEpochDay(), amountPaise = 300_000L))
        return id
    }

    private fun TestScope.listVm(): ProviderListViewModel {
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true))
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    private fun TestScope.listVm(analytics: RecordingAnalytics): ProviderListViewModel {
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), analytics = analytics)
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        return vm
    }

    @Test
    fun saveOrder_changed_logsProvidersReorderedOnce_noParams() = runTest {
        val pro = FakeProStatus(true)
        add("A", pro); add("B", pro); add("C", pro)
        val analytics = RecordingAnalytics()
        val vm = listVm(analytics)
        val ids = vm.state.value.active.map { it.provider.id }

        vm.saveOrder(ids.reversed())

        assertEquals(listOf(AnalyticsEvents.PROVIDERS_REORDERED), analytics.events.toList())
        assertEquals(emptyMap<String, Any>(), analytics.params.single().second)
        assertEquals(ids.reversed(), vm.state.value.active.map { it.provider.id })
        assertEquals(listOf(0, 1, 2), db.providers.all.value.sortedBy { ids.reversed().indexOf(it.id) }.map { it.sortOrder })
    }

    @Test
    fun saveOrder_unchanged_noWriteNoEvent() = runTest {
        val pro = FakeProStatus(true)
        add("A", pro); add("B", pro)
        val analytics = RecordingAnalytics()
        val vm = listVm(analytics)
        val before = db.providers.all.value

        vm.saveOrder(vm.state.value.active.map { it.provider.id })

        assertTrue(analytics.events.isEmpty())
        assertEquals(before, db.providers.all.value)
    }

    @Test
    fun currentMonthSettlement_marksRowSettled() = runTest {
        val id = addFixed(LocalDate.now().withDayOfMonth(1))
        val vm = listVm()
        val before = vm.state.value.active.single()
        assertFalse(before.isCurrentMonthSettled)
        assertEquals(before.monthTotalPaise, before.netDuePaise)

        val ym = LocalDate.now().let { it.year * 100 + it.monthValue }
        db.settlements.upsert(
            MonthSettlementEntity(id, ym, billedPaise = before.monthTotalPaise, paidPaise = before.monthTotalPaise, paidOnEpochDay = LocalDate.now().toEpochDay()),
        )
        val after = vm.state.value.active.single()
        assertTrue(after.isCurrentMonthSettled)
        assertEquals(0L, after.netDuePaise)
        assertEquals(0L, after.previousBalancePaise)
    }

    @Test
    fun householdTotal_zeroProviders_hidden() = runTest {
        val s = listVm().state.value
        assertEquals(0L, s.householdMonthTotalPaise)
        assertFalse(s.showHouseholdTotal)
    }

    @Test
    fun householdTotal_oneProvider_matchesRowTotal() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        val s = listVm().state.value
        assertEquals(s.active.single().monthTotalPaise, s.householdMonthTotalPaise)
        assertTrue(s.showHouseholdTotal)
    }

    @Test
    fun householdTotal_severalProviders_sumsRows_archivedExcluded() = runTest {
        val pro = FakeProStatus(true)
        add("A", pro); add("B", pro); add("C", pro)
        val vm = listVm()
        var s = vm.state.value
        assertEquals(s.active.sumOf { it.monthTotalPaise }, s.householdMonthTotalPaise)
        val all = s.householdMonthTotalPaise
        val first = s.active.first()

        db.providers.archive(first.provider.id, LocalDate.now().toEpochDay())
        s = vm.state.value
        assertEquals(2, s.active.size)
        assertEquals(all - first.monthTotalPaise, s.householdMonthTotalPaise)
    }

    @Test
    fun householdTotal_lastMonthUnpaid_absentWhenNothingOwed() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        assertTrue(listVm().state.value.lastMonthUnpaid.isEmpty())
    }

    @Test
    fun householdTotal_lastMonthUnpaid_presentWhenOwed() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1).minusMonths(1))
        val s = listVm().state.value
        assertTrue(s.lastMonthUnpaid.isNotEmpty())
        assertEquals(s.lastMonthUnpaid.sumOf { it.duePaise }, s.lastMonthUnpaidTotalPaise)
    }

    @Test
    fun unpaidPreviousMonth_showsPreviousDue() = runTest {
        val prev = LocalDate.now().withDayOfMonth(1).minusMonths(1)
        val id = addFixed(prev)
        db.settlements.upsert(
            MonthSettlementEntity(id, prev.year * 100 + prev.monthValue, billedPaise = 300_000, paidPaise = 100_000, paidOnEpochDay = prev.toEpochDay()),
        )
        val row = listVm().state.value.active.single()
        assertEquals(200_000L, row.previousBalancePaise)
        assertFalse(row.isCurrentMonthSettled)
        assertEquals(row.monthTotalPaise + 200_000L, row.netDuePaise)
    }

    // ---- Mark last month paid ----

    private val prevMonth: LocalDate get() = LocalDate.now().withDayOfMonth(1).minusMonths(1)
    private val prevYm: Int get() = prevMonth.year * 100 + prevMonth.monthValue

    private suspend fun addFixedNamed(name: String, startsOn: LocalDate, amountPaise: Long = 300_000L): Long {
        val id = db.providers.upsert(
            ProviderEntity(
                name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
                scheduleMask = Schedule.ALL_DAYS, startEpochDay = startsOn.toEpochDay(), createdAt = 0,
            ),
        )
        db.rates.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = startsOn.toEpochDay(), amountPaise = amountPaise))
        return id
    }

    @Test
    fun markLastMonthPaid_noneUnpaid_nothingToDo() = runTest {
        val vm = listVm()
        assertTrue(vm.state.value.lastMonthUnpaid.isEmpty())

        val id = addFixedNamed("Maid", prevMonth)
        db.settlements.upsert(MonthSettlementEntity(id, prevYm, 300_000, 300_000, prevMonth.toEpochDay()))

        assertTrue(vm.state.value.lastMonthUnpaid.isEmpty())
        assertEquals(null, vm.markLastMonthPaid())
    }

    @Test
    fun markLastMonthPaid_someUnpaid_settlesOnlyThose() = runTest {
        val unpaid = addFixedNamed("Unpaid", prevMonth)
        val paid = addFixedNamed("Paid", prevMonth)
        val paidRow = MonthSettlementEntity(paid, prevYm, 300_000, 100_000, prevMonth.toEpochDay(), note = "part")
        db.settlements.upsert(paidRow)
        val vm = listVm()
        assertEquals(listOf(unpaid), vm.state.value.lastMonthUnpaid.map { it.providerId })
        assertEquals(300_000L, vm.state.value.lastMonthUnpaidTotalPaise)

        val result = vm.markLastMonthPaid()!!

        assertEquals(listOf(unpaid), result.providerIds)
        assertEquals(300_000L, result.totalPaise)
        val s = db.settlements.get(unpaid, prevYm)!!
        assertEquals(300_000L, s.billedPaise)
        assertEquals(300_000L, s.paidPaise)
        assertEquals(paidRow, db.settlements.get(paid, prevYm))
        assertTrue(vm.state.value.lastMonthUnpaid.isEmpty())
    }

    @Test
    fun markLastMonthPaid_firesReviewAndMilestoneHooksOncePerAction() = runTest {
        addFixedNamed("A", prevMonth)
        addFixedNamed("B", prevMonth)
        val reviews = IntArray(1)
        val milestones = IntArray(1)
        val review = object : com.postpole.gharkhata.review.ReviewPrompter by com.postpole.gharkhata.review.NoReviewPrompter {
            override suspend fun onSettlementSaved() { reviews[0]++ }
        }
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), countingPrompts(milestones), review = review)
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }

        assertEquals(2, vm.markLastMonthPaid()!!.providerIds.size)
        assertEquals(1, reviews[0])
        assertEquals(1, milestones[0])

        assertEquals(null, vm.markLastMonthPaid())
        assertEquals(1, reviews[0])
        assertEquals(1, milestones[0])
    }

    @Test
    fun markLastMonthPaid_logsOneEventWithProviderCount_nothingToPayLogsNothing() = runTest {
        val analytics = RecordingAnalytics()
        addFixedNamed("A", prevMonth)
        addFixedNamed("B", prevMonth)
        val vm = listVm(analytics)

        assertEquals(2, vm.markLastMonthPaid()!!.providerIds.size)

        val events = analytics.params.filter { it.first == AnalyticsEvents.LAST_MONTH_MARKED_PAID }
        assertEquals(1, events.size)
        assertEquals(mapOf<String, Any>(AnalyticsParams.ITEM_COUNT to 2), events.single().second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)

        // Nothing left to pay: no second event.
        assertEquals(null, vm.markLastMonthPaid())
        assertEquals(1, analytics.events.count { it == AnalyticsEvents.LAST_MONTH_MARKED_PAID })
    }

    @Test
    fun markLastMonthPaid_noneUnpaid_logsNoEvent() = runTest {
        val analytics = RecordingAnalytics()
        val vm = listVm(analytics)
        assertEquals(null, vm.markLastMonthPaid())
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun markLastMonthPaid_zeroBill_isSkipped() = runTest {
        addFixedNamed("Zero", prevMonth, amountPaise = 0L)
        val vm = listVm()
        assertTrue(vm.state.value.lastMonthUnpaid.isEmpty())
        assertEquals(null, vm.markLastMonthPaid())
    }

    @Test
    fun undoMarkLastMonthPaid_restoresOnlyWhatThisActionSettled() = runTest {
        val a = addFixedNamed("A", prevMonth)
        val b = addFixedNamed("B", prevMonth)
        val paid = addFixedNamed("Paid", prevMonth)
        val paidRow = MonthSettlementEntity(paid, prevYm, 300_000, 300_000, prevMonth.toEpochDay())
        db.settlements.upsert(paidRow)
        val vm = listVm()

        val result = vm.markLastMonthPaid()!!
        assertEquals(setOf(a, b), result.providerIds.toSet())
        assertEquals(600_000L, result.totalPaise)

        vm.undoMarkLastMonthPaid(result)

        assertEquals(null, db.settlements.get(a, prevYm))
        assertEquals(null, db.settlements.get(b, prevYm))
        assertEquals(paidRow, db.settlements.get(paid, prevYm))
        assertEquals(setOf(a, b), vm.state.value.lastMonthUnpaid.map { it.providerId }.toSet())
    }

    private val stubFormatter = com.postpole.gharkhata.ui.month.HouseholdBillTextFormatter(
        com.postpole.gharkhata.ui.month.StringSource { id, args -> "s$id:" + args.joinToString("|") },
        java.util.Locale.ENGLISH,
    )

    @Test
    fun defaultMonth_onDays1to5_isPreviousMonth() {
        assertEquals(202612, ProviderListViewModel.defaultShareYearMonth(LocalDate.of(2027, 1, 1)))
        assertEquals(202611, ProviderListViewModel.defaultShareYearMonth(LocalDate.of(2026, 12, 5)))
        assertEquals(202611, ProviderListViewModel.defaultShareYearMonth(LocalDate.of(2026, 12, 2)))
    }

    @Test
    fun defaultMonth_onDay6_isCurrentMonth() {
        assertEquals(202612, ProviderListViewModel.defaultShareYearMonth(LocalDate.of(2026, 12, 6)))
        assertEquals(202612, ProviderListViewModel.defaultShareYearMonth(LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun share_logsBillSharedTextAll_once_andRecordsMilestone() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        val analytics = RecordingAnalytics()
        var milestones = 0
        val prompts = object : com.postpole.gharkhata.pro.ProPrompts by com.postpole.gharkhata.pro.NoProPrompts {
            override suspend fun recordBillMilestone() { milestones++ }
        }
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), prompts, analytics)
        val ym = LocalDate.now().let { it.year * 100 + it.monthValue }

        assertTrue(vm.buildShareText(ym, stubFormatter) != null)
        assertTrue(analytics.events.isEmpty())
        vm.onBillsShared()

        assertEquals(listOf(AnalyticsEvents.BILL_SHARED), analytics.events.toList())
        assertEquals(mapOf<String, Any>("format" to "text_all"), analytics.params.single().second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
        assertEquals(1, milestones)
    }

    private val cardBuilder = com.postpole.gharkhata.ui.month.HouseholdBillCardBuilder(
        com.postpole.gharkhata.ui.month.StringSource { _, _ -> "x" },
    )

    private fun countingPrompts(counter: IntArray) = object : com.postpole.gharkhata.pro.ProPrompts by com.postpole.gharkhata.pro.NoProPrompts {
        override suspend fun recordBillMilestone() { counter[0]++ }
    }

    @Test
    fun image_notPro_opensHardGate_noShareEvent() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        val analytics = RecordingAnalytics()
        val milestones = IntArray(1)
        val vm = ProviderListViewModel(db.repository, FakeProStatus(false), countingPrompts(milestones), analytics)
        // The screen opens ProSheet(BILL_IMAGE) (a hard gate) when this is false, and builds nothing.
        assertFalse(vm.canShareFile())
        assertTrue(com.postpole.gharkhata.ui.pro.ProReason.BILL_IMAGE.isHardGate)
        assertTrue(analytics.events.isEmpty())
        assertEquals(0, milestones[0])
    }

    @Test
    fun pdf_pro_logsBillSharedPdfAll_andRecordsMilestone() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        val analytics = RecordingAnalytics()
        val milestones = IntArray(1)
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), countingPrompts(milestones), analytics)
        val ym = LocalDate.now().let { it.year * 100 + it.monthValue }
        assertTrue(vm.canShareFile())
        assertTrue(vm.buildShareCard(ym, cardBuilder) != null)
        assertTrue(analytics.events.isEmpty())
        vm.onBillsFileShared("pdf_all")
        assertEquals(listOf(AnalyticsEvents.BILL_SHARED), analytics.events.toList())
        assertEquals(mapOf<String, Any>("format" to "pdf_all"), analytics.params.single().second)
        assertEquals(1, milestones[0])
    }

    @Test
    fun image_empty_noEvent() = runTest {
        addFixed(LocalDate.now().withDayOfMonth(1))
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), analytics = analytics)
        assertEquals(null, vm.buildShareCard(ProviderListViewModel.previousYearMonth(LocalDate.now()), cardBuilder))
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun text_share_still_formatTextAll() = runTest {
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, FakeProStatus(false), analytics = analytics)
        vm.onBillsShared()
        assertEquals(mapOf<String, Any>("format" to "text_all"), analytics.params.single().second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
    }

    @Test
    fun share_empty_noEvent() = runTest {
        // Provider starts this month, so the previous month bills nothing.
        addFixed(LocalDate.now().withDayOfMonth(1))
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true), analytics = analytics)
        val prev = ProviderListViewModel.previousYearMonth(LocalDate.now())

        assertEquals(null, vm.buildShareText(prev, stubFormatter))
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun share_omitsArchivedProviders() = runTest {
        val id = addFixed(LocalDate.now().withDayOfMonth(1))
        db.providers.archive(id, LocalDate.now().toEpochDay())
        val vm = ProviderListViewModel(db.repository, FakeProStatus(true))
        val ym = LocalDate.now().let { it.year * 100 + it.monthValue }
        assertEquals(null, vm.buildShareText(ym, stubFormatter))
    }

    @Test
    fun overpaidPreviousMonth_showsCredit() = runTest {
        val prev = LocalDate.now().withDayOfMonth(1).minusMonths(1)
        val id = addFixed(prev)
        db.settlements.upsert(
            MonthSettlementEntity(id, prev.year * 100 + prev.monthValue, billedPaise = 300_000, paidPaise = 400_000, paidOnEpochDay = prev.toEpochDay()),
        )
        val row = listVm().state.value.active.single()
        assertEquals(-100_000L, row.previousBalancePaise)
        assertFalse(row.isCurrentMonthSettled)
    }

    @Test
    fun restore_underLimit_movesFromArchivedToActive() = runTest {
        val pro = FakeProStatus(false)
        add("A", pro)
        add("B", pro)
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, pro, analytics = analytics)
        backgroundScope.launch(UnconfinedTestDispatcher()) { vm.state.collect { } }
        val a = db.providers.all.value.first { it.name == "A" }.id
        db.providers.archive(a, LocalDate.now().toEpochDay())
        assertEquals(1, vm.state.value.archived.size)

        assertEquals(RestoreResult.RESTORED, vm.restore(a))

        assertEquals(0, vm.state.value.archived.size)
        assertEquals(listOf("B", "A"), vm.state.value.active.map { it.provider.name })
        assertEquals(listOf(AnalyticsEvents.PROVIDER_RESTORED), analytics.events)
    }

    @Test
    fun restore_atLimit_free_returnsLimitReached() = runTest {
        val pro = FakeProStatus(false)
        listOf("A", "B", "C").forEach { add(it, pro) }
        val a = db.providers.all.value.first { it.name == "A" }.id
        db.providers.archive(a, LocalDate.now().toEpochDay())
        add("D", pro)
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, pro, analytics = analytics)

        assertEquals(RestoreResult.LIMIT_REACHED, vm.restore(a))

        assertTrue(db.providers.getById(a)!!.archived)
        assertEquals(listOf(AnalyticsEvents.PROVIDER_LIMIT_REACHED), analytics.events)
    }

    @Test
    fun search_hiddenAtFiveOrFewer_shownAtSix() = runTest {
        val pro = FakeProStatus(true)
        listOf("A", "B", "C", "D", "E").forEach { add(it, pro) }
        val vm = listVm()
        assertFalse(vm.state.value.showSearch)
        // A query is ignored while the field is hidden.
        vm.onQueryChange("zzz")
        assertEquals(5, vm.state.value.visibleActive.size)
        assertFalse(vm.state.value.noMatch)

        add("F", pro)
        assertTrue(vm.state.value.showSearch)
    }

    @Test
    fun search_isCaseInsensitive_andDevanagari_andClearRestores() = runTest {
        val pro = FakeProStatus(true)
        listOf("Ramesh Milk", "Sita", "Paper Boy", "Maid", "Cook", "दूधवाला").forEach { add(it, pro) }
        val vm = listVm()

        vm.onQueryChange("rAmEsH")
        assertEquals(listOf("Ramesh Milk"), vm.state.value.visibleActive.map { it.provider.name })

        vm.onQueryChange("दूध")
        assertEquals(listOf("दूधवाला"), vm.state.value.visibleActive.map { it.provider.name })

        vm.clearQuery()
        assertEquals(6, vm.state.value.visibleActive.size)
        assertEquals("", vm.state.value.query)
    }

    @Test
    fun search_noMatch_setsEmptyState_andClearLeavesIt() = runTest {
        val pro = FakeProStatus(true)
        listOf("A", "B", "C", "D", "E", "F").forEach { add(it, pro) }
        val vm = listVm()

        vm.onQueryChange("nobody")
        assertTrue(vm.state.value.visibleActive.isEmpty())
        assertTrue(vm.state.value.noMatch)

        vm.clearQuery()
        assertFalse(vm.state.value.noMatch)
        assertEquals(6, vm.state.value.visibleActive.size)
    }

    @Test
    fun restore_missingId_returnsNotArchived() = runTest {
        val analytics = RecordingAnalytics()
        val vm = ProviderListViewModel(db.repository, FakeProStatus(false), analytics = analytics)

        assertEquals(RestoreResult.NOT_ARCHIVED, vm.restore(999))

        assertTrue(analytics.events.isEmpty())
    }
}
