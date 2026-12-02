package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.RateChangeEntity
import java.time.LocalDate

enum class RateStatus { CURRENT, SCHEDULED, PAST }

data class RateHistoryRow(
    val id: Long,
    val effectiveFromEpochDay: Long,
    val amountPaise: Long,
    val status: RateStatus,
    val removable: Boolean,
    val previousAmountPaise: Long?,
    val affectsSettledMonth: Boolean,
)

/** Pure helpers for the Edit Provider "Rate history" section. [today] is always passed in. */
object RateHistory {
    /** Newest effective date first. */
    fun rows(rates: List<RateChangeEntity>, settlements: List<MonthSettlementEntity>, today: Long): List<RateHistoryRow> {
        val asc = rates.sortedBy { it.effectiveFromEpochDay }
        val current = currentOf(asc, today)
        return asc.mapIndexed { i, r ->
            val status = when {
                r === current -> RateStatus.CURRENT
                r.effectiveFromEpochDay > today -> RateStatus.SCHEDULED
                else -> RateStatus.PAST
            }
            val ym = yyyymm(r.effectiveFromEpochDay)
            RateHistoryRow(
                id = r.id,
                effectiveFromEpochDay = r.effectiveFromEpochDay,
                amountPaise = r.amountPaise,
                status = status,
                removable = i > 0,
                previousAmountPaise = if (i > 0) asc[i - 1].amountPaise else null,
                affectsSettledMonth = settlements.any { it.yearMonth >= ym },
            )
        }.asReversed()
    }

    /** The rate in force today; if every rate starts later, the earliest one (it prices the early days). */
    fun currentRatePaise(rates: List<RateChangeEntity>, today: Long): Long? =
        currentOf(rates.sortedBy { it.effectiveFromEpochDay }, today)?.amountPaise

    private fun currentOf(asc: List<RateChangeEntity>, today: Long): RateChangeEntity? =
        asc.lastOrNull { it.effectiveFromEpochDay <= today } ?: asc.firstOrNull()

    private fun yyyymm(epochDay: Long): Int = LocalDate.ofEpochDay(epochDay).let { it.year * 100 + it.monthValue }
}
