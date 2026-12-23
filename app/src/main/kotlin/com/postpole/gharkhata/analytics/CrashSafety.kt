package com.postpole.gharkhata.analytics

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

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

/** Runs every step in order; a failing step is reported and does not stop the later ones. */
internal fun runGuardedSteps(report: (Throwable) -> Unit, vararg steps: () -> Unit) {
    for (step in steps) guarded(Unit, report) { step() }
}

/**
 * Collects this flow, guarding the per-emission [action] so one failed emission is reported and
 * later emissions are still handled. [CancellationException] always propagates.
 */
internal suspend fun <T> Flow<T>.collectGuarded(report: (Throwable) -> Unit, action: suspend (T) -> Unit) {
    collect { value -> guardedSuspend(Unit, report) { action(value) } }
}

/** Logs (no personal data) and, when [analytics] is given, records a Crashlytics non-fatal. */
internal fun reportNonFatal(tag: String, analytics: Analytics?, throwable: Throwable) {
    runCatching { Log.w(tag, "Handled ${throwable.javaClass.simpleName}") }
    analytics?.recordNonFatal(throwable)
}
