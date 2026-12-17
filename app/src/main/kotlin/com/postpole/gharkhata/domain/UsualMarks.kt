package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.ui.today.TodayViewModel
import kotlinx.coroutines.flow.first

/**
 * Writes explicit PRESENT marks at the usual quantity for providers scheduled on a day that have no
 * stored mark yet. Never deletes or overwrites a stored mark (absent, half, extra, present all stay).
 * This is NOT the in-app "Mark all as usual" reset, which clears marks.
 */
object UsualMarks {

    /** Marks to insert for [epochDay]: active, scheduled, not in an inactive period, and with no stored mark. */
    fun pending(
        providers: List<ProviderEntity>,
        marks: List<DayMarkEntity>,
        epochDay: Long,
        nowMillis: Long,
        periods: List<ProviderInactivePeriodEntity> = emptyList(),
    ): List<DayMarkEntity> {
        val marked = marks.filter { it.epochDay == epochDay }.map { it.providerId }.toSet()
        return providers
            .filter { !it.archived && it.id !in marked }
            .filter { p -> TodayViewModel.isScheduledOn(p, epochDay, periods.filter { it.providerId == p.id }) }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { p -> DayMarkEntity(p.id, epochDay, DayStatus.PRESENT, Schedule.usualQty(p, epochDay), null, nowMillis) }
    }

    /** Reads today's state, inserts the missing marks without overwriting any row; returns what was inserted. */
    suspend fun markUnmarked(repository: ProviderRepository, epochDay: Long, nowMillis: Long): List<DayMarkEntity> {
        val providers = repository.observeActive().first()
        val marks = repository.observeMarksForDay(epochDay).first()
        val periods = providers.flatMap { repository.getInactivePeriods(it.id) }
        val pending = pending(providers, marks, epochDay, nowMillis, periods)
        return if (pending.isEmpty()) emptyList() else repository.markAway(pending)
    }
}
