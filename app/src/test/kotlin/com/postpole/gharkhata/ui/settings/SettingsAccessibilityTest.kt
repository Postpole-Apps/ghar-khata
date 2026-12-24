package com.postpole.gharkhata.ui.settings

import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.WithLocaleAndFontScale
import com.postpole.gharkhata.ui.assertMinTouchTarget
import com.postpole.gharkhata.ui.assertNoClippedText
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(tag: String, fontScale: Float, isPro: Boolean = false, reminderMinutes: Int? = 8 * 60) {
        compose.setContent {
            WithLocaleAndFontScale(tag, fontScale) {
                GharKhataTheme(dynamicColor = false) {
                    SettingsContent(
                        isPro = isPro, themeMode = ThemeMode.SYSTEM, dynamicColor = false,
                        reminderMinutes = reminderMinutes, showWidgetPin = true, showPrivacyOptions = true,
                        removeAds = RemoveAdsOffer.Price("₹99"),
                    )
                }
            }
        }
    }

    @Test fun english_switchRow_isOneToggleableElementWithTheRowLabel() {
        show("en", 1.0f)
        val row = compose.onNode(isToggleable())
        row.assertIsToggleable()
        compose.onAllNodes(isToggleable()).assertCountEquals1()
        // The switch does not announce separately: the row's merged node carries the label.
        compose.onNode(isToggleable() and hasText("Dynamic colour")).assertExists()
        compose.onNode(isToggleable() and hasText("Dynamic colour")).performScrollTo()
    }

    @Test fun english_rows_meet48dp() {
        show("en", 1.0f)
        listOf("Language", "Theme", "Share Ghar Khata", "Week starts on").forEach { label ->
            val node = compose.onNode(hasText(label, substring = true) and hasClickAction()).also { it.performScrollTo() }
            compose.assertMinTouchTarget(label, node)
        }
        compose.assertMinTouchTarget("Dynamic colour", compose.onNode(isToggleable()).also { it.performScrollTo() })
    }

    @Test fun english_proBadge_isReadWithItsRowLabel() {
        show("en", 1.0f)
        // The badge sits inside the clickable row, so it is announced as part of "Export ... as CSV ... Pro".
        val rows = compose.onAllNodes(hasText("Pro") and hasText("as CSV", substring = true) and hasClickAction())
        assertEquals(1, rows.fetchSemanticsNodes().size)
    }

    @Test fun hindi_switchRow_isOneToggleableElementWithTheRowLabel() {
        show("hi", 1.0f)
        compose.onNode(isToggleable() and hasText("डायनामिक रंग")).assertExists()
    }

    @Test fun reminderTurnOff_isReachableAsCustomActionOnTheRow() {
        show("en", 1.0f, isPro = true)
        val row = compose.onNode(hasText("Daily reminder", substring = true) and hasClickAction()).fetchSemanticsNode()
        val labels = row.config[androidx.compose.ui.semantics.SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Turn off"), labels)
    }

    @Test fun english_fontScale2_rendersWithoutClippedText() {
        show("en", 2.0f)
        compose.assertNoClippedText()
    }

    @Test fun hindi_fontScale2_rendersWithoutClippedText() {
        show("hi", 2.0f)
        compose.assertNoClippedText()
    }

    @Test fun english_fontScale2_proUserRendersWithoutClippedText() {
        show("en", 2.0f, isPro = true)
        compose.assertNoClippedText()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals1() {
        assertEquals(1, fetchSemanticsNodes().size)
    }
}
