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
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val PLAY_URL = "https://play.google.com/store/apps/details?id=com.postpole.gharkhata"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsShareAppRowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, onShareApp: () -> Unit = {}) = compose.setContent {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
            GharKhataTheme(dynamicColor = false) {
                SettingsContent(
                    isPro = true, themeMode = ThemeMode.SYSTEM, dynamicColor = false,
                    reminderMinutes = null, onShareApp = onShareApp,
                )
            }
        }
    }

    private class Recording : Analytics {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun logEvent(name: String, params: Map<String, Any>) { events += name to params }
        override fun setUserProperty(name: String, value: String?) = Unit
        override fun logScreenView(screenName: String) = Unit
        override fun recordNonFatal(throwable: Throwable) = Unit
    }

    @Test fun shareRow_isVisibleInAbout() {
        var taps = 0
        show(onShareApp = { taps++ })
        compose.onNodeWithText("Send the Play Store link").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Share Ghar Khata").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, taps)
    }

    @Test fun shareRow_launchesActionSend_withPlayUrl() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var shared = 0
        context.shareApp { shared++ }
        val chooser = shadowOf(context as android.app.Application).nextStartedActivity
        assertNotNull(chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val inner = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, inner.action)
        assertEquals("text/plain", inner.type)
        val text = inner.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(text.contains(PLAY_URL))
        assertTrue(text.contains("Your data stays on your device."))
        assertEquals(1, shared)
    }

    @Test fun shareRow_noHandler_showsToastNoCrash() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val failing = object : ContextWrapper(base) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException()
        }
        var shared = 0
        failing.shareApp { shared++ }
        assertEquals(0, shared)
        assertEquals("Couldn't open the share option.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    @Test fun share_logsAppShared_noParams_onceOnSuccess_notOnFailure() {
        val analytics = Recording()
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.shareApp { analytics.logEvent(AnalyticsEvents.APP_SHARED, emptyMap()) }
        val failing = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException()
        }
        failing.shareApp { analytics.logEvent(AnalyticsEvents.APP_SHARED, emptyMap()) }
        assertEquals(listOf("app_shared" to emptyMap<String, Any>()), analytics.events)
    }

    @Test fun fontScale2_rowWraps() {
        show(fontScale = 2f)
        compose.onNodeWithText("Share Ghar Khata").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(64.dp)
        compose.onNodeWithText("Send the Play Store link").performScrollTo().assertIsDisplayed()
    }
}
