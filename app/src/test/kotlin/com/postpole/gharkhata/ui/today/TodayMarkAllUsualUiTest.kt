package com.postpole.gharkhata.ui.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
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
class TodayMarkAllUsualUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 3).toEpochDay()
    private val maid = ProviderEntity(
        id = 7, name = "Sunita didi", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )
    private val mark = DayMarkEntity(maid.id, day, DayStatus.ABSENT, updatedAt = 1)
    private val calls = mutableListOf<String>()

    private fun show(marked: Boolean, pending: List<DayMarkEntity> = emptyList(), fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    TodayContent(
                        state = TodayState(
                            day, day, rows = listOf(TodayRow(maid, if (marked) mark else null, true)), activeCount = 1,
                        ),
                        onSelectDate = {}, onCycle = {}, onSetQty = { _, _, _ -> }, onReset = {}, onAddExtra = {},
                        onAddProvider = {}, onPreset = {}, onOpenPro = {},
                        pendingUsualUndo = pending,
                        onMarkAllUsual = { calls += "usual" },
                        onUndoAllUsual = { calls += "undo" },
                    )
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.assertTouchHeightIsAtLeast(min: androidx.compose.ui.unit.Dp) {
        val node = fetchSemanticsNode()
        val heightDp = node.touchBoundsInRoot.height / node.layoutInfo.density.density
        assertTrue("touch height $heightDp dp < $min", heightDp >= min.value - 0.01f)
    }

    private fun openMenu() = compose.onNodeWithContentDescription("More options").performClick()

    @Test
    fun menuItem_disabledWhenNoChanges() {
        show(marked = false)
        openMenu()
        compose.onNodeWithText("Mark all as usual").assertIsNotEnabled()
    }

    @Test
    fun menuItem_enabledWithAStoredMark() {
        show(marked = true)
        openMenu()
        compose.onNodeWithText("Mark all as usual").assertIsEnabled().performClick()
        assertEquals(listOf("usual"), calls)
    }

    @Test
    fun menuItem_hasAtLeast48dpTouchTarget() {
        show(marked = true)
        openMenu()
        compose.onNodeWithText("Mark all as usual").assertTouchHeightIsAtLeast(48.dp)
    }

    @Test
    fun snackbar_showsCount_andUndoRestores() {
        show(marked = false, pending = listOf(mark, mark.copy(providerId = 8)))
        compose.onNodeWithText("Back to usual · 2 providers").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertTouchHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf("undo"), calls)
    }

    @Test
    fun fontScale2_menuAndSnackbarVisible() {
        show(marked = true, pending = listOf(mark), fontScale = 2f)
        compose.onNodeWithText("Undo").assertIsDisplayed()
        openMenu()
        compose.onNodeWithText("Mark all as usual").assertIsDisplayed()
    }
}
