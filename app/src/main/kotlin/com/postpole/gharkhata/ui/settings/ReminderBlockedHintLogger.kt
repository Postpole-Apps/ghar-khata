package com.postpole.gharkhata.ui.settings

import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents

/** Logs `reminder_blocked_hint_shown` at most once per instance (one Settings visit). */
internal class ReminderBlockedHintLogger(private val analytics: Analytics) {
    private var logged = false

    fun onShown() {
        if (logged) return
        logged = true
        analytics.logEvent(AnalyticsEvents.REMINDER_BLOCKED_HINT_SHOWN)
    }
}
