package com.postpole.gharkhata.ui.pro

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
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

/** Every [ProBenefit] the sheet advertises is drawn, in English and Hindi, with and without the ads line. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ProSheetBenefitsRenderTest {
    @get:Rule
    val compose = createComposeRule()

    /** Shows the sheet body and returns the localized title of each benefit that should be on it. */
    private fun show(tag: String, showNoAds: Boolean, fontScale: Float = 1.0f): List<String> {
        val titles = mutableListOf<String>()
        compose.setContent {
            WithLocaleAndFontScale(tag, fontScale) {
                GharKhataTheme(dynamicColor = false) {
                    titles.clear()
                    ProBenefit.forSheet(showNoAds).forEach { titles += stringResource(it.titleRes) }
                    ProSheetContent(
                        ProSheetState(price = "₹199", showNoAds = showNoAds), ProReason.GENERAL,
                        onBuy = {}, onRestore = {},
                    )
                }
            }
        }
        return titles.toList()
    }

    private fun assertAllRendered(titles: List<String>, expectedCount: Int) {
        assertEquals(expectedCount, titles.size)
        assertEquals("benefit titles must be distinct", titles.size, titles.toSet().size)
        titles.forEach { title ->
            compose.onNode(hasText(title)).performScrollTo()
            compose.onNode(hasText(title)).assertExists()
        }
    }

    @Test fun english_everyBenefitIsShown() =
        assertAllRendered(show("en", showNoAds = false), ProBenefit.entries.size - 1)

    @Test fun hindi_everyBenefitIsShown() =
        assertAllRendered(show("hi", showNoAds = false), ProBenefit.entries.size - 1)

    @Test fun english_withNoAds_everyBenefitIsShown() =
        assertAllRendered(show("en", showNoAds = true), ProBenefit.entries.size)

    @Test fun hindi_withNoAds_everyBenefitIsShown() =
        assertAllRendered(show("hi", showNoAds = true), ProBenefit.entries.size)

    @Test fun english_fontScale2_rendersWithoutClippedText() {
        show("en", showNoAds = true, fontScale = 2.0f)
        compose.assertNoClippedText()
    }

    @Test fun hindi_fontScale2_rendersWithoutClippedText() {
        show("hi", showNoAds = true, fontScale = 2.0f)
        compose.assertNoClippedText()
    }
}
