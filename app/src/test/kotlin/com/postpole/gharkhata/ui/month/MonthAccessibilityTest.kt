package com.postpole.gharkhata.ui.month

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class MonthAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val first = LocalDate.of(2026, 11, 1).toEpochDay()
    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = first - 40, createdAt = 0,
        phone = "+91 98765-43210",
    )

    private fun show() {
        Locale.setDefault(Locale.ENGLISH)
        val cells = (0 until 30).map { DayCell(first + it, DayCellKind.PRESENT, scheduled = true, mark = null) }
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                ProviderMonthContent(
                    state = MonthState(202611, today, loaded = true, provider = raju, cells = cells, canGoPrevious = true, canGoNext = true),
                    onBack = {}, onEdit = {}, onPrev = {}, onNext = {}, onCellClick = {}, onBill = {}, onMarkPaid = {},
                )
            }
        }
    }

    @Test fun iconOnlyButtons_haveDescriptionsAndClickActions() {
        show()
        listOf("Back", "Edit provider", "More options", "Call Raju").forEach {
            compose.onNodeWithContentDescription(it).assertHasClickAction()
        }
    }

    @Test fun dayCell_announcesDateAndStatus_andTouchTargetIsPadded() {
        show()
        val cell = compose.onNodeWithContentDescription("5 November, Present")
        cell.assertHasClickAction()
        val bounds = cell.fetchSemanticsNode().touchBoundsInRoot
        // 360 dp wide minus 32 dp screen padding, split in 7 columns, is ~46.9 dp; height is 56 dp.
        assertTrue("width ${bounds.width}", bounds.width >= with(compose.density) { 46.dp.toPx() })
        assertTrue("height ${bounds.height}", bounds.height >= with(compose.density) { 48.dp.toPx() })
    }
}
