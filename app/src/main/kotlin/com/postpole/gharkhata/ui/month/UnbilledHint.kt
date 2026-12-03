package com.postpole.gharkhata.ui.month

import java.time.LocalDate
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/** Text for the "Not billed: …" line under the month: the archive gaps that fall inside the viewed month. */
internal object UnbilledHint {
    /** `11–19 Nov 2026` for a range inside one month, a bare date for one day, comma separated for several. */
    fun format(ranges: List<LongRange>, locale: Locale): String {
        val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        // "11–19 Nov 2026" only reads right where the day comes first; elsewhere both dates are written out.
        val dayFirst = DateTimeFormatterBuilder
            .getLocalizedDateTimePattern(FormatStyle.MEDIUM, null, IsoChronology.INSTANCE, locale)
            .startsWith("d")
        return ranges.joinToString(", ") { r ->
            val from = LocalDate.ofEpochDay(r.first)
            val to = LocalDate.ofEpochDay(r.last)
            when {
                from == to -> to.format(medium)
                dayFirst && from.year == to.year && from.month == to.month -> "${from.dayOfMonth}–${to.format(medium)}"
                else -> "${from.format(medium)}–${to.format(medium)}"
            }
        }
    }
}
