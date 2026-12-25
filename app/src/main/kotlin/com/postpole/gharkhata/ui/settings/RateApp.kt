package com.postpole.gharkhata.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.postpole.gharkhata.BuildConfig
import com.postpole.gharkhata.ui.month.LaunchResult
import com.postpole.gharkhata.ui.month.startActivitySafely

/** `market://` deep link to this app's Play listing. */
internal fun playMarketIntent(packageId: String = BuildConfig.APPLICATION_ID): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId"))

/** Web listing, used when no Play Store handler exists for [playMarketIntent]. */
internal fun playWebIntent(packageId: String = BuildConfig.APPLICATION_ID): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageId"))

/**
 * Opens the Play listing (market:// first, https fallback) through the crash-safe launcher. Never throws;
 * [onFailed] runs once when neither intent could be started.
 */
internal fun Context.rateApp(onFailed: () -> Unit) {
    if (startActivitySafely(this, playMarketIntent(), playWebIntent()) == LaunchResult.FAILED) onFailed()
}
