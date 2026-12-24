package com.postpole.gharkhata.ui.provider

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.postpole.gharkhata.analytics.guardedSuspend
import com.postpole.gharkhata.ui.month.HouseholdBillCardData
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.domain.Money
import com.postpole.gharkhata.pro.ProDismissMethod
import com.postpole.gharkhata.pro.ProPromptTrigger
import com.postpole.gharkhata.ui.month.BillFileFormat
import com.postpole.gharkhata.ui.month.BillPersonalizationViewModel
import com.postpole.gharkhata.ui.month.HouseholdBillCardBuilder
import com.postpole.gharkhata.ui.month.HouseholdBillTextFormatter
import com.postpole.gharkhata.ui.month.HouseholdShareResult
import com.postpole.gharkhata.ui.month.shareHouseholdFile
import com.postpole.gharkhata.ui.month.LaunchResult
import com.postpole.gharkhata.ui.month.StringSource
import com.postpole.gharkhata.ui.month.startShareSafely
import com.postpole.gharkhata.ui.month.textShareChooser
import com.postpole.gharkhata.ui.pro.ProInlineCard
import com.postpole.gharkhata.ui.pro.ProReason
import com.postpole.gharkhata.ui.pro.ProSheet
import com.postpole.gharkhata.ui.theme.GharNumerals
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import com.postpole.gharkhata.ui.theme.gharColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** Providers list: active first, then archived. Rows show this month's per-provider total only. */
@Composable
fun ProviderListScreen(
    onOpenProvider: (Long) -> Unit,
    onAddProvider: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ProviderListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPro by remember { mutableStateOf<ProReason?>(null) }
    var showCardPro by remember { mutableStateOf(false) }
    val showCard by viewModel.showCard.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    LaunchedEffect(showCard) { if (showCard) viewModel.onCardShown() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val householdFormatter = remember(context) {
        HouseholdBillTextFormatter(StringSource { id, args -> context.getString(id, *args) })
    }
    val cardBuilder = remember(context) {
        HouseholdBillCardBuilder(StringSource { id, args -> context.getString(id, *args) })
    }
    val personalization = hiltViewModel<BillPersonalizationViewModel>().personalization
        .collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val renderFailedMessage = stringResource(R.string.bill_render_failed)
    Box(Modifier.fillMaxSize()) {
    ProviderListContent(
        state = state,
        proCard = if (showCard) {
            ProCardUi(
                price = price,
                onSeePro = { viewModel.onCardCta(); showCardPro = true },
                onDismiss = viewModel::onCardDismissed,
            )
        } else {
            null
        },
        onOpenProvider = onOpenProvider,
        onAddProvider = { if (state.canAdd) onAddProvider() else showPro = ProReason.PROVIDER_LIMIT },
        onSeePro = { showPro = if (state.canAdd) ProReason.GENERAL else ProReason.PROVIDER_LIMIT },
        onOpenSettings = onOpenSettings,
        onSaveOrder = viewModel::saveOrder,
        onQueryChange = viewModel::onQueryChange,
        onClearQuery = viewModel::clearQuery,
        onRestoreProvider = { id ->
            scope.launch {
                val name = state.archived.firstOrNull { it.id == id }?.name.orEmpty()
                when (viewModel.restore(id)) {
                    RestoreResult.RESTORED ->
                        Toast.makeText(context, context.getString(R.string.provider_restored_toast, name), Toast.LENGTH_SHORT).show()
                    RestoreResult.LIMIT_REACHED -> showPro = ProReason.PROVIDER_LIMIT
                    RestoreResult.NOT_ARCHIVED -> Unit
                }
            }
        },
        onMarkLastMonthPaid = {
            scope.launch {
                val result = viewModel.markLastMonthPaid() ?: return@launch
                val count = result.providerIds.size
                snackbarHostState.currentSnackbarData?.dismiss()
                val outcome = snackbarHostState.showSnackbar(
                    message = context.resources.getQuantityString(R.plurals.providers_mark_last_month_paid_done, count, count),
                    actionLabel = context.getString(R.string.providers_mark_last_month_paid_undo),
                    duration = SnackbarDuration.Long,
                )
                if (outcome == SnackbarResult.ActionPerformed) viewModel.undoMarkLastMonthPaid(result)
            }
        },
        onShareBills = { ym ->
            scope.launch {
                val text = viewModel.buildShareText(ym, householdFormatter, personalization.value)
                if (text == null) {
                    Toast.makeText(context, R.string.household_bills_empty, Toast.LENGTH_SHORT).show()
                } else if (shareBillsText(context, text)) {
                    viewModel.onBillsShared()
                }
            }
        },
        onShareBillsFile = { ym, format ->
            scope.launch {
                // Image and PDF are Pro: free users get the existing bill image/PDF hard gate, nothing is built.
                if (!viewModel.canShareFile()) {
                    showPro = ProReason.BILL_IMAGE
                    return@launch
                }
                var failed = false
                val report: (Throwable) -> Unit = { failed = true; viewModel.onShareRenderFailed(it) }
                val card = guardedSuspend<HouseholdBillCardData?>(null, report) {
                    viewModel.buildShareCard(ym, cardBuilder, personalization.value)
                }
                if (failed) {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(renderFailedMessage)
                    return@launch
                }
                if (card == null) {
                    Toast.makeText(context, R.string.household_bills_empty, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                var actual = format
                var result = shareHouseholdFile(context, card, actual, "household-bills-$ym", report)
                if (result == HouseholdShareResult.TOO_LONG_FOR_IMAGE) {
                    Toast.makeText(context, R.string.household_image_too_long, Toast.LENGTH_LONG).show()
                    actual = BillFileFormat.PDF
                    result = shareHouseholdFile(context, card, actual, "household-bills-$ym", report)
                }
                when (result) {
                    HouseholdShareResult.SHARED ->
                        viewModel.onBillsFileShared(if (actual == BillFileFormat.IMAGE) "image_all" else "pdf_all")
                    HouseholdShareResult.RENDER_FAILED -> {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(renderFailedMessage)
                    }
                    else -> Toast.makeText(context, R.string.bill_share_failed, Toast.LENGTH_SHORT).show()
                }
            }
        },
    )
    SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
    showPro?.let { ProSheet(onDismiss = { showPro = null }, reason = it) }
    if (showCardPro) {
        ProSheet(onDismiss = { showCardPro = false }, reason = ProReason.GENERAL, attribution = ProPromptTrigger.MARKED_DAYS_MILESTONE)
    }
}

/** Plain text via the system share sheet; false (after a Toast) when nothing can handle it. */
private fun shareBillsText(context: Context, text: String): Boolean {
    val chooser = textShareChooser(text, context.getString(R.string.household_bill_share_chooser))
    return startShareSafely(context, chooser) != LaunchResult.FAILED
}

/** The automatic marked-days Pro card and what its buttons do. */
internal class ProCardUi(
    val price: String?,
    val onSeePro: () -> Unit,
    val onDismiss: (ProDismissMethod) -> Unit,
)

/** Stateless Providers list (also used by the screenshot tests). */
@Composable
internal fun ProviderListContent(
    state: ProviderListState,
    onOpenProvider: (Long) -> Unit,
    onAddProvider: () -> Unit,
    onSeePro: () -> Unit,
    onOpenSettings: () -> Unit = {},
    proCard: ProCardUi? = null,
    showArchivedInitially: Boolean = true,
    today: LocalDate = LocalDate.now(),
    onSaveOrder: (List<Long>) -> Unit = {},
    onMarkLastMonthPaid: () -> Unit = {},
    onShareBills: (Int) -> Unit = {},
    onShareBillsFile: (Int, BillFileFormat) -> Unit = { _, _ -> },
    onRestoreProvider: (Long) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onClearQuery: () -> Unit = {},
) {
    val gk = MaterialTheme.gharColors
    var showArchived by remember { mutableStateOf(showArchivedInitially) }
    var menu by remember { mutableStateOf(false) }
    var showReorder by rememberSaveable { mutableStateOf(false) }
    if (showReorder && state.active.size >= 2) {
        ReorderProvidersSheet(
            providers = state.active.map { it.provider },
            onSave = { showReorder = false; onSaveOrder(it) },
            onDismiss = { showReorder = false },
        )
    }

    var showMarkPaid by rememberSaveable { mutableStateOf(false) }
    if (showMarkPaid && state.lastMonthUnpaid.isNotEmpty()) {
        val count = state.lastMonthUnpaid.size
        AlertDialog(
            onDismissRequest = { showMarkPaid = false },
            title = { Text(stringResource(R.string.providers_mark_last_month_paid_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.providers_mark_last_month_paid_body, count, count,
                        Money.format(state.lastMonthUnpaidTotalPaise),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { showMarkPaid = false; onMarkLastMonthPaid() }) {
                    Text(stringResource(R.string.providers_mark_last_month_paid_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkPaid = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    var showShare by rememberSaveable { mutableStateOf(false) }
    if (showShare && state.active.isNotEmpty()) {
        ShareBillsSheet(
            options = listOf(ProviderListViewModel.previousYearMonth(today), today.year * 100 + today.monthValue),
            initial = ProviderListViewModel.defaultShareYearMonth(today),
            isPro = state.isPro,
            onShare = { showShare = false; onShareBills(it) },
            onShareImage = { showShare = false; onShareBillsFile(it, BillFileFormat.IMAGE) },
            onSharePdf = { showShare = false; onShareBillsFile(it, BillFileFormat.PDF) },
            onDismiss = { showShare = false },
        )
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(gk.hero, gk.heroVariant)))
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.providers_title),
                style = MaterialTheme.typography.headlineMedium,
                color = gk.onHero,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.providers_more), tint = gk.onHero)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.providers_reorder)) },
                        enabled = state.active.size >= 2,
                        onClick = { menu = false; showReorder = true },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.providers_share_bills)) },
                        enabled = state.active.isNotEmpty(),
                        onClick = { menu = false; showShare = true },
                    )
                    if (state.lastMonthUnpaid.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.providers_mark_last_month_paid)) },
                            onClick = { menu = false; showMarkPaid = true },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(if (showArchived) R.string.providers_hide_archived else R.string.providers_show_archived))
                        },
                        onClick = { showArchived = !showArchived; menu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.nav_settings)) },
                        onClick = { menu = false; onOpenSettings() },
                    )
                }
            }
        }
        if (!state.isPro) {
            FreeLimitCard(used = state.active.size, onSeePro = onSeePro)
        }
        Column(
            Modifier.padding(top = 16.dp).fillMaxSize().clip(GharShapesExtra.SheetTop)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.providers_active_header, state.active.size),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                PillButton(
                    onClick = onAddProvider,
                    container = MaterialTheme.colorScheme.surfaceContainerHigh,
                    horizontalPadding = 16.dp,
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.providers_add), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (state.showSearch) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    label = { Text(stringResource(R.string.providers_search_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (proCard != null) {
                    item(key = "pro-card") {
                        ProInlineCard(
                            price = proCard.price,
                            onSeePro = proCard.onSeePro,
                            onNotNow = { proCard.onDismiss(ProDismissMethod.NOT_NOW) },
                            onClose = { proCard.onDismiss(ProDismissMethod.CLOSE) },
                        )
                    }
                }
                if (state.showHouseholdTotal) {
                    item(key = "household-total") { HouseholdTotalCard(state) }
                }
                if (state.active.isEmpty() && (!showArchived || state.archived.isEmpty())) {
                    item(key = "empty") {
                        Column(
                            Modifier.fillMaxWidth().padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                stringResource(R.string.providers_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            PillButton(
                                onClick = onAddProvider,
                                container = MaterialTheme.colorScheme.primary,
                                horizontalPadding = 24.dp,
                            ) {
                                Icon(
                                    Icons.Outlined.PersonAdd, contentDescription = null,
                                    modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.providers_empty_add),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                }
                if (state.noMatch) {
                    item(key = "no-match") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.providers_search_no_match),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(8.dp),
                            )
                            TextButton(onClick = onClearQuery, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.providers_search_clear))
                            }
                        }
                    }
                }
                val visible = state.visibleActive
                items(visible.size, key = { visible[it].provider.id }) { i ->
                    ActiveRow(visible[i], style = i % 3, today = today, onClick = { onOpenProvider(visible[i].provider.id) })
                }
                if (showArchived && state.archived.isNotEmpty()) {
                    item(key = "archived-header") {
                        Text(
                            stringResource(R.string.providers_archived_header),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp).semantics { heading() },
                        )
                    }
                    items(state.archived, key = { "a${it.id}" }) { p ->
                        ArchivedRow(p, onClick = { onOpenProvider(p.id) }, onRestore = { onRestoreProvider(p.id) })
                    }
                }
            }
        }
    }
}

/** "This month so far" household total; one TalkBack element. Not clickable. */
@Composable
internal fun HouseholdTotalCard(state: ProviderListState) {
    val count = state.active.size
    val total = Money.format(state.householdMonthTotalPaise)
    val description = pluralStringResource(R.plurals.providers_household_total_cd, count, total, count)
    Column(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.providers_household_total_title), style = MaterialTheme.typography.titleSmall)
        Text(total, style = GharNumerals.M)
        Text(
            pluralStringResource(R.plurals.providers_household_total_count, count, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.lastMonthUnpaid.isNotEmpty()) {
            Text(
                stringResource(R.string.providers_household_last_month_unpaid, Money.format(state.lastMonthUnpaidTotalPaise)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun FreeLimitCard(used: Int, onSeePro: () -> Unit) {
    val gk = MaterialTheme.gharColors
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(GharShapesExtra.Card)
            .background(gk.onHero.copy(alpha = 0.10f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.providers_used_count, used, FREE_ACTIVE_PROVIDER_LIMIT),
            style = GharNumerals.M,
            color = if (used >= FREE_ACTIVE_PROVIDER_LIMIT) gk.lime else gk.onHero,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.providers_free_used), style = MaterialTheme.typography.titleSmall, color = gk.onHero)
            Text(stringResource(R.string.providers_free_hint), style = MaterialTheme.typography.bodySmall, color = gk.onHeroVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(FREE_ACTIVE_PROVIDER_LIMIT) { i ->
                    Box(
                        Modifier.width(28.dp).height(6.dp).clip(CircleShape)
                            .background(if (i < used) gk.lime else gk.onHero.copy(alpha = 0.2f)),
                    )
                }
            }
        }
        PillButton(onClick = onSeePro, container = gk.lime, horizontalPadding = 20.dp) {
            Text(stringResource(R.string.providers_see_pro), color = gk.onLime, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ActiveRow(row: ProviderRow, style: Int, today: LocalDate, onClick: () -> Unit) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    // 0 = lime card, 1 = hero card, 2 = neutral card (as in the mockup); text on lime is always onLime.
    val bg: Modifier = when (style) {
        // lime -> limeContainer per the v3 tokens. In dark mode limeContainer is dark olive, which would
        // sink the always-dark onLime text, so the gradient ends on limeDim there.
        0 -> Modifier.background(
            Brush.linearGradient(listOf(gk.lime, if (gk.limeContainer.luminance() > 0.4f) gk.limeContainer else gk.limeDim)),
        )
        1 -> Modifier.background(gk.hero)
        else -> Modifier.background(cs.surfaceContainerHigh)
    }
    val fg = when (style) { 0 -> gk.onLime; 1 -> gk.onHero; else -> cs.onSurface }
    val delivered = when (style) { 0 -> gk.onLime; 1 -> gk.lime; else -> cs.primary }
    val p = row.provider
    Column(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card).then(bg).clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val (avatarBg, avatarFg) = when (style) {
                0 -> gk.onLime to gk.lime
                1 -> fg.copy(alpha = 0.12f) to fg
                else -> cs.primaryContainer to cs.onPrimaryContainer
            }
            ProviderAvatar(p.type, container = avatarBg, content = avatarFg)
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = fg)
                Text(subtitle(p, rateLabel(row)), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(row.monthTotalPaise), style = GharNumerals.S, color = fg)
                Text(stringResource(R.string.providers_this_month), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = fg.copy(alpha = 0.8f))
        }
        StatusPill(row)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            monthLabel(today),
            style = MaterialTheme.typography.labelMedium,
            color = fg.copy(alpha = 0.8f),
          )
          Row(Modifier.weight(1f).height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            row.strip.forEach { day ->
                val color = when (day) {
                    StripDay.DELIVERED -> delivered
                    StripDay.ABSENT -> cs.error
                    StripDay.HALF -> gk.saffron
                    StripDay.NONE -> fg.copy(alpha = 0.18f)
                }
                Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(50)).background(color))
            }
          }
        }
    }
}

/** Settled / previous due / credit caption for one provider; wraps (never truncates) at large font scales. */
@Composable
private fun StatusPill(row: ProviderRow) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    val (text, container, content) = when {
        row.isCurrentMonthSettled ->
            Triple(stringResource(R.string.providers_status_settled), cs.primaryContainer, cs.onPrimaryContainer)
        row.previousBalancePaise > 0 ->
            Triple(
                stringResource(R.string.providers_status_prev_due, Money.format(row.previousBalancePaise)),
                gk.saffronContainer, gk.onSaffronContainer,
            )
        row.previousBalancePaise < 0 ->
            Triple(
                stringResource(R.string.providers_status_credit, Money.format(-row.previousBalancePaise)),
                cs.secondaryContainer, cs.onSecondaryContainer,
            )
        else -> return
    }
    val description = stringResource(R.string.status_cd, text)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(container).padding(horizontal = 12.dp, vertical = 4.dp)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun subtitle(p: ProviderEntity, rate: String): String {
    val type = stringResource(p.type.labelRes())
    return stringResource(R.string.providers_subtitle, type, rate, scheduleLabel(p.scheduleMask))
}

@Composable
private fun monthLabel(today: LocalDate): String =
    today.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(Locale.getDefault())

@Composable
private fun rateLabel(row: ProviderRow): String = row.ratePaise?.let {
    when (row.provider.billingMode) {
        BillingMode.MONTHLY_FIXED -> stringResource(R.string.providers_rate_monthly, Money.format(it))
        else -> stringResource(R.string.providers_rate_per_unit, Money.format(it), row.provider.unitLabel)
    }
} ?: ""

@Composable
internal fun ArchivedRow(p: ProviderEntity, onClick: () -> Unit, onRestore: () -> Unit = {}) {
    // The Restore button sits inside the clickable row, so TalkBack also gets it as a custom action on the row.
    val rowRestoreCd = stringResource(R.string.provider_restore_cd, p.name)
    Row(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { customActions = listOf(CustomAccessibilityAction(rowRestoreCd) { onRestore(); true }) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProviderAvatar(
            p.type,
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(
                p.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val type = stringResource(p.type.labelRes())
            val on = p.archivedOnEpochDay
            Text(
                if (on != null) {
                    stringResource(
                        R.string.providers_archived_on,
                        type,
                        LocalDate.ofEpochDay(on).format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())),
                    )
                } else {
                    stringResource(R.string.providers_archived_subtitle, type)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val restoreCd = stringResource(R.string.provider_restore_cd, p.name)
        TextButton(
            onClick = onRestore,
            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics { contentDescription = restoreCd },
        ) {
            Text(
                stringResource(R.string.provider_restore),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
            )
        }
    }
}
