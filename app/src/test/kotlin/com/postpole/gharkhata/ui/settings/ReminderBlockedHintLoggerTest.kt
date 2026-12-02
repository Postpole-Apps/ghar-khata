package com.postpole.gharkhata.ui.settings

import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderBlockedHintLoggerTest {
    private class RecordingAnalytics : Analytics {
        val events = CopyOnWriteArrayList<Pair<String, Map<String, Any>>>()

        override fun logEvent(name: String, params: Map<String, Any>) {
            events += name to params
        }

        override fun setUserProperty(name: String, value: String?) = Unit
        override fun logScreenView(screenName: String) = Unit
        override fun recordNonFatal(throwable: Throwable) = Unit
    }

    @Test fun onShown_twice_logsOnce() {
        val a = RecordingAnalytics()
        val logger = ReminderBlockedHintLogger(a)
        logger.onShown()
        logger.onShown()
        assertEquals(listOf("reminder_blocked_hint_shown"), a.events.map { it.first })
    }

    @Test fun newInstance_logsAgain() {
        val a = RecordingAnalytics()
        ReminderBlockedHintLogger(a).onShown()
        ReminderBlockedHintLogger(a).onShown()
        assertEquals(2, a.events.size)
    }

    @Test fun eventsHaveNoParams() {
        val a = RecordingAnalytics()
        ReminderBlockedHintLogger(a).onShown()
        assertTrue(a.events.all { it.second.isEmpty() })
        assertEquals("reminder_blocked_hint_shown", AnalyticsEvents.REMINDER_BLOCKED_HINT_SHOWN)
        assertEquals("reminder_notification_settings_opened", AnalyticsEvents.REMINDER_NOTIFICATION_SETTINGS_OPENED)
    }
}
