package com.postpole.gharkhata.ui.month

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class SafeLauncherTest {
    private val wa = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/911234567890"))
    private val chooser = textShareChooser("bill", "Share")

    @Test
    fun launches_normally() {
        val started = mutableListOf<Intent>()
        assertEquals(LaunchResult.LAUNCHED, launchSafely({ started += it }, wa, chooser))
        assertEquals(listOf(wa), started)
    }

    @Test
    fun throwingLauncher_returnsFailed_withoutException() {
        assertEquals(LaunchResult.FAILED, launchSafely({ throw ActivityNotFoundException() }, chooser))
        assertEquals(LaunchResult.FAILED, launchSafely({ throw SecurityException("blocked") }, chooser))
    }

    @Test
    fun targetedAppMissing_usesGenericChooser() {
        val started = mutableListOf<Intent>()
        val result = launchSafely({ i -> if (i === wa) throw ActivityNotFoundException() else started += i }, wa, chooser)
        assertEquals(LaunchResult.LAUNCHED_FALLBACK, result)
        assertSame(chooser, started.single())
    }

    @Test
    fun yearShare_noHandler_returnsFailed_withoutException() {
        val base = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val ctx = object : android.content.ContextWrapper(base) {
            override fun startActivity(intent: Intent) = throw ActivityNotFoundException()
        }
        assertEquals(LaunchResult.FAILED, shareYearText(ctx, "year"))
    }

    @Test
    fun targetedAppBlocked_andChooserFails_returnsFailed() {
        val result = launchSafely({ throw SecurityException() }, wa, chooser)
        assertEquals(LaunchResult.FAILED, result)
    }
}
