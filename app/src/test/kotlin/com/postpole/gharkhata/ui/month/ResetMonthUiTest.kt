package com.postpole.gharkhata.ui.month

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ResetMonthUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )

    private fun cells(marked: Boolean): List<DayCell> = (1..30).map { d ->
        val epoch = LocalDate.of(2026, 11, d).toEpochDay()
        val mark = if (marked && d == 3) DayMarkEntity(1, epoch, DayStatus.ABSENT, null, null, 0L) else null
        ViewModelCell.of(raju, epoch, mark, today)
    }

    private object ViewModelCell {
        fun of(p: ProviderEntity, epoch: Long, mark: DayMarkEntity?, today: Long) =
            ProviderMonthViewModel.cellFor(p, epoch, mark, today)
    }

    private fun showMonth(marked: Boolean) = compose.setContent {
        GharKhataTheme(dynamicColor = false) {
            ProviderMonthContent(
                state = MonthState(202611, today, loaded = true, provider = raju, cells = cells(marked)),
                onBack = {}, onEdit = {}, onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
            )
        }
    }

    @Test fun menuItem_shownWhenADayIsMarked() {
        showMonth(marked = true)
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Reset month to usual").assertIsDisplayed()
    }

    @Test fun menuItem_hiddenWhenNothingToReset() {
        showMonth(marked = false)
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Reset month to usual").assertDoesNotExist()
    }

    private fun showDialog(count: Int, settled: Boolean = false) = compose.setContent {
        GharKhataTheme(dynamicColor = false) { ResetMonthDialog(count, settled, onConfirm = {}, onDismiss = {}) }
    }

    @Test fun dialog_pluralEnglish() {
        showDialog(6)
        compose.onNodeWithText("Clear 6 marked days back to usual?").assertIsDisplayed()
    }

    @Test fun dialog_singularEnglish_withSettledWarning() {
        showDialog(1, settled = true)
        compose.onNodeWithText("Clear 1 marked day back to usual?").assertIsDisplayed()
        compose.onNodeWithText("This month is already marked paid. Changes to days will update the bill.").assertIsDisplayed()
    }

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun dialog_hindi() {
        showDialog(6)
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val expected = ctx.resources.getQuantityString(R.plurals.month_reset_title, 6, 6)
        compose.onNodeWithText(expected).assertIsDisplayed()
        assert(expected.contains("सामान्य")) { expected }
    }
}
