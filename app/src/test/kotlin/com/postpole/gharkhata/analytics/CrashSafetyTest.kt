package com.postpole.gharkhata.analytics

import com.postpole.gharkhata.widget.TodayWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CrashSafetyTest {
    @Test
    fun suspendGuardReportsAndReturnsFallback() = runTest {
        val seen = mutableListOf<Throwable>()
        val boom = IllegalStateException("repository exploded")
        val result = guardedSuspend("ok", { seen += it }) { throw boom }
        assertEquals("ok", result)
        assertSame(boom, seen.single())
    }

    @Test
    fun suspendGuardRethrowsCancellation() = runTest {
        val seen = mutableListOf<Throwable>()
        try {
            guardedSuspend("ok", { seen += it }) { throw CancellationException("cancelled") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun guardSurvivesAFailingReporter() {
        val result = guarded(1, { throw RuntimeException("reporter down") }) { throw RuntimeException("x") }
        assertEquals(1, result)
    }

    @Test
    fun guardRethrowsCancellation() {
        try {
            guarded(Unit, { }) { throw CancellationException("c") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
    }

    @Test
    fun widgetRefreshSwallowsThrowingDependency() = runTest {
        val seen = mutableListOf<Throwable>()
        TodayWidgetUpdater.refreshGuarded({ seen += it }) { error("glance failed") }
        assertEquals(1, seen.size)
    }

    @Test
    fun widgetRefreshPropagatesCancellation() = runTest {
        try {
            TodayWidgetUpdater.refreshGuarded({ }) { throw CancellationException("c") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
    }
}
