package com.postpole.gharkhata.domain

/** Decides whether Today shows the quiet "save a copy" card. Pure; never carries amounts or names. */
object BackupNudge {
    const val INTERVAL_DAYS = 14L
    private const val INTERVAL_MILLIS = INTERVAL_DAYS * 24 * 60 * 60 * 1000

    fun shouldShow(
        nowMillis: Long,
        lastBackupAtMillis: Long?,
        dismissedAtMillis: Long?,
        hasProviders: Boolean,
        firstDataAtMillis: Long? = null,
    ): Boolean {
        if (!hasProviders) return false
        // With no backup yet, the clock starts at the first data, so a new install is not nudged at once.
        val since = lastBackupAtMillis ?: firstDataAtMillis
        val backupDue = since == null || nowMillis - since >= INTERVAL_MILLIS
        val dismissDue = dismissedAtMillis == null || nowMillis - dismissedAtMillis >= INTERVAL_MILLIS
        return backupDue && dismissDue
    }
}
