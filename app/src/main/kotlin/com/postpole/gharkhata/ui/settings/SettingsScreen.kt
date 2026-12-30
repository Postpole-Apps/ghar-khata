package com.postpole.gharkhata.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.gharkhata.BuildConfig
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BackupRejectReason
import com.postpole.gharkhata.data.BackupSummary
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.domain.WeekStart
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.OutlinedTextField
import com.postpole.gharkhata.domain.BillPersonalization
import com.postpole.gharkhata.ui.pro.ProBadge
import com.postpole.gharkhata.ui.pro.ProGate
import com.postpole.gharkhata.ui.pro.ProReason
import com.postpole.gharkhata.ui.pro.ProSheet
import com.postpole.gharkhata.ui.pro.findActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.postpole.gharkhata.ui.pro.CrownIcon
import com.postpole.gharkhata.ui.provider.BadgeShape
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import com.postpole.gharkhata.ui.theme.gharColors
import com.postpole.gharkhata.widget.TodayWidgetReceiver
import com.postpole.gharkhata.widget.TodayWidgetUpdater
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    showPrivacyOptions: Boolean = false,
    onPrivacyOptions: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val hasRemoveAds by viewModel.hasRemoveAds.collectAsStateWithLifecycle()
    val removeAdsPrice by viewModel.removeAdsPrice.collectAsStateWithLifecycle()
    val removeAdsPending by viewModel.removeAdsPending.collectAsStateWithLifecycle()
    val removeAdsUnavailable by viewModel.removeAdsUnavailable.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val reminderMinutes by viewModel.reminderMinutes.collectAsStateWithLifecycle()
    val billGreeting by viewModel.billGreeting.collectAsStateWithLifecycle()
    val billFooter by viewModel.billFooter.collectAsStateWithLifecycle()
    val lastBackupAtMillis by viewModel.lastBackupAtMillis.collectAsStateWithLifecycle()
    val undoRestoreSavedAt by viewModel.undoRestoreSavedAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resolver = context.contentResolver
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
    val widgetPinSupported = remember { appWidgetManager.isRequestPinAppWidgetSupported }

    var showPro by rememberSaveable { mutableStateOf<String?>(null) }
    var showTheme by rememberSaveable { mutableStateOf(false) }
    var showWeekStart by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    var language by remember { mutableStateOf(AppLanguage.fromLocales(AppCompatDelegate.getApplicationLocales())) }
    var showReminderPicker by rememberSaveable { mutableStateOf(false) }
    var pendingReminder by rememberSaveable { mutableStateOf<Int?>(null) }
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    var showUndoConfirm by rememberSaveable { mutableStateOf(false) }
    // Recomputed on resume, so it is never saved.
    var reminderBlocked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        reminderBlocked = readReminderBlocked(context)
        viewModel.refreshUndo()
    }
    LaunchedEffect(reminderMinutes, isPro) { reminderBlocked = readReminderBlocked(context) }

    // Storage Access Framework: the system picker grants access to the one chosen file, so no
    // storage permission is needed.
    val exportJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { viewModel.exportJson(resolver, it) } }
    val exportCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> uri?.let { viewModel.exportCsv(resolver, it) } }
    val pickImport = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.previewImport(resolver, it) } }

    // Android 13+: ask for the notification permission when the user turns the reminder on. The
    // reminder is saved either way; without permission the worker simply posts nothing.
    val askNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingReminder?.let(viewModel::setReminder)
        pendingReminder = null
        reminderBlocked = readReminderBlocked(context)
    }
    fun confirmReminder(minutes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingReminder = minutes
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setReminder(minutes)
        }
    }

    val offerShown = removeAdsOffer(
        isPro = isPro,
        hasRemoveAds = hasRemoveAds,
        price = removeAdsPrice,
        pending = removeAdsPending,
        unavailable = removeAdsUnavailable,
    ) is RemoveAdsOffer.Price
    LaunchedEffect(offerShown) { if (offerShown) viewModel.onRemoveAdsOfferShown() }

    val reminderHintShown = isPro && reminderMinutes != null && reminderBlocked
    LaunchedEffect(reminderHintShown) { if (reminderHintShown) viewModel.onReminderBlockedHintShown() }

    val messages = rememberEventMessages()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { snackbarHostState.showSnackbar(messages(it)) }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsContent(
            isPro = isPro,
            removeAds = removeAdsOffer(
                isPro = isPro,
                hasRemoveAds = hasRemoveAds,
                price = removeAdsPrice,
                pending = removeAdsPending,
                unavailable = removeAdsUnavailable,
            ),
            onRemoveAds = { context.findActivity()?.let(viewModel::buyRemoveAds) },
            themeMode = themeMode,
            weekStart = weekStart,
            onWeekStart = { showWeekStart = true },
            dynamicColor = dynamicColor,
            reminderMinutes = reminderMinutes,
            lastBackupAtMillis = lastBackupAtMillis,
            undoRestoreSavedAtMillis = undoRestoreSavedAt,
            onUndoRestore = { showUndoConfirm = true },
            onUpgrade = { showPro = "general" },
            onRestorePurchases = viewModel::restore,
            onBackup = { exportJson.launch(backupFileName("json")) },
            onRestoreBackup = { pickImport.launch(arrayOf("application/json", "text/plain", "*/*")) },
            onExportCsv = { if (isPro) exportCsv.launch(backupFileName("csv")) else showPro = "csv" },
            onReminder = { if (isPro) showReminderPicker = true else showPro = "reminder" },
            onTurnOffReminder = viewModel::clearReminder,
            billGreeting = billGreeting,
            billFooter = billFooter,
            onBillGreeting = viewModel::setBillGreeting,
            onBillFooter = viewModel::setBillFooter,
            onPersonalLocked = { showPro = "personal_bill" },
            reminderBlocked = reminderBlocked,
            onOpenNotificationSettings = {
                viewModel.onOpenNotificationSettings()
                context.openNotificationSettings()
            },
            onTheme = { showTheme = true },
            language = language,
            onLanguage = { showLanguage = true },
            onDynamicColor = viewModel::setDynamicColor,
            showPrivacyOptions = showPrivacyOptions,
            onPrivacyOptions = onPrivacyOptions,
            onPrivacy = {
                context.openLink(Intent(Intent.ACTION_VIEW, Uri.parse(context.getString(R.string.privacy_policy_url))))
            },
            showWidgetPin = widgetPinSupported,
            onWidgetPin = {
                val requested = appWidgetManager.requestPinAppWidget(
                    ComponentName(context, TodayWidgetReceiver::class.java), null, null,
                )
                if (!requested) {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.settings_widget_pin_unavailable)) }
                }
            },
            onShareApp = { context.shareApp(onShared = viewModel::onAppShared) },
            onRateApp = {
                viewModel.onRateAppTapped()
                context.rateApp(
                    onFailed = {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.settings_rate_app_failed)) }
                    },
                )
            },
            onFeedback = {
                val email = context.getString(R.string.support_email)
                context.openLink(
                    Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:")
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                        putExtra(
                            Intent.EXTRA_SUBJECT,
                            context.getString(R.string.settings_feedback_subject, context.getString(R.string.app_name)),
                        )
                    },
                )
            },
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }

    showPro?.let { why ->
        ProSheet(
            onDismiss = { showPro = null },
            reason = when (why) {
                "csv" -> ProReason.CSV
                "reminder" -> ProReason.REMINDER
                else -> ProReason.GENERAL
            },
        )
    }

    if (showReminderPicker) {
        val initial = reminderMinutes ?: (8 * 60)
        val pickerState = rememberTimePickerState(
            initialHour = initial / 60,
            initialMinute = initial % 60,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { showReminderPicker = false },
            title = { Text(stringResource(R.string.settings_reminder)) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReminderPicker = false
                        confirmReminder(pickerState.hour * 60 + pickerState.minute)
                    },
                ) { Text(stringResource(R.string.settings_reminder_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showTheme) {
        ChoiceDialog(
            title = R.string.settings_theme,
            onDismiss = { showTheme = false },
        ) {
            ThemeMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidthSelectable(mode == themeMode) {
                        viewModel.setThemeMode(mode)
                        showTheme = false
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == themeMode, onClick = null)
                    Text(stringResource(mode.label()), Modifier.padding(start = 12.dp))
                }
            }
        }
    }

    if (showWeekStart) {
        ChoiceDialog(
            title = R.string.settings_week_start,
            onDismiss = { showWeekStart = false },
        ) {
            WeekStart.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidthSelectable(mode == weekStart) {
                        viewModel.setWeekStart(mode)
                        showWeekStart = false
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == weekStart, onClick = null)
                    Text(stringResource(mode.label()), Modifier.padding(start = 12.dp))
                }
            }
        }
    }

    if (showLanguage) {
        LanguageDialog(
            current = language,
            onDismiss = { showLanguage = false },
            onChoose = { choice ->
                showLanguage = false
                if (viewModel.onLanguageChosen(language, choice)) {
                    language = choice
                    // Persisted by AppCompat's per-app locale store; AppCompatActivity recreates itself.
                    AppCompatDelegate.setApplicationLocales(choice.toLocaleList())
                    // Not on rememberCoroutineScope: the activity recreate would cancel it.
                    val appContext = context.applicationContext
                    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                        withContext(NonCancellable) { TodayWidgetUpdater.refresh(appContext) }
                    }
                }
            },
        )
    }

    pendingImport?.let { pending ->
        ImportConfirmDialog(
            summary = pending.summary,
            onConfirm = {
                viewModel.importJson(resolver, Uri.parse(pending.uri))
                viewModel.clearPendingImport()
            },
            onDismiss = viewModel::clearPendingImport,
        )
    }

    if (showUndoConfirm) {
        UndoRestoreDialog(
            onConfirm = {
                showUndoConfirm = false
                viewModel.undoLastRestore()
            },
            onDismiss = { showUndoConfirm = false },
        )
    }
}

/** Confirm dialog for putting back the data kept before the last restore. */
@Composable
internal fun UndoRestoreDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.backup_undo_confirm_title)) },
        text = {
            Text(
                stringResource(R.string.backup_undo_confirm_message),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.backup_undo_confirm_action), color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/** Stateless Settings (also used by the screenshot tests): hero Pro card on top, grouped sections below. */
@Composable
internal fun SettingsContent(
    isPro: Boolean,
    removeAds: RemoveAdsOffer? = null,
    onRemoveAds: () -> Unit = {},
    themeMode: ThemeMode,
    weekStart: WeekStart = WeekStart.SYSTEM,
    onWeekStart: () -> Unit = {},
    dynamicColor: Boolean,
    reminderMinutes: Int?,
    lastBackupAtMillis: Long? = null,
    undoRestoreSavedAtMillis: Long? = null,
    onUndoRestore: () -> Unit = {},
    onUpgrade: () -> Unit = {},
    onRestorePurchases: () -> Unit = {},
    onBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onReminder: () -> Unit = {},
    onTurnOffReminder: () -> Unit = {},
    billGreeting: String? = null,
    billFooter: String? = null,
    onBillGreeting: (String) -> Unit = {},
    onBillFooter: (String) -> Unit = {},
    onPersonalLocked: () -> Unit = {},
    reminderBlocked: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
    onTheme: () -> Unit = {},
    language: AppLanguage = AppLanguage.SYSTEM,
    onLanguage: () -> Unit = {},
    onDynamicColor: (Boolean) -> Unit = {},
    onPrivacy: () -> Unit = {},
    showPrivacyOptions: Boolean = false,
    onPrivacyOptions: () -> Unit = {},
    onFeedback: () -> Unit = {},
    onShareApp: () -> Unit = {},
    onRateApp: () -> Unit = {},
    showWidgetPin: Boolean = false,
    onWidgetPin: () -> Unit = {},
) {
    val gk = MaterialTheme.gharColors
    val context = LocalContext.current
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(gk.hero, gk.heroVariant))).statusBarsPadding(),
    ) {
        Text(
            stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineMedium,
            color = gk.onHero,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
        )
        // Pro is only pitched as "everything + no ads" while ads are still on for this user.
        ProHeroCard(isPro = isPro, includesNoAds = removeAds != null, onClick = onUpgrade)
        if (removeAds != null) RemoveAdsRow(removeAds, onRemoveAds)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = onRestorePurchases, modifier = Modifier.padding(end = 12.dp)) {
                Text(stringResource(R.string.pro_restore), style = MaterialTheme.typography.titleMedium, color = gk.lime)
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(GharShapesExtra.SheetTop)
                .background(MaterialTheme.colorScheme.surface)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SectionHeader(R.string.settings_section_data)
            SettingsGroup {
                val lastBackupLine = lastBackupAtMillis?.let {
                    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it))
                    stringResource(R.string.settings_backup_last, date)
                } ?: stringResource(R.string.settings_backup_never)
                SettingsRow(
                    Icons.Outlined.FileUpload, stringResource(R.string.backup_export_json),
                    stringResource(R.string.backup_export_json_hint) + "\n" + lastBackupLine, onClick = onBackup,
                )
                SettingsRow(Icons.Outlined.Restore, stringResource(R.string.backup_import_json), stringResource(R.string.backup_import_json_hint), onClick = onRestoreBackup)
                if (undoRestoreSavedAtMillis != null) {
                    val saved = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                        .format(java.util.Date(undoRestoreSavedAtMillis))
                    SettingsRow(
                        Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.backup_undo_title),
                        stringResource(R.string.backup_undo_hint, saved), onClick = onUndoRestore,
                    )
                }
                SettingsRow(
                    Icons.Outlined.TableChart, stringResource(R.string.backup_export_csv_pro), stringResource(R.string.backup_export_csv_hint),
                    trailing = { if (!isPro) ProBadge() }, onClick = onExportCsv,
                )
            }

            SectionHeader(R.string.settings_section_reminder)
            SettingsGroup {
                SettingsRow(
                    Icons.Outlined.Notifications, stringResource(R.string.settings_reminder),
                    reminderMinutes?.let { formatTime(context, it) } ?: stringResource(R.string.settings_reminder_off),
                    trailing = {
                        if (!isPro) {
                            ProBadge()
                        } else if (reminderMinutes != null) {
                            TextButton(onClick = onTurnOffReminder) { Text(stringResource(R.string.settings_reminder_turn_off)) }
                        }
                    },
                    onClick = onReminder,
                    actionLabel = if (isPro && reminderMinutes != null) stringResource(R.string.settings_reminder_turn_off) else null,
                    onAction = onTurnOffReminder,
                )
                if (isPro && reminderMinutes != null && reminderBlocked) {
                    SettingsRow(
                        Icons.Outlined.NotificationsOff, stringResource(R.string.settings_reminder_blocked_title),
                        stringResource(R.string.settings_reminder_blocked_hint),
                        onClick = onOpenNotificationSettings,
                        iconTint = MaterialTheme.colorScheme.error,
                    )
                }
                SettingsRow(
                    Icons.Outlined.Translate, stringResource(R.string.settings_language),
                    languageSubtitle(language),
                    onClick = onLanguage,
                )
                if (showWidgetPin) {
                    SettingsRow(
                        Icons.Outlined.Widgets, stringResource(R.string.settings_widget_pin_title),
                        stringResource(R.string.settings_widget_pin_sub), onClick = onWidgetPin,
                    )
                }
            }

            SectionHeader(R.string.settings_section_personal_bill)
            SettingsGroup {
                ProGate(
                    isPro = isPro,
                    onUpgrade = onPersonalLocked,
                    locked = {
                        SettingsRow(
                            Icons.Outlined.Edit, stringResource(R.string.settings_bill_greeting_label),
                            stringResource(R.string.settings_bill_personal_locked),
                            trailing = { ProBadge() }, onClick = onPersonalLocked,
                        )
                        SettingsRow(
                            Icons.Outlined.Edit, stringResource(R.string.settings_bill_footer_label),
                            stringResource(R.string.settings_bill_personal_locked),
                            trailing = { ProBadge() }, onClick = onPersonalLocked,
                        )
                    },
                ) {
                    Column(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PersonalField(
                            saved = billGreeting, max = BillPersonalization.GREETING_MAX,
                            label = R.string.settings_bill_greeting_label, hint = R.string.settings_bill_greeting_hint,
                            onSave = onBillGreeting,
                        )
                        PersonalField(
                            saved = billFooter, max = BillPersonalization.FOOTER_MAX,
                            label = R.string.settings_bill_footer_label, hint = R.string.settings_bill_footer_hint,
                            onSave = onBillFooter,
                        )
                        Text(
                            stringResource(R.string.settings_bill_personal_helper),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionHeader(R.string.settings_section_appearance)
            SettingsGroup {
                SettingsRow(Icons.Outlined.Palette, stringResource(R.string.settings_theme), stringResource(themeMode.label()), onClick = onTheme)
                SettingsRow(Icons.Outlined.ViewWeek, stringResource(R.string.settings_week_start), stringResource(weekStart.label()), onClick = onWeekStart)
                SettingsRow(
                    Icons.Outlined.ColorLens, stringResource(R.string.settings_dynamic_color),
                    if (dynamicSupported) null else stringResource(R.string.settings_dynamic_color_unsupported),
                    trailing = {
                        Switch(checked = dynamicColor && dynamicSupported, onCheckedChange = null, enabled = dynamicSupported)
                    },
                    checked = dynamicColor && dynamicSupported,
                    onCheckedChange = onDynamicColor,
                    enabled = dynamicSupported,
                )
            }

            SectionHeader(R.string.settings_section_about)
            SettingsGroup {
                SettingsRow(Icons.Outlined.Info, stringResource(R.string.settings_version), BuildConfig.VERSION_NAME)
                SettingsRow(Icons.Outlined.PrivacyTip, stringResource(R.string.settings_privacy_policy), null, onClick = onPrivacy)
                if (showPrivacyOptions) {
                    SettingsRow(
                        Icons.Outlined.PrivacyTip, stringResource(R.string.settings_privacy_options),
                        stringResource(R.string.settings_privacy_options_hint), onClick = onPrivacyOptions,
                    )
                }
                SettingsRow(Icons.Outlined.Mail, stringResource(R.string.settings_feedback), stringResource(R.string.support_email), onClick = onFeedback)
                SettingsRow(
                    Icons.Outlined.Share, stringResource(R.string.settings_share_app),
                    stringResource(R.string.settings_share_app_sub), onClick = onShareApp,
                )
                SettingsRow(
                    Icons.Outlined.Star, stringResource(R.string.settings_rate_app),
                    stringResource(R.string.settings_rate_app_sub), onClick = onRateApp,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** One optional single-line text field, capped at [max]; saves on every edit (blank clears it). */
@Composable
private fun PersonalField(saved: String?, max: Int, label: Int, hint: Int, onSave: (String) -> Unit) {
    var edited by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = edited ?: saved.orEmpty()
    OutlinedTextField(
        value = shown,
        onValueChange = { raw ->
            val v = raw.replace('\n', ' ').take(max)
            edited = v
            onSave(v)
        },
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(hint)) },
        supportingText = { Text("${shown.length}/$max") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Upgrade to Pro hero card; shows the active state (not clickable) once Pro is owned. */
@Composable
private fun ProHeroCard(isPro: Boolean, includesNoAds: Boolean, onClick: () -> Unit) {
    val gk = MaterialTheme.gharColors
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(GharShapesExtra.Card)
            .background(gk.onHero.copy(alpha = 0.10f))
            .then(if (isPro) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(56.dp).clip(BadgeShape).background(gk.lime), contentAlignment = Alignment.Center) {
            Icon(CrownIcon, contentDescription = null, tint = gk.onLime, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (isPro) R.string.pro_active else R.string.upgrade_to_pro),
                style = MaterialTheme.typography.titleLarge, color = gk.onHero,
            )
            Text(
                stringResource(
                    when {
                        isPro -> R.string.settings_pro_active_subtitle
                        includesNoAds -> R.string.settings_pro_hero_subtitle_no_ads
                        else -> R.string.settings_pro_hero_subtitle
                    },
                ),
                style = MaterialTheme.typography.bodyMedium, color = gk.onHeroVariant,
            )
        }
        if (!isPro) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = gk.onHero)
    }
}

/** What the Settings "Remove ads" row shows; null means the row is hidden. */
internal sealed interface RemoveAdsOffer {
    data class Price(val price: String) : RemoveAdsOffer
    data object Loading : RemoveAdsOffer
    data object Unavailable : RemoveAdsOffer
    data object Pending : RemoveAdsOffer
}

/**
 * The row is only offered in the ads-shipping build, and only while ads are still on: Pro buyers and
 * Remove-ads buyers never see it. Prices come from Play only.
 */
internal fun removeAdsOffer(
    isPro: Boolean,
    hasRemoveAds: Boolean,
    price: String?,
    pending: Boolean,
    unavailable: Boolean,
    adsShipping: Boolean = BuildConfig.ADS_SHIPPING,
): RemoveAdsOffer? = when {
    !adsShipping || isPro || hasRemoveAds -> null
    pending -> RemoveAdsOffer.Pending
    price != null -> RemoveAdsOffer.Price(price)
    unavailable -> RemoveAdsOffer.Unavailable
    else -> RemoveAdsOffer.Loading
}

/** Secondary offer under the Pro card: ads off only, and says so. */
@Composable
private fun RemoveAdsRow(offer: RemoveAdsOffer, onClick: () -> Unit) {
    val gk = MaterialTheme.gharColors
    val enabled = offer is RemoveAdsOffer.Price
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(GharShapesExtra.Card)
            .background(gk.onHero.copy(alpha = 0.06f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when (offer) {
                    is RemoveAdsOffer.Price -> stringResource(R.string.remove_ads_buy, offer.price)
                    RemoveAdsOffer.Loading -> stringResource(R.string.pro_loading)
                    RemoveAdsOffer.Unavailable -> stringResource(R.string.remove_ads_unavailable)
                    RemoveAdsOffer.Pending -> stringResource(R.string.remove_ads_pending)
                },
                style = MaterialTheme.typography.titleMedium, color = gk.onHero,
            )
            Text(
                stringResource(R.string.remove_ads_note),
                style = MaterialTheme.typography.bodyMedium, color = gk.onHeroVariant,
            )
        }
        if (enabled) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = gk.onHero)
    }
}

/** Rounded card group: the rows inside share the outer corners and are separated by a thin gap. */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    iconTint: Color? = null,
    /** Non-null makes the whole row one toggleable (switch) element; the trailing Switch is then display-only. */
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    /** A button inside a clickable row is merged away, so TalkBack reaches it as a custom action on the row. */
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val clickModifier = when {
        checked != null && onCheckedChange != null ->
            Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier.fillMaxWidth().background(cs.surfaceContainerHigh)
            .then(clickModifier)
            .then(
                if (actionLabel != null) {
                    Modifier.semantics { customActions = listOf(CustomAccessibilityAction(actionLabel) { onAction(); true }) }
                } else {
                    Modifier
                },
            )
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = iconTint ?: cs.onSurface, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SectionHeader(titleRes: Int) {
    Text(
        stringResource(titleRes).uppercase(java.util.Locale.getDefault()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun ChoiceDialog(title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Column { content() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A dialog choice row: one radio-button element, at least 48 dp tall. */
private fun Modifier.fillMaxWidthSelectable(selected: Boolean, onClick: () -> Unit): Modifier =
    fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 12.dp)

@Composable
internal fun LanguageDialog(current: AppLanguage, onDismiss: () -> Unit, onChoose: (AppLanguage) -> Unit) {
    ChoiceDialog(title = R.string.settings_language, onDismiss = onDismiss) {
        AppLanguage.entries.forEach { choice ->
            Row(
                Modifier.fillMaxWidthSelectable(choice == current) { onChoose(choice) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = choice == current, onClick = null)
                Text(
                    stringResource(choice.optionLabel()),
                    Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun languageSubtitle(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> {
        val phone = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        stringResource(R.string.settings_language_system, phone.getDisplayLanguage(phone))
    }
    else -> stringResource(R.string.settings_language_pinned, stringResource(language.optionLabel()))
}

private fun AppLanguage.optionLabel(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system_option
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.HINDI -> R.string.settings_language_hindi
}

private fun WeekStart.label(): Int = when (this) {
    WeekStart.SYSTEM -> R.string.settings_week_start_system
    WeekStart.SUNDAY -> R.string.settings_week_start_sunday
    WeekStart.MONDAY -> R.string.settings_week_start_monday
}

private fun ThemeMode.label(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun formatTime(context: Context, minutesOfDay: Int): String =
    android.text.format.DateFormat.getTimeFormat(context).format(
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(java.util.Calendar.MINUTE, minutesOfDay % 60)
        }.time,
    )

private fun backupFileName(extension: String): String {
    val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    return "backup-$date.$extension"
}

/** Opens the share sheet with the Play Store pitch. Toasts on failure; [onShared] runs only on success. */
internal fun Context.shareApp(onShared: () -> Unit) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_share_app_text))
    }
    try {
        startActivity(Intent.createChooser(send, getString(R.string.settings_share_app_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        onShared()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.settings_share_app_failed, Toast.LENGTH_SHORT).show()
    }
}

/** Opens the notification settings that match what is blocked; falls back to app details, then a Toast. */
private fun Context.openNotificationSettings() {
    val newTask = if (findActivity() == null) Intent.FLAG_ACTIVITY_NEW_TASK else 0
    for (intent in listOf(NotificationSettingsIntent.build(this), NotificationSettingsIntent.appDetails(this))) {
        try {
            startActivity(intent.addFlags(newTask))
            return
        } catch (_: ActivityNotFoundException) {
            // Try the next screen.
        }
    }
    Toast.makeText(this, R.string.settings_notification_settings_unavailable, Toast.LENGTH_LONG).show()
}

private fun Context.openLink(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser / mail app installed: nothing sensible to do.
    }
}

/** Restore confirmation: what the chosen file holds, then the existing replace and 24-hour undo warning. */
@Composable
internal fun ImportConfirmDialog(summary: BackupSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val counts = stringResource(
        R.string.backup_import_summary,
        pluralStringResource(R.plurals.backup_import_summary_providers, summary.providers, summary.providers),
        pluralStringResource(R.plurals.backup_import_summary_days, summary.markedDays, summary.markedDays),
    )
    val date = summary.exportedAt?.let {
        stringResource(
            R.string.backup_import_summary_date,
            java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it)),
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_import_confirm_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(counts)
                if (date != null) Text(date)
                Text(stringResource(R.string.backup_import_confirm_message))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_import_confirm_action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The snackbar text for each reason a restore can be rejected. */
@androidx.annotation.StringRes
internal fun importRejectedMessageRes(reason: BackupRejectReason): Int = when (reason) {
    BackupRejectReason.NOT_BACKUP -> R.string.backup_import_invalid
    BackupRejectReason.NEWER_VERSION -> R.string.backup_import_newer
    BackupRejectReason.INVALID_DATA -> R.string.backup_import_corrupt
    BackupRejectReason.TOO_LARGE -> R.string.backup_import_too_large
}

/** Resolves [SettingsEvent]s to localized text. */
@Composable
private fun rememberEventMessages(): (SettingsEvent) -> String {
    val exported = stringResource(R.string.backup_exported_generic)
    val exportFailed = stringResource(R.string.backup_export_failed)
    val imported = stringResource(R.string.backup_imported_generic)
    val rejected = BackupRejectReason.entries.associateWith { stringResource(importRejectedMessageRes(it)) }
    val importFailed = stringResource(R.string.backup_import_failed)
    val importedNoUndo = stringResource(R.string.backup_imported_no_undo)
    val undoDone = stringResource(R.string.backup_undo_done)
    val undoUnavailable = stringResource(R.string.backup_undo_unavailable)
    val undoFailed = stringResource(R.string.backup_undo_failed)
    val restoreChecked = stringResource(R.string.restore_checked)
    val restoreFailed = stringResource(R.string.restore_failed)
    return { event ->
        when (event) {
            is SettingsEvent.Exported -> exported
            SettingsEvent.ExportFailed -> exportFailed
            is SettingsEvent.Imported -> imported
            is SettingsEvent.ImportRejected -> rejected.getValue(event.reason)
            SettingsEvent.ImportFailed -> importFailed
            is SettingsEvent.ImportedWithoutUndo -> importedNoUndo
            is SettingsEvent.UndoRestored -> undoDone
            SettingsEvent.UndoUnavailable -> undoUnavailable
            SettingsEvent.UndoFailed -> undoFailed
            SettingsEvent.RestoreChecked -> restoreChecked
            SettingsEvent.RestoreFailed -> restoreFailed
        }
    }
}
