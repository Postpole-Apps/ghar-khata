package com.postpole.gharkhata.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.WithLocaleAndFontScale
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
class SettingsProHeroTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(tag: String, fontScale: Float, withNoAds: Boolean) {
        compose.setContent {
            WithLocaleAndFontScale(tag, fontScale) {
                GharKhataTheme(dynamicColor = false) {
                    SettingsContent(
                        isPro = false, themeMode = ThemeMode.SYSTEM, dynamicColor = false, reminderMinutes = null,
                        removeAds = if (withNoAds) RemoveAdsOffer.Price("₹99") else null,
                    )
                }
            }
        }
    }

    /** The hero is one clickable (merged) element that carries every expected phrase. */
    private fun assertHero(tag: String, fontScale: Float, withNoAds: Boolean, vararg parts: String) {
        show(tag, fontScale, withNoAds)
        var matcher = hasClickAction()
        parts.forEach { matcher = matcher and hasText(it, substring = true) }
        val hero = compose.onAllNodes(matcher)
        assertEquals(1, hero.fetchSemanticsNodes().size)
        hero[0].assertIsDisplayed()
        compose.assertNoClippedText()
    }

    @Test fun english_withoutAds() =
        assertHero("en", 1f, false, "unlimited providers", "bill image or PDF", "greeting and footer", "CSV", "year summary")

    @Test fun english_withAds_mentionsNoAds() =
        assertHero("en", 1f, true, "greeting and footer", "year summary", "no ads")

    @Test fun hindi_withoutAds() =
        assertHero("hi", 1f, false, "असीमित सेवाएँ", "अभिवादन", "CSV", "साल का सारांश")

    @Test fun hindi_withAds_mentionsNoAds() =
        assertHero("hi", 1f, true, "अभिवादन", "साल का सारांश", "कोई विज्ञापन नहीं")

    @Test fun english_fontScale2_wrapsWithoutClipping() =
        assertHero("en", 2f, true, "year summary", "no ads")

    @Test fun hindi_fontScale2_wrapsWithoutClipping() =
        assertHero("hi", 2f, true, "साल का सारांश")
}
