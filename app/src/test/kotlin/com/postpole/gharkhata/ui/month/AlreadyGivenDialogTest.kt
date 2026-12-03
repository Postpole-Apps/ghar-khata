package com.postpole.gharkhata.ui.month

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class AlreadyGivenDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )
    private var saved: Pair<Long, String?>? = null
    private var cleared = false
    private var dismissed = false

    private fun showDialog(initial: Long? = null, note: String? = null, fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    AlreadyGivenDialog(
                        providerName = "Raju",
                        yearMonth = YearMonth.of(2026, 11),
                        initialPaise = initial,
                        initialNote = note,
                        onDismiss = { dismissed = true },
                        onSave = { paise, n -> saved = paise to n },
                        onClear = if (initial != null) ({ cleared = true }) else null,
                        inline = true,
                    )
                }
            }
        }
    }

    @Test fun monthScreen_showsAlreadyGivenAction_atLeast48dp() {
        Locale.setDefault(Locale.ENGLISH)
        var taps = 0
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                ProviderMonthContent(
                    state = MonthState(202611, today, loaded = true, provider = raju),
                    onBack = {}, onEdit = {}, onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
                    onAlreadyGiven = { taps++ },
                )
            }
        }
        compose.onNodeWithContentDescription("Already given").assertIsDisplayed().assertHasClickAction()
            .assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, taps)
    }

    @Test fun save_withBlankAmount_showsErrorAndDoesNotSave() {
        showDialog()
        compose.onNodeWithText("Enter an amount up to 9,99,99,999").assertDoesNotExist()
        compose.onNodeWithContentDescription("Save").performClick()
        compose.onNodeWithText("Enter an amount up to 9,99,99,999").assertIsDisplayed()
        assertNull(saved)
    }

    @Test fun save_withInvalidAmount_isBlocked() {
        showDialog()
        compose.onNodeWithText("Amount").performTextInput("0")
        compose.onNodeWithContentDescription("Save").performClick()
        assertNull(saved)
        compose.onNodeWithText("Amount").performTextInput("abc")
        compose.onNodeWithContentDescription("Save").performClick()
        assertNull(saved)
    }

    @Test fun save_withAmount_callsOnSave() {
        showDialog()
        compose.onNodeWithText("Amount").performTextInput("2000")
        compose.onNodeWithText("Note (optional)").performTextInput("advance")
        compose.onNodeWithContentDescription("Save").assertIsEnabled().performClick()
        assertEquals(200_000L to "advance", saved)
    }

    @Test fun cancel_dismisses_withoutSaving() {
        showDialog()
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertEquals(true, dismissed)
        assertNull(saved)
    }

    @Test fun clearHiddenWhenNoRow() {
        showDialog()
        compose.onNodeWithContentDescription("Clear").assertDoesNotExist()
    }

    @Test fun clear_prefills_andNeedsConfirm() {
        showDialog(initial = 200_000, note = "advance")
        compose.onNodeWithText("2000").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(false, cleared)
        compose.onNodeWithText("Clear this amount?").assertIsDisplayed()
    }

    @Test fun disclaimerVisible() {
        showDialog()
        compose.onNodeWithText("This is only a record for you. No money moves through the app.").assertIsDisplayed()
    }

    @Test fun fontScale2_dialogWraps() {
        showDialog(initial = 200_000, fontScale = 2f)
        compose.onNodeWithText("Amount already given").assertIsDisplayed()
        compose.onNodeWithText("This is only a record for you. No money moves through the app.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Save").assertHeightIsAtLeast(48.dp).assertHasClickAction()
        compose.onNodeWithContentDescription("Cancel").assertHeightIsAtLeast(48.dp)
    }
}
