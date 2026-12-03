package com.postpole.gharkhata.data

import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import kotlinx.coroutines.CancellationException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class RestoreResult(val count: Int, val hadPrevious: Boolean, val undoSaved: Boolean)

sealed interface UndoResult {
    class Done(val count: Int) : UndoResult
    data object Unavailable : UndoResult
    data object Failed : UndoResult
}

/** Restore with a 24 hour undo: keeps a copy of the replaced data and puts it back on request. */
@Singleton
class RestoreUndo @Inject constructor(
    private val backup: BackupRepository,
    private val store: RestoreUndoStore,
    private val analytics: Analytics,
) {
    /** Restores [input]. A failed copy write does not fail the restore; other failures propagate and keep the old copy. */
    suspend fun restore(input: java.io.InputStream): RestoreResult {
        val outcome = backup.importJsonKeepingPrevious(input)
        val previous = outcome.previous
        return if (previous != null) {
            RestoreResult(outcome.count, hadPrevious = true, undoSaved = store.save(previous))
        } else {
            store.save(null)
            RestoreResult(outcome.count, hadPrevious = false, undoSaved = false)
        }
    }

    /** Puts the saved copy back (one level only: no new copy is made). */
    suspend fun undo(): UndoResult {
        val stream = store.open() ?: return UndoResult.Unavailable
        val count = try {
            stream.use { backup.importJson(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: InvalidBackupException) {
            return UndoResult.Failed
        } catch (_: IOException) {
            return UndoResult.Failed
        }
        store.clear()
        analytics.logEvent(AnalyticsEvents.BACKUP_RESTORE_UNDONE, emptyMap())
        return UndoResult.Done(count)
    }
}
