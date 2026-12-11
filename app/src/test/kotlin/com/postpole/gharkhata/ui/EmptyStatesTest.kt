package com.postpole.gharkhata.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.BillLine
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.month.BillPreviewContent
import com.postpole.gharkhata.ui.month.DayCell
import com.postpole.gharkhata.ui.month.DayCellKind
import com.postpole.gharkhata.ui.month.MonthState
import com.postpole.gharkhata.ui.month.ProviderMonthContent
import com.postpole.gharkhata.ui.provider.ProviderListContent
import com.postpole.gharkhata.ui.provider.ProviderListState
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class EmptyStatesTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
    )
    private val noBill = MonthBill(202611, emptyList(), 0, 0, 0)
    private val billed = MonthBill(
        202611,
        listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 5000, 12.0, 60_000)),
        60_000, 0, 60_000,
    )

    // --- Providers ---

    private fun showProviders(state: ProviderListState, onAdd: () -> Unit = {}) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                ProviderListContent(
                    state, onOpenProvider = {}, onAddProvider = onAdd, onSeePro = {},
                    today = LocalDate.ofEpochDay(today),
                )
            }
        }
    }

    @Test fun providers_empty_showsMessageAndAddButtonOpensAddFlow() {
        var added = 0
        showProviders(ProviderListState(isPro = true, loaded = true), onAdd = { added++ })
        compose.onNodeWithText("No providers yet", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Add provider").assertIsDisplayed().performClick()
        assertEquals(1, added)
    }

    // --- Month ---

    private fun cell(day: Long, mark: DayMarkEntity? = null) =
        DayCell(day, DayCellKind.PRESENT, true, mark)

    private fun showMonth(state: MonthState) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                ProviderMonthContent(
                    state = state,
                    onBack = {}, onEdit = {}, onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
                )
            }
        }
    }

    @Test fun month_withNoEntries_showsHint() {
        val state = MonthState(202611, today, loaded = true, provider = raju, bill = noBill, cells = listOf(cell(today)))
        assertTrue(state.hasNoEntries)
        showMonth(state)
        compose.onNodeWithTag("month_empty_hint").assertIsDisplayed()
    }

    @Test fun month_withEntries_hasNoHint() {
        val mark = DayMarkEntity(providerId = 1, epochDay = today, status = DayStatus.PRESENT, updatedAt = 0)
        val state = MonthState(202611, today, loaded = true, provider = raju, bill = billed, cells = listOf(cell(today, mark)))
        assertFalse(state.hasNoEntries)
        showMonth(state)
        compose.onNodeWithTag("month_empty_hint").assertDoesNotExist()
    }

    // --- Bill ---

    private fun showBill(bill: MonthBill, onShareText: () -> Unit = {}) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                BillPreviewContent(
                    state = MonthState(202611, today, loaded = true, provider = raju, bill = bill),
                    isPro = true, onBack = {}, onShareImage = {}, onSharePdf = {},
                    onShareText = onShareText, onShareWhatsApp = {}, onMarkPaid = {},
                )
            }
        }
    }

    @Test fun bill_nothingToBill_showsMessageAndDisablesShare() {
        var shared = 0
        showBill(noBill, onShareText = { shared++ })
        compose.onNodeWithTag("bill_empty_message").assertIsDisplayed()
        compose.onNodeWithTag("bill_share_disabled").assertIsNotEnabled()
        compose.onNodeWithTag("bill_share_disabled").performClick()
        assertEquals(0, shared)
        compose.onNodeWithTag("bill_donut").assertDoesNotExist()
    }

    @Test fun bill_withData_unchanged() {
        showBill(billed)
        compose.onNodeWithTag("bill_empty_message").assertDoesNotExist()
        compose.onNodeWithTag("bill_donut").assertIsDisplayed()
    }
}
