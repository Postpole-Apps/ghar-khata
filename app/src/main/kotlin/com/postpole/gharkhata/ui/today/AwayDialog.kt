package com.postpole.gharkhata.ui.today

import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.domain.AwayInvalid
import com.postpole.gharkhata.ui.provider.ProviderAvatar
import com.postpole.gharkhata.ui.theme.gharColors
import java.time.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * "I was away" flow: pick a past date range, then confirm which providers to mark absent.
 * Nothing is written until the confirm button; the step and selection survive rotation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AwayFlow(
    todayEpochDay: Long,
    providers: List<ProviderEntity>,
    preview: suspend (fromDay: Long, toDay: Long, providerIds: Set<Long>) -> AwayPreview,
    onApply: (fromDay: Long, toDay: Long, providerIds: Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(0) }
    var fromMillis by rememberSaveable { mutableStateOf(0L) }
    var toMillis by rememberSaveable { mutableStateOf(0L) }
    var checkedIds by rememberSaveable { mutableStateOf(providers.map { it.id }.toLongArray()) }

    if (step == 0) {
        val pickerState = rememberDateRangePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) <= todayEpochDay
                override fun isSelectableYear(year: Int) = year <= LocalDate.ofEpochDay(todayEpochDay).year
            },
        )
        val start = pickerState.selectedStartDateMillis
        val end = pickerState.selectedEndDateMillis
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    enabled = start != null,
                    onClick = {
                        fromMillis = start ?: return@TextButton
                        toMillis = end ?: fromMillis
                        step = 1
                    },
                ) { Text(stringResource(R.string.provider_ok)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        stringResource(R.string.today_away_pick_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                    )
                },
            )
        }
    } else {
        val from = Math.floorDiv(fromMillis, MILLIS_PER_DAY)
        val to = Math.floorDiv(toMillis, MILLIS_PER_DAY)
        val checked = checkedIds.toSet()
        val result by produceState<AwayPreview?>(null, from, to, checked) {
            value = null
            value = preview(from, to, checked)
        }
        AwayConfirmDialog(
            rangeLabel = awayRangeLabel(fromMillis, toMillis),
            providers = providers,
            checked = checked,
            onToggle = { id, on -> checkedIds = (if (on) checked + id else checked - id).toLongArray() },
            preview = result,
            onApply = { onApply(from, to, checked); onDismiss() },
            onDismiss = onDismiss,
        )
    }
}

/** Localized range text; ICU builds the separator so right-to-left locales order it correctly. */
@Composable
private fun awayRangeLabel(fromMillis: Long, toMillis: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val fmt = DateIntervalFormat.getInstance(DateFormat.YEAR_ABBR_MONTH_DAY, locale)
    fmt.timeZone = TimeZone.GMT_ZONE
    return stringResource(R.string.today_away_range, fmt.format(DateInterval(fromMillis, toMillis)))
}

/** Step 2: provider checklist, planned day count, and the paid-month caution. */
@Composable
internal fun AwayConfirmDialog(
    rangeLabel: String,
    providers: List<ProviderEntity>,
    checked: Set<Long>,
    onToggle: (providerId: Long, checked: Boolean) -> Unit,
    preview: AwayPreview?,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val gk = MaterialTheme.gharColors
    val ready = preview as? AwayPreview.Ready
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                stringResource(R.string.today_away_confirm_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(rangeLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    items(providers, key = { it.id }) { p ->
                        val on = p.id in checked
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(value = on, role = Role.Checkbox) { onToggle(p.id, it) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            ProviderAvatar(
                                p.type,
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer,
                                size = 32.dp,
                            )
                            Text(
                                p.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val message = when (preview) {
                    is AwayPreview.Invalid ->
                        stringResource(if (preview.reason == AwayInvalid.TOO_LONG) R.string.today_away_too_long else R.string.today_away_none)
                    is AwayPreview.Ready ->
                        if (preview.days == 0) stringResource(R.string.today_away_none)
                        else pluralStringResource(R.plurals.today_away_confirm_message, preview.days, preview.days)
                    null -> ""
                }
                if (message.isNotEmpty()) {
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (ready?.settledAffected == true) {
                    Spacer(Modifier.height(12.dp))
                    Surface(color = gk.saffronContainer, shape = MaterialTheme.shapes.medium) {
                        Text(
                            stringResource(R.string.today_away_settled_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = gk.onSaffronContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onApply,
                enabled = ready != null && ready.days > 0,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.today_away_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) }
        },
    )
}
