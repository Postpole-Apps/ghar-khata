package com.postpole.gharkhata.ui.settings

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class NotificationSettingsIntentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test fun appDisabled_opensAppNotificationSettings_withPackage() {
        shadowOf(manager).setNotificationsEnabled(false)
        val intent = NotificationSettingsIntent.build(context)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertNull(intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    @Test fun appEnabled_channelBlocked_opensChannelSettings_withPackageAndChannelId() {
        shadowOf(manager).setNotificationsEnabled(true)
        val intent = NotificationSettingsIntent.build(context)
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertEquals("daily_reminder", intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
    }

    @Test fun appDetails_hasPackageUri() {
        val intent = NotificationSettingsIntent.appDetails(context)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:${context.packageName}", intent.data.toString())
    }
}
