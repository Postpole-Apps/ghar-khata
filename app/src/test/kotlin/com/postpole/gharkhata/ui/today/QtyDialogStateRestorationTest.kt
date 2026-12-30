package com.postpole.gharkhata.ui.today

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** The Today quantity dialog keeps typed text across recreation, and cancel clears it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class QtyDialogStateRestorationTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val row = TodayRow(
        provider = ProviderEntity(
            id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
            defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
        ),
        mark = null,
        scheduled = true,
    )

    @Composable
    private fun Host() {
        var open by rememberSaveable { mutableStateOf(true) }
        if (open) {
            QtyDialog(row = row, onDismiss = { open = false }, onSave = { _, _ -> open = false }, onReset = { open = false }, inline = true)
        } else {
            Text("closed")
            Button(onClick = { open = true }) { Text("Reopen") }
        }
    }

    @Test fun typedNoteSurvivesRecreation() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { Host() } }
        compose.onNodeWithText("Note (optional)").performTextInput("extra packet")
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("extra packet").assertIsDisplayed()
    }

    @Test fun cancelClearsTextAndReopenStartsEmpty() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { Host() } }
        compose.onNodeWithText("Note (optional)").performTextInput("extra packet")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("closed").assertIsDisplayed()
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("closed").assertIsDisplayed()
        compose.onNodeWithText("Reopen").performClick()
        compose.onNodeWithText("extra packet").assertDoesNotExist()
    }
}
