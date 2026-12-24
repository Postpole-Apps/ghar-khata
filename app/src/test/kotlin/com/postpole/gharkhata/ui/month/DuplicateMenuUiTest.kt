package com.postpole.gharkhata.ui.month

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class DuplicateMenuUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )

    private var duplicated = false

    private fun showMonth() = compose.setContent {
        GharKhataTheme(dynamicColor = false) {
            ProviderMonthContent(
                state = MonthState(202611, today, loaded = true, provider = raju),
                onBack = {}, onEdit = {}, onDuplicate = { duplicated = true },
                onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
            )
        }
    }

    @Test fun overflow_hasDuplicate_english() {
        showMonth()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Duplicate provider").assertIsDisplayed()
        compose.onNodeWithText("Duplicate provider").performClick()
        assertTrue(duplicated)
    }

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun overflow_hasDuplicate_hindi() {
        showMonth()
        compose.onNodeWithContentDescription("और विकल्प").performClick()
        compose.onNodeWithText("प्रदाता की प्रति बनाएँ").assertIsDisplayed()
    }
}
