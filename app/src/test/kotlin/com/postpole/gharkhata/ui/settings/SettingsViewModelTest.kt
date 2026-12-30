package com.postpole.gharkhata.ui.settings

import android.app.Activity
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.billing.BillingGateway
import com.postpole.gharkhata.billing.BillingRepository
import com.postpole.gharkhata.billing.OwnedPurchase
import com.postpole.gharkhata.billing.Product
import com.postpole.gharkhata.billing.ProductResult
import com.postpole.gharkhata.billing.PurchaseUpdate
import com.postpole.gharkhata.data.AppDatabase
import com.postpole.gharkhata.data.BackupRepository
import com.postpole.gharkhata.data.RestoreUndo
import com.postpole.gharkhata.data.RestoreUndoStore
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.domain.WeekStart
import com.postpole.gharkhata.pro.NoProPrompts
import com.postpole.gharkhata.reminder.ReminderController
import com.postpole.gharkhata.reminder.ReminderScheduling
import com.postpole.gharkhata.ui.MainDispatcherRule
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Gateway that owns nothing; [purchasesOk] = false makes the owned-purchases query fail. */
private class IdleGateway : BillingGateway {
    override val updates: Flow<PurchaseUpdate> = MutableSharedFlow()
    override val disconnects: Flow<Unit> = MutableSharedFlow()
    var purchasesOk = true
    override suspend fun connect() = true
    override suspend fun queryProducts() = mapOf(
        Product.PRO to ProductResult.Loaded("PRO-PRICE"),
        Product.REMOVE_ADS to ProductResult.Loaded("ADS-PRICE"),
    )
    override suspend fun queryPurchases(): List<OwnedPurchase>? = if (purchasesOk) emptyList() else null
    override fun launchPurchase(activity: Activity, product: Product) = true
    override suspend fun acknowledge(token: String) = true
}

private class FakeScheduler : ReminderScheduling {
    val scheduled = mutableListOf<Int>()
    var cancelled = 0
    override fun schedule(minutesOfDay: Int) {
        scheduled += minutesOfDay
    }
    override fun cancel() {
        cancelled++
    }
}

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val tmp = TemporaryFolder()

    // DataStore on the test dispatcher so no real thread resumes after resetMain.
    private val storeScope = CoroutineScope(mainRule.dispatcher + SupervisorJob())

    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var billing: BillingRepository
    private lateinit var billingStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var undoStore: RestoreUndoStore
    private val gateway = IdleGateway()
    private val scheduler = FakeScheduler()
    private val analytics = RecordingAnalytics()
    private val vms = mutableListOf<SettingsViewModel>()
    private var now = 1_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = storeScope) { File(tmp.root, "s.preferences_pb") })
        billingStore = PreferenceDataStoreFactory.create(scope = storeScope) { File(tmp.root, "b.preferences_pb") }
        billing = BillingRepository(gateway, billingStore, storeScope, log = {})
        undoStore = RestoreUndoStore(File(tmp.root, "restore-undo")) { now }
    }

    @After
    fun tearDown() {
        vms.forEach { it.viewModelScope.cancel() }
        storeScope.cancel()
        db.close()
    }

    private suspend fun setPro(pro: Boolean) {
        // BillingRepository keeps its key private; this is the stored entitlement flag it reads.
        billingStore.edit { it[androidx.datastore.preferences.core.booleanPreferencesKey("is_pro")] = pro }
    }

    private fun TestScope.vm(): SettingsViewModel {
        val backup = BackupRepository(db)
        val vm = SettingsViewModel(
            billing, settings, backup, RestoreUndo(backup, undoStore, analytics), undoStore, analytics,
            ReminderController(settings, scheduler) { billing.isProStored() }, NoProPrompts,
        ).also { vms += it }
        // The settings flows are WhileSubscribed, so keep one collector per flow for the test.
        backgroundScope.launch(mainRule.dispatcher) { vm.themeMode.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.weekStart.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.dynamicColor.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.defaultCurrency.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.reminderMinutes.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.lastBackupAtMillis.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.billGreeting.collect { } }
        backgroundScope.launch(mainRule.dispatcher) { vm.billFooter.collect { } }
        return vm
    }

    @Test
    fun initialState_reflectsDefaultSettings() = runTest {
        val vm = vm()
        assertEquals(ThemeMode.SYSTEM, vm.themeMode.value)
        assertEquals(WeekStart.SYSTEM, vm.weekStart.value)
        assertNull(vm.reminderMinutes.value)
        assertNull(vm.lastBackupAtMillis.value)
        assertNull(vm.billGreeting.value)
        assertNull(vm.billFooter.value)
        assertFalse(vm.isPro.value)
        assertFalse(vm.hasRemoveAds.value)
        assertNull(vm.undoRestoreSavedAt.value)
    }

    @Test
    fun initialState_readsValuesAlreadyStored() = runTest {
        settings.setThemeMode(ThemeMode.DARK)
        settings.setWeekStart(WeekStart.MONDAY)
        settings.setLastBackupAtMillis(1234L)
        val vm = vm()
        assertEquals(ThemeMode.DARK, vm.themeMode.value)
        assertEquals(WeekStart.MONDAY, vm.weekStart.value)
        assertEquals(1234L, vm.lastBackupAtMillis.value)
    }

    @Test
    fun setWeekStart_updatesState() = runTest {
        val vm = vm()
        vm.setWeekStart(WeekStart.SUNDAY)
        assertEquals(WeekStart.SUNDAY, vm.weekStart.value)
        vm.setWeekStart(WeekStart.MONDAY)
        assertEquals(WeekStart.MONDAY, vm.weekStart.value)
    }

    @Test
    fun setThemeMode_andDynamicColor_updateState() = runTest {
        val vm = vm()
        vm.setThemeMode(ThemeMode.LIGHT)
        vm.setDynamicColor(true)
        assertEquals(ThemeMode.LIGHT, vm.themeMode.value)
        assertTrue(vm.dynamicColor.value)
    }

    @Test
    fun languageChange_logsOnlyRealChanges() = runTest {
        val vm = vm()
        assertFalse(vm.onLanguageChosen(AppLanguage.ENGLISH, AppLanguage.ENGLISH))
        assertTrue(analytics.events.isEmpty())

        assertTrue(vm.onLanguageChosen(AppLanguage.ENGLISH, AppLanguage.HINDI))
        assertEquals(listOf(AnalyticsEvents.SETTINGS_LANGUAGE_CHANGED), analytics.events)
        assertEquals(mapOf<String, Any>(AnalyticsParams.LANGUAGE to "hi"), analytics.params.single().second)
    }

    @Test
    fun reminder_nonPro_isNotEnabled() = runTest {
        val vm = vm()
        vm.setReminder(8 * 60)
        assertNull(vm.reminderMinutes.value)
        assertTrue(scheduler.scheduled.isEmpty())
        assertTrue(analytics.events.none { it == AnalyticsEvents.REMINDER_TOGGLED })
    }

    @Test
    fun reminder_pro_isStoredAndScheduled_thenCleared() = runTest {
        setPro(true)
        val vm = vm()
        assertTrue(vm.isPro.value)

        vm.setReminder(7 * 60 + 30)
        assertEquals(450, vm.reminderMinutes.value)
        assertEquals(listOf(450), scheduler.scheduled)

        vm.clearReminder()
        assertNull(vm.reminderMinutes.value)
        assertEquals(1, scheduler.cancelled)
        assertEquals(listOf(AnalyticsEvents.REMINDER_TOGGLED, AnalyticsEvents.REMINDER_TOGGLED), analytics.events)
        assertEquals(
            listOf<Map<String, Any>>(mapOf(AnalyticsParams.STATUS to "on"), mapOf(AnalyticsParams.STATUS to "off")),
            analytics.params.map { it.second },
        )
    }

    @Test
    fun billPersonalization_isProOnly() = runTest {
        val vm = vm()
        vm.setBillGreeting("Namaste")
        vm.setBillFooter("Thanks")
        assertNull(vm.billGreeting.value)
        assertNull(vm.billFooter.value)

        setPro(true)
        vm.setBillGreeting("Namaste")
        vm.setBillFooter("Thanks")
        assertEquals("Namaste", vm.billGreeting.value)
        assertEquals("Thanks", vm.billFooter.value)
    }

    @Test
    fun undoWindow_showsWhileCopyIsFresh_andGoesAwayAfter24Hours() = runTest {
        assertTrue(undoStore.save("{}".toByteArray()))
        val vm = vm()
        assertEquals(now, vm.undoRestoreSavedAt.value)

        now += RestoreUndoStore.TTL_MS - 1
        vm.refreshUndo()
        assertNotNull(vm.undoRestoreSavedAt.value)

        now += 1
        vm.refreshUndo()
        assertNull(vm.undoRestoreSavedAt.value)
    }

    @Test
    fun undoLastRestore_withoutACopy_reportsUnavailable() = runTest {
        val vm = vm()
        vm.undoLastRestore()
        assertEquals(SettingsEvent.UndoUnavailable, vm.events.first())
        assertNull(vm.undoRestoreSavedAt.value)
    }

    @Test
    fun undoLastRestore_withAnUnreadableCopy_failsAndKeepsAnalyticsClean() = runTest {
        undoStore.save("not a backup".toByteArray())
        val vm = vm()
        assertNotNull(vm.undoRestoreSavedAt.value)

        vm.undoLastRestore()
        assertEquals(SettingsEvent.UndoFailed, vm.events.first())
        assertFalse(analytics.events.contains(AnalyticsEvents.BACKUP_RESTORE_UNDONE))
    }

    @Test
    fun restorePurchases_reportsCheckedOrFailed() = runTest {
        val vm = vm()
        vm.restore()
        assertEquals(SettingsEvent.RestoreChecked, vm.events.first())

        gateway.purchasesOk = false
        vm.restore()
        assertEquals(SettingsEvent.RestoreFailed, vm.events.first())
    }
}
