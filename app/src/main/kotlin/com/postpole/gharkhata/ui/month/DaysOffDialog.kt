package com.postpole.gharkhata.ui.month

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.ui.theme.gharColors

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Date-range picker for "Mark days off", limited to [markable] (the shown month's billed days).
 * [settled] shows the "already marked paid" warning (same text as #117) before the user confirms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaysOffDialog(
    markable: LongRange,
    settled: Boolean,
    onConfirm: (fromDay: Long, toDay: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberDateRangePickerState(
        initialDisplayedMonthMillis = markable.first * MILLIS_PER_DAY,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) in markable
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
                    val from = Math.floorDiv(start ?: return@TextButton, MILLIS_PER_DAY)
                    val to = Math.floorDiv(end ?: start, MILLIS_PER_DAY)
                    onConfirm(from, to)
                },
            ) { Text(stringResource(R.string.month_days_off_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Column(Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) {
                    Text(stringResource(R.string.month_days_off_title), style = MaterialTheme.typography.titleMedium)
                    if (settled) {
                        Surface(
                            color = MaterialTheme.gharColors.saffronContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(top = 8.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Text(
                                stringResource(R.string.month_settled_edit_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.gharColors.onSaffronContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}
