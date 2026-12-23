package com.postpole.gharkhata.ui.month

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ShareRenderSafetyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun halfResolutionRetryDecision() {
        assertEquals(540, halfResolutionRetryWidth(1080, alreadyRetried = false))
        assertNull(halfResolutionRetryWidth(1080, alreadyRetried = true))
        assertNull(halfResolutionRetryWidth(2 * MIN_RETRY_WIDTH - 1, alreadyRetried = false))
        assertEquals(MIN_RETRY_WIDTH, halfResolutionRetryWidth(2 * MIN_RETRY_WIDTH, alreadyRetried = false))
    }

    @Test
    fun throwingRendererReturnsNullAndReports() = runBlocking {
        val reported = mutableListOf<Throwable>()
        val file = writeShareFileGuarded(context, "t1", BillFileFormat.PDF, { reported += it }) { throw IOException("disk full") }
        assertNull(file)
        assertEquals(1, reported.size)
        assertTrue(reported[0] is IOException)
    }

    @Test
    fun outOfMemoryInRendererIsAlsoContained() = runBlocking {
        val reported = mutableListOf<Throwable>()
        val file = writeShareFileGuarded(context, "t2", BillFileFormat.IMAGE, { reported += it }) { throw OutOfMemoryError() }
        assertNull(file)
        assertTrue(reported.single() is OutOfMemoryError)
    }

    @Test
    fun workingRendererWritesFile() = runBlocking {
        val reported = mutableListOf<Throwable>()
        val file = writeShareFileGuarded(context, "t3", BillFileFormat.PDF, { reported += it }) { it.write(byteArrayOf(1, 2, 3)) }
        assertNotNull(file)
        assertEquals(3L, file!!.length())
        assertTrue(reported.isEmpty())
    }

    @Test
    fun cancellationPropagates() {
        try {
            runBlocking {
                writeShareFileGuarded(context, "t4", BillFileFormat.PDF, {}) { throw CancellationException("stop") }
            }
            fail("expected cancellation")
        } catch (_: CancellationException) {
        }
    }

    @Test
    fun bitmapAllocationRetriesOnceAtHalfWidth() {
        val sizes = mutableListOf<Pair<Int, Int>>()
        val bmp = createBitmapWithRetry(1080, { it * 2 }) { w, h ->
            sizes += w to h
            if (sizes.size == 1) throw OutOfMemoryError()
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        assertEquals(listOf(1080 to 2160, 540 to 1080), sizes)
        assertEquals(540, bmp.width)
    }

    @Test
    fun secondOutOfMemoryPropagates() {
        var calls = 0
        try {
            createBitmapWithRetry(1080, { it }) { _, _ -> calls++; throw OutOfMemoryError() }
            fail("expected OOM")
        } catch (_: OutOfMemoryError) {
        }
        assertEquals(2, calls)
    }
}
