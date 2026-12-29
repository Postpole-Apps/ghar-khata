package com.postpole.gharkhata.ui.pro

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.ui.provider.FREE_ACTIVE_PROVIDER_LIMIT
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Pro sheet shows every gated Pro feature once, from the single [proBenefits] list. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ProBenefitsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun listHasHouseholdPackAndPersonalGreetingFooter() {
        val titles = proBenefits(showNoAds = false).map { it.titleRes }
        assertTrue(R.string.pro_feature_household_pack in titles)
        assertTrue(R.string.pro_benefit_personal_bill in titles)
    }

    @Test fun everyGatedFeatureAppearsExactlyOnce() {
        val titles = proBenefits(showNoAds = true).map { it.titleRes }
        assertEquals(titles.size, titles.toSet().size)
        assertEquals(
            setOf(
                R.string.pro_benefit_providers, R.string.pro_benefit_image, R.string.pro_benefit_csv,
                R.string.pro_benefit_reminder, R.string.pro_benefit_year, R.string.pro_feature_household_pack,
                R.string.pro_benefit_personal_bill, R.string.pro_benefit_no_ads,
            ),
            titles.toSet(),
        )
    }

    @Test fun noAdsLineOnlyWhenShipping() {
        assertTrue(R.string.pro_benefit_no_ads !in proBenefits(showNoAds = false).map { it.titleRes })
    }

    private fun assertEveryBenefitRenders(fontScale: Float = 1f) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent {
            GharKhataTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    ProSheetContent(ProSheetState(price = "₹199", showNoAds = true), ProReason.GENERAL, onBuy = {}, onRestore = {})
                }
            }
        }
        proBenefits(showNoAds = true).forEach { b ->
            compose.onNodeWithText(context.getString(b.titleRes)).performScrollTo().assertIsDisplayed()
            b.noteRes?.let { compose.onNodeWithText(context.getString(it, FREE_ACTIVE_PROVIDER_LIMIT)).assertExists() }
        }
    }

    @Test @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    fun everyBenefitRendersInEnglish() = assertEveryBenefitRenders()

    @Test @Config(qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun everyBenefitRendersInHindi() = assertEveryBenefitRenders()

    @Test @Config(qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun everyBenefitRendersAt200PercentFont() = assertEveryBenefitRenders(fontScale = 2f)
}
