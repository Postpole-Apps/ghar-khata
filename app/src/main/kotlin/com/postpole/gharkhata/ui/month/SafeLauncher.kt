package com.postpole.gharkhata.ui.month

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.postpole.gharkhata.R

/** Outcome of [launchSafely]. */
internal enum class LaunchResult { LAUNCHED, LAUNCHED_FALLBACK, FAILED }

/**
 * Starts [intent] through [launcher]. A missing handler ([ActivityNotFoundException]) or a blocked intent
 * ([SecurityException]) never propagates: if a [fallback] (e.g. the generic share sheet) is given it is tried next,
 * otherwise (or if that also fails) [LaunchResult.FAILED] is returned. Pure, so it is unit-testable.
 */
internal fun launchSafely(launcher: (Intent) -> Unit, intent: Intent, fallback: Intent? = null): LaunchResult {
    if (tryLaunch(launcher, intent)) return LaunchResult.LAUNCHED
    if (fallback != null && tryLaunch(launcher, fallback)) return LaunchResult.LAUNCHED_FALLBACK
    return LaunchResult.FAILED
}

private fun tryLaunch(launcher: (Intent) -> Unit, intent: Intent): Boolean = try {
    launcher(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Starts [intent] without ever throwing: adds NEW_TASK outside an Activity. The caller reports [LaunchResult.FAILED]. */
internal fun startActivitySafely(context: Context, intent: Intent, fallback: Intent? = null): LaunchResult =
    launchSafely(
        launcher = { i ->
            if (context !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        },
        intent = intent,
        fallback = fallback,
    )

/** Single entry point for external bill shares: shows a Toast on failure. */
internal fun startShareSafely(context: Context, intent: Intent, fallback: Intent? = null): LaunchResult {
    val result = startActivitySafely(context, intent, fallback)
    if (result == LaunchResult.FAILED) {
        Toast.makeText(context, R.string.bill_share_failed, Toast.LENGTH_SHORT).show()
    }
    return result
}

/** Generic "share this text" chooser. */
internal fun textShareChooser(text: String, title: String): Intent =
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        },
        title,
    )
