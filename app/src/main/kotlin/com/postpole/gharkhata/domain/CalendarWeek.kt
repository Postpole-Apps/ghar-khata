package com.postpole.gharkhata.domain

import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** Which day the custom week grids (Today strip, Month grid) start on. Display only; never affects schedules. */
enum class WeekStart { SYSTEM, SUNDAY, MONDAY }

object CalendarWeek {
    fun firstDay(mode: WeekStart, locale: Locale): DayOfWeek =
        when (mode) {
            WeekStart.SYSTEM -> WeekFields.of(locale).firstDayOfWeek
            WeekStart.SUNDAY -> DayOfWeek.SUNDAY
            WeekStart.MONDAY -> DayOfWeek.MONDAY
        }

    /** Epoch day of the [firstDay] on or before [epochDay]. */
    fun startOfWeek(epochDay: Long, firstDay: DayOfWeek): Long =
        epochDay - offsetFrom(epochDay, firstDay)

    /** Empty slots (0..6) before day 1 of a month in a grid whose first column is [firstDay]. */
    fun leadDays(firstOfMonthEpochDay: Long, firstDay: DayOfWeek): Int =
        offsetFrom(firstOfMonthEpochDay, firstDay)

    /** [firstDay], then the next six days. */
    fun daysFrom(firstDay: DayOfWeek): List<DayOfWeek> = List(7) { firstDay.plus(it.toLong()) }

    private fun offsetFrom(epochDay: Long, firstDay: DayOfWeek): Int {
        // 1970-01-01 (epochDay 0) was a Thursday (ISO value 4).
        val isoIndex = Math.floorMod(epochDay + 3, 7L).toInt() // Monday = 0
        return Math.floorMod(isoIndex - (firstDay.value - 1), 7)
    }
}
