package com.postpole.gharkhata.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One private copy of the data from just before the last restore, kept for [TTL_MS]. It lives in
 * the cache directory on purpose: it is not part of any backup or device transfer and the system
 * may clear it when storage is very low (the undo row then simply disappears).
 */
@Singleton
class RestoreUndoStore internal constructor(private val dir: File, private val clock: () -> Long) {
    @Inject constructor(@ApplicationContext context: Context) :
        this(File(context.cacheDir, "restore-undo"), System::currentTimeMillis)

    private val file get() = File(dir, FILE_NAME)

    /** Stores [bytes] (null clears). Returns false when the write failed; never throws. */
    @Synchronized
    fun save(bytes: ByteArray?): Boolean {
        if (bytes == null) {
            clear()
            return true
        }
        return try {
            if (!dir.isDirectory && !dir.mkdirs()) {
                clear()
                return false
            }
            val tmp = File(dir, "$FILE_NAME.tmp")
            tmp.writeBytes(bytes)
            tmp.setLastModified(clock())
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) {
                    clear() // removes the tmp file and any older copy
                    return false
                }
            }
            true
        } catch (_: Exception) {
            clear() // a half-written tmp and the older, now-stale copy
            false
        }
    }

    /** When the copy was saved, or null when there is none or it has expired (an expired file is deleted). */
    @Synchronized
    fun savedAtMillis(): Long? = try {
        val f = file
        if (!f.isFile) {
            null
        } else {
            val savedAt = f.lastModified()
            if (savedAt <= 0L || clock() - savedAt >= TTL_MS) {
                f.delete()
                null
            } else {
                savedAt
            }
        }
    } catch (_: Exception) {
        null
    }

    /** The copy's bytes, or null when there is none or it has expired. */
    @Synchronized
    fun open(): InputStream? {
        if (savedAtMillis() == null) return null
        return try {
            file.readBytes().inputStream()
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun clear() {
        try {
            file.delete()
            File(dir, "$FILE_NAME.tmp").delete()
        } catch (_: Exception) {
            // Nothing to do.
        }
    }

    companion object {
        private const val FILE_NAME = "before-restore.json"
        val TTL_MS: Long = TimeUnit.HOURS.toMillis(24)
    }
}
