package com.postpole.gharkhata.ui.settings

import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.postpole.gharkhata.data.BackupSummary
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
class ImportConfirmDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        summary: BackupSummary,
        locale: Locale = Locale.ENGLISH,
        onConfirm: () -> Unit = {},
        onDismiss: () -> Unit = {},
    ) = compose.setContent {
        val base = LocalContext.current
        val config = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
        val localized = base.createConfigurationContext(config)
        CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides config) {
            GharKhataTheme(dynamicColor = false) { ImportConfirmDialog(summary, onConfirm, onDismiss) }
        }
    }

    private fun dateText(millis: Long) =
        java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(millis))

    @Test fun english_plural_countsAndDate_andExistingWarningKept() {
        val at = 1_700_000_000_000L
        show(BackupSummary(providers = 3, markedDays = 120, exportedAt = at))
        compose.onNodeWithText("The selected file has 3 providers and 120 marked days.").assertExists()
        compose.onNodeWithText("Backup made on ${dateText(at)}.").assertExists()
        compose.onNodeWithText("24 hours", substring = true).assertExists()
    }

    @Test fun english_singular_noDateLine() {
        show(BackupSummary(providers = 1, markedDays = 1, exportedAt = null))
        compose.onNodeWithText("The selected file has 1 provider and 1 marked day.").assertExists()
        compose.onNodeWithText("Backup made on", substring = true).assertDoesNotExist()
    }

    @Test fun hindi_singularAndPlural() {
        val hi = Locale.forLanguageTag("hi")
        show(BackupSummary(providers = 1, markedDays = 5, exportedAt = null), hi)
        compose.onNodeWithText("चुनी हुई फ़ाइल में 1 सेवा और 5 दर्ज किए हुए दिन हैं।").assertExists()
    }

    @Test fun hindi_pluralProviders_singleDay() {
        val hi = Locale.forLanguageTag("hi")
        show(BackupSummary(providers = 2, markedDays = 1, exportedAt = null), hi)
        compose.onNodeWithText("चुनी हुई फ़ाइल में 2 सेवाएँ और 1 दर्ज किया हुआ दिन हैं।").assertExists()
    }

    @Test fun buttons_invokeCallbacks() {
        var confirmed = 0
        var dismissed = 0
        show(BackupSummary(1, 0, null), onConfirm = { confirmed++ }, onDismiss = { dismissed++ })
        compose.onNodeWithText("Replace data").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }
}
