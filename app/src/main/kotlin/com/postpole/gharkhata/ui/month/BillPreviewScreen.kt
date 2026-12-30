package com.postpole.gharkhata.ui.month

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import com.postpole.gharkhata.analytics.guardedSuspend
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.postpole.gharkhata.ui.pro.ProReason
import com.postpole.gharkhata.ui.pro.ProSheet
import com.postpole.gharkhata.ui.pro.rememberIsPro
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.domain.BillLine
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.ComparisonReason
import com.postpole.gharkhata.domain.MonthComparison
import com.postpole.gharkhata.domain.Money
import com.postpole.gharkhata.ui.provider.labelRes
import com.postpole.gharkhata.ui.theme.GharNumerals
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import com.postpole.gharkhata.ui.theme.gharColors
import com.postpole.gharkhata.ui.today.formatQty
import java.time.YearMonth
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L

/** Bill for one provider-month: line items, totals, text share (ACTION_SEND / wa.me) and Mark paid. */
@Composable
fun BillPreviewScreen(
    onBack: () -> Unit,
    viewModel: ProviderMonthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPaid by rememberSaveable { mutableStateOf(false) }
    var showPro by remember { mutableStateOf(false) }
    val isPro = rememberIsPro()
    val scope = rememberCoroutineScope()
    val provider = state.provider
    val bill = state.bill
    val comparisonShown = state.comparison != null
    LaunchedEffect(comparisonShown) { if (comparisonShown) viewModel.onComparisonShown() }
    var shareLanguage by remember { mutableStateOf(ShareLanguage.fromLocale(Locale.getDefault())) }
    val shareLocale = shareLanguage.locale
    val formatter = remember(context, shareLocale) { BillTextFormatter(localizedStrings(context, shareLocale), shareLocale) }
    val personal = rememberBillPersonalization()
    val shareText = remember(provider, bill, state.settlement, state.cells, personal, formatter) {
        if (provider != null && bill != null) {
            formatter.format(provider, bill, state.settlement, marks = state.cells.mapNotNull { it.mark }, personal = personal)
        } else {
            ""
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMessage = stringResource(R.string.bill_copied)
    val copyLabel = stringResource(R.string.bill_copy_clip_label)
    val copyDueLabel = stringResource(R.string.bill_copy_due_clip_label)
    val dueCopiedMessage = stringResource(R.string.bill_due_copied)
    val renderFailedMessage = stringResource(R.string.bill_render_failed)
    val cardBuilder = remember(context, shareLocale) { BillCardBuilder(localizedStrings(context, shareLocale), shareLocale) }
    fun shareFile(format: BillFileFormat) {
        if (!isPro) { showPro = true; return }
        if (provider == null || bill == null) return
        scope.launch {
            val result = guardedSuspend(BillShareResult.RENDER_FAILED, viewModel::onShareRenderFailed) {
                val data = cardBuilder.build(provider, bill, state.settlement, personal)
                shareBillFile(context, data, format, "bill-${provider.id}-${state.yearMonth}", viewModel::onShareRenderFailed)
            }
            when (result) {
                BillShareResult.SHARED -> viewModel.onShared(format.analytics)
                BillShareResult.NO_APP ->
                    android.widget.Toast.makeText(context, R.string.bill_share_failed, android.widget.Toast.LENGTH_SHORT).show()
                BillShareResult.RENDER_FAILED -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(renderFailedMessage)
                }
            }
        }
    }
    BillPreviewContent(
        state = state,
        isPro = isPro,
        shareLanguage = shareLanguage,
        onShareLanguageChange = { shareLanguage = it },
        onBack = onBack,
        onShareImage = { shareFile(BillFileFormat.IMAGE) },
        onSharePdf = { shareFile(BillFileFormat.PDF) },
        onShareText = { shareAsText(context, shareText); viewModel.onShared("text") },
        onCopy = {
            if (copyToClipboard(context, copyLabel, shareText)) {
                viewModel.onCopied()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(copiedMessage)
                }
            }
        },
        onCopyDue = {
            if (bill != null && copyDueToClipboard(context, copyDueLabel, bill.duePaise)) {
                viewModel.onCopied()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(dueCopiedMessage)
                }
            }
        },
        snackbarHostState = snackbarHostState,
        onShareWhatsApp = {
            BillTextFormatter.whatsAppUrl(provider?.phone, shareText)?.let {
                if (openUrl(context, it, shareText) != LaunchResult.FAILED) viewModel.onShared("whatsapp")
            }
        },
        onMarkPaid = { showPaid = true },
    )
    if (showPro) ProSheet(onDismiss = { showPro = false }, reason = ProReason.BILL_IMAGE)
    if (showPaid && provider != null && bill != null) {
        MarkPaidDialog(
            providerName = provider.name,
            yearMonth = state.yearMonthValue,
            duePaise = bill.duePaise,
            todayEpochDay = state.todayEpochDay,
            initialPaidOn = state.settlement?.paidOnEpochDay ?: state.todayEpochDay,
            initialPaidPaise = state.settlement?.paidPaise,
            initialNote = state.settlement?.note,
            onDismiss = { showPaid = false },
            onSave = { paid, on, note -> if (viewModel.markPaid(paid, on, note)) showPaid = false },
            onClear = if (state.settlement != null) ({ viewModel.clearPayment(); showPaid = false }) else null,
        )
    }
}

/** Plain text via the system share sheet. Needs no permission. */
private fun shareAsText(context: Context, text: String) {
    startShareSafely(context, textShareChooser(text, context.getString(R.string.bill_share_chooser)))
}

/** Puts [text] on the clipboard as plain text. Needs no permission. Returns false if the clipboard is unavailable. */
internal fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return false
    return try {
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        true
    } catch (_: RuntimeException) {
        false
    }
}

/** Copies just the due amount, formatted like the "Total due" row (keeps paise and a credit's minus). */
internal fun copyDueToClipboard(context: Context, label: String, duePaise: Long): Boolean =
    copyToClipboard(context, label, BillTextFormatter.money(duePaise))

/** Opens WhatsApp; if nothing handles the link, falls back to the generic share sheet with [fallbackText]. */
private fun openUrl(context: Context, url: String, fallbackText: String): LaunchResult =
    startShareSafely(
        context,
        Intent(Intent.ACTION_VIEW, Uri.parse(url)),
        textShareChooser(fallbackText, context.getString(R.string.bill_share_chooser)),
    )

/** Stateless bill preview (also used by the screenshot tests). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BillPreviewContent(
    state: MonthState,
    isPro: Boolean,
    onBack: () -> Unit,
    onShareImage: () -> Unit,
    onSharePdf: () -> Unit,
    onShareText: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onMarkPaid: () -> Unit,
    onCopy: () -> Unit = {},
    onCopyDue: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    shareLanguage: ShareLanguage = ShareLanguage.fromLocale(Locale.getDefault()),
    onShareLanguageChange: (ShareLanguage) -> Unit = {},
) {
    // Only when the choice differs from the app language is the screen re-resolved in the other language.
    val appLocale = Locale.getDefault()
    val context = LocalContext.current
    if (shareLanguage == ShareLanguage.fromLocale(appLocale)) {
        BillPreviewBody(state, isPro, appLocale, shareLanguage, onShareLanguageChange, onBack, onShareImage, onSharePdf, onShareText, onShareWhatsApp, onMarkPaid, onCopy, onCopyDue, snackbarHostState)
    } else {
        val locale = shareLanguage.locale
        val localized = remember(context, locale) { localizedContext(context, locale) }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalResources provides localized.resources,
            LocalConfiguration provides localized.resources.configuration,
        ) {
            BillPreviewBody(state, isPro, locale, shareLanguage, onShareLanguageChange, onBack, onShareImage, onSharePdf, onShareText, onShareWhatsApp, onMarkPaid, onCopy, onCopyDue, snackbarHostState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillPreviewBody(
    state: MonthState,
    isPro: Boolean,
    locale: Locale,
    shareLanguage: ShareLanguage,
    onShareLanguageChange: (ShareLanguage) -> Unit,
    onBack: () -> Unit,
    onShareImage: () -> Unit,
    onSharePdf: () -> Unit,
    onShareText: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onMarkPaid: () -> Unit,
    onCopy: () -> Unit,
    onCopyDue: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    val provider = state.provider
    val bill = state.bill
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(gk.hero, gk.heroVariant))).statusBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.month_back), tint = gk.onHero)
            }
            Text(
                stringResource(R.string.bill_title, BillTextFormatter.monthLabel(state.yearMonthValue, locale)),
                style = MaterialTheme.typography.titleLarge, color = gk.onHero,
            )
        }
        if (provider == null || bill == null) {
            if (state.loaded) Text(stringResource(R.string.month_not_found), color = gk.onHero, modifier = Modifier.padding(24.dp))
            return@Column
        }
        if (state.nothingToBill) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.bill_nothing_to_bill),
                    style = MaterialTheme.typography.bodyLarge, color = gk.onHero,
                    modifier = Modifier.testTag("bill_empty_message"),
                )
                BigButton(
                    stringResource(R.string.bill_share_text), Icons.Outlined.Share,
                    container = cs.surfaceContainerHigh, content = cs.onSurface,
                    modifier = Modifier.fillMaxWidth().testTag("bill_share_disabled"),
                    enabled = false, onClick = onShareText,
                )
            }
            return@Column
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.bill_hero_label, provider.name, stringResource(provider.type.labelRes())).uppercase(locale),
                        style = MaterialTheme.typography.labelLarge, color = gk.onHeroVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                        val copyDueCd = stringResource(R.string.bill_copy_due_cd)
                        Text(
                            Money.format(bill.duePaise), style = GharNumerals.L, color = gk.lime, maxLines = 1,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pointerInput(onCopyDue) { detectTapGestures(onLongPress = { onCopyDue() }) }
                                .semantics { customActions = listOf(CustomAccessibilityAction(copyDueCd) { onCopyDue(); true }) }
                                .wrapContentHeight(Alignment.CenterVertically),
                        )
                        IconButton(onClick = onCopyDue, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = copyDueCd, tint = gk.lime, modifier = Modifier.size(24.dp))
                        }
                    }
                    val range = state.billedRange
                    Text(
                        stringResource(
                            R.string.bill_total_due_range,
                            if (range != null) BillTextFormatter.rangeLabel(range.first, range.last, locale) + " " + state.yearMonthValue.year
                            else BillTextFormatter.monthLabel(state.yearMonthValue, locale),
                        ),
                        style = MaterialTheme.typography.bodyLarge, color = gk.onHeroVariant,
                    )
                }
                Donut(state, Modifier.size(104.dp).testTag("bill_donut"))
            }
            FlowRow(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val perUnit = provider.billingMode == BillingMode.PER_UNIT
                HeroChip(
                    stringResource(if (perUnit) R.string.bill_chip_delivered else R.string.bill_chip_present, state.deliveredDays),
                    gk.lime,
                )
                HeroChip(stringResource(R.string.bill_chip_skipped, state.absentDays), cs.error)
                if (perUnit) HeroChip(stringResource(R.string.bill_chip_qty, formatQty(state.totalQty), provider.unitLabel), null)
            }
            Spacer(Modifier.size(12.dp))
            Column(
                Modifier.fillMaxWidth().heightIn(min = 520.dp).clip(GharShapesExtra.SheetTop)
                    .background(cs.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val segments = bill.lines.filter { it.kind == BillLineKind.RATE_SEGMENT }
                segments.forEachIndexed { i, line -> SegmentCard(provider, line, first = i == 0, locale = locale) }
                if (segments.isEmpty()) {
                    Text(stringResource(R.string.bill_nothing_yet), color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                }
                bill.lines.filter { it.kind != BillLineKind.RATE_SEGMENT && it.kind != BillLineKind.PREVIOUS_BALANCE }.forEach { ExtraLine(it) }

                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AmountRow(
                        stringResource(R.string.bill_month_total, BillTextFormatter.monthName(state.yearMonthValue, locale)),
                        BillTextFormatter.money(bill.totalPaise),
                    )
                    AmountRow(stringResource(R.string.bill_previous_balance), BillTextFormatter.money(bill.previousBalancePaise))
                    AmountRow(stringResource(R.string.bill_due), BillTextFormatter.money(bill.duePaise), bold = true)
                    state.settlement?.let {
                        Text(
                            stringResource(
                                R.string.bill_paid_stamp,
                                BillTextFormatter.dateLabel(it.paidOnEpochDay, locale),
                                BillTextFormatter.money(it.paidPaise),
                            ),
                            style = MaterialTheme.typography.labelLarge, color = gk.saffron,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                state.comparison?.let { CompareCard(it, provider, state.yearMonthValue, locale) }

                Text(
                    stringResource(R.string.bill_share_header),
                    style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
                ShareLanguageSelector(shareLanguage, onShareLanguageChange)
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (BillTextFormatter.whatsAppNumber(provider.phone) != null) {
                        BigButton(
                            stringResource(R.string.bill_share_whatsapp), Icons.AutoMirrored.Outlined.Chat,
                            container = gk.hero, content = gk.lime, modifier = Modifier.weight(1.4f), onClick = onShareWhatsApp,
                        )
                    }
                    BigButton(
                        stringResource(R.string.bill_share_text), Icons.Outlined.Share,
                        container = cs.surfaceContainerHigh, content = cs.onSurface, modifier = Modifier.weight(1f), onClick = onShareText,
                    )
                    if (!(segments.isEmpty() && bill.duePaise == 0L)) {
                        val copyCd = stringResource(R.string.bill_copy_cd)
                        BigButton(
                            stringResource(R.string.bill_share_copy), Icons.Outlined.ContentCopy,
                            container = cs.surfaceContainerHigh, content = cs.onSurface,
                            modifier = Modifier.weight(1f).semantics { contentDescription = copyCd }, onClick = onCopy,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(
                        stringResource(R.string.bill_share_image), Icons.Outlined.Image,
                        container = cs.surfaceContainerHigh, content = cs.onSurface, modifier = Modifier.weight(1f), onClick = onShareImage,
                        badge = !isPro,
                    )
                    BigButton(
                        stringResource(R.string.bill_share_pdf), Icons.Outlined.PictureAsPdf,
                        container = cs.surfaceContainerHigh, content = cs.onSurface, modifier = Modifier.weight(1f), onClick = onSharePdf,
                        badge = !isPro,
                    )
                }
                BigButton(
                    stringResource(if (state.settlement != null) R.string.month_update_payment else R.string.month_mark_paid),
                    Icons.Outlined.DoneAll,
                    container = gk.lime, content = gk.onLime, modifier = Modifier.fillMaxWidth(), onClick = onMarkPaid,
                )
            }
        }
    }
    SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** Two-option language choice for this share only (not persisted, app language unchanged). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareLanguageSelector(selected: ShareLanguage, onSelect: (ShareLanguage) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.bill_share_language),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("share_language_selector")) {
            ShareLanguage.entries.forEachIndexed { i, option ->
                val name = stringResource(if (option == ShareLanguage.ENGLISH) R.string.bill_share_language_en else R.string.bill_share_language_hi)
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(i, ShareLanguage.entries.size),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("share_language_" + option.tag),
                ) { Text(name) }
            }
        }
    }
}

/** "Compared with last month": one headline and at most one line of reasons. Not a button. */
@Composable
private fun CompareCard(comparison: MonthComparison, provider: ProviderEntity, month: YearMonth, locale: Locale) {
    val cs = MaterialTheme.colorScheme
    val lastName = BillTextFormatter.monthName(month.minusMonths(1), locale)
    val delta = comparison.deltaTotalPaise
    val headline = when {
        delta > 0 -> stringResource(R.string.bill_compare_more, BillTextFormatter.money(delta), lastName)
        delta < 0 -> stringResource(R.string.bill_compare_less, BillTextFormatter.money(-delta), lastName)
        else -> stringResource(R.string.bill_compare_same, lastName)
    }
    val reasons = comparison.reasons.map {
        when (it) {
            ComparisonReason.RATE_CHANGED -> stringResource(R.string.bill_compare_reason_rate)
            ComparisonReason.QTY_UP -> stringResource(R.string.bill_compare_reason_qty_up, formatQty(comparison.deltaQuantity), provider.unitLabel)
            ComparisonReason.QTY_DOWN -> stringResource(R.string.bill_compare_reason_qty_down, formatQty(-comparison.deltaQuantity), provider.unitLabel)
            ComparisonReason.ABSENCES_UP -> stringResource(R.string.bill_compare_reason_absences_up, formatQty(comparison.deltaAbsences))
            ComparisonReason.ABSENCES_DOWN -> stringResource(R.string.bill_compare_reason_absences_down, formatQty(-comparison.deltaAbsences))
        }
    }.joinToString(" · ")
    val cd = stringResource(R.string.bill_compare_cd, lastName, if (reasons.isEmpty()) headline else "$headline. $reasons")
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(cs.surfaceContainerHigh)
            .padding(16.dp).clearAndSetSemantics { contentDescription = cd },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.bill_compare_title), style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
        Text(headline, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
        if (reasons.isNotEmpty()) Text(reasons, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
    }
}

@Composable
private fun HeroChip(text: String, dot: androidx.compose.ui.graphics.Color?) {
    val gk = MaterialTheme.gharColors
    Row(
        Modifier.heightIn(min = 32.dp).clip(CircleShape).background(gk.onHero.copy(alpha = 0.12f)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Spacer(Modifier.size(12.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = gk.onHero)
    }
}

/** Attendance donut: delivered days vs. counted days, with a red arc for skipped days. */
@Composable
private fun Donut(state: MonthState, modifier: Modifier) {
    val gk = MaterialTheme.gharColors
    val error = MaterialTheme.colorScheme.error
    val counted = state.countedDays.coerceAtLeast(1)
    val delivered = state.deliveredDays.toFloat() / counted
    val skipped = state.absentDays.toFloat() / counted
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(gk.onHero.copy(alpha = 0.12f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            drawArc(gk.lime, -90f, 360f * delivered, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            if (skipped > 0f) {
                drawArc(error, -90f + 360f * delivered, 360f * skipped, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${state.deliveredDays}", style = GharNumerals.M, color = gk.onHero)
            Text(
                stringResource(R.string.bill_donut_of_days, state.countedDays),
                style = MaterialTheme.typography.labelMedium, color = gk.onHeroVariant, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SegmentCard(provider: ProviderEntity, line: BillLine, first: Boolean, locale: Locale) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    val range = BillTextFormatter.rangeLabel(line.fromEpochDay!!, line.toEpochDay!!, locale)
    val title = when (provider.billingMode) {
        BillingMode.PER_UNIT -> stringResource(
            R.string.bill_line_segment_unit, range, "${formatQty(line.quantity)} ${provider.unitLabel}", BillTextFormatter.money(line.ratePaise),
        )
        BillingMode.PER_VISIT -> stringResource(
            R.string.bill_line_segment_visit, range, formatQty(line.quantity), BillTextFormatter.money(line.ratePaise),
        )
        BillingMode.MONTHLY_FIXED -> stringResource(
            R.string.bill_line_segment_monthly, range, formatQty(line.quantity), BillTextFormatter.money(line.ratePaise),
        )
    }
    val bg = if (first) Modifier.background(Brush.linearGradient(listOf(gk.lime, gk.limeDim))) else Modifier.background(cs.surfaceContainerHigh)
    val fg = if (first) gk.onLime else cs.onSurface
    Row(
        Modifier.fillMaxWidth().clip(GharShapesExtra.Card).then(bg).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = fg, modifier = Modifier.weight(1f))
        Text(BillTextFormatter.money(line.amountPaise), style = GharNumerals.S, color = fg, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun ExtraLine(line: BillLine) {
    val text = when (line.kind) {
        BillLineKind.ABSENCES -> stringResource(R.string.bill_line_absences)
        BillLineKind.PAID_LEAVES -> stringResource(R.string.bill_line_paid_leaves)
        BillLineKind.DEDUCTION -> stringResource(R.string.bill_line_deduction, formatQty(line.quantity))
        BillLineKind.ALREADY_GIVEN -> stringResource(R.string.bill_line_already_given)
        BillLineKind.OPENING_DUE -> stringResource(R.string.bill_line_opening_due)
        else -> return
    }
    val right = if (line.kind == BillLineKind.DEDUCTION || line.kind == BillLineKind.ALREADY_GIVEN || line.kind == BillLineKind.OPENING_DUE || line.amountPaise != 0L) BillTextFormatter.money(line.amountPaise)
    else formatQty(line.quantity)
    AmountRow(text, right, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun AmountRow(label: String, value: String, modifier: Modifier = Modifier, bold: Boolean = false) {
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = if (bold) GharNumerals.S else MaterialTheme.typography.titleMedium)
    }
}

/**
 * Mark paid: amount (defaults to the total due), date (defaults to today) and a note. A short amount
 * is carried into next month's bill; an overpayment is taken off it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarkPaidDialog(
    providerName: String,
    yearMonth: YearMonth,
    duePaise: Long,
    todayEpochDay: Long,
    initialPaidOn: Long,
    initialPaidPaise: Long?,
    initialNote: String?,
    onDismiss: () -> Unit,
    onSave: (paidPaise: Long, paidOnEpochDay: Long, note: String?) -> Unit,
    /** Non-null only when updating an existing payment: shows Clear payment (after a confirm). */
    onClear: (() -> Unit)? = null,
    /** Draw the dialog card in place instead of in a window (the screenshot tests can't capture windows). */
    inline: Boolean = false,
) {
    val gk = MaterialTheme.gharColors
    val locale = Locale.getDefault()
    var amount by rememberSaveable { mutableStateOf(plainAmount(initialPaidPaise ?: duePaise.coerceAtLeast(0))) }
    var paidOn by rememberSaveable { mutableLongStateOf(initialPaidOn) }
    var note by rememberSaveable { mutableStateOf(initialNote.orEmpty()) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    val paise = com.postpole.gharkhata.domain.NumberInput.parseAmountPaiseOrZero(amount)
    val diff = if (paise == null) 0L else duePaise - paise
    val nextMonth = BillTextFormatter.monthName(yearMonth.plusMonths(1), locale)

    val title: @Composable () -> Unit = {
        Text(stringResource(R.string.paid_title, BillTextFormatter.monthName(yearMonth, locale)), style = MaterialTheme.typography.headlineSmall)
    }
    val body: @Composable () -> Unit = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.paid_due_line, providerName, BillTextFormatter.money(duePaise)))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.paid_amount_label)) },
                    prefix = { Text("₹") },
                    isError = paise == null,
                    supportingText = {
                        when {
                            paise == null -> Text(stringResource(R.string.paid_invalid))
                            diff > 0 -> Text(stringResource(R.string.paid_short, BillTextFormatter.money(diff), nextMonth), color = gk.saffron)
                            diff < 0 -> Text(stringResource(R.string.paid_extra, BillTextFormatter.money(-diff), nextMonth), color = gk.saffron)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    textStyle = GharNumerals.M,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = BillTextFormatter.dateLabel(paidOn, locale),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.paid_date_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = { showPicker = true }) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.paid_pick_date))
                        }
                    },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.paid_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.paid_disclaimer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onClear != null) {
                    val clearLabel = stringResource(R.string.month_clear_payment)
                    TextButton(
                        onClick = { showClearConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = clearLabel },
                    ) { Text(clearLabel) }
                }
            }
        
    }
    val confirm: @Composable () -> Unit = {
        Button(
            enabled = paise != null,
            onClick = { onSave(paise ?: return@Button, paidOn, note) },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = gk.hero, contentColor = gk.lime),
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.provider_save), style = MaterialTheme.typography.labelLarge)
        }
    }
    val dismiss: @Composable () -> Unit = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) } }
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
            shape = GharShapesExtra.ExtraLargeIncreased,
            title = title,
            text = body,
            confirmButton = confirm,
            dismissButton = dismiss,
        )
    }

    if (showClearConfirm && onClear != null) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = GharShapesExtra.ExtraLargeIncreased,
            title = { Text(stringResource(R.string.month_clear_payment_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.month_clear_payment_message,
                        providerName,
                        BillTextFormatter.monthName(yearMonth, locale),
                    ),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showClearConfirm = false; onClear() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.month_clear_payment_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = paidOn * MILLIS_PER_DAY,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) <= todayEpochDay
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { paidOn = Math.floorDiv(it, MILLIS_PER_DAY) }
                    showPicker = false
                }) { Text(stringResource(R.string.provider_ok)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

/** "1700" or "1700.5": no currency symbol or grouping, so it can be edited and re-parsed. */
internal fun plainAmount(paise: Long): String {
    val whole = paise / 100
    val frac = paise % 100
    return if (frac == 0L) "$whole" else "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
}
