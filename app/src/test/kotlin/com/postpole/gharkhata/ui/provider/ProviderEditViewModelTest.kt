package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsPrivacy
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderEditViewModelTest {

    private val db = TestDb()
    private val analytics = RecordingAnalytics()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(id: Long = NEW_PROVIDER_ID, pro: FakeProStatus = FakeProStatus()) =
        ProviderEditViewModel(SavedStateHandle(mapOf("id" to id)), db.repository, pro, analytics)

    private fun vmToday(id: Long, today: Long) =
        ProviderEditViewModel(SavedStateHandle(mapOf("id" to id)), db.repository, FakeProStatus(true), analytics) { today }

    /** Provider "A" with rates 5000 from START, 6000 from START+30, 7000 from START+60. */
    private suspend fun providerWithThreeRates(): Long {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A", "50")
        v.save()
        val id = idOf("A")
        db.repository.addRate(RateChangeEntity(providerId = id, effectiveFromEpochDay = START + 30, amountPaise = 6000))
        db.repository.addRate(RateChangeEntity(providerId = id, effectiveFromEpochDay = START + 60, amountPaise = 7000))
        return id
    }

    private fun rateIdAt(day: Long) = db.rates.all.value.first { it.effectiveFromEpochDay == day }.id

    private fun ProviderEditViewModel.fill(name: String, rate: String = "60", type: ProviderType = ProviderType.MILK) {
        selectType(type)
        update { it.copy(name = name, rate = rate, startEpochDay = START) }
    }

    private suspend fun addActive(pro: FakeProStatus, name: String): SaveResult {
        val v = vm(pro = pro)
        v.fill(name)
        return v.save()
    }

    @Test
    fun newProvider_getsNextSortOrder() = runTest {
        val pro = FakeProStatus(true)
        listOf("A", "B", "C").forEach { addActive(pro, it) }
        db.providers.reorder(db.providers.all.value.sortedBy { it.name }.map { it.id })
        assertEquals(listOf(0, 1, 2), db.providers.all.value.sortedBy { it.name }.map { it.sortOrder })

        addActive(pro, "D")

        assertEquals(3, db.providers.all.value.first { it.name == "D" }.sortOrder)
    }

    @Test
    fun editProvider_keepsSortOrder() = runTest {
        val pro = FakeProStatus(true)
        addActive(pro, "A")
        addActive(pro, "B")
        val b = db.providers.all.value.first { it.name == "B" }
        assertEquals(1, b.sortOrder)

        val v = vm(id = b.id)
        v.update { it.copy(name = "B2") }
        v.save()

        assertEquals(1, db.providers.getById(b.id)!!.sortOrder)
    }

    // ---- presets ----

    @Test
    fun preset_milk() = assertPreset(ProviderType.MILK, BillingMode.PER_UNIT, "L", "1", Schedule.ALL_DAYS, "0")

    @Test
    fun preset_maid() = assertPreset(
        ProviderType.MAID, BillingMode.MONTHLY_FIXED, "day", "1",
        Schedule.MON or Schedule.TUE or Schedule.WED or Schedule.THU or Schedule.FRI or Schedule.SAT, "2",
    )

    @Test
    fun preset_newspaper() = assertPreset(ProviderType.NEWSPAPER, BillingMode.PER_UNIT, "copy", "1", Schedule.ALL_DAYS, "0")

    @Test
    fun preset_waterCan_isOnDemand() = assertPreset(ProviderType.WATER_CAN, BillingMode.PER_UNIT, "can", "1", 0, "0")

    @Test
    fun preset_cook() = assertPreset(ProviderType.COOK, BillingMode.PER_VISIT, "visit", "1", Schedule.ALL_DAYS, "0")

    @Test
    fun preset_driver() = assertPreset(ProviderType.DRIVER, BillingMode.PER_VISIT, "day", "1", Schedule.ALL_DAYS, "0")

    @Test
    fun preset_other_isOnDemand() = assertPreset(ProviderType.OTHER, BillingMode.PER_VISIT, "visit", "1", 0, "0")

    private fun assertPreset(type: ProviderType, mode: BillingMode, unit: String, qty: String, mask: Int, leaves: String) {
        val v = vm()
        v.selectType(type)
        val f = v.form.value
        assertEquals(type, f.type)
        assertEquals(mode, f.billingMode)
        assertEquals(unit, f.unitLabel)
        assertEquals(qty, f.defaultQty)
        assertEquals(mask, f.scheduleMask)
        assertEquals(leaves, f.paidLeaves)
    }

    @Test
    fun preset_staysEditable() {
        val v = vm()
        v.selectType(ProviderType.MILK)
        v.update { it.copy(unitLabel = "ml", scheduleMask = Schedule.MON) }
        assertEquals("ml", v.form.value.unitLabel)
        assertEquals(Schedule.MON, v.form.value.scheduleMask)
    }

    // ---- validation ----

    @Test
    fun validation_blocksEmptyName() = runTest {
        val v = vm()
        v.fill("  ")
        val r = v.save()
        assertEquals(SaveResult.Invalid(setOf(FormError.NAME_REQUIRED)), r)
        assertTrue(db.providers.all.value.isEmpty())
    }

    @Test
    fun validation_blocksZeroNegativeAndBlankRate() = runTest {
        for (bad in listOf("", "0", "0.00", "-5", "abc")) {
            val v = vm()
            v.fill("Raju", rate = bad)
            assertEquals("rate '$bad'", SaveResult.Invalid(setOf(FormError.RATE_INVALID)), v.save())
        }
        assertTrue(db.providers.all.value.isEmpty())
    }

    @Test
    fun validation_monthlyAmountMustBePositive() = runTest {
        val v = vm()
        v.fill("Sunita", rate = "0", type = ProviderType.MAID)
        assertEquals(SaveResult.Invalid(setOf(FormError.RATE_INVALID)), v.save())
    }

    // ---- create + rates ----

    @Test
    fun create_savesProviderAndFirstRateAtStartDate() = runTest {
        val v = vm()
        v.fill("Raju", rate = "60.50")
        assertEquals(SaveResult.Saved, v.save())
        val p = db.providers.all.value.single()
        assertEquals("Raju", p.name)
        assertEquals(ProviderType.MILK, p.type)
        val rate = db.rates.all.value.single()
        assertEquals(p.id, rate.providerId)
        assertEquals(START, rate.effectiveFromEpochDay)
        assertEquals(6050L, rate.amountPaise)
        assertTrue(AnalyticsEvents.PROVIDER_ADDED in analytics.events)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
    }

    @Test
    fun editRate_requiresEffectiveFrom_thenInsertsRateChange() = runTest {
        vm().apply { fill("Raju", "60") }.save()
        val id = db.providers.all.value.single().id

        val edit = vm(id)
        assertTrue(edit.loaded.first { it })
        assertEquals("60", edit.form.value.rate)
        edit.update { it.copy(rate = "65") }
        assertEquals(SaveResult.NeedsEffectiveFrom, edit.save())
        assertEquals(1, db.rates.all.value.size) // nothing written yet

        val effective = START + 40
        assertEquals(SaveResult.Saved, edit.save(effectiveFrom = effective))
        assertEquals(2, db.rates.all.value.size)
        // Earlier days keep the old rate, later days get the new one.
        assertEquals(6000L, db.rates.rateOn(id, effective - 1))
        assertEquals(6500L, db.rates.rateOn(id, effective))
    }

    @Test
    fun editWithoutRateChange_doesNotAskForEffectiveFromOrAddRate() = runTest {
        vm().apply { fill("Raju", "60") }.save()
        val id = db.providers.all.value.single().id
        val edit = vm(id)
        edit.update { it.copy(name = "Raju ji") }
        assertEquals(SaveResult.Saved, edit.save())
        assertEquals("Raju ji", db.providers.all.value.single().name)
        assertEquals(1, db.rates.all.value.size)
    }

    // ---- free limit ----

    @Test
    fun freeUser_canAddThreeActive_fourthIsBlocked() = runTest {
        val pro = FakeProStatus(false)
        assertEquals(SaveResult.Saved, addActive(pro, "A"))
        assertEquals(SaveResult.Saved, addActive(pro, "B"))
        assertEquals(SaveResult.Saved, addActive(pro, "C"))
        assertEquals(SaveResult.LimitReached, addActive(pro, "D"))
        assertEquals(3, db.providers.all.value.size)
        assertTrue(AnalyticsEvents.PROVIDER_LIMIT_REACHED in analytics.events)
    }

    @Test
    fun proUser_hasNoCap() = runTest {
        val pro = FakeProStatus(true)
        repeat(6) { assertEquals(SaveResult.Saved, addActive(pro, "P$it")) }
        assertEquals(6, db.providers.all.value.size)
    }

    @Test
    fun upgradingToPro_unblocksFourth() = runTest {
        val pro = FakeProStatus(false)
        repeat(3) { addActive(pro, "P$it") }
        assertEquals(SaveResult.LimitReached, addActive(pro, "D"))
        pro.isPro.value = true
        assertEquals(SaveResult.Saved, addActive(pro, "D"))
    }

    @Test
    fun archiving_freesASlot() = runTest {
        val pro = FakeProStatus(false)
        repeat(3) { addActive(pro, "P$it") }
        assertEquals(SaveResult.LimitReached, addActive(pro, "D"))

        val id = db.providers.all.value.first().id
        val edit = vm(id, pro)
        assertTrue(edit.loaded.first { it })
        edit.archive()

        assertTrue(edit.archived.value)
        assertEquals(4 - 1, db.providers.all.value.size) // archived row is kept
        assertTrue(db.providers.all.value.first { it.id == id }.archived)
        assertEquals(SaveResult.Saved, addActive(pro, "D"))
        assertEquals(4, db.providers.all.value.size)
    }

    @Test
    fun deleting_freesASlot_andRemovesRates() = runTest {
        val pro = FakeProStatus(false)
        repeat(3) { addActive(pro, "P$it") }
        val id = db.providers.all.value.first().id
        val edit = vm(id, pro)
        assertTrue(edit.loaded.first { it })
        edit.delete()
        assertEquals(2, db.providers.all.value.size)
        assertFalse(db.rates.all.value.any { it.providerId == id })
        assertEquals(SaveResult.Saved, addActive(pro, "D"))
    }

    @Test
    fun limitHelper() {
        assertTrue(canAddActiveProvider(2, false))
        assertFalse(canAddActiveProvider(3, false))
        assertTrue(canAddActiveProvider(50, true))
        assertNotNull(FREE_ACTIVE_PROVIDER_LIMIT)
        assertEquals(3, FREE_ACTIVE_PROVIDER_LIMIT)
    }

    // ---- weekend usual quantity ----

    @Test
    fun save_perUnit_storesWeekendQty() = runTest {
        val v = vm()
        v.fill("Milk")
        v.update { it.copy(weekendQty = "1.5") }
        assertEquals(SaveResult.Saved, v.save())
        assertEquals(1.5, db.providers.all.value.single().weekendQty)
    }

    @Test
    fun save_equalToDefault_storesNull() = runTest {
        val v = vm()
        v.fill("Milk")
        v.update { it.copy(weekendQty = "1") }
        assertEquals(SaveResult.Saved, v.save())
        assertEquals(null, db.providers.all.value.single().weekendQty)
    }

    @Test
    fun save_blankWeekend_storesNull_andClearingStoresNull() = runTest {
        val v = vm()
        v.fill("Milk")
        v.update { it.copy(weekendQty = "2") }
        v.save()
        val id = db.providers.all.value.single().id
        val edit = vm(id)
        assertTrue(edit.loaded.first { it })
        assertEquals("2", edit.form.value.weekendQty)
        edit.update { it.copy(weekendQty = "") }
        edit.save()
        assertEquals(null, db.providers.getById(id)!!.weekendQty)
    }

    @Test
    fun save_zeroWeekend_isInvalid() = runTest {
        val v = vm()
        v.fill("Milk")
        v.update { it.copy(weekendQty = "0") }
        val result = v.save()
        assertTrue(result is SaveResult.Invalid && FormError.WEEKEND_QTY_INVALID in result.errors)
        assertTrue(db.providers.all.value.isEmpty())
    }

    @Test
    fun save_monthlyFixed_clearsWeekendQty() = runTest {
        val v = vm()
        v.fill("Milk")
        v.update { it.copy(weekendQty = "1.5") }
        v.save()
        val id = db.providers.all.value.single().id
        val edit = vm(id)
        assertTrue(edit.loaded.first { it })
        edit.update { it.copy(billingMode = BillingMode.MONTHLY_FIXED) }
        assertEquals(SaveResult.Saved, edit.save())
        assertEquals(null, db.providers.getById(id)!!.weekendQty)
    }

    // ---- restore ----

    private fun idOf(name: String) = db.providers.all.value.first { it.name == name }.id

    private suspend fun archive(name: String) = vm(idOf(name)).archive()

    @Test
    fun unarchive_underLimit_restores_logsProviderRestoredWithType() = runTest {
        val pro = FakeProStatus(false)
        addActive(pro, "A")
        archive("A")
        analytics.events.clear()
        analytics.params.clear()

        assertEquals(RestoreResult.RESTORED, vm(idOf("A"), pro).unarchive())

        assertFalse(db.providers.getById(idOf("A"))!!.archived)
        assertEquals(listOf(AnalyticsEvents.PROVIDER_RESTORED), analytics.events)
        assertEquals(mapOf<String, Any>(AnalyticsParams.PROVIDER_TYPE to "MILK"), analytics.params.single().second)
    }

    @Test
    fun unarchive_atLimit_free_returnsLimitReached_staysArchived_logsLimitEvent() = runTest {
        val pro = FakeProStatus(false)
        listOf("A", "B", "C").forEach { addActive(pro, it) }
        archive("A")
        addActive(pro, "D")
        analytics.events.clear()

        assertEquals(RestoreResult.LIMIT_REACHED, vm(idOf("A"), pro).unarchive())

        assertTrue(db.providers.getById(idOf("A"))!!.archived)
        assertEquals(listOf(AnalyticsEvents.PROVIDER_LIMIT_REACHED), analytics.events)
    }

    @Test
    fun unarchive_freeBoundary_fourAndThreeBlocked_twoRestores() = runTest {
        val proUser = FakeProStatus(true)
        listOf("A", "B", "C", "D", "E").forEach { addActive(proUser, it) }
        archive("A")
        val free = FakeProStatus(false)
        // Four active: blocked.
        assertEquals(RestoreResult.LIMIT_REACHED, vm(idOf("A"), free).unarchive())
        archive("B")
        // Three active: blocked.
        assertEquals(RestoreResult.LIMIT_REACHED, vm(idOf("A"), free).unarchive())
        archive("C")
        // Two active: allowed.
        assertEquals(RestoreResult.RESTORED, vm(idOf("A"), free).unarchive())
    }

    @Test
    fun unarchive_pro_atAnyCount_restores() = runTest {
        val pro = FakeProStatus(true)
        listOf("A", "B", "C", "D").forEach { addActive(pro, it) }
        archive("A")
        addActive(pro, "E")

        assertEquals(RestoreResult.RESTORED, vm(idOf("A"), pro).unarchive())

        assertEquals(5, db.providers.all.value.count { !it.archived })
    }

    @Test
    fun unarchive_twice_isNoOp_logsOnce() = runTest {
        val pro = FakeProStatus(false)
        addActive(pro, "A")
        archive("A")
        val v = vm(idOf("A"), pro)
        analytics.events.clear()

        assertEquals(RestoreResult.RESTORED, v.unarchive())
        assertEquals(RestoreResult.NOT_ARCHIVED, v.unarchive())

        assertEquals(1, analytics.events.count { it == AnalyticsEvents.PROVIDER_RESTORED })
        assertFalse(v.archived.value)
    }

    @Test
    fun unarchive_afterArchivingAnother_atLimit_succeeds() = runTest {
        val pro = FakeProStatus(false)
        listOf("A", "B", "C").forEach { addActive(pro, it) }
        archive("A")
        addActive(pro, "D")
        assertEquals(RestoreResult.LIMIT_REACHED, vm(idOf("A"), pro).unarchive())

        archive("B")

        assertEquals(RestoreResult.RESTORED, vm(idOf("A"), pro).unarchive())
    }

    @Test
    fun unarchive_putsProviderLast() = runTest {
        val pro = FakeProStatus(true)
        listOf("A", "B", "C").forEach { addActive(pro, it) }
        archive("A")

        vm(idOf("A"), pro).unarchive()

        assertEquals(3, db.providers.getById(idOf("A"))!!.sortOrder)
        assertEquals(1, db.providers.getById(idOf("B"))!!.sortOrder)
        assertEquals(2, db.providers.getById(idOf("C"))!!.sortOrder)
    }

    @Test
    fun unarchive_activeProvider_isNotArchived_logsNothing() = runTest {
        val pro = FakeProStatus(false)
        addActive(pro, "A")

        assertEquals(RestoreResult.NOT_ARCHIVED, vm(idOf("A"), pro).unarchive())

        assertTrue(analytics.events.none { it == AnalyticsEvents.PROVIDER_RESTORED })
    }

    // ---- rate history ----

    @Test
    fun currentRatePaise_isRateInForceToday_notScheduledOne() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 40)
        assertEquals(6000L, v.currentRatePaise)
        assertEquals("60", v.form.value.rate)
    }

    @Test
    fun saveUnchanged_withScheduledRate_doesNotAskEffectiveFrom() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 40)
        assertEquals(SaveResult.Saved, v.save())
        assertEquals(3, db.rates.all.value.size)
    }

    @Test
    fun removeRate_middle_removes_logsOneEvent() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 40)
        assertTrue(v.removeRate(rateIdAt(START + 60)))
        assertEquals(listOf(START + 30, START), db.rates.all.value.map { it.effectiveFromEpochDay }.sortedDescending())
        assertEquals(1, analytics.events.count { it == AnalyticsEvents.RATE_CHANGE_REMOVED })
        assertEquals(2, v.rateHistory.value.size)
    }

    @Test
    fun removeRate_earliest_refused_noEvent_ratesUnchanged() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 40)
        assertFalse(v.removeRate(rateIdAt(START)))
        assertEquals(3, db.rates.all.value.size)
        assertTrue(analytics.events.none { it == AnalyticsEvents.RATE_CHANGE_REMOVED })
    }

    @Test
    fun removeRate_missingId_false_noEvent() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 40)
        val gone = rateIdAt(START + 60)
        assertTrue(v.removeRate(gone))
        assertFalse(v.removeRate(gone)) // double tap
        assertFalse(v.removeRate(9_999L))
        assertEquals(1, analytics.events.count { it == AnalyticsEvents.RATE_CHANGE_REMOVED })
    }

    @Test
    fun removeRate_whenItWasCurrent_formRateFollows() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        assertEquals("70", v.form.value.rate)
        assertTrue(v.removeRate(rateIdAt(START + 60)))
        assertEquals("60", v.form.value.rate)
        assertEquals(6000L, v.currentRatePaise)
        // No rate change is detected on an unedited save.
        assertEquals(SaveResult.Saved, v.save())
    }

    @Test
    fun removeRate_whenRateFieldEdited_formRateKept() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        v.update { it.copy(rate = "75") }
        assertTrue(v.removeRate(rateIdAt(START + 60)))
        assertEquals("75", v.form.value.rate)
    }

    // ---- dirty state ----

    @Test
    fun newProvider_notDirty_withOnlyPreset() = runTest {
        assertFalse(vm().isDirty.value)
    }

    @Test
    fun newProvider_dirty_afterNameEdit() = runTest {
        val v = vm()
        v.update { it.copy(name = "Raju") }
        assertTrue(v.isDirty.value)
        v.update { it.copy(name = "") }
        assertFalse(v.isDirty.value)
    }

    @Test
    fun newProvider_dirty_afterTypeChange() = runTest {
        val v = vm()
        v.selectType(ProviderType.MAID)
        assertTrue(v.isDirty.value)
    }

    @Test
    fun existingProvider_notDirty_afterLoad() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        assertTrue(v.loaded.value)
        assertEquals("A", v.form.value.name)
        assertFalse(v.isDirty.value)
    }

    @Test
    fun existingProvider_dirty_afterPhoneOrRateEdit() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        v.update { it.copy(phone = "9876543210") }
        assertTrue(v.isDirty.value)
        v.update { it.copy(phone = "") }
        assertFalse(v.isDirty.value)
        v.update { it.copy(rate = "75") }
        assertTrue(v.isDirty.value)
    }

    @Test
    fun removeRate_success_notLeftDirty() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        assertTrue(v.removeRate(rateIdAt(START + 60)))
        assertEquals("60", v.form.value.rate)
        assertFalse(v.isDirty.value)
    }

    @Test
    fun removeRate_success_keepsOtherEditsDirty() = runTest {
        val id = providerWithThreeRates()
        val v = vmToday(id, START + 70)
        v.update { it.copy(phone = "9876543210") }
        assertTrue(v.removeRate(rateIdAt(START + 60)))
        assertTrue(v.isDirty.value)
    }

    @Test
    fun invalidSave_leavesFormDirty() = runTest {
        val v = vm()
        v.update { it.copy(name = "Raju") }
        assertTrue(v.save() is SaveResult.Invalid)
        assertTrue(v.isDirty.value)
    }

    @Test
    fun rateHistory_emptyForNewProvider() = runTest {
        assertTrue(vm().rateHistory.value.isEmpty())
    }

    // ---- Opening due ----

    private fun ym(day: Long) = java.time.YearMonth.from(java.time.LocalDate.ofEpochDay(day)).let { it.year * 100 + it.monthValue }
    private fun openingRows() =
        db.adjustments.all.value.filter { it.kind == com.postpole.gharkhata.data.AdjustmentKind.OPENING_DUE }

    @Test
    fun save_writesOpeningDueOnStartMonth() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "150.50") }
        assertEquals(SaveResult.Saved, v.save())
        val row = openingRows().single()
        assertEquals(15_050L, row.amountPaise)
        assertEquals(ym(START), row.yearMonth)
        assertEquals(null, row.note)
        assertTrue(analytics.events.none { it.contains("opening") })
    }

    @Test
    fun save_blankOpeningDue_writesNothing_andInvalidIsRejected() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "0") }
        assertEquals(SaveResult.Saved, v.save())
        assertTrue(openingRows().isEmpty())
        val bad = vm(pro = FakeProStatus(true))
        bad.fill("B")
        bad.update { it.copy(openingDue = "-5") }
        assertEquals(SaveResult.Invalid(setOf(FormError.OPENING_DUE_INVALID)), bad.save())
    }

    @Test
    fun save_blank_deletesUnlockedOpeningDue() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "500") }
        v.save()
        val id = idOf("A")
        val edit = vmToday(id, START)
        assertEquals("500", edit.form.value.openingDue)
        assertFalse(edit.openingDueLocked.value)
        edit.update { it.copy(openingDue = "") }
        assertEquals(SaveResult.Saved, edit.save())
        assertTrue(openingRows().isEmpty())
    }

    @Test
    fun save_movesUnlockedOpeningDue_withStartDate() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "500") }
        v.save()
        val edit = vmToday(idOf("A"), START)
        val newStart = START + 40
        edit.update { it.copy(startEpochDay = newStart) }
        edit.save()
        assertEquals(ym(newStart), openingRows().single().yearMonth)
    }

    @Test
    fun save_doesNotChangeLockedOpeningDue() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "500") }
        v.save()
        val id = idOf("A")
        db.settlements.upsert(com.postpole.gharkhata.data.MonthSettlementEntity(id, ym(START), 50_000, 50_000, START))
        val edit = vmToday(id, START)
        assertTrue(edit.openingDueLocked.value)
        assertEquals("500", edit.form.value.openingDue)
        edit.update { it.copy(openingDue = "900", startEpochDay = START + 40) }
        assertEquals(SaveResult.Saved, edit.save())
        val row = openingRows().single()
        assertEquals(50_000L, row.amountPaise)
        assertEquals(ym(START), row.yearMonth)
    }

    @Test
    fun isDirty_tracksOpeningDue() = runTest {
        val v = vm(pro = FakeProStatus(true))
        v.fill("A")
        v.update { it.copy(openingDue = "500") }
        v.save()
        val edit = vmToday(idOf("A"), START)
        assertFalse(edit.isDirty.value)
        edit.update { it.copy(openingDue = "600") }
        assertTrue(edit.isDirty.value)
    }

    // ---- duplicate ----

    private fun dupVm(from: Long, pro: FakeProStatus = FakeProStatus(true)) =
        ProviderEditViewModel(
            SavedStateHandle(mapOf("id" to NEW_PROVIDER_ID, "from" to from)), db.repository, pro, analytics,
        ) { START + 5 }

    /** "Raju" with every copied field set, plus phone, notes and an opening balance that must not be copied. */
    private suspend fun sourceProvider(): Long {
        val v = vm(pro = FakeProStatus(true))
        v.fill("Raju", "50")
        v.update {
            it.copy(
                defaultQty = "2", weekendQty = "3", scheduleMask = Schedule.ALL_DAYS, paidLeaves = "2",
                phone = "9876543210", note = "gate code 12", openingDue = "400",
            )
        }
        assertEquals(SaveResult.Saved, v.save())
        val id = idOf("Raju")
        db.repository.addRate(RateChangeEntity(providerId = id, effectiveFromEpochDay = START + 2, amountPaise = 6000))
        return id
    }

    @Test
    fun duplicate_prefillsFromSource_blankPhoneNotesBalance_suffixedName() = runTest {
        val src = sourceProvider()
        val v = dupVm(src)
        assertTrue(v.isNew)
        assertTrue(v.isDuplicate)
        v.prefillFromSource("%1\$s 2")

        val f = v.form.value
        assertEquals("Raju 2", f.name)
        assertEquals(ProviderType.MILK, f.type)
        assertEquals(BillingMode.PER_UNIT, f.billingMode)
        assertEquals("2", f.defaultQty)
        assertEquals("3", f.weekendQty)
        assertEquals(Schedule.ALL_DAYS, f.scheduleMask)
        assertEquals("2", f.paidLeaves)
        assertEquals("60", f.rate) // current rate only
        assertEquals("", f.phone)
        assertEquals("", f.note)
        assertEquals("", f.openingDue)
        assertTrue(v.isDirty.value) // Back shows the discard dialog
        assertEquals(1, db.providers.all.value.size) // nothing saved yet
    }

    @Test
    fun duplicate_save_createsNewRow_sourceUntouched_rateHistoryNotCopied() = runTest {
        val src = sourceProvider()
        val before = db.providers.getById(src)
        val v = dupVm(src)
        v.prefillFromSource("%1\$s 2")

        assertEquals(SaveResult.Saved, v.save())

        val copy = db.providers.all.value.first { it.name == "Raju 2" }
        assertTrue(copy.id != src)
        assertEquals(before, db.providers.getById(src))
        assertEquals(1, db.rates.all.value.count { it.providerId == copy.id })
        assertEquals(6000L, db.rates.all.value.single { it.providerId == copy.id }.amountPaise)
        assertEquals(2, db.rates.all.value.count { it.providerId == src })
        assertEquals(null, copy.phone)
        assertEquals(null, copy.note)
        assertEquals(null, db.repository.getOpeningDue(copy.id))
    }

    @Test
    fun duplicate_save_atFreeLimit_returnsLimitReached() = runTest {
        val src = sourceProvider()
        val pro = FakeProStatus(false)
        addActive(pro, "B")
        addActive(pro, "C")
        val v = dupVm(src, pro)
        v.prefillFromSource("%1\$s 2")

        assertEquals(SaveResult.LimitReached, v.save())
        assertEquals(3, db.providers.all.value.size)
    }

    @Test
    fun duplicate_logsEventOnlyWhenCopyIsSaved_notOnOpenInvalidOrLimit() = runTest {
        val src = sourceProvider()
        fun duplicated() = analytics.events.count { it == AnalyticsEvents.PROVIDER_DUPLICATED }

        // Opening the form and discarding it (never saving) logs nothing.
        val discarded = dupVm(src)
        discarded.prefillFromSource("%1\$s 2")
        discarded.clearDraft()
        assertEquals(0, duplicated())

        // A save that fails validation logs nothing.
        val invalid = dupVm(src)
        invalid.prefillFromSource("%1\$s 2")
        invalid.update { it.copy(name = "") }
        assertTrue(invalid.save() is SaveResult.Invalid)
        assertEquals(0, duplicated())

        // Hitting the free limit logs nothing.
        val pro = FakeProStatus(false)
        addActive(pro, "B")
        addActive(pro, "C")
        val limited = dupVm(src, pro)
        limited.prefillFromSource("%1\$s 3")
        assertEquals(SaveResult.LimitReached, limited.save())
        assertEquals(0, duplicated())

        // The saved copy logs exactly one event, with no params.
        val saved = dupVm(src)
        saved.prefillFromSource("%1\$s 2")
        assertEquals(SaveResult.Saved, saved.save())
        assertEquals(1, duplicated())
        assertEquals(emptyMap<String, Any>(), analytics.params.single { it.first == AnalyticsEvents.PROVIDER_DUPLICATED }.second)
        AnalyticsPrivacy.assertAllPrivate(analytics.params)
    }

    @Test
    fun plainAdd_doesNotLogDuplicated() = runTest {
        val v = vm()
        v.fill("Raju", rate = "60.50")
        assertEquals(SaveResult.Saved, v.save())
        assertTrue(AnalyticsEvents.PROVIDER_ADDED in analytics.events)
        assertTrue(AnalyticsEvents.PROVIDER_DUPLICATED !in analytics.events)
    }

    // ---- process-death restore ----

    private fun vmWith(handle: SavedStateHandle) =
        ProviderEditViewModel(handle, db.repository, FakeProStatus(true), analytics) { START }

    private fun handleFor(id: Long) = SavedStateHandle(mapOf("id" to id))

    @Test
    fun restore_newProvider_showsSameValues_andIsDirty() = runTest {
        val handle = handleFor(NEW_PROVIDER_ID)
        val first = vmWith(handle)
        first.selectType(ProviderType.MAID)
        first.update {
            it.copy(
                name = "Sunita", rate = "3000", phone = "98", note = "n", openingDue = "40", weekendQty = "2",
                paidLeaves = "3", defaultQty = "4", unitLabel = "hr", scheduleMask = Schedule.MON, startEpochDay = START + 3,
            )
        }
        val expected = first.form.value

        val second = vmWith(handle)

        assertEquals(expected, second.form.value)
        assertTrue(second.isDirty.value)
    }

    @Test
    fun restore_editedProvider_overridesLoadedValues_andIsDirty() = runTest {
        val id = providerWithThreeRates()
        val handle = handleFor(id)
        val first = vmWith(handle)
        assertTrue(first.loaded.first { it })
        first.update { it.copy(name = "Edited", phone = "123") }

        val second = vmWith(handle)

        assertTrue(second.loaded.first { it })
        assertEquals("Edited", second.form.value.name)
        assertEquals("123", second.form.value.phone)
        assertTrue(second.isDirty.value)
    }

    @Test
    fun restore_differentId_isIgnored() = runTest {
        val id = providerWithThreeRates()
        val handle = handleFor(NEW_PROVIDER_ID)
        vmWith(handle).update { it.copy(name = "Draft") }
        // Same handle contents, but now opened for another provider id.
        val other = SavedStateHandle(mapOf("id" to id, "draft_id" to NEW_PROVIDER_ID, "draft_name" to "Draft"))

        val v = vmWith(other)

        assertTrue(v.loaded.first { it })
        assertEquals("A", v.form.value.name)
        assertFalse(v.isDirty.value)
    }

    @Test
    fun save_clearsDraft_soAddStartsEmpty() = runTest {
        val handle = handleFor(NEW_PROVIDER_ID)
        val v = vmWith(handle)
        v.fill("Raju")
        assertEquals(SaveResult.Saved, v.save())

        val again = vmWith(handle)

        assertEquals("", again.form.value.name)
        assertFalse(again.isDirty.value)
    }

    @Test
    fun discard_clearsDraft() = runTest {
        val handle = handleFor(NEW_PROVIDER_ID)
        val v = vmWith(handle)
        v.update { it.copy(name = "Raju") }
        v.clearDraft()

        val again = vmWith(handle)

        assertEquals("", again.form.value.name)
        assertFalse(again.isDirty.value)
    }

    @Test
    fun restore_invalidOrMissingValues_fallBackToDefaults() = runTest {
        val handle = SavedStateHandle(
            mapOf(
                "id" to NEW_PROVIDER_ID,
                "draft_id" to NEW_PROVIDER_ID,
                "draft_type" to "NOPE",
                "draft_mode" to 42,
                "draft_name" to "Keep",
                "draft_mask" to "not-an-int",
                "draft_start" to "x",
                "draft_rate" to 7,
            ),
        )

        val f = vmWith(handle).form.value

        assertEquals("Keep", f.name)
        assertEquals(ProviderType.MILK, f.type)
        assertEquals(BillingMode.PER_UNIT, f.billingMode)
        assertEquals(Schedule.ALL_DAYS, f.scheduleMask)
        assertEquals(START, f.startEpochDay)
        assertEquals("", f.rate)
    }

    private companion object {
        const val START = 20_400L
    }
}
