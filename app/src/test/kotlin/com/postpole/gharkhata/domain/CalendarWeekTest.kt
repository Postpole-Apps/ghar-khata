package com.postpole.gharkhata.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class CalendarWeekTest {
    private val wednesday = LocalDate.of(2026, 12, 2).toEpochDay()

    @Test
    fun system_usesWeekFieldsOfLocale() {
        assertEquals(DayOfWeek.SUNDAY, CalendarWeek.firstDay(WeekStart.SYSTEM, Locale.forLanguageTag("en-IN")))
        assertEquals(DayOfWeek.SUNDAY, CalendarWeek.firstDay(WeekStart.SYSTEM, Locale.forLanguageTag("hi-IN")))
        assertEquals(DayOfWeek.MONDAY, CalendarWeek.firstDay(WeekStart.SYSTEM, Locale.forLanguageTag("en-GB")))
    }

    @Test
    fun sunday_andMonday_ignoreLocale() {
        for (tag in listOf("en-IN", "en-GB", "hi-IN")) {
            val l = Locale.forLanguageTag(tag)
            assertEquals(DayOfWeek.SUNDAY, CalendarWeek.firstDay(WeekStart.SUNDAY, l))
            assertEquals(DayOfWeek.MONDAY, CalendarWeek.firstDay(WeekStart.MONDAY, l))
        }
    }

    @Test
    fun startOfWeek_containsTheDay_andIsFirstDay() {
        assertEquals(LocalDate.of(2026, 11, 29), LocalDate.ofEpochDay(CalendarWeek.startOfWeek(wednesday, DayOfWeek.SUNDAY)))
        assertEquals(LocalDate.of(2026, 11, 30), LocalDate.ofEpochDay(CalendarWeek.startOfWeek(wednesday, DayOfWeek.MONDAY)))
        for (first in DayOfWeek.entries) {
            for (offset in 0L..13L) {
                val day = wednesday + offset
                val start = CalendarWeek.startOfWeek(day, first)
                assertEquals(first, LocalDate.ofEpochDay(start).dayOfWeek)
                assert(day - start in 0..6)
            }
        }
    }

    @Test
    fun startOfWeek_onFirstDay_isItself() {
        val sunday = LocalDate.of(2026, 11, 29).toEpochDay()
        assertEquals(sunday, CalendarWeek.startOfWeek(sunday, DayOfWeek.SUNDAY))
    }

    @Test
    fun leadDays_mondayFirst_matchesFormerWeekdayIndex() {
        for (month in 1..12) {
            for (year in listOf(2024, 2025, 2026, 1969)) {
                val first = LocalDate.of(year, month, 1).toEpochDay()
                assertEquals(Schedule.weekdayIndex(first), CalendarWeek.leadDays(first, DayOfWeek.MONDAY))
            }
        }
    }

    @Test
    fun leadDays_sundayFirst_isOneMoreMod7() {
        for (month in 1..12) {
            val first = LocalDate.of(2026, month, 1).toEpochDay()
            val monday = CalendarWeek.leadDays(first, DayOfWeek.MONDAY)
            assertEquals((monday + 1) % 7, CalendarWeek.leadDays(first, DayOfWeek.SUNDAY))
        }
    }

    @Test
    fun leadDays_firstOnFirstColumn_isZero() {
        val sunday = LocalDate.of(2026, 11, 1).toEpochDay() // a Sunday
        assertEquals(0, CalendarWeek.leadDays(sunday, DayOfWeek.SUNDAY))
        assertEquals(6, CalendarWeek.leadDays(sunday, DayOfWeek.MONDAY))
    }

    @Test
    fun daysFrom_startsAtFirstDay_andCoversSeven() {
        assertEquals(
            listOf(
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
            ),
            CalendarWeek.daysFrom(DayOfWeek.SUNDAY),
        )
        assertEquals(DayOfWeek.MONDAY, CalendarWeek.daysFrom(DayOfWeek.MONDAY).first())
        assertEquals(DayOfWeek.SUNDAY, CalendarWeek.daysFrom(DayOfWeek.MONDAY).last())
    }
}
