package com.postpole.gharkhata.ui.settings

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsPrivacy
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BackupRejectReason
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class BackupRejectionTest {
    private val keys = listOf(
        R.string.backup_import_invalid,
        R.string.backup_import_newer,
        R.string.backup_import_corrupt,
        R.string.backup_import_too_large,
    )

    private fun localized(tag: String): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }

    @Test
    fun rejectionMessages_everyReason_nonEmpty_inEnglishAndHindi() {
        listOf("en", "hi").forEach { tag ->
            val context = localized(tag)
            val texts = keys.map { context.getString(it) }
            texts.forEach { assertTrue("$tag: empty", it.isNotBlank()) }
            assertEquals("$tag: messages must differ", texts.size, texts.toSet().size)
        }
        // Hindi really is translated, not an English fallback.
        keys.forEach { assertTrue(localized("en").getString(it) != localized("hi").getString(it)) }
    }

    @Test
    fun eventMapping_everyReason_hasDistinctMessage() {
        val context = localized("en")
        val resIds = BackupRejectReason.entries.map { importRejectedMessageRes(it) }
        assertEquals(BackupRejectReason.entries.size, resIds.toSet().size)
        assertEquals(keys.toSet(), resIds.toSet())
        assertEquals(resIds.size, resIds.map { context.getString(it) }.toSet().size)
    }

    @Test
    fun logImportRejected_logsOneEvent_withReasonEnum_only() {
        BackupRejectReason.entries.forEach { reason ->
            val analytics = RecordingAnalytics()
            logImportRejected(analytics, reason)
            assertEquals(listOf(AnalyticsEvents.BACKUP_IMPORT_REJECTED), analytics.events.toList())
            assertEquals("backup_import_rejected", analytics.params.single().first)
            assertEquals(mapOf<String, Any>(AnalyticsParams.REASON to reason.analytics), analytics.params.single().second)
            AnalyticsPrivacy.assertAllPrivate(analytics.params)
        }
    }
}
