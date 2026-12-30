package com.postpole.gharkhata.ui.settings

import android.content.ContentResolver
import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.AdPaywallSources
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.billing.BillingRepository
import com.postpole.gharkhata.billing.Product
import com.postpole.gharkhata.data.BackupRejectReason
import com.postpole.gharkhata.data.BackupRepository
import com.postpole.gharkhata.data.BackupSummary
import com.postpole.gharkhata.data.InvalidBackupException
import com.postpole.gharkhata.data.RestoreUndo
import com.postpole.gharkhata.data.RestoreUndoStore
import com.postpole.gharkhata.data.UndoResult
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.domain.WeekStart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** A picked backup file that passed validation and awaits the user's confirmation. */
data class PendingImport(val uri: String, val summary: BackupSummary)

/** One-shot results shown as a snackbar. */
sealed interface SettingsEvent {
    data class Exported(val count: Int) : SettingsEvent
    data object ExportFailed : SettingsEvent
    data class Imported(val count: Int) : SettingsEvent
    data class ImportRejected(val reason: BackupRejectReason) : SettingsEvent
    data class ImportedWithoutUndo(val count: Int) : SettingsEvent
    data object ImportFailed : SettingsEvent
    data class UndoRestored(val count: Int) : SettingsEvent
    data object UndoUnavailable : SettingsEvent
    data object UndoFailed : SettingsEvent
    data object RestoreChecked : SettingsEvent
    data object RestoreFailed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val billing: BillingRepository,
    private val settings: SettingsRepository,
    private val backup: BackupRepository,
    private val restoreUndo: RestoreUndo,
    private val undoStore: RestoreUndoStore,
    private val analytics: Analytics,
    private val reminders: com.postpole.gharkhata.reminder.ReminderController,
    private val prompts: com.postpole.gharkhata.pro.ProPrompts,
) : ViewModel() {
    val isPro: StateFlow<Boolean> = billing.isPro
    val hasRemoveAds: StateFlow<Boolean> = billing.hasRemoveAds
    val removeAdsPrice: StateFlow<String?> = billing.removeAdsPrice
    val removeAdsPending: StateFlow<Boolean> = billing.removeAdsPending
    val removeAdsUnavailable: StateFlow<Boolean> = billing.removeAdsUnavailable

    private val paywallViewLogger = RemoveAdsPaywallViewLogger(analytics)

    /** Logged once per Settings visit when a purchasable Remove ads offer is on screen. */
    fun onRemoveAdsOfferShown() {
        prompts.onPaywallShown()
        paywallViewLogger.onOfferShown()
    }

    private val reminderBlockedHintLogger = ReminderBlockedHintLogger(analytics)

    /** Logged once per Settings visit, the first time the "Notifications are off" row is on screen. */
    fun onReminderBlockedHintShown() = reminderBlockedHintLogger.onShown()

    /** Logged on every tap of the "Notifications are off" row, before the system screen opens. */
    fun onOpenNotificationSettings() = analytics.logEvent(AnalyticsEvents.REMINDER_NOTIFICATION_SETTINGS_OPENED, emptyMap())

    fun buyRemoveAds(activity: Activity) {
        analytics.logEvent(
            AnalyticsEvents.AD_PAYWALL_ENTRY,
            mapOf(AnalyticsParams.SOURCE to AdPaywallSources.SETTINGS_ROW),
        )
        billing.launchPurchase(activity, Product.REMOVE_ADS)
    }

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)
    val weekStart: StateFlow<WeekStart> = settings.weekStart
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekStart.SYSTEM)
    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val defaultCurrency: StateFlow<String?> = settings.defaultCurrency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val billGreeting: StateFlow<String?> = settings.billGreeting
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val billFooter: StateFlow<String?> = settings.billFooter
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pro only: a non-Pro call changes nothing (the fields are locked for them). */
    fun setBillGreeting(value: String) {
        if (!isPro.value) return
        viewModelScope.launch { settings.setBillGreeting(value) }
    }

    fun setBillFooter(value: String) {
        if (!isPro.value) return
        viewModelScope.launch { settings.setBillFooter(value) }
    }

    val reminderMinutes: StateFlow<Int?> = settings.reminderMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val lastBackupAtMillis: StateFlow<Long?> = settings.lastBackupAtMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _undoRestoreSavedAt = MutableStateFlow(undoStore.savedAtMillis())

    /** When the pre-restore copy was saved; null when there is none or it expired. */
    val undoRestoreSavedAt: StateFlow<Long?> = _undoRestoreSavedAt

    /** Re-reads the copy's state (an expired copy is deleted, so the Undo row goes away). */
    fun refreshUndo() {
        _undoRestoreSavedAt.value = undoStore.savedAtMillis()
    }

    fun undoLastRestore() {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { restoreUndo.undo() }
                _events.trySend(
                    when (result) {
                        is UndoResult.Done -> SettingsEvent.UndoRestored(result.count)
                        UndoResult.Unavailable -> SettingsEvent.UndoUnavailable
                        UndoResult.Failed -> SettingsEvent.UndoFailed
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Undo restore failed", e))
                _events.trySend(SettingsEvent.UndoFailed)
            } finally {
                refreshUndo()
            }
        }
    }

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    /** Returns true when [chosen] is a real change (and logs it); see [logLanguageChange]. */
    fun onLanguageChosen(current: AppLanguage, chosen: AppLanguage): Boolean = logLanguageChange(analytics, current, chosen)

    /** Logs [AnalyticsEvents.APP_SHARED] (no params); call only after the chooser launched. */
    fun onAppShared() = analytics.logEvent(AnalyticsEvents.APP_SHARED, emptyMap())

    /** Logs [AnalyticsEvents.RATE_APP_TAPPED] (no params), once per tap on the Rate row. */
    fun onRateAppTapped() = analytics.logEvent(AnalyticsEvents.RATE_APP_TAPPED, emptyMap())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setWeekStart(mode: WeekStart) {
        viewModelScope.launch { settings.setWeekStart(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settings.setDynamicColor(enabled) }
    }

    fun setDefaultCurrency(code: String) {
        viewModelScope.launch { settings.setDefaultCurrency(code) }
    }

    /** Pro only; a non-Pro call changes nothing (the screen routes those users to the Pro sheet). */
    fun setReminder(minutesOfDay: Int) {
        viewModelScope.launch {
            if (reminders.enable(minutesOfDay)) logReminderToggled("on")
        }
    }

    fun clearReminder() {
        viewModelScope.launch {
            reminders.disable()
            logReminderToggled("off")
        }
    }

    private fun logReminderToggled(status: String) =
        analytics.logEvent(AnalyticsEvents.REMINDER_TOGGLED, mapOf(AnalyticsParams.STATUS to status))

    fun restore() {
        viewModelScope.launch {
            _events.trySend(if (billing.restore()) SettingsEvent.RestoreChecked else SettingsEvent.RestoreFailed)
        }
    }

    fun exportJson(resolver: ContentResolver, uri: Uri) = export(resolver, uri, "json") { backup.exportJson(it) }

    fun exportCsv(resolver: ContentResolver, uri: Uri) = export(resolver, uri, "csv") { backup.exportItemsCsv(it) }

    private fun export(
        resolver: ContentResolver,
        uri: Uri,
        format: String,
        write: suspend (java.io.OutputStream) -> Int,
    ) {
        viewModelScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val out = resolver.openOutputStream(uri, "wt") ?: error("Could not open $uri for writing")
                    out.use { write(it) }
                }
                if (format == "json") {
                    settings.setLastBackupAtMillis(System.currentTimeMillis())
                    analytics.logEvent(
                        AnalyticsEvents.BACKUP_EXPORTED,
                        mapOf(AnalyticsParams.FORMAT to format, AnalyticsParams.ITEM_COUNT to count),
                    )
                }
                _events.trySend(SettingsEvent.Exported(count))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Export ($format) failed", e))
                _events.trySend(SettingsEvent.ExportFailed)
            }
        }
    }

    private val _pendingImport = MutableStateFlow<PendingImport?>(null)

    /** Set only once the picked file has passed validation; the confirm dialog shows it. */
    val pendingImport: StateFlow<PendingImport?> = _pendingImport

    fun clearPendingImport() {
        _pendingImport.value = null
    }

    /** Reads the picked file without writing anything; a rejected file becomes a snackbar, no dialog. */
    fun previewImport(resolver: ContentResolver, uri: Uri) {
        _pendingImport.value = null
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    val input = resolver.openInputStream(uri) ?: error("Could not open $uri for reading")
                    input.use { backup.preview(it) }
                }
                _pendingImport.value = PendingImport(uri.toString(), summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupException) {
                logImportRejected(analytics, e.reason)
                _events.trySend(SettingsEvent.ImportRejected(e.reason))
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Import preview failed", e))
                _events.trySend(SettingsEvent.ImportFailed)
            }
        }
    }

    fun importJson(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val input = resolver.openInputStream(uri) ?: error("Could not open $uri for reading")
                    input.use { restoreUndo.restore(it) }
                }
                refreshUndo()
                analytics.logEvent(AnalyticsEvents.BACKUP_IMPORTED, mapOf(AnalyticsParams.ITEM_COUNT to result.count))
                _events.trySend(
                    if (result.hadPrevious && !result.undoSaved) {
                        SettingsEvent.ImportedWithoutUndo(result.count)
                    } else {
                        SettingsEvent.Imported(result.count)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupException) {
                // User picked a wrong/newer file: expected, not a crash-worthy event.
                logImportRejected(analytics, e.reason)
                _events.trySend(SettingsEvent.ImportRejected(e.reason))
            } catch (e: Exception) {
                analytics.recordNonFatal(BackupException("Import failed", e))
                _events.trySend(SettingsEvent.ImportFailed)
            }
        }
    }
}

/** Wraps a backup I/O failure so Crashlytics groups them as one non-fatal type. */
class BackupException(message: String, cause: Throwable) : Exception(message, cause)

/** Logs one enum-only `settings_language_changed` per real change; returns false and logs nothing when unchanged. */
internal fun logLanguageChange(analytics: Analytics, current: AppLanguage, chosen: AppLanguage): Boolean {
    if (chosen == current) return false
    analytics.logEvent(
        AnalyticsEvents.SETTINGS_LANGUAGE_CHANGED,
        mapOf(AnalyticsParams.LANGUAGE to chosen.analyticsValue),
    )
    return true
}

/** Logs one enum-only `backup_import_rejected` per rejected restore. */
internal fun logImportRejected(analytics: Analytics, reason: BackupRejectReason) {
    analytics.logEvent(AnalyticsEvents.BACKUP_IMPORT_REJECTED, mapOf(AnalyticsParams.REASON to reason.analytics))
}
