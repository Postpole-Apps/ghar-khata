package com.postpole.gharkhata.ui.month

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
import androidx.compose.ui.test.performTextClearance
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
import java.time.YearMonth
import java.util.Locale

/** Typed text in dialogs and sheets survives activity recreation, and is cleared by cancel. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class DialogStateRestorationTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )

    @Composable
    private fun PaidHost() {
        var open by rememberSaveable { mutableStateOf(true) }
        if (open) {
            MarkPaidDialog(
                providerName = "Raju",
                yearMonth = YearMonth.of(2026, 11),
                duePaise = 100_000,
                todayEpochDay = today,
                initialPaidOn = today,
                initialPaidPaise = null,
                initialNote = null,
                onDismiss = { open = false },
                onSave = { _, _, _ -> open = false },
                inline = true,
            )
        } else {
            Text("closed")
            Button(onClick = { open = true }) { Text("Reopen") }
        }
    }

    @Composable
    private fun SheetHost() {
        var open by rememberSaveable { mutableStateOf(true) }
        if (open) {
            DayMarkSheetContent(
                provider = raju, epochDay = today, mark = null,
                onSave = { _, _, _ -> open = false }, onReset = { open = false },
            )
        } else {
            Text("closed")
            Button(onClick = { open = true }) { Text("Reopen") }
        }
    }

    @Test fun markPaid_typedTextSurvivesRecreation() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { PaidHost() } }
        compose.onNodeWithText("Note (optional)").performTextInput("part payment")
        compose.onNodeWithText("Amount paid").performTextClearance()
        compose.onNodeWithText("Amount paid").performTextInput("750")
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("part payment").assertIsDisplayed()
        compose.onNodeWithText("750").assertIsDisplayed()
    }

    @Test fun markPaid_cancelClearsText() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { PaidHost() } }
        compose.onNodeWithText("Note (optional)").performTextInput("part payment")
        compose.onNodeWithText("Amount paid").performTextClearance()
        compose.onNodeWithText("Amount paid").performTextInput("750")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("closed").assertIsDisplayed()
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("closed").assertIsDisplayed()
        compose.onNodeWithText("Reopen").performClick()
        compose.onNodeWithText("part payment").assertDoesNotExist()
        compose.onNodeWithText("750").assertDoesNotExist()
    }

    @Test fun dayMarkSheet_typedNoteSurvivesRecreation() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { SheetHost() } }
        compose.onNodeWithText("Note (optional)").performTextInput("extra packet")
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("extra packet").assertIsDisplayed()
    }

    @Test fun dayMarkSheet_saveClearsNote() {
        Locale.setDefault(Locale.ENGLISH)
        val restorer = StateRestorationTester(compose)
        restorer.setContent { GharKhataTheme(dynamicColor = false) { SheetHost() } }
        compose.onNodeWithText("Note (optional)").performTextInput("extra packet")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("closed").assertIsDisplayed()
        restorer.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("closed").assertIsDisplayed()
        compose.onNodeWithText("Reopen").performClick()
        compose.onNodeWithText("extra packet").assertDoesNotExist()
    }
}
