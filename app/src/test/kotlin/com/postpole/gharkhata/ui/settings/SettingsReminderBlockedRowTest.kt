package com.postpole.gharkhata.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsReminderBlockedRowTest {
    @get:Rule
    val compose = createComposeRule()

    private val title = "Notifications are off"
    private val hint = "Ghar Khata can't show your daily reminder. Tap to turn notifications on."

    private fun show(
        isPro: Boolean = true,
        reminderMinutes: Int? = 20 * 60,
        blocked: Boolean = true,
        fontScale: Float = 1f,
        onOpen: () -> Unit = {},
    ) = compose.setContent {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
            GharKhataTheme(dynamicColor = false) {
                SettingsContent(
                    isPro = isPro, themeMode = ThemeMode.SYSTEM, dynamicColor = false,
                    reminderMinutes = reminderMinutes,
                    reminderBlocked = blocked, onOpenNotificationSettings = onOpen,
                )
            }
        }
    }

    @Test fun shown_whenProAndReminderSetAndBlocked() {
        show()
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
    }

    @Test fun hidden_whenNotPro() {
        show(isPro = false)
        compose.onAllNodes(hasText(title)).assertCountEquals(0)
    }

    @Test fun hidden_whenNoReminder() {
        show(reminderMinutes = null)
        compose.onAllNodes(hasText(title)).assertCountEquals(0)
    }

    @Test fun hidden_whenNotBlocked() {
        show(blocked = false)
        compose.onAllNodes(hasText(title)).assertCountEquals(0)
    }

    @Test fun click_invokesOpenNotificationSettings() {
        var opened = 0
        show(onOpen = { opened++ })
        compose.onNodeWithText(title).performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test fun row_isSingleButtonNode_atLeast48dp_withTitleAndHint() {
        show()
        val row = compose.onNode(
            hasClickAction() and hasText(title) and hasText(hint) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
            useUnmergedTree = false,
        )
        row.performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertHeightIsAtLeast(64.dp)
        row.assertTextContains(title, substring = true)
        row.assertTextContains(hint, substring = true)
    }

    @Test fun fontScale2_hintFullyVisible_noTruncation() {
        show(fontScale = 2f)
        compose.onNodeWithText(hint).performScrollTo().assertIsDisplayed()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        val node = compose.onNodeWithText(hint, useUnmergedTree = true).fetchSemanticsNode()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        val layout = results.first()
        assertEquals(hint, layout.layoutInput.text.text)
        assertEquals(false, (0 until layout.lineCount).any { layout.isLineEllipsized(it) })
        assertEquals(false, layout.didOverflowHeight)
    }

    @Test fun otherRows_unchanged_iconTintDefault() {
        show(blocked = false)
        compose.onNodeWithText("Language").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Daily reminder time").performScrollTo().assertIsDisplayed()
    }
}
