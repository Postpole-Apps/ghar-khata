package com.postpole.gharkhata.analytics

import android.util.Log
import kotlinx.coroutines.CancellationException

/**
 * Runs [block]; any non-cancellation exception is reported through [report] and [fallback] is returned
 * instead. [CancellationException] is always rethrown so structured concurrency keeps working.
 * Never include personal data in what is reported: only the throwable goes out.
 */
internal suspend inline fun <T> guardedSuspend(
    fallback: T,
    report: (Throwable) -> Unit,
    block: () -> T,
): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    runCatching { report(e) }
    fallback
}

/** Non-suspending twin of [guardedSuspend] for alarm and broadcast code. */
internal inline fun <T> guarded(fallback: T, report: (Throwable) -> Unit, block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    runCatching { report(e) }
    fallback
}

/** Logs (no personal data) and, when [analytics] is given, records a Crashlytics non-fatal. */
internal fun reportNonFatal(tag: String, analytics: Analytics?, throwable: Throwable) {
    runCatching { Log.w(tag, "Handled ${throwable.javaClass.simpleName}") }
    analytics?.recordNonFatal(throwable)
}
