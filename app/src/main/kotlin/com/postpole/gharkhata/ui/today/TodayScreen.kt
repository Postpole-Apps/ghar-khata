package com.postpole.gharkhata.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Remove
import com.postpole.gharkhata.ui.pro.CrownIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.CalendarWeek
import com.postpole.gharkhata.domain.PrevBillsCue
import com.postpole.gharkhata.ui.month.BillTextFormatter
import com.postpole.gharkhata.ui.month.DayMarkSheet
import com.postpole.gharkhata.ui.pro.ProReason
import com.postpole.gharkhata.ui.pro.ProSheet
import com.postpole.gharkhata.ui.provider.PILL_HEIGHT
import com.postpole.gharkhata.ui.provider.PillButton
import com.postpole.gharkhata.ui.provider.ProviderAvatar
import com.postpole.gharkhata.ui.provider.icon
import com.postpole.gharkhata.ui.provider.labelRes
import com.postpole.gharkhata.ui.provider.scheduleLabel
import com.postpole.gharkhata.ui.provider.stepQty
import com.postpole.gharkhata.ui.theme.GharNumerals
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import com.postpole.gharkhata.ui.theme.gharColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L

/** Start destination: one date and the household's marks for it. */
@Composable
fun TodayScreen(
    onAddProvider: () -> Unit,
    onPreset: (ProviderType) -> Unit,
    onOpenBills: () -> Unit,
    onOpenProvider: (Long) -> Unit = {},
    onOpenProviderMonth: (Long, Int) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPro by remember { mutableStateOf<ProReason?>(null) }
    val pendingUndo by viewModel.pendingUndo.collectAsStateWithLifecycle()
    val pendingAwayUndo by viewModel.pendingAwayUndo.collectAsStateWithLifecycle()
    val pendingUsualUndo by viewModel.pendingUsualUndo.collectAsStateWithLifecycle()
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.recordTodayOpened() }
    TodayContent(
        state = state,
        firstDay = CalendarWeek.firstDay(weekStart, Locale.getDefault()),
        onSelectDate = viewModel::selectDate,
        onCycle = viewModel::cycleStatus,
        onSetQty = viewModel::setQty,
        onReset = viewModel::reset,
        onAddExtra = viewModel::addExtra,
        onAddProvider = { if (state.canAddProvider) onAddProvider() else showPro = ProReason.PROVIDER_LIMIT },
        onPreset = onPreset,
        onOpenPro = { showPro = ProReason.GENERAL },
        onOpenBills = onOpenBills,
        onOpenProvider = onOpenProvider,
        onOpenProviderMonth = onOpenProviderMonth,
        onOpenSettings = onOpenSettings,
        onDismissBackupNudge = viewModel::dismissBackupNudge,
        pendingUndo = pendingUndo,
        onUndo = viewModel::undoLast,
        onClearUndo = viewModel::clearUndo,
        pendingAwayUndo = pendingAwayUndo,
        onPreviewAway = viewModel::previewAway,
        onApplyAway = viewModel::applyAway,
        onUndoAway = viewModel::undoAway,
        onClearAwayUndo = viewModel::clearAwayUndo,
        pendingUsualUndo = pendingUsualUndo,
        onMarkAllUsual = viewModel::markAllUsual,
        onUndoAllUsual = viewModel::undoAllUsual,
        onClearUsualUndo = viewModel::clearUsualUndo,
        onDismissCatchUp = viewModel::dismissCatchUp,
        onSaveYesterday = viewModel::saveYesterday,
    )
    showPro?.let { ProSheet(onDismiss = { showPro = null }, reason = it) }
}

/** Stateless Today (also used by the screenshot tests). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayContent(
    state: TodayState,
    firstDay: DayOfWeek = DayOfWeek.MONDAY,
    onSelectDate: (Long) -> Unit,
    onCycle: (TodayRow) -> Unit,
    onSetQty: (TodayRow, Double, String?) -> Unit,
    onReset: (TodayRow) -> Unit,
    onAddExtra: (ProviderEntity) -> Unit,
    onAddProvider: () -> Unit,
    onPreset: (ProviderType) -> Unit,
    onOpenPro: () -> Unit,
    onOpenBills: () -> Unit = {},
    onOpenProvider: (Long) -> Unit = {},
    onOpenProviderMonth: (Long, Int) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    onDismissBackupNudge: () -> Unit = {},
    pendingUndo: UndoableMark? = null,
    onUndo: () -> Unit = {},
    onClearUndo: () -> Unit = {},
    pendingAwayUndo: List<Pair<Long, Long>> = emptyList(),
    onPreviewAway: suspend (Long, Long, Set<Long>) -> AwayPreview = { _, _, _ -> AwayPreview.Ready(0, false) },
    onApplyAway: (Long, Long, Set<Long>) -> Unit = { _, _, _ -> },
    onUndoAway: () -> Unit = {},
    onClearAwayUndo: () -> Unit = {},
    pendingUsualUndo: List<DayMarkEntity> = emptyList(),
    onMarkAllUsual: () -> Unit = {},
    onUndoAllUsual: () -> Unit = {},
    onClearUsualUndo: () -> Unit = {},
    onDismissCatchUp: () -> Unit = {},
    onSaveYesterday: (ProviderEntity, DayStatus, Double?, String?) -> Unit = { _, _, _, _ -> },
) {
    val gk = MaterialTheme.gharColors
    val snackbarHostState = remember { SnackbarHostState() }
    val awayUndoLabelFor = stringResource(R.string.today_undo_action)
    val usualMessage = stringResource(R.string.today_undo_all_usual, pendingUsualUndo.size)
    val currentOnUndoUsual by rememberUpdatedState(onUndoAllUsual)
    val currentOnClearUsual by rememberUpdatedState(onClearUsualUndo)
    LaunchedEffect(pendingUsualUndo) {
        if (pendingUsualUndo.isNotEmpty()) {
            val result = snackbarHostState.showSnackbar(
                message = usualMessage,
                actionLabel = awayUndoLabelFor,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            when (result) {
                SnackbarResult.ActionPerformed -> currentOnUndoUsual()
                SnackbarResult.Dismissed -> currentOnClearUsual()
            }
        }
    }
    val awayCount = pendingAwayUndo.size
    val awayMessage = pluralStringResource(R.plurals.today_away_done, awayCount, awayCount)
    val awayUndoLabel = stringResource(R.string.today_undo_action)
    val currentOnUndoAway by rememberUpdatedState(onUndoAway)
    val currentOnClearAway by rememberUpdatedState(onClearAwayUndo)
    LaunchedEffect(pendingAwayUndo) {
        if (pendingAwayUndo.isNotEmpty()) {
            val result = snackbarHostState.showSnackbar(
                message = awayMessage,
                actionLabel = awayUndoLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            when (result) {
                SnackbarResult.ActionPerformed -> currentOnUndoAway()
                SnackbarResult.Dismissed -> currentOnClearAway()
            }
        }
    }
    var showAway by rememberSaveable { mutableStateOf(false) }
    // Rows are looked up so a per-unit PRESENT reads "Delivered", the same as the chip.
    val undoMessage = pendingUndo?.let { undoMessage(it, state.rows.firstOrNull { r -> r.provider.id == it.providerId }?.provider) }
    val undoLabel = stringResource(R.string.today_undo_action)
    val currentOnUndo by rememberUpdatedState(onUndo)
    val currentOnClear by rememberUpdatedState(onClearUndo)
    // Re-keyed on every new pending change: the old snackbar is cancelled and replaced. Going back to null
    // (undone, or the date changed) cancels it too.
    LaunchedEffect(pendingUndo) {
        if (pendingUndo != null && undoMessage != null) {
            val result = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            when (result) {
                SnackbarResult.ActionPerformed -> currentOnUndo()
                SnackbarResult.Dismissed -> currentOnClear()
            }
        }
    }

    var qtyRowId by rememberSaveable { mutableStateOf<Long?>(null) }
    val qtyRow = state.rows.firstOrNull { it.provider.id == qtyRowId }
    var showPicker by remember { mutableStateOf(false) }
    var showExtra by remember { mutableStateOf(false) }
    var fixProviderId by remember { mutableStateOf<Long?>(null) }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(gk.hero, gk.heroVariant)))
            .statusBarsPadding(),
    ) {
        TopRow(
            canAddExtra = state.extraCandidates.isNotEmpty(),
            onOpenPro = onOpenPro,
            onAddExtra = { showExtra = true },
            canMarkAway = state.activeCount > 0,
            onMarkAway = { showAway = true },
            canMarkAllUsual = state.changes > 0,
            onMarkAllUsual = onMarkAllUsual,
        )
        if (state.noProviders) {
            EmptyHero(state)
            PresetSheet(onPreset)
        } else {
            Hero(state, firstDay, onSelectDate, onPickDate = { showPicker = true }, onOpenBills = onOpenBills, onOpenProviderMonth = onOpenProviderMonth)
            Sheet(
                state, onCycle, onEditQty = { qtyRowId = it.provider.id }, onAddProvider = onAddProvider, onOpenProvider = onOpenProvider,
                onOpenSettings = onOpenSettings, onDismissBackupNudge = onDismissBackupNudge,
                onFixCatchUp = { fixProviderId = state.catchUp.firstOrNull()?.id },
                onDismissCatchUp = onDismissCatchUp,
            )
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
        snackbar = { data -> UndoSnackbar(data) },
    )
    }

    if (showPicker) {
        val today = state.todayEpochDay
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.epochDay * MILLIS_PER_DAY,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) <= today
                override fun isSelectableYear(year: Int) = year <= LocalDate.ofEpochDay(today).year
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onSelectDate(Math.floorDiv(it, MILLIS_PER_DAY)) }
                    showPicker = false
                }) { Text(stringResource(R.string.provider_ok)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showAway) {
        AwayFlow(
            todayEpochDay = state.todayEpochDay,
            providers = state.activeProviders,
            preview = onPreviewAway,
            onApply = onApplyAway,
            onDismiss = { showAway = false },
        )
    }

    // The existing day mark sheet, for the first affected provider and yesterday. Closes once that provider is marked.
    state.catchUp.firstOrNull { it.id == fixProviderId }?.let { provider ->
        DayMarkSheet(
            provider = provider,
            epochDay = state.todayEpochDay - 1,
            mark = null,
            onSave = { status, qty, note -> onSaveYesterday(provider, status, qty, note); fixProviderId = null },
            onReset = { fixProviderId = null },
            onDismiss = { fixProviderId = null },
        )
    }

    qtyRow?.let { row ->
        QtyDialog(
            row = row,
            onDismiss = { qtyRowId = null },
            onSave = { qty, note -> onSetQty(row, qty, note); qtyRowId = null },
            onReset = { onReset(row); qtyRowId = null },
        )
    }

    if (showExtra) {
        AlertDialog(
            onDismissRequest = { showExtra = false },
            title = { Text(stringResource(R.string.today_extra_title)) },
            text = {
                Column {
                    state.extraCandidates.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { onAddExtra(p); showExtra = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ProviderAvatar(
                                p.type,
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer,
                                size = 40.dp,
                            )
                            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showExtra = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Status first, then the provider, so a long name never pushes the status out. */
@Composable
private fun undoMessage(undo: UndoableMark, provider: ProviderEntity?): String {
    val newStatus = undo.newStatus ?: return stringResource(R.string.today_undo_reset, undo.providerName)
    val status = when (newStatus) {
        DayStatus.ABSENT -> stringResource(R.string.status_absent)
        DayStatus.HALF -> stringResource(R.string.status_half)
        DayStatus.EXTRA -> stringResource(R.string.status_extra)
        DayStatus.PRESENT ->
            if (provider?.billingMode == BillingMode.PER_UNIT) stringResource(R.string.status_delivered)
            else stringResource(R.string.status_present)
    }
    return stringResource(R.string.today_undo_marked, status, undo.providerName)
}

/** Default M3 snackbar colours and shape; only the message is capped and the dismiss icon described. */
@Composable
private fun UndoSnackbar(data: SnackbarData) {
    val dismissCd = stringResource(R.string.today_undo_dismiss_cd)
    Snackbar(
        action = {
            data.visuals.actionLabel?.let { label ->
                TextButton(
                    onClick = data::performAction,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
                ) { Text(label) }
            }
        },
        dismissAction = {
            IconButton(onClick = data::dismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Close, contentDescription = dismissCd)
            }
        },
        dismissActionContentColor = SnackbarDefaults.dismissActionContentColor,
    ) {
        Text(data.visuals.message, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TopRow(
    canAddExtra: Boolean,
    onOpenPro: () -> Unit,
    onAddExtra: () -> Unit,
    canMarkAway: Boolean,
    onMarkAway: () -> Unit,
    canMarkAllUsual: Boolean,
    onMarkAllUsual: () -> Unit,
) {
    val gk = MaterialTheme.gharColors
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(gk.lime), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Home, contentDescription = null, tint = gk.onLime, modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = gk.onHero,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onOpenPro) {
            Icon(CrownIcon, contentDescription = stringResource(R.string.nav_pro), tint = gk.saffron)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.today_more), tint = gk.onHero)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.today_add_extra)) },
                    enabled = canAddExtra,
                    onClick = { menu = false; onAddExtra() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.today_away)) },
                    enabled = canMarkAway,
                    onClick = { menu = false; onMarkAway() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.today_mark_all_usual)) },
                    enabled = canMarkAllUsual,
                    onClick = { menu = false; onMarkAllUsual() },
                )
            }
        }
    }
}

@Composable
internal fun dateLabel(epochDay: Long, todayEpochDay: Long): String {
    val d = LocalDate.ofEpochDay(epochDay)
    val text = d.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())).uppercase(Locale.getDefault())
    return when (epochDay) {
        todayEpochDay -> stringResource(R.string.today_label_today, text)
        todayEpochDay - 1 -> stringResource(R.string.today_label_yesterday, text)
        else -> text
    }
}

@Composable
private fun Hero(state: TodayState, firstDay: DayOfWeek, onSelectDate: (Long) -> Unit, onPickDate: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenProviderMonth: (Long, Int) -> Unit,
) {
    val gk = MaterialTheme.gharColors
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DayStrip(state, firstDay, onSelectDate)
        val pickDesc = stringResource(R.string.today_pick_date)
        Text(
            dateLabel(state.epochDay, state.todayEpochDay),
            style = MaterialTheme.typography.labelLarge,
            color = gk.onHeroVariant,
            modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp)
                .clickable(onClickLabel = pickDesc, role = Role.Button, onClick = onPickDate),
        )
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            val total = state.rows.size
            Text("$total", style = GharNumerals.XL, color = gk.lime)
            Text(
                stringResource(R.string.today_of_marked, total),
                style = MaterialTheme.typography.headlineMedium,
                color = gk.onHeroVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
        }
        // FlowRow: at large font scales on narrow screens the bills chip drops to its own line instead of being squeezed.
        FlowRow(
            Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.height(PILL_HEIGHT).clip(CircleShape).background(gk.onHero.copy(alpha = 0.10f)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(gk.saffron))
                Text(
                    pluralStringResource(R.plurals.today_changes, state.changes, state.changes),
                    style = MaterialTheme.typography.labelLarge,
                    color = gk.onHero,
                )
            }
            val cue = state.prevBills
            if (cue != null) PrevBillsChip(cue, onOpenBills, onOpenProviderMonth)
            else NextBillsChip(state.todayEpochDay, onOpenBills)
        }
        Text(
            stringResource(R.string.today_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = gk.onHeroVariant,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 20.dp),
        )
    }
}

/**
 * Saffron "bills are ready" (days 1–5) / "still due" chip: earlier months still have something due. Names the provider (one)
 * or counts them (several), never a rupee total. Replaces [NextBillsChip] in the hero row.
 */
@Composable
private fun PrevBillsChip(
    cue: PrevBillsCue,
    onOpenBills: () -> Unit,
    onOpenProviderMonth: (Long, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gk = MaterialTheme.gharColors
    val month = BillTextFormatter.monthShort(cue.previousMonth, Locale.getDefault())
    val single = cue.providers.singleOrNull()
    val label: String
    val desc: String
    if (single != null) {
        label = stringResource(if (cue.stillDue) R.string.today_prev_bills_one_open else R.string.today_prev_bills_one, single.name, month)
        desc = stringResource(if (cue.stillDue) R.string.today_prev_bills_cd_one_open else R.string.today_prev_bills_cd_one, single.name, month)
    } else {
        label = stringResource(if (cue.stillDue) R.string.today_prev_bills_many_open else R.string.today_prev_bills_many, cue.providers.size, month)
        desc = stringResource(if (cue.stillDue) R.string.today_prev_bills_cd_many_open else R.string.today_prev_bills_cd_many, cue.providers.size, month)
    }
    // The pill is 32 dp tall (grows when text wraps); the clickable box keeps a 48 dp touch target.
    Box(
        modifier.minimumInteractiveComponentSize().semantics { contentDescription = desc }
            .clickable(role = Role.Button) {
                if (single != null) onOpenProviderMonth(single.id, cue.previousYearMonth) else onOpenBills()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = PILL_HEIGHT).clip(RoundedCornerShape(50)).background(gk.saffronContainer)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.CalendarMonth, contentDescription = null, tint = gk.onSaffronContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = gk.onSaffronContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Lime "Next bills · 1 Dec" chip: bills close at month end, so the next ones are due on the 1st. Opens Providers. */
@Composable
private fun NextBillsChip(todayEpochDay: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val gk = MaterialTheme.gharColors
    val next = LocalDate.ofEpochDay(todayEpochDay).plusMonths(1).withDayOfMonth(1)
    val date = next.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    val desc = stringResource(R.string.today_next_bills_desc, date)
    // The pill is 32 dp tall; the clickable box around it keeps a 48 dp touch target.
    Box(
        modifier.minimumInteractiveComponentSize().semantics { contentDescription = desc }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = PILL_HEIGHT).clip(RoundedCornerShape(50)).background(gk.lime)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = gk.onLime, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.today_next_bills, date),
                style = MaterialTheme.typography.labelLarge,
                color = gk.onLime,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** Seven-day strip starting on [firstDay], for the week containing the selected day. Future days are disabled. */
@Composable
internal fun DayStrip(state: TodayState, firstDay: DayOfWeek, onSelectDate: (Long) -> Unit) {
    val gk = MaterialTheme.gharColors
    val weekStartDay = CalendarWeek.startOfWeek(state.epochDay, firstDay)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0..6).forEach { i ->
            val day = weekStartDay + i
            val date = LocalDate.ofEpochDay(day)
            val isSel = day == state.epochDay
            val enabled = day <= state.todayEpochDay
            val name = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            val fg = if (isSel) gk.onLime else gk.onHero
            Column(
                Modifier.weight(1f).heightIn(min = 88.dp).clip(RoundedCornerShape(50))
                    .then(
                        if (isSel) Modifier.background(gk.lime)
                        else if (enabled) Modifier.background(gk.onHero.copy(alpha = 0.10f))
                        else Modifier.border(1.dp, gk.onHero.copy(alpha = 0.16f), RoundedCornerShape(50)),
                    )
                    .clickable(enabled = enabled, role = Role.Button) { onSelectDate(day) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                val alpha = if (enabled) 1f else 0.45f
                Text(name, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = alpha))
                Text(date.dayOfMonth.toString(), style = GharNumerals.S, color = fg.copy(alpha = alpha))
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    if (enabled) {
                        Box(
                            Modifier.size(16.dp).clip(CircleShape).background(if (isSel) gk.hero else gk.onHero.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Check, contentDescription = null,
                                tint = if (isSel) gk.lime else gk.lime, modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Sheet(
    state: TodayState,
    onCycle: (TodayRow) -> Unit,
    onEditQty: (TodayRow) -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBackupNudge: () -> Unit,
    onFixCatchUp: () -> Unit,
    onDismissCatchUp: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().clip(GharShapesExtra.SheetTop).background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (state.epochDay == state.todayEpochDay) {
                    stringResource(R.string.today_scheduled_today, state.rows.size)
                } else {
                    stringResource(R.string.today_scheduled_day, state.rows.size)
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                onClick = onAddProvider,
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                horizontalPadding = 16.dp,
            ) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.provider_add_title), style = MaterialTheme.typography.labelLarge)
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.catchUp.isNotEmpty()) {
                item(key = "catch-up") { CatchUpChip(state.catchUp.size, onFixCatchUp, onDismissCatchUp) }
            }
            if (state.showBackupNudge) {
                item(key = "backup-nudge") { BackupNudgeCard(onOpenSettings, onDismissBackupNudge) }
            }
            if (state.settledCount > 0 && state.rows.isNotEmpty()) {
                item(key = "settled-warning") {
                    Surface(
                        color = MaterialTheme.gharColors.saffronContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Text(
                            pluralStringResource(R.plurals.today_settled_edit_warning, state.settledCount, state.settledCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.gharColors.onSaffronContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
            if (state.rows.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.today_nothing_scheduled),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(state.rows, key = { it.provider.id }) { row ->
                val index = state.rows.indexOf(row)
                TodayRowCard(
                    row,
                    style = index % 3,
                    onCycle = { onCycle(row) },
                    onEditQty = { onEditQty(row) },
                    onOpen = { onOpenProvider(row.provider.id) },
                )
            }
        }
    }
}

private fun statusIcon(s: DayStatus): ImageVector = when (s) {
    DayStatus.ABSENT -> Icons.Filled.Close
    DayStatus.HALF -> Icons.Filled.Contrast
    else -> Icons.Filled.Check
}

@Composable
private fun statusLabel(row: TodayRow): String = when (row.status) {
    DayStatus.ABSENT -> stringResource(R.string.status_absent)
    DayStatus.HALF -> stringResource(R.string.status_half)
    DayStatus.EXTRA -> stringResource(R.string.status_extra)
    DayStatus.PRESENT ->
        if (row.provider.billingMode == BillingMode.PER_UNIT) stringResource(R.string.status_delivered)
        else stringResource(R.string.status_present)
}

internal fun formatQty(q: Double): String = if (q % 1.0 == 0.0) q.toLong().toString() else q.toString()

@Composable
internal fun TodayRowCard(row: TodayRow, style: Int, onCycle: () -> Unit, onEditQty: () -> Unit, onOpen: () -> Unit = {}) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    val bg: Modifier = when (style) {
        0 -> Modifier.background(
            Brush.linearGradient(listOf(gk.lime, if (gk.limeContainer.luminance() > 0.4f) gk.limeContainer else gk.limeDim)),
        )
        1 -> Modifier.background(gk.hero)
        else -> Modifier.background(cs.surfaceContainerHigh)
    }
    val fg = when (style) { 0 -> gk.onLime; 1 -> gk.onHero; else -> cs.onSurface }
    val (avatarBg, avatarFg) = when (style) {
        0 -> gk.onLime to gk.lime
        1 -> fg.copy(alpha = 0.12f) to fg
        else -> cs.primaryContainer to cs.onPrimaryContainer
    }
    val (chipBg, chipFg) = when (row.status) {
        DayStatus.ABSENT -> cs.errorContainer to cs.onErrorContainer
        DayStatus.HALF -> gk.saffronContainer to gk.onSaffronContainer
        else -> if (style == 1) gk.lime to gk.onLime else gk.hero to gk.onHero
    }
    val p = row.provider
    Row(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card).then(bg).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Only the name/rate area opens the month; the chip and qty pills keep their own click targets.
        val openDesc = stringResource(R.string.today_open_provider_cd, p.name)
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable(onClickLabel = openDesc, role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = openDesc },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        ProviderAvatar(p.type, container = avatarBg, content = avatarFg)
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.today_row_subtitle, stringResource(p.type.labelRes()), scheduleLabel(p.scheduleMask)),
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            row.note?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        }
        Column(horizontalAlignment = Alignment.End) {
            PillButton(onClick = onCycle, container = chipBg, horizontalPadding = 14.dp) {
                Icon(statusIcon(row.status), contentDescription = null, tint = chipFg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(statusLabel(row), color = chipFg, style = MaterialTheme.typography.labelLarge)
            }
            if (p.billingMode == BillingMode.PER_UNIT && row.status != DayStatus.ABSENT) {
                val qtyDesc = stringResource(R.string.today_edit_qty)
                PillButton(
                    onClick = onEditQty,
                    container = fg.copy(alpha = 0.12f),
                    horizontalPadding = 14.dp,
                ) {
                    Text("${formatQty(row.qty)} ${p.unitLabel}", color = fg, style = GharNumerals.S.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize))
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.Edit, contentDescription = qtyDesc, tint = fg, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
internal fun QtyDialog(
    row: TodayRow,
    onDismiss: () -> Unit,
    onSave: (Double, String?) -> Unit,
    onReset: () -> Unit,
    /** Draw the dialog card in place instead of in a window (window dialogs never go idle under Robolectric). */
    inline: Boolean = false,
) {
    val unit = row.provider.unitLabel
    var qty by rememberSaveable(row.provider.id) { mutableStateOf(formatQty(row.qty)) }
    var note by rememberSaveable(row.provider.id) { mutableStateOf(row.note.orEmpty()) }
    val value = com.postpole.gharkhata.domain.NumberInput.parseQty(qty)
    val title: @Composable () -> Unit = { Text(row.provider.name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    val body: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IconButton(onClick = { qty = stepQty(qty, unit, -1) }) {
                        Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.provider_qty_decrease))
                    }
                    Text("$qty $unit", style = GharNumerals.M, modifier = Modifier.padding(horizontal = 16.dp))
                    IconButton(onClick = { qty = stepQty(qty, unit, 1) }) {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.provider_qty_increase))
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.today_note)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
    }
    val confirm: @Composable () -> Unit = {
        TextButton(enabled = value != null && value > 0.0, onClick = { onSave(value ?: return@TextButton, note) }) {
            Text(stringResource(R.string.provider_save))
        }
    }
    val dismiss: @Composable () -> Unit = {
        Row {
            TextButton(onClick = onReset) { Text(stringResource(R.string.today_reset)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
    if (inline) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp).clip(GharShapesExtra.ExtraLargeIncreased)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            title()
            body()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { dismiss(); confirm() }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = title,
            text = body,
            confirmButton = confirm,
            dismissButton = dismiss,
        )
    }
}

// ---- Empty state ----------------------------------------------------------------------------------

@Composable
private fun EmptyHero(state: TodayState) {
    val gk = MaterialTheme.gharColors
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Doorstep(Modifier.padding(top = 8.dp).size(width = 320.dp, height = 170.dp))
        Text(
            dateLabel(state.epochDay, state.todayEpochDay).let { it + " " + LocalDate.ofEpochDay(state.epochDay).year },
            style = MaterialTheme.typography.labelLarge,
            color = gk.onHeroVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun Doorstep(modifier: Modifier) {
    val gk = MaterialTheme.gharColors
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val ground = h - 14.dp.toPx()
        // doorstep
        drawRoundRect(gk.onHero.copy(alpha = 0.12f), Offset(0f, ground), Size(w, 14.dp.toPx()), CornerRadius(7.dp.toPx()))
        // arch + door
        val dw = 110.dp.toPx()
        val left = (w - dw) / 2
        drawRoundRect(gk.onHero.copy(alpha = 0.14f), Offset(left - 14.dp.toPx(), 12.dp.toPx()), Size(dw + 28.dp.toPx(), ground - 12.dp.toPx()), CornerRadius(70.dp.toPx()))
        drawRoundRect(gk.lime, Offset(left, 28.dp.toPx()), Size(dw, ground - 28.dp.toPx()), CornerRadius(55.dp.toPx(), 55.dp.toPx()))
        drawRect(gk.lime, Offset(left, ground - 40.dp.toPx()), Size(dw, 40.dp.toPx()))
        drawLine(gk.limeDim, Offset(w / 2, 40.dp.toPx()), Offset(w / 2, ground), 3.dp.toPx())
        drawCircle(gk.onLime, 3.dp.toPx(), Offset(w / 2 - 12.dp.toPx(), 80.dp.toPx()))
        drawCircle(gk.onLime, 3.dp.toPx(), Offset(w / 2 + 12.dp.toPx(), 80.dp.toPx()))
        // milk jar
        val jx = left - 80.dp.toPx()
        drawRoundRect(gk.onHero.copy(alpha = 0.9f), Offset(jx, ground - 62.dp.toPx()), Size(40.dp.toPx(), 62.dp.toPx()), CornerRadius(10.dp.toPx()))
        drawRoundRect(gk.onHeroVariant, Offset(jx + 4.dp.toPx(), ground - 74.dp.toPx()), Size(32.dp.toPx(), 12.dp.toPx()), CornerRadius(6.dp.toPx()))
        // broom
        val bx = left + dw + 40.dp.toPx()
        drawLine(gk.lime, Offset(bx + 28.dp.toPx(), 20.dp.toPx()), Offset(bx + 6.dp.toPx(), ground - 34.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
        drawRoundRect(gk.limeDim, Offset(bx - 6.dp.toPx(), ground - 36.dp.toPx()), Size(30.dp.toPx(), 34.dp.toPx()), CornerRadius(8.dp.toPx()))
        // sparkle
        drawCircle(gk.lime, 5.dp.toPx(), Offset(left - 90.dp.toPx(), 50.dp.toPx()))
        drawCircle(gk.saffron, 4.dp.toPx(), Offset(bx + 36.dp.toPx(), 70.dp.toPx()))
    }
}

@Composable
private fun PresetSheet(onPreset: (ProviderType) -> Unit) {
    Column(
        Modifier.fillMaxSize().clip(GharShapesExtra.SheetTop).background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.today_empty_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.today_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        PresetCard(ProviderType.MILK, R.string.provider_type_milk, R.string.today_preset_milk, 0, onPreset)
        PresetCard(ProviderType.MAID, R.string.provider_type_maid, R.string.today_preset_maid, 1, onPreset)
        PresetCard(ProviderType.NEWSPAPER, R.string.provider_type_newspaper, R.string.today_preset_newspaper, 2, onPreset)
        PresetCard(ProviderType.COOK, R.string.provider_type_cook, R.string.today_preset_cook, 0, onPreset)
    }
}

@Composable
private fun PresetCard(type: ProviderType, title: Int, subtitle: Int, style: Int, onPreset: (ProviderType) -> Unit) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    val bg: Modifier = when (style) {
        0 -> Modifier.background(
            Brush.linearGradient(listOf(gk.lime, if (gk.limeContainer.luminance() > 0.4f) gk.limeContainer else gk.limeDim)),
        )
        1 -> Modifier.background(gk.hero)
        else -> Modifier.background(cs.surfaceContainerHigh)
    }
    val fg = when (style) { 0 -> gk.onLime; 1 -> gk.onHero; else -> cs.onSurface }
    val (avatarBg, avatarFg) = when (style) {
        0 -> gk.onLime to gk.lime
        1 -> fg.copy(alpha = 0.12f) to fg
        else -> cs.primaryContainer to cs.onPrimaryContainer
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(GharShapesExtra.Card).then(bg)
            .clickable(role = Role.Button) { onPreset(type) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProviderAvatar(type, container = avatarBg, content = avatarFg)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = fg)
            Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
        }
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = fg)
    }
}

/** "Yesterday isn't marked for N providers" with Fix now and a dismiss; wraps at large font sizes. */
@Composable
internal fun CatchUpChip(count: Int, onFix: () -> Unit, onDismiss: () -> Unit) {
    val gk = MaterialTheme.gharColors
    val dismissCd = stringResource(R.string.today_catch_up_dismiss_cd)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(gk.saffronContainer)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                pluralStringResource(R.plurals.today_catch_up, count, count),
                style = MaterialTheme.typography.bodyMedium,
                color = gk.onSaffronContainer,
            )
            TextButton(
                onClick = onFix,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = gk.onSaffronContainer),
            ) { Text(stringResource(R.string.today_catch_up_action)) }
        }
        IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Filled.Close, contentDescription = dismissCd, tint = gk.onSaffronContainer)
        }
    }
}

/** Compact, dismissible reminder to save a copy; sits on its own line of actions so they stay on-screen at large font sizes. */
@Composable
internal fun BackupNudgeCard(onBackUp: () -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cd = stringResource(R.string.today_backup_nudge_cd)
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.surfaceContainerHigh)
            .semantics { contentDescription = cd }
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Text(
            stringResource(R.string.today_backup_nudge),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurface,
            modifier = Modifier.padding(end = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.today_backup_nudge_dismiss))
            }
            TextButton(onClick = onBackUp, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.today_backup_nudge_action))
            }
        }
    }
}
