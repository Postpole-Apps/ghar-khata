package com.postpole.gharkhata.ui.month

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.domain.Money
import com.postpole.gharkhata.domain.NumberInput
import com.postpole.gharkhata.ui.theme.GharNumerals
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import java.time.YearMonth
import java.util.Locale

/**
 * Records one amount already given to the provider against the month's bill (a personal record, no money
 * moves). Save is disabled until the amount is a positive number. [onClear] is non-null only when a row
 * already exists: Clear asks for a confirm first. Field state survives rotation.
 */
@Composable
internal fun AlreadyGivenDialog(
    providerName: String,
    yearMonth: YearMonth,
    initialPaise: Long?,
    initialNote: String?,
    onDismiss: () -> Unit,
    onSave: (paise: Long, note: String?) -> Unit,
    onClear: (() -> Unit)? = null,
    /** Draw the dialog card in place instead of in a window (the screenshot tests can't capture windows). */
    inline: Boolean = false,
) {
    val locale = Locale.getDefault()
    var amount by rememberSaveable { mutableStateOf(initialPaise?.let(::plainAmount).orEmpty()) }
    var note by rememberSaveable { mutableStateOf(initialNote.orEmpty()) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val paise = NumberInput.parseAmountPaise(amount)
    // Blank only complains after a Save attempt; anything else invalid shows at once.
    val showError = paise == null && (amount.isNotEmpty() || submitted)

    val title: @Composable () -> Unit = {
        Text(stringResource(R.string.month_already_given_title), style = MaterialTheme.typography.headlineSmall)
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.month_already_given_amount)) },
                prefix = { Text("₹") },
                isError = showError,
                supportingText = if (showError) {
                    { Text(stringResource(R.string.paid_invalid)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = GharNumerals.M,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.month_already_given_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.already_given_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onClear != null) {
                val clearLabel = stringResource(R.string.month_already_given_clear)
                TextButton(
                    onClick = { showClearConfirm = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = clearLabel },
                ) { Text(clearLabel) }
            }
        }
    }
    val saveLabel = stringResource(R.string.provider_save)
    val confirm: @Composable () -> Unit = {
        Button(
            onClick = {
                if (paise == null) submitted = true else onSave(paise, note)
            },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = saveLabel },
        ) {
            Text(saveLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
    val cancelLabel = stringResource(R.string.cancel)
    val dismiss: @Composable () -> Unit = {
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = cancelLabel }) {
            Text(cancelLabel)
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
            title = { Text(stringResource(R.string.month_already_given_clear_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.month_already_given_clear_message,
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
                ) { Text(stringResource(R.string.month_already_given_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
