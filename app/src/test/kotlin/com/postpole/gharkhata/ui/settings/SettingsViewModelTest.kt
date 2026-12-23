package com.postpole.gharkhata.ui.settings

import android.app.Activity
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

private class FakeGateway : BillingGateway {
    override val updates: Flow<PurchaseUpdate> = MutableSharedFlow()
    override val disconnects: Flow<Unit> = MutableSharedFlow()
    var connectOk = true
    override suspend fun connect() = connectOk
    override suspend fun queryProducts() =
        mapOf(Product.PRO to ProductResult.Loaded("P"), Product.REMOVE_ADS to ProductResult.Loaded("R"))
    override suspend fun queryPurchases(): List<OwnedPurchase>? = emptyList()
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

/** Real DataStore-backed repositories in a temp dir, a fake Play gateway and scheduler; no sleeps. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val mainRule = MainDispatcherRule()
    @get:Rule val tmp = TemporaryFolder()

    private val gateway = FakeGateway()
    private val scheduler = FakeScheduler()
    private val analytics = RecordingAnalytics()
    private var now = System.currentTimeMillis()
    private lateinit var db: AppDatabase
    private lateinit var store: RestoreUndoStore
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settings: SettingsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        store = RestoreUndoStore(File(tmp.root, "restore-undo")) { now }
    }

    @After fun tearDown() = db.close()

    private suspend fun TestScope.vm(
        pro: Boolean = false,
        seed: suspend (SettingsRepository) -> Unit = {},
    ): SettingsViewModel {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "s.preferences_pb") }
        settings = SettingsRepository(dataStore)
        seed(settings)
        if (pro) dataStore.edit { it[booleanPreferencesKey("is_pro")] = true }
        val billing = BillingRepository(gateway, dataStore, scope, maxConnectAttempts = 1, initialBackoffMs = 1, log = {})
        if (pro) billing.isPro.first { it }
        val backup = BackupRepository(db)
        val controller = ReminderController(settings, scheduler) { billing.isProStored() }
        val vm = SettingsViewModel(billing, settings, backup, RestoreUndo(backup, store, analytics), store, analytics, controller, NoProPrompts)
        // WhileSubscribed state flows only run while observed.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.themeMode.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.weekStart.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.reminderMinutes.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.billGreeting.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.billFooter.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.defaultCurrency.collect { } }
        return vm
    }

    @Test fun initialState_usesDefaultsFromSettings() = runTest {
        val vm = vm()
        assertEquals(ThemeMode.SYSTEM, vm.themeMode.first())
        assertEquals(WeekStart.SYSTEM, vm.weekStart.first())
        assertNull(vm.reminderMinutes.first())
        assertNull(vm.billGreeting.first())
        assertNull(vm.billFooter.first())
        assertNull(vm.lastBackupAtMillis.value)
        assertNull(vm.undoRestoreSavedAt.value)
        assertFalse(vm.isPro.value)
    }

    @Test fun initialState_readsStoredValues() = runTest {
        val vm = vm {
            it.setWeekStart(WeekStart.MONDAY)
            it.setThemeMode(ThemeMode.DARK)
            it.setReminderMinutes(7 * 60)
        }
        assertEquals(WeekStart.MONDAY, vm.weekStart.first { it == WeekStart.MONDAY })
        assertEquals(ThemeMode.DARK, vm.themeMode.first { it == ThemeMode.DARK })
        assertEquals(420, vm.reminderMinutes.first { it != null })
    }

    @Test fun setWeekStart_persistsAndEmits() = runTest {
        val vm = vm()
        vm.setWeekStart(WeekStart.SUNDAY)
        assertEquals(WeekStart.SUNDAY, vm.weekStart.first { it == WeekStart.SUNDAY })
        assertEquals(WeekStart.SUNDAY, settings.weekStart.first())
        vm.setWeekStart(WeekStart.MONDAY)
        assertEquals(WeekStart.MONDAY, vm.weekStart.first { it == WeekStart.MONDAY })
    }

    @Test fun setThemeMode_persistsAndEmits() = runTest {
        val vm = vm()
        vm.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, vm.themeMode.first { it == ThemeMode.LIGHT })
    }

    @Test fun languageChange_logsEnumOnlyOnRealChange() = runTest {
        val vm = vm()
        assertTrue(vm.onLanguageChosen(AppLanguage.SYSTEM, AppLanguage.HINDI))
        assertEquals(listOf(AnalyticsEvents.SETTINGS_LANGUAGE_CHANGED), analytics.events)
        assertEquals(mapOf<String, Any>(AnalyticsParams.LANGUAGE to "hi"), analytics.params.single().second)
    }

    @Test fun languageChange_sameLanguageLogsNothing() = runTest {
        val vm = vm()
        assertFalse(vm.onLanguageChosen(AppLanguage.ENGLISH, AppLanguage.ENGLISH))
        assertTrue(analytics.events.isEmpty())
    }

    @Test fun reminder_nonPro_changesNothing() = runTest {
        val vm = vm(pro = false)
        vm.setReminder(8 * 60)
        assertNull(settings.reminderMinutes.first())
        assertNull(vm.reminderMinutes.value)
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test fun reminder_pro_enableStoresTimeAndSchedules() = runTest {
        val vm = vm(pro = true)
        assertTrue(vm.isPro.value)
        vm.setReminder(7 * 60 + 30)
        assertEquals(450, vm.reminderMinutes.first { it != null })
        assertEquals(listOf(450), scheduler.scheduled)
    }

    @Test fun reminder_pro_clearRemovesTimeAndCancels() = runTest {
        val vm = vm(pro = true)
        vm.setReminder(9 * 60)
        vm.reminderMinutes.first { it != null }
        vm.clearReminder()
        assertNull(vm.reminderMinutes.first { it == null })
        assertEquals(1, scheduler.cancelled)
    }

    @Test fun billPersonalization_nonProIsIgnored() = runTest {
        val vm = vm(pro = false)
        vm.setBillGreeting("Namaste")
        vm.setBillFooter("Thanks")
        assertNull(settings.billGreeting.first())
        assertNull(settings.billFooter.first())
    }

    @Test fun billPersonalization_proStoresAndBlankClears() = runTest {
        val vm = vm(pro = true)
        vm.setBillGreeting("Namaste")
        assertEquals("Namaste", vm.billGreeting.first { it != null })
        vm.setBillGreeting("   ")
        assertNull(vm.billGreeting.first { it == null })
    }

    @Test fun undoWindow_noCopy_isNull() = runTest {
        assertNull(vm().undoRestoreSavedAt.value)
    }

    @Test fun undoWindow_savedCopyIsExposedAtConstruction() = runTest {
        assertTrue(store.save("{}".toByteArray()))
        val vm = vm()
        assertNotNull(vm.undoRestoreSavedAt.value)
    }

    @Test fun undoWindow_expiresAfter24HoursOnRefresh() = runTest {
        store.save("{}".toByteArray())
        val vm = vm()
        assertNotNull(vm.undoRestoreSavedAt.value)
        now += 25L * 60 * 60 * 1000
        vm.refreshUndo()
        assertNull(vm.undoRestoreSavedAt.value)
    }

    @Test fun undoLastRestore_withoutCopy_reportsUnavailable() = runTest {
        val vm = vm()
        vm.undoLastRestore()
        assertEquals(SettingsEvent.UndoUnavailable, vm.events.first())
        assertNull(vm.undoRestoreSavedAt.value)
    }

    @Test fun restore_reportsCheckedOrFailed() = runTest {
        val vm = vm()
        vm.restore()
        assertEquals(SettingsEvent.RestoreChecked, vm.events.first())
        gateway.connectOk = false
        vm.restore()
        assertEquals(SettingsEvent.RestoreFailed, vm.events.first())
    }

    @Test fun notificationSettingsOpened_logsEventWithoutParams() = runTest {
        vm().onOpenNotificationSettings()
        assertEquals(listOf(AnalyticsEvents.REMINDER_NOTIFICATION_SETTINGS_OPENED), analytics.events)
        assertTrue(analytics.params.single().second.isEmpty())
    }
}
