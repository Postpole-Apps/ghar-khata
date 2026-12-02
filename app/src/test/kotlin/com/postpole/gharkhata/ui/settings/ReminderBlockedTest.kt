package com.postpole.gharkhata.ui.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class ReminderBlockedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)

    private fun createChannel(importance: Int) {
        manager.createNotificationChannel(NotificationChannel(ReminderBlocked.CHANNEL_ID, "Daily reminder", importance))
    }

    @Test fun channelId_isDailyReminder() {
        assertEquals("daily_reminder", ReminderBlocked.CHANNEL_ID)
    }

    @Test fun isBlocked_appDisabled_true() {
        assertTrue(ReminderBlocked.isBlocked(false, NotificationManager.IMPORTANCE_DEFAULT))
    }

    @Test fun isBlocked_channelNone_true() {
        assertTrue(ReminderBlocked.isBlocked(true, NotificationManager.IMPORTANCE_NONE))
    }

    @Test fun isBlocked_channelLowDefaultHigh_false() {
        listOf(
            NotificationManager.IMPORTANCE_LOW,
            NotificationManager.IMPORTANCE_DEFAULT,
            NotificationManager.IMPORTANCE_HIGH,
        ).forEach { assertFalse(ReminderBlocked.isBlocked(true, it)) }
    }

    @Test fun isBlocked_noChannelYet_enabled_false() {
        assertFalse(ReminderBlocked.isBlocked(true, null))
    }

    @Test fun isBlocked_noChannelYet_disabled_true() {
        assertTrue(ReminderBlocked.isBlocked(false, null))
    }

    @Test fun readReminderBlocked_follows_notificationsEnabled() {
        val shadow = shadowOf(manager)
        shadow.setNotificationsEnabled(false)
        assertTrue(readReminderBlocked(context))
        shadow.setNotificationsEnabled(true)
        assertFalse(readReminderBlocked(context))
    }

    @Test fun readReminderBlocked_channelImportanceNone_true() {
        shadowOf(manager).setNotificationsEnabled(true)
        createChannel(NotificationManager.IMPORTANCE_NONE)
        assertTrue(readReminderBlocked(context))
    }

    @Test fun readReminderBlocked_channelDefault_false() {
        shadowOf(manager).setNotificationsEnabled(true)
        createChannel(NotificationManager.IMPORTANCE_DEFAULT)
        assertFalse(readReminderBlocked(context))
    }
}
