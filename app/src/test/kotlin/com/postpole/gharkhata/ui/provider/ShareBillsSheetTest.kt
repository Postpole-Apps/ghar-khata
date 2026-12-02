package com.postpole.gharkhata.ui.provider

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ShareBillsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private fun row(id: Long, name: String, today: LocalDate): ProviderRow {
        val p = ProviderEntity(id = id, name = name, type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L", startEpochDay = 20_000, createdAt = 0)
        return ProviderRow(p, 0, 6_000, ProviderListViewModel.strip(p, emptyList(), today.toEpochDay()))
    }

    private fun showList(count: Int, today: LocalDate, onShare: (Int) -> Unit = {}) {
        val state = ProviderListState(active = (1..count).map { row(it.toLong(), "P$it", today) }, isPro = true, loaded = true)
        compose.setContent {
            GharKhataTheme(darkTheme = false) {
                ProviderListContent(state, onOpenProvider = {}, onAddProvider = {}, onSeePro = {}, today = today, onShareBills = onShare)
            }
        }
        compose.onNodeWithContentDescription("More options").performClick()
    }

    @Test
    fun menuItem_disabledWithNoProviders() {
        showList(0, LocalDate.of(2026, 11, 12))
        compose.onNodeWithText("Share this month's bills").assertIsNotEnabled()
    }

    @Test
    fun menuItem_enabledWithOneProvider() {
        showList(1, LocalDate.of(2026, 11, 12))
        compose.onNodeWithText("Share this month's bills").assertIsEnabled()
    }

    @Test
    fun sheet_defaultsPreviousMonthOnDay2() {
        val shared = mutableListOf<Int>()
        showList(1, LocalDate.of(2026, 12, 2)) { shared += it }
        compose.onNodeWithText("Share this month's bills").performClick()
        compose.onNodeWithText("Share bills for which month?").assertIsDisplayed()
        compose.onNodeWithText("November 2026").assertIsSelected()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        compose.onNodeWithText("Share").performClick()
        assertEquals(listOf(202611), shared)
    }

    @Test
    fun sheet_defaultsCurrentMonthOnDay12() {
        showList(1, LocalDate.of(2026, 11, 12))
        compose.onNodeWithText("Share this month's bills").performClick()
        compose.onNodeWithText("November 2026").assertIsSelected()
    }

    @Test
    fun cancel_doesNotShare() {
        val shared = mutableListOf<Int>()
        showList(1, LocalDate.of(2026, 12, 2)) { shared += it }
        compose.onNodeWithText("Share this month's bills").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Share bills for which month?").assertDoesNotExistCompat()
        assertEquals(emptyList<Int>(), shared)
    }

    @Test
    fun fontScale2_buttonsVisible_andTargetsAtLeast48dp() {
        compose.setContent {
            GharKhataTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    ShareBillsContent(options = listOf(202611, 202612), initial = 202611, onShare = {}, onCancel = {})
                }
            }
        }
        compose.onNodeWithText("Share").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Cancel").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() =
        this.assertDoesNotExist()
}
