package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.ProviderInactivePeriodEntity

/**
 * Days a provider was away. The archive day is the last billed day and the restore day the first billed day
 * again, so only the days strictly between them (the gap) are neither billed nor counted.
 */
object InactivePeriods {
    /** True when [day] is strictly after archivedOn and strictly before restoredOn (or the period is still open). */
    fun covers(day: Long, periods: List<ProviderInactivePeriodEntity>): Boolean =
        periods.any { day > it.archivedOnEpochDay && (it.restoredOnEpochDay == null || day < it.restoredOnEpochDay) }

    /**
     * The gap days that fall inside [from]..[to], as merged inclusive ranges, oldest first. Used for the
     * "Not billed" hint on the month screen.
     */
    fun gapRanges(from: Long, to: Long, periods: List<ProviderInactivePeriodEntity>): List<LongRange> {
        if (from > to) return emptyList()
        val out = mutableListOf<LongRange>()
        for (p in periods.sortedBy { it.archivedOnEpochDay }) {
            val gapStart = maxOf(p.archivedOnEpochDay + 1, from)
            val gapEnd = minOf((p.restoredOnEpochDay?.minus(1)) ?: Long.MAX_VALUE, to)
            if (gapStart <= gapEnd) out += gapStart..gapEnd
        }
        return out
    }
}
