package com.postpole.gharkhata.domain

/** Rules for the optional note on a day's entry. */
object DayNotes {
    /** Longest note a day may carry. */
    const val MAX_LENGTH = 80

    /** Trimmed and capped note, or null when blank. */
    fun clean(note: String?): String? = note?.trim()?.take(MAX_LENGTH)?.trim()?.ifEmpty { null }
}
