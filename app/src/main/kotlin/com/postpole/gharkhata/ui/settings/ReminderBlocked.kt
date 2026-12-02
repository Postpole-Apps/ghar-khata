package com.postpole.gharkhata.ui.settings

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat

object ReminderBlocked {
    /** Must match the channel id used by ReminderWorker ("daily_reminder"). */
    const val CHANNEL_ID = "daily_reminder"

    /** channelImportance is null when the channel hasn't been created yet (before the first reminder was posted). */
    fun isBlocked(appNotificationsEnabled: Boolean, channelImportance: Int?): Boolean =
        !appNotificationsEnabled || channelImportance == NotificationManager.IMPORTANCE_NONE
}

internal fun readReminderBlocked(context: Context): Boolean {
    val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(ReminderBlocked.CHANNEL_ID)
    return ReminderBlocked.isBlocked(enabled, channel?.importance)
}
