package com.postpole.gharkhata.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RestoreUndoStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000_000_000L
    private fun store(dir: File = File(tmp.root, "restore-undo")) = RestoreUndoStore(dir) { now }
    private val bytes = "hello".toByteArray()

    @Test fun saveThenOpen_roundTripsBytes() {
        val s = store()
        assertTrue(s.save(bytes))
        assertArrayEquals(bytes, s.open()!!.use { it.readBytes() })
        assertEquals(now, s.savedAtMillis())
    }

    @Test fun ttl_boundaries() {
        val s = store()
        val file = File(tmp.root, "restore-undo/before-restore.json")
        s.save(bytes)
        val saved = now
        now = saved + RestoreUndoStore.TTL_MS - 1
        assertNotNull(s.savedAtMillis())
        now = saved + RestoreUndoStore.TTL_MS
        assertNull(s.savedAtMillis())
        assertFalse(file.exists())
        now = saved
        s.save(bytes)
        now = saved + RestoreUndoStore.TTL_MS + 1
        assertNull(s.open())
        assertFalse(file.exists())
    }

    @Test fun saveNull_clears() {
        val s = store()
        s.save(bytes)
        assertTrue(s.save(null))
        assertNull(s.savedAtMillis())
        assertNull(s.open())
    }

    @Test fun clear_isIdempotent() {
        val s = store()
        s.clear()
        s.save(bytes)
        s.clear()
        s.clear()
        assertNull(s.savedAtMillis())
    }

    @Test fun savedAtMillis_null_whenNone() {
        assertNull(store().savedAtMillis())
        assertNull(store().open())
    }

    @Test fun secondSave_overwrites() {
        val s = store()
        s.save(bytes)
        now += 5_000
        s.save("second".toByteArray())
        assertEquals("second", s.open()!!.use { String(it.readBytes()) })
        assertEquals(now, s.savedAtMillis())
    }

    @Test fun save_whenDirIsAFile_returnsFalse_doesNotThrow() {
        val notADir = tmp.newFile("blocker")
        val s = store(notADir)
        assertFalse(s.save(bytes))
        assertNull(s.savedAtMillis())
    }

    @Test fun save_failure_clearsOlderCopy() {
        val s = store()
        assertTrue(s.save(bytes))
        File(tmp.root, "restore-undo/before-restore.json.tmp").mkdirs()
        assertFalse(s.save("new".toByteArray()))
        assertNull(s.savedAtMillis())
        assertNull(s.open())
    }

    private fun writeRaw(content: ByteArray): File {
        val dir = File(tmp.root, "restore-undo").also { it.mkdirs() }
        return File(dir, "before-restore.json").also {
            it.writeBytes(content)
            it.setLastModified(now)
        }
    }

    @Test fun garbageFile_stillReadsAvailable_doesNotThrow() {
        writeRaw(byteArrayOf(0, -1, 42, 7, -128, 13))
        val s = store()
        assertNotNull(s.savedAtMillis())
        assertNotNull(s.open()?.use { it.readBytes() })
    }

    @Test fun emptyFile_stillReadsAvailable_doesNotThrow() {
        writeRaw(ByteArray(0))
        val s = store()
        assertNotNull(s.savedAtMillis())
        assertEquals(0, s.open()!!.use { it.readBytes() }.size)
    }

    @Test fun truncatedFile_stillReadsAvailable_doesNotThrow() {
        writeRaw("{\"version\":1,\"hous".toByteArray())
        val s = store()
        assertNotNull(s.savedAtMillis())
        assertNotNull(s.open()?.use { it.readBytes() })
    }

    @Test fun lastModifiedZero_readsAsNone_andIsDeleted() {
        val file = writeRaw(bytes)
        assertTrue(file.setLastModified(0L))
        val s = store()
        assertNull(s.savedAtMillis())
        assertFalse(file.exists())
        writeRaw(bytes).setLastModified(0L)
        assertNull(s.open())
        assertFalse(file.exists())
    }

    @Test fun dirIsAFile_readsReturnNull_doNotThrow() {
        val s = store(tmp.newFile("blocker2"))
        assertNull(s.savedAtMillis())
        assertNull(s.open())
    }

    @Test fun validFreshCopy_afterDamagedOne_roundTrips() {
        writeRaw(ByteArray(0))
        val s = store()
        assertTrue(s.save(bytes))
        assertArrayEquals(bytes, s.open()!!.use { it.readBytes() })
        assertEquals(now, s.savedAtMillis())
    }

    @Test fun leftoverTmpFile_isIgnored() {
        val dir = File(tmp.root, "restore-undo").also { it.mkdirs() }
        File(dir, "before-restore.json.tmp").writeBytes(bytes)
        val s = store(dir)
        assertNull(s.savedAtMillis())
        assertNull(s.open())
    }
}
