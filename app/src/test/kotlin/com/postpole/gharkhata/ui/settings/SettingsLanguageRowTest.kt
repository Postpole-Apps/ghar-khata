package com.postpole.gharkhata.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsLanguageRowTest {
    @get:Rule
    val compose = createComposeRule()

    @After fun reset() = AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())

    private fun showDialog(fontScale: Float = 1f, onChoose: (AppLanguage) -> Unit = {}, onDismiss: () -> Unit = {}) =
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    LanguageDialog(current = AppLanguage.SYSTEM, onDismiss = onDismiss, onChoose = onChoose)
                }
            }
        }

    @Test fun languageRow_isClickable_andShowsSubtitle() {
        var opened = 0
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                SettingsContent(
                    isPro = true, themeMode = ThemeMode.SYSTEM, dynamicColor = false,
                    reminderMinutes = null, onLanguage = { opened++ },
                )
            }
        }
        compose.onNode(hasText("System default ·", substring = true)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Language").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, opened)
    }

    @Test fun dialog_selectHindi_appliesHiLocale() {
        showDialog(onChoose = { AppCompatDelegate.setApplicationLocales(it.toLocaleList()) })
        compose.onNodeWithText("Hindi").performClick()
        assertEquals("hi", AppCompatDelegate.getApplicationLocales()[0]?.language)
    }

    @Test fun dialog_cancel_keepsLocale() {
        var dismissed = 0
        showDialog(onChoose = { AppCompatDelegate.setApplicationLocales(it.toLocaleList()) }, onDismiss = { dismissed++ })
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, dismissed)
        assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)
    }

    @Test fun dialog_rows_atLeast48dp() {
        showDialog()
        listOf("System default", "English", "Hindi").forEach {
            compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp)
        }
    }

    @Test fun fontScale2_dialogButtonsVisible() {
        showDialog(fontScale = 2f)
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }
}
