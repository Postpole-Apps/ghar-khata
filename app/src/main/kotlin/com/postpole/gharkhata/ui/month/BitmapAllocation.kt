package com.postpole.gharkhata.ui.month

import android.graphics.Bitmap

/** Smallest width the half-resolution retry may use; below this the card would be unreadable. */
internal const val MIN_RETRY_WIDTH = 270

/**
 * Pure retry decision after an [OutOfMemoryError] while allocating the card bitmap: the width for the single
 * retry (half of [width]), or null when a retry was already made or the half width would be too small.
 */
internal fun halfResolutionRetryWidth(width: Int, alreadyRetried: Boolean): Int? =
    if (alreadyRetried) null else (width / 2).takeIf { it >= MIN_RETRY_WIDTH }

/**
 * Allocates the card bitmap at [width]. [OutOfMemoryError] is caught only around the allocation itself and
 * retried once at half resolution (see [halfResolutionRetryWidth]); a second failure propagates to the
 * caller's guard. The layout is arithmetic on the width, so the card looks the same, just smaller.
 * The caller reads the real width from the returned [Bitmap].
 */
internal fun createBitmapWithRetry(
    width: Int,
    heightFor: (Int) -> Int,
    create: (Int, Int) -> Bitmap = { w, h -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) },
): Bitmap {
    val first: OutOfMemoryError = try {
        return create(width, heightFor(width))
    } catch (e: OutOfMemoryError) {
        e
    }
    val retryWidth = halfResolutionRetryWidth(width, alreadyRetried = false) ?: throw first
    return create(retryWidth, heightFor(retryWidth))
}
