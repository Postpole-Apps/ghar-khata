package com.postpole.gharkhata.ui.settings

import androidx.core.os.LocaleListCompat
import com.postpole.gharkhata.analytics.Analytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLanguageTest {
    private class Recording : Analytics {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun logEvent(name: String, params: Map<String, Any>) { events += name to params }
        override fun setUserProperty(name: String, value: String?) = Unit
        override fun logScreenView(screenName: String) = Unit
        override fun recordNonFatal(throwable: Throwable) = Unit
    }

    @Test fun system_mapsToEmptyList() {
        assertTrue(AppLanguage.SYSTEM.toLocaleList().isEmpty)
    }

    @Test fun en_and_hi_mapToTheirLocale() {
        assertEquals("en", AppLanguage.ENGLISH.toLocaleList()[0]?.language)
        assertEquals("hi", AppLanguage.HINDI.toLocaleList()[0]?.language)
    }

    @Test fun storedLocales_roundTrip_andInvalidFallsBackToSystem() {
        assertEquals(AppLanguage.HINDI, AppLanguage.fromLocales(LocaleListCompat.forLanguageTags("hi-IN")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocales(LocaleListCompat.forLanguageTags("en")))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLocales(LocaleListCompat.getEmptyLocaleList()))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLocales(LocaleListCompat.forLanguageTags("fr")))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("not-a-tag"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
    }

    @Test fun change_logsExactEnumValue_once() {
        val a = Recording()
        assertTrue(logLanguageChange(a, AppLanguage.SYSTEM, AppLanguage.HINDI))
        assertEquals(listOf("settings_language_changed" to mapOf<String, Any>("language" to "hi")), a.events)
    }

    @Test fun sameChoice_logsNothing() {
        val a = Recording()
        assertFalse(logLanguageChange(a, AppLanguage.ENGLISH, AppLanguage.ENGLISH))
        assertTrue(a.events.isEmpty())
    }
}
