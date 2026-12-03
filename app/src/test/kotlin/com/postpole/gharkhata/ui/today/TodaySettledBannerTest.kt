package com.postpole.gharkhata.ui.today

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.month.DayMarkSheetContent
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
class TodaySettledBannerTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 3).toEpochDay()
    private val milk = ProviderEntity(
        id = 7, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )
    private val one = "This month is already marked paid for 1 provider. Changes will update the bill."

    private fun showToday(count: Int, fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    TodayContent(
                        state = TodayState(day, day, rows = listOf(TodayRow(milk, null, true)), activeCount = 1, settledCount = count),
                        onSelectDate = {}, onCycle = {}, onSetQty = { _, _, _ -> }, onReset = {}, onAddExtra = {},
                        onAddProvider = {}, onPreset = {}, onOpenPro = {},
                    )
                }
            }
        }
    }

    @Test
    fun todayBanner_visibleWhenSettledCountPositive() {
        showToday(1)
        compose.onNodeWithText(one).assertIsDisplayed()
    }

    @Test
    fun todayBanner_hiddenWhenZero() {
        showToday(0)
        compose.onAllNodesWithText(one).assertCountEquals(0)
    }

    @Test
    fun fontScale2_settledBannerDoesNotCoverFirstRow() {
        showToday(1, fontScale = 2f)
        compose.onNodeWithText(one).assertIsDisplayed()
        compose.onNodeWithText("Raju").assertIsDisplayed()
    }

    private fun showSheet(settled: Boolean, fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    DayMarkSheetContent(milk, day, null, onSave = { _, _, _ -> }, onReset = {}, settled = settled)
                }
            }
        }
    }

    private val sheetText = "This month is already marked paid. Changing this day will update the bill."

    @Test
    fun dayMarkSheet_showsBannerWhenSettled() {
        showSheet(true)
        compose.onNodeWithText(sheetText).assertIsDisplayed()
    }

    @Test
    fun dayMarkSheet_hiddenWhenNotSettled() {
        showSheet(false)
        compose.onAllNodesWithText(sheetText).assertCountEquals(0)
    }
}
