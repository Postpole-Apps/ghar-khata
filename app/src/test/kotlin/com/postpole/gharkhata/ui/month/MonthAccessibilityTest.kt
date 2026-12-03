package com.postpole.gharkhata.ui.month

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class MonthAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
        phone = "+91 98765-43210",
    )

    @Test fun keyButtonsAndDayCells_haveContentDescriptions() {
        Locale.setDefault(Locale.ENGLISH)
        val cells = listOf(
            DayCell(LocalDate.of(2026, 11, 3).toEpochDay(), DayCellKind.PRESENT, scheduled = true, mark = null),
            DayCell(LocalDate.of(2026, 11, 4).toEpochDay(), DayCellKind.ABSENT, scheduled = true, mark = null),
        )
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                ProviderMonthContent(
                    state = MonthState(202611, today, loaded = true, provider = raju, cells = cells),
                    onBack = {}, onEdit = {}, onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
                    onCallTapped = {}, onDialError = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription("Edit provider").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription("More options").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithContentDescription("3 November, Present").assertHasClickAction()
        compose.onNodeWithContentDescription("4 November, Absent").assertHasClickAction()
    }
}
