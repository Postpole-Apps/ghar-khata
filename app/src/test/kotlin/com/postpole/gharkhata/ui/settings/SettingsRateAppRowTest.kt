package com.postpole.gharkhata.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.BuildConfig
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsRateAppRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, onRateApp: () -> Unit = {}) = compose.setContent {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
            GharKhataTheme(dynamicColor = false) {
                SettingsContent(
                    isPro = true, themeMode = ThemeMode.SYSTEM, dynamicColor = false,
                    reminderMinutes = null, onRateApp = onRateApp,
                )
            }
        }
    }

    private class FailingContext(base: Context) : ContextWrapper(base) {
        val attempted = mutableListOf<Intent>()
        override fun startActivity(intent: Intent) {
            attempted += intent
            throw ActivityNotFoundException()
        }
    }

    @Test fun intents_marketThenHttps_withApplicationId() {
        val market = playMarketIntent()
        val web = playWebIntent()
        assertEquals(Intent.ACTION_VIEW, market.action)
        assertEquals("market://details?id=${BuildConfig.APPLICATION_ID}", market.dataString)
        assertEquals(Intent.ACTION_VIEW, web.action)
        assertEquals("https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}", web.dataString)
    }

    @Test fun rateApp_bothLaunchesFail_failureCallbackRunsOnce_noCrash() {
        val ctx = FailingContext(ApplicationProvider.getApplicationContext())
        var failed = 0
        ctx.rateApp { failed++ }
        assertEquals(2, ctx.attempted.size)
        assertEquals(playMarketIntent().dataString, ctx.attempted[0].dataString)
        assertEquals(playWebIntent().dataString, ctx.attempted[1].dataString)
        assertEquals(1, failed)
    }

    @Test fun rateApp_marketFails_httpsFallbackLaunches_noFailure() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val started = mutableListOf<Intent>()
        val ctx = object : ContextWrapper(base) {
            override fun startActivity(intent: Intent) {
                if (intent.dataString?.startsWith("market:") == true) throw ActivityNotFoundException()
                started += intent
            }
        }
        var failed = 0
        ctx.rateApp { failed++ }
        assertEquals(0, failed)
        assertEquals(playWebIntent().dataString, started.single().dataString)
    }

    @Test fun rateRow_english_visibleAndClickable() {
        var taps = 0
        show(onRateApp = { taps++ })
        compose.onNodeWithText("Opens the Play Store").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Rate Ghar Khata").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, taps)
    }

    @Test @Config(sdk = [32], qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun rateRow_hindi_visibleAndClickable() {
        Locale.setDefault(Locale("hi"))
        var taps = 0
        show(onRateApp = { taps++ })
        compose.onNodeWithText("Play Store खुलेगा").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("घर खाता को रेटिंग दें").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, taps)
    }

    @Test fun fontScale2_rowWraps() {
        show(fontScale = 2f)
        compose.onNodeWithText("Rate Ghar Khata").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(64.dp)
        compose.onNodeWithText("Opens the Play Store").performScrollTo().assertIsDisplayed()
    }
}
