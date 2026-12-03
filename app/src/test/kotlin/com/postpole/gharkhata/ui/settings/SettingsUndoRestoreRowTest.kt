package com.postpole.gharkhata.ui.settings

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.ThemeMode
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h800dp-xhdpi")
class SettingsUndoRestoreRowTest {
    @get:Rule
    val compose = createComposeRule()

    private val savedAt = 1_700_000_000_000L
    private val title = "Undo last restore"

    private fun show(savedAtMillis: Long?, onUndo: () -> Unit = {}) = compose.setContent {
        GharKhataTheme(dynamicColor = false) {
            SettingsContent(
                isPro = true, themeMode = ThemeMode.SYSTEM, dynamicColor = false, reminderMinutes = null,
                undoRestoreSavedAtMillis = savedAtMillis, onUndoRestore = onUndo,
            )
        }
    }

    private fun localized(locale: Locale, id: Int, vararg args: Any): String {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config).getString(id, *args)
    }

    @Test fun row_hidden_whenNoCopy() {
        show(null)
        compose.onNodeWithText(title).assertDoesNotExist()
    }

    @Test fun row_shown_withDateTimeInSubtitle() {
        show(savedAt)
        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(savedAt))
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Put back the data you had before restoring · $date", substring = true).assertExists()
    }

    @Test fun row_isSingleButtonNode_atLeast48dp() {
        show(savedAt)
        compose.onNodeWithText(title).performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test fun click_invokesUndo() {
        var taps = 0
        show(savedAt) { taps++ }
        compose.onNodeWithText(title).performScrollTo().performClick()
        assertEquals(1, taps)
    }

    private fun showDialog(fontScale: Float = 1f, onConfirm: () -> Unit = {}, onDismiss: () -> Unit = {}) =
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) { UndoRestoreDialog(onConfirm, onDismiss) }
            }
        }

    @Test fun confirmDialog_buttonsAtLeast48dp() {
        showDialog()
        compose.onNodeWithText("Put back").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp)
    }

    @Test fun confirm_invokesUndo() {
        var confirmed = 0
        showDialog(onConfirm = { confirmed++ })
        compose.onNodeWithText("Put back").performClick()
        assertEquals(1, confirmed)
    }

    @Test fun cancel_doesNot() {
        var confirmed = 0
        var dismissed = 0
        showDialog(onConfirm = { confirmed++ }, onDismiss = { dismissed++ })
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, confirmed)
        assertEquals(1, dismissed)
    }

    @Test fun fontScale2_dialogScrolls_buttonsReachable() {
        showDialog(fontScale = 2f)
        compose.onNodeWithText("Put back").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithText("Undo the last restore?").assertIsDisplayed()
    }

    @Test fun eventMessages_everyNewEvent_nonEmpty_inEnglishAndHindi() {
        val ids = listOf(
            R.string.backup_undo_done, R.string.backup_undo_unavailable, R.string.backup_undo_failed,
            R.string.backup_imported_no_undo, R.string.backup_undo_title, R.string.backup_undo_confirm_title,
            R.string.backup_undo_confirm_message, R.string.backup_undo_confirm_action,
        )
        for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("hi"))) {
            ids.forEach { assertTrue(localized(locale, it).isNotBlank()) }
            assertTrue(localized(locale, R.string.backup_undo_hint, "x").contains("x"))
        }
    }

    @Test fun importConfirmMessage_noLongerSaysCannotBeUndone() {
        val en = localized(Locale.ENGLISH, R.string.backup_import_confirm_message)
        assertFalse(en.contains("can't be undone"))
        assertTrue(en.contains("24 hours"))
        val hi = localized(Locale.forLanguageTag("hi"), R.string.backup_import_confirm_message)
        assertFalse(hi.contains("वापस नहीं किया जा सकता"))
    }
}
