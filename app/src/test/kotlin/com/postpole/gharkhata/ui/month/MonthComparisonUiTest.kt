package com.postpole.gharkhata.ui.month

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.BillLine
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.ComparisonReason
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.domain.MonthComparison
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
class MonthComparisonUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 60, createdAt = 0,
        phone = "+91 98765-43210",
    )
    private val bill = MonthBill(
        202611, listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 6000, 34.0, 204_000)), 204_000, 0, 204_000,
    )
    private val comparison = MonthComparison(202610, 24_000, 4.0, 0.0, listOf(ComparisonReason.QTY_UP))

    private fun show(c: MonthComparison?, fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    BillPreviewContent(
                        state = MonthState(202611, today, loaded = true, provider = raju, bill = bill, comparison = c),
                        isPro = false, onBack = {}, onShareImage = {}, onSharePdf = {},
                        onShareText = {}, onShareWhatsApp = {}, onMarkPaid = {},
                    )
                }
            }
        }
    }

    @Test fun cardHidden_whenNoComparison() {
        show(null)
        compose.onNodeWithText("Compared with last month").assertDoesNotExist()
        compose.onNodeWithText("Text").assertExists()
    }

    @Test fun cardVisible_withTalkBackDescription_andShareButtons() {
        show(comparison)
        compose.onNodeWithContentDescription("Compared with October: ₹240 more than October. 4 more L").assertExists()
        compose.onNodeWithText("Text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Image").assertExists()
        compose.onNodeWithText("PDF").assertExists()
    }

    @Test fun fontScale2_cardWrapsAndShareRowVisible() {
        show(comparison, fontScale = 2f)
        compose.onNodeWithContentDescription("Compared with October: ₹240 more than October. 4 more L").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Image").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PDF").performScrollTo().assertIsDisplayed()
    }
}
