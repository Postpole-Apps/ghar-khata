package com.postpole.gharkhata.ui.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.postpole.gharkhata.data.BillingMode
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
class TodayAwayDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 3).toEpochDay()
    private val maid = ProviderEntity(
        id = 7, name = "Sunita didi", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )

    private fun content(state: TodayState, undo: List<Pair<Long, Long>> = emptyList(), onUndoAway: () -> Unit = {}, fontScale: Float = 1f) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    TodayContent(
                        state = state,
                        onSelectDate = {}, onCycle = {}, onSetQty = { _, _, _ -> }, onReset = {}, onAddExtra = {},
                        onAddProvider = {}, onPreset = {}, onOpenPro = {},
                        pendingAwayUndo = undo,
                        onUndoAway = onUndoAway,
                    )
                }
            }
        }
    }

    private fun confirm(
        preview: AwayPreview?,
        providers: List<ProviderEntity> = listOf(maid),
        checked: Set<Long> = setOf(7L),
        onToggle: (Long, Boolean) -> Unit = { _, _ -> },
        fontScale: Float = 1f,
    ) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    AwayConfirmDialog("3 Nov – 12 Nov 2026", providers, checked, onToggle, preview, onApply = {}, onDismiss = {})
                }
            }
        }
    }

    @Test
    fun menuItem_disabledWithNoProviders() {
        content(TodayState(day, day, activeCount = 0))
        compose.onNodeWithContentDescriptionMore().performClick()
        compose.onNodeWithText("I was away…").assertIsNotEnabled()
    }

    @Test
    fun menuItem_enabledWithProviders() {
        content(TodayState(day, day, rows = listOf(TodayRow(maid, null, true)), activeCount = 1, activeProviders = listOf(maid)))
        compose.onNodeWithContentDescriptionMore().performClick()
        compose.onNodeWithText("I was away…").assertIsEnabled()
    }

    @Test
    fun confirm_disabledWhenNothingToMark() {
        confirm(AwayPreview.Ready(days = 0, settledAffected = false))
        compose.onNodeWithText("No scheduled days to mark in these dates.").assertIsDisplayed()
        compose.onNodeWithText("Mark absent").assertIsNotEnabled()
    }

    @Test
    fun confirm_disabledWhenTooLong_enabledWhenReady() {
        confirm(AwayPreview.Invalid(com.postpole.gharkhata.domain.AwayInvalid.TOO_LONG))
        compose.onNodeWithText("Choose up to 31 days.").assertIsDisplayed()
        compose.onNodeWithText("Mark absent").assertIsNotEnabled()
    }

    @Test
    fun confirm_enabledWithDays_showsPluralCount() {
        confirm(AwayPreview.Ready(days = 1, settledAffected = false))
        compose.onNodeWithText("1 scheduled day will be marked absent.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Mark absent").assertIsEnabled()
    }

    @Test
    fun checklistRow_isSingleToggleNode_atLeast48dp() {
        val toggles = mutableListOf<Pair<Long, Boolean>>()
        confirm(AwayPreview.Ready(3, false), onToggle = { id, on -> toggles += id to on })
        val row = compose.onAllNodes(isToggleable()).onFirst()
        val node = row.fetchSemanticsNode()
        assertTrue(node.layoutInfo.height / node.layoutInfo.density.density >= 48f - 0.01f)
        assertEquals(1, compose.onAllNodes(isToggleable()).fetchSemanticsNodes().size)
        compose.onNodeWithText("Sunita didi").performClick()
        assertEquals(listOf(7L to false), toggles)
    }

    @Test
    fun settledWarning_shownWhenFlagged() {
        confirm(AwayPreview.Ready(2, settledAffected = true))
        compose.onNodeWithText("Some of these months are already marked paid. Their bills will change.").assertIsDisplayed()
    }

    @Test
    fun settledWarning_hiddenWhenNotFlagged() {
        confirm(AwayPreview.Ready(2, settledAffected = false))
        compose.onAllNodes(hasText("already marked paid", substring = true)).assertCountEquals(0)
    }

    @Test
    fun fontScale2_dialogScrolls_buttonsReachable() {
        val many = (1L..8L).map { maid.copy(id = it, name = "Provider number $it with a fairly long name") }
        confirm(AwayPreview.Ready(5, settledAffected = true), providers = many, checked = many.map { it.id }.toSet(), fontScale = 2f)
        compose.onNodeWithText("Mark absent").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithText("Some of these months are already marked paid. Their bills will change.").performScrollTo()
    }

    @Test
    fun afterApply_snackbarShowsUndo() {
        var undone = 0
        content(
            TodayState(day, day, rows = listOf(TodayRow(maid, null, true)), activeCount = 1, activeProviders = listOf(maid)),
            undo = listOf(7L to day, 7L to day - 1),
            onUndoAway = { undone++ },
        )
        compose.onNodeWithText("2 days marked absent").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(1, undone)
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithContentDescriptionMore() =
    onNodeWithContentDescription("More options")
