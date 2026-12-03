package com.postpole.gharkhata.ui.today

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.domain.WeekStart
import com.postpole.gharkhata.ui.month.CalendarGrid
import com.postpole.gharkhata.ui.month.DayCell
import com.postpole.gharkhata.ui.month.DayCellKind
import com.postpole.gharkhata.ui.month.MonthState
import com.postpole.gharkhata.ui.settings.SettingsContent
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class WeekStartUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val saved = Locale.getDefault()

    @Before fun english() = Locale.setDefault(Locale.ENGLISH)

    @After fun restore() = Locale.setDefault(saved)

    // Wed 2 Dec 2026 is selected; today is Thu 3 Dec.
    private val wednesday = LocalDate.of(2026, 12, 2).toEpochDay()
    private val today = wednesday + 1

    private fun showStrip(first: DayOfWeek, fontScale: Float = 1f) = compose.setContent {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
            GharKhataTheme(dynamicColor = false) {
                DayStrip(TodayState(wednesday, today), first, onSelectDate = {})
            }
        }
    }

    private fun left(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().left

    @Test fun dayStrip_mondayFirst_startsOnMonday() {
        showStrip(DayOfWeek.MONDAY)
        assertTrue(left("Mon") < left("Tue"))
        assertTrue(left("Sun") > left("Sat"))
        assertTrue(left("30") < left("2")) // Mon 30 Nov is the first cell; selected 2 Dec is the third
        compose.onNodeWithText("29").assertDoesNotExist()
    }

    @Test fun dayStrip_sundayFirst_startsOnSunday() {
        showStrip(DayOfWeek.SUNDAY)
        assertTrue(left("Sun") < left("Mon"))
        assertTrue(left("Sat") > left("Fri"))
        assertTrue(left("29") < left("30")) // Sun 29 Nov is the first cell; selected 2 Dec is the fourth
        assertTrue(left("30") < left("2"))
    }

    @Test fun dayStrip_futureDaysDisabled() {
        showStrip(DayOfWeek.SUNDAY)
        compose.onNode(hasText("3").and(hasClickAction())).assertIsEnabled()
        compose.onNode(hasText("4").and(hasClickAction())).assertIsNotEnabled()
    }

    @Test fun dayStrip_fontScale2_stillShowsWeekdayName() {
        showStrip(DayOfWeek.SUNDAY, fontScale = 2f)
        compose.onNodeWithText("Sun").assertExists()
        compose.onNodeWithText("Sat").assertExists()
    }

    private fun label(epochDay: Long) {
        compose.setContent { GharKhataTheme(dynamicColor = false) { Text(dateLabel(epochDay, today)) } }
    }

    @Test fun dateLabel_today() {
        label(today)
        compose.onNodeWithText("TODAY · THU, 3 DEC").assertExists()
    }

    @Test fun dateLabel_yesterday() {
        label(wednesday)
        compose.onNodeWithText("YESTERDAY · WED, 2 DEC").assertExists()
    }

    @Test fun dateLabel_twoDaysAgo_hasNeitherPrefix() {
        label(today - 2)
        compose.onNodeWithText("TUE, 1 DEC").assertExists()
    }

    // December 2026 starts on a Tuesday.
    private fun monthState(): MonthState {
        val first = LocalDate.of(2026, 12, 1).toEpochDay()
        val cells = (0 until 31).map { DayCell(first + it, DayCellKind.UNSCHEDULED, false, null) }
        return MonthState(202612, today, loaded = true, cells = cells)
    }

    private fun headerLetters(first: DayOfWeek): List<String> {
        compose.setContent { GharKhataTheme(dynamicColor = false) { CalendarGrid(monthState(), first, onCellClick = {}) } }
        return compose.onAllNodes(hasLetterOnly()).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.left }
            .map { it.config[SemanticsProperties.Text].first().text }
    }

    private fun hasLetterOnly() = androidx.compose.ui.test.SemanticsMatcher("single letter") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.matches(Regex("[A-Za-z]")) == true
    }

    @Test fun monthGrid_mondayFirst_headersStartWithMonday() {
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), headerLetters(DayOfWeek.MONDAY))
    }

    @Test fun monthGrid_sundayFirst_headersStartWithSunday() {
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), headerLetters(DayOfWeek.SUNDAY))
    }

    @Test fun monthGrid_firstOnTuesday_hasLeadingBlanks() {
        compose.setContent { GharKhataTheme(dynamicColor = false) { CalendarGrid(monthState(), DayOfWeek.SUNDAY, onCellClick = {}) } }
        val one = compose.onAllNodes(hasText("1")).fetchSemanticsNodes().minBy { it.boundsInRoot.top }
        val two = compose.onAllNodes(hasText("2")).fetchSemanticsNodes().minBy { it.boundsInRoot.top }
        val colWidth = two.boundsInRoot.left - one.boundsInRoot.left
        // Sunday-first: Tue 1 Dec is the third column, so two blanks come first.
        assertTrue(one.boundsInRoot.left > 1.5f * colWidth)
    }

    @Test fun settingsRow_showsTitleAndCurrentChoice() {
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                SettingsContent(
                    isPro = true, themeMode = ThemeMode.SYSTEM, weekStart = WeekStart.SUNDAY,
                    dynamicColor = false, reminderMinutes = null,
                )
            }
        }
        compose.onNodeWithText("Week starts on").performScrollTo()
        compose.onNode(hasText("Week starts on").and(hasText("Sunday"))).assertExists()
    }
}
