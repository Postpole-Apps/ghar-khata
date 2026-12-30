package com.postpole.gharkhata.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.ui.provider.RecordingAnalytics
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RestoreUndoTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var repo: BackupRepository
    private lateinit var store: RestoreUndoStore
    private lateinit var analytics: RecordingAnalytics
    private lateinit var undo: RestoreUndo
    private var now = 1_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = BackupRepository(db)
        store = RestoreUndoStore(File(tmp.root, "restore-undo")) { now }
        analytics = RecordingAnalytics()
        undo = RestoreUndo(repo, store, analytics)
    }

    @After
    fun tearDown() = db.close()

    private fun export(): String = ByteArrayOutputStream().also { runBlocking { repo.exportJson(it, now = 1) } }
        .toString(Charsets.UTF_8)

    private suspend fun seed(name: String) {
        val id = db.providerDao().upsert(
            ProviderEntity(
                name = name, type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
                defaultQty = 1.0, scheduleMask = 127, startEpochDay = 20_000, createdAt = 5,
            ),
        )
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 20_000, amountPaise = 6000))
        db.dayMarkDao().upsert(DayMarkEntity(id, 20_001, DayStatus.PRESENT, qty = 2.0, updatedAt = 9))
        db.monthSettlementDao().upsert(MonthSettlementEntity(id, 202611, 18000, 6000, 20_030, null))
    }

    /** Backup text for a database holding only [name]; leaves the database empty. */
    private suspend fun backupOf(name: String): String {
        db.providerDao().deleteAll()
        seed(name)
        return export().also { db.providerDao().deleteAll() }
    }

    private fun stream(text: String) = ByteArrayInputStream(text.toByteArray())

    private fun undoneEvents() = analytics.events.count { it == AnalyticsEvents.BACKUP_RESTORE_UNDONE }

    @Test fun restore_thenUndo_putsOriginalDataBack_clearsCopy_logsOneEvent() = runBlocking {
        val other = backupOf("Other")
        seed("Mine")
        val original = export()
        val result = undo.restore(stream(other))
        assertTrue(result.hadPrevious)
        assertTrue(result.undoSaved)
        assertTrue(export() != original)
        assertNotNull(store.savedAtMillis())

        val done = undo.undo()
        assertTrue(done is UndoResult.Done)
        assertEquals(1, (done as UndoResult.Done).count)
        assertEquals(original, export())
        assertNull(store.savedAtMillis())
        assertEquals(1, undoneEvents())
    }

    @Test fun restore_invalidFile_keepsOlderCopy() = runBlocking {
        val other = backupOf("Other")
        seed("Mine")
        undo.restore(stream(other))
        val saved = store.savedAtMillis()
        val dataNow = export()
        assertThrows(InvalidBackupException::class.java) { runBlocking { undo.restore(stream("{}")) } }
        assertEquals(saved, store.savedAtMillis())
        assertEquals(dataNow, export())
    }

    @Test fun restore_emptyDatabase_noCopy_clearsOlder_hadPreviousFalse() = runBlocking {
        val other = backupOf("Other")
        store.save("older".toByteArray())
        val result = undo.restore(stream(other))
        assertFalse(result.hadPrevious)
        assertFalse(result.undoSaved)
        assertNull(store.savedAtMillis())
    }

    @Test fun restore_copyWriteFails_stillRestores_hadPreviousTrue_undoSavedFalse() = runBlocking {
        val other = backupOf("Other")
        seed("Mine")
        val blocker = tmp.newFile("blocker")
        val failing = RestoreUndo(repo, RestoreUndoStore(blocker) { now }, analytics)
        val result = failing.restore(stream(other))
        assertTrue(result.hadPrevious)
        assertFalse(result.undoSaved)
        assertEquals(other, export())
    }

    @Test fun secondRestore_copyWriteFails_olderCopyNotOffered() = runBlocking {
        val a = backupOf("A")
        val b = backupOf("B")
        seed("Mine")
        assertTrue(undo.restore(stream(a)).undoSaved)
        File(tmp.root, "restore-undo/before-restore.json.tmp").mkdirs()
        val result = undo.restore(stream(b))
        assertTrue(result.hadPrevious)
        assertFalse(result.undoSaved)
        val afterSecond = export()
        assertNull(store.savedAtMillis())
        assertTrue(undo.undo() === UndoResult.Unavailable)
        assertEquals(afterSecond, export())
        assertEquals(0, undoneEvents())
    }

    @Test fun undo_afterExpiry_unavailable_dataUntouched_noEvent() = runBlocking {
        val other = backupOf("Other")
        seed("Mine")
        undo.restore(stream(other))
        val restored = export()
        now += RestoreUndoStore.TTL_MS
        assertTrue(undo.undo() === UndoResult.Unavailable)
        assertEquals(restored, export())
        assertEquals(0, undoneEvents())
    }

    @Test fun undo_corruptCopy_failed_dataUntouched_copyKept_noEvent() = runBlocking {
        seed("Mine")
        val before = export()
        store.save("not json".toByteArray())
        assertTrue(undo.undo() === UndoResult.Failed)
        assertEquals(before, export())
        assertNotNull(store.savedAtMillis())
        assertEquals(0, undoneEvents())
    }

    @Test fun undo_emptyCopy_failed_dataUntouched_copyKept_noEvent() = runBlocking {
        seed("Mine")
        val before = export()
        store.save(ByteArray(0))
        assertTrue(undo.undo() === UndoResult.Failed)
        assertEquals(before, export())
        assertNotNull(store.savedAtMillis())
        assertEquals(0, undoneEvents())
    }

    @Test fun undo_twice_secondUnavailable() = runBlocking {
        val other = backupOf("Other")
        seed("Mine")
        undo.restore(stream(other))
        assertTrue(undo.undo() is UndoResult.Done)
        assertTrue(undo.undo() === UndoResult.Unavailable)
        assertEquals(1, undoneEvents())
    }

    @Test fun secondRestore_replacesCopy_undoReturnsToStateBeforeSecondRestore() = runBlocking {
        val a = backupOf("A")
        val b = backupOf("B")
        seed("Mine")
        undo.restore(stream(a))
        val afterFirst = export()
        undo.restore(stream(b))
        assertTrue(undo.undo() is UndoResult.Done)
        assertEquals(afterFirst, export())
    }
}
