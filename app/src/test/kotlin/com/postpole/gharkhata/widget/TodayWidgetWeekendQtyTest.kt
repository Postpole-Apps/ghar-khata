package com.postpole.gharkhata.widget

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TodayWidgetWeekendQtyTest {
    private val saturday = LocalDate.of(2026, 11, 21).toEpochDay()
    private val monday = saturday + 2

    private val milk = ProviderEntity(
        id = 1, name = "Milk", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, weekendQty = 1.5, scheduleMask = Schedule.ALL_DAYS,
        startEpochDay = saturday - 100, createdAt = 0,
    )

    private fun row(mark: DayMarkEntity?, day: Long) = TodayWidgetState.build(listOf(milk), listOfNotNull(mark), day).rows.single()

    @Test
    fun cycle_weekendUsual_isTreatedAsDefault() {
        // Absent -> Present on Saturday with a stored 1.5 L (the weekend usual) is the default: clear, not Set.
        val absent = DayMarkEntity(1, saturday, DayStatus.ABSENT, 1.5, null, 0)
        assertEquals(ChipWrite.Clear(1, saturday), TodayWidgetState.cycle(row(absent, saturday), saturday, 5))
    }

    @Test
    fun cycle_weekdayAtWeekendQty_isNotDefault() {
        val absent = DayMarkEntity(1, monday, DayStatus.ABSENT, 1.5, null, 0)
        val write = TodayWidgetState.cycle(row(absent, monday), monday, 5)
        assertEquals(DayStatus.PRESENT, (write as ChipWrite.Set).mark.status)
    }
}
