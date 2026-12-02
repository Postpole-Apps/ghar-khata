package com.postpole.gharkhata.ui.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.ui.month.BillTextFormatter
import com.postpole.gharkhata.ui.pro.ProBadge
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import java.time.YearMonth
import java.util.Locale

/**
 * Bottom sheet to pick which month's bills to share: [options] are yyyymm values (previous, then current),
 * [initial] is preselected. Cancel or swiping down shares nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareBillsSheet(
    options: List<Int>,
    initial: Int,
    onShare: (Int) -> Unit,
    onDismiss: () -> Unit,
    isPro: Boolean = false,
    onShareImage: (Int) -> Unit = {},
    onSharePdf: (Int) -> Unit = {},
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = GharShapesExtra.SheetTop) {
        ShareBillsContent(options, initial, onShare = onShare, onCancel = onDismiss, isPro = isPro, onShareImage = onShareImage, onSharePdf = onSharePdf)
    }
}

/** Sheet body, separate from the window so tests can render it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareBillsContent(
    options: List<Int>,
    initial: Int,
    onShare: (Int) -> Unit,
    onCancel: () -> Unit,
    isPro: Boolean = false,
    onShareImage: (Int) -> Unit = {},
    onSharePdf: (Int) -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    var selected by rememberSaveable { mutableIntStateOf(initial) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.providers_share_bills_title),
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup()) {
            for (ym in options) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(selected = ym == selected, role = Role.RadioButton, onClick = { selected = ym })
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = ym == selected, onClick = null)
                    Text(
                        BillTextFormatter.monthLabel(YearMonth.of(ym / 100, ym % 100), Locale.getDefault()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // Share (free text) stays as in #75; Image and PDF are Pro. FlowRow so all four wrap at 200% font.
        FlowRow(
            Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cancel))
            }
            OutlinedButton(onClick = { onShareImage(selected) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.bill_share_image))
                if (!isPro) {
                    Spacer(Modifier.width(8.dp))
                    ProBadge()
                }
            }
            OutlinedButton(onClick = { onSharePdf(selected) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.bill_share_pdf))
                if (!isPro) {
                    Spacer(Modifier.width(8.dp))
                    ProBadge()
                }
            }
            Button(onClick = { onShare(selected) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.providers_share_bills_confirm))
            }
        }
    }
}
