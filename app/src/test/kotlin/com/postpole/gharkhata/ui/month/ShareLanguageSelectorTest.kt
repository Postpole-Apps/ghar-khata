package com.postpole.gharkhata.ui.month

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.BillLine
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h800dp-xhdpi")
class ShareLanguageSelectorTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )
    private val billed = MonthBill(
        202611,
        listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 5000, 12.0, 60_000)),
        60_000, 0, 60_000,
    )

    private fun show(onChange: (ShareLanguage) -> Unit = {}) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            var language by androidx.compose.runtime.remember { mutableStateOf(ShareLanguage.fromLocale(Locale.getDefault())) }
            GharKhataTheme(dynamicColor = false) {
                BillPreviewContent(
                    state = MonthState(202611, today, loaded = true, provider = raju, bill = billed),
                    isPro = false, onBack = {}, onShareImage = {}, onSharePdf = {}, onShareText = {},
                    onShareWhatsApp = {}, onMarkPaid = {},
                    shareLanguage = language,
                    onShareLanguageChange = { language = it; onChange(it) },
                )
            }
        }
    }

    @Test fun defaultsToAppLanguage() {
        show()
        compose.onNodeWithTag("share_language_en").performScrollTo().assertIsSelected()
    }

    @Test fun switchingToHindi_relabelsPreview_andKeepsAppLocale() {
        val seen = mutableListOf<ShareLanguage>()
        show { seen += it }
        compose.onNodeWithText("SHARE BILL").assertExists()
        compose.onNodeWithTag("share_language_hi").performScrollTo().performClick()
        compose.onNodeWithTag("share_language_hi").assertIsSelected()
        compose.onNodeWithText("हिन्दी").assertIsDisplayed()
        compose.onNodeWithText("बिल शेयर करें").assertExists()
        assertEquals(listOf(ShareLanguage.HINDI), seen)
        assertEquals("en", Locale.getDefault().language)
        compose.onNodeWithTag("share_language_en").performScrollTo().performClick()
        compose.onNodeWithText("SHARE BILL").assertExists()
    }
}
