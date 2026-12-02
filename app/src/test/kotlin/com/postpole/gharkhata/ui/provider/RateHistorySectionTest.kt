package com.postpole.gharkhata.ui.provider

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.domain.RateHistoryRow
import com.postpole.gharkhata.domain.RateStatus
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RateHistorySectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    private val d1 = LocalDate.of(2026, 9, 1).toEpochDay()
    private val d2 = LocalDate.of(2026, 11, 1).toEpochDay()
    private val d3 = LocalDate.of(2026, 12, 1).toEpochDay()
    private fun text(d: Long) = LocalDate.ofEpochDay(d).format(fmt)
    private fun removeCd(d: Long) = "Remove the rate from " + text(d)
    private fun from(d: Long) = "From " + text(d)

    private fun rows(settled: Boolean = false) = listOf(
        RateHistoryRow(3, d3, 7000, RateStatus.SCHEDULED, true, 6000, settled),
        RateHistoryRow(2, d2, 6000, RateStatus.CURRENT, true, 5000, settled),
        RateHistoryRow(1, d1, 5000, RateStatus.PAST, false, null, false),
    )

    private fun show(rows: List<RateHistoryRow>, fontScale: Float = 1f, onRemove: (Long) -> Unit = {}) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                GharKhataTheme(darkTheme = false) {
                    Column {
                        RateHistorySection(rows = rows, monthly = false, unitLabel = "L", onRemove = onRemove)
                    }
                }
            }
        }
    }

    @Test
    fun hiddenWithOneRate() {
        show(rows().takeLast(1))
        compose.onNodeWithText("RATE HISTORY").assertDoesNotExist()
        compose.onNodeWithText("Current").assertDoesNotExist()
    }

    @Test
    fun showsRowsNewestFirst_withChips() {
        show(rows())
        compose.onNodeWithText("RATE HISTORY").assertIsDisplayed()
        compose.onNodeWithText("Current").assertIsDisplayed()
        compose.onNodeWithText("Scheduled").assertIsDisplayed()
        compose.onNodeWithText(from(d3)).assertIsDisplayed()
        compose.onNodeWithText(from(d1)).assertIsDisplayed()
    }

    @Test
    fun removeButton_onlyOnRemovable_atLeast48dp_withDateInDescription() {
        show(rows())
        compose.onNodeWithContentDescription(removeCd(d3)).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithContentDescription(removeCd(d2)).assertHeightIsAtLeast(48.dp)
        compose.onAllNodesWithContentDescription(removeCd(d1)).assertCountEquals(0)
    }

    @Test
    fun confirmDialog_showsPreviousAmount() {
        show(rows())
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Remove this rate?").assertIsDisplayed()
        compose.onNodeWithText("Days from " + text(d2) + " will use the earlier rate, ₹50. Bills for those days will change.")
            .assertIsDisplayed()
    }

    @Test
    fun confirmDialog_showsSettledCaution_onlyWhenFlagged() {
        show(rows(settled = true))
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Some of these months are already marked paid. Their bills will change.").assertIsDisplayed()
    }

    @Test
    fun confirmDialog_noCaution_whenNotFlagged() {
        show(rows(settled = false))
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Some of these months are already marked paid. Their bills will change.").assertDoesNotExist()
    }

    @Test
    fun confirm_invokesRemove() {
        val removed = mutableListOf<Long>()
        show(rows()) { removed += it }
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Remove").performClick()
        assertEquals(listOf(2L), removed)
        compose.onNodeWithText("Remove this rate?").assertDoesNotExist()
    }

    @Test
    fun cancel_doesNot() {
        val removed = mutableListOf<Long>()
        show(rows()) { removed += it }
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<Long>(), removed)
        compose.onNodeWithText("Remove this rate?").assertDoesNotExist()
    }

    @Test
    fun fontScale2_dialogScrolls_buttonsReachable() {
        show(rows(settled = true), fontScale = 2f)
        compose.onNodeWithContentDescription(removeCd(d2)).performClick()
        compose.onNodeWithText("Remove").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
    }
}
