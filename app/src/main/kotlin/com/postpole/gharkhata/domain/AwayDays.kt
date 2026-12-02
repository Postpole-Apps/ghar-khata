package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import java.time.LocalDate

enum class AwayInvalid { FUTURE, TOO_LONG }

sealed interface AwayPlan {
    /** [yearMonths] is `(providerId, yyyymm)` for every planned mark, used to look for settlements. */
    data class Ready(val marks: List<DayMarkEntity>, val yearMonths: Set<Pair<Long, Int>>) : AwayPlan
    data class Invalid(val reason: AwayInvalid) : AwayPlan
}

/** Plans "I was away": ABSENT marks for every scheduled day of a past date range. Pure, no clock. */
object AwayDays {
    const val MAX_DAYS = 31

    fun plan(
        providers: List<ProviderEntity>,
        fromDay: Long,
        toDay: Long,
        todayEpochDay: Long,
        nowMillis: Long,
    ): AwayPlan {
        if (fromDay > toDay || toDay > todayEpochDay) return AwayPlan.Invalid(AwayInvalid.FUTURE)
        if (toDay - fromDay + 1 > MAX_DAYS) return AwayPlan.Invalid(AwayInvalid.TOO_LONG)
        val marks = mutableListOf<DayMarkEntity>()
        val months = linkedSetOf<Pair<Long, Int>>()
        for (p in providers) {
            if (p.archived) continue
            for (day in maxOf(fromDay, p.startEpochDay)..toDay) {
                if (!Schedule.isScheduled(p.scheduleMask, day)) continue
                marks += DayMarkEntity(p.id, day, DayStatus.ABSENT, qty = null, note = null, updatedAt = nowMillis)
                val d = LocalDate.ofEpochDay(day)
                months += p.id to d.year * 100 + d.monthValue
            }
        }
        return AwayPlan.Ready(marks, months)
    }

    /** Enum-only analytics bucket for a range length in days. */
    fun bucket(days: Int): String = when {
        days <= 3 -> "d1_3"
        days <= 7 -> "d4_7"
        days <= 14 -> "d8_14"
        else -> "d15_31"
    }
}
