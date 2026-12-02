package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AwayDaysTest {
    private val monday = LocalDate.of(2026, 11, 2).toEpochDay()
    private val today = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun provider(
        id: Long = 1,
        mask: Int = Schedule.ALL_DAYS,
        start: Long = 0,
        archived: Boolean = false,
    ) = ProviderEntity(
        id = id, name = "P$id", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = mask, startEpochDay = start, archived = archived, createdAt = 0,
    )

    private fun ready(plan: AwayPlan) = plan as AwayPlan.Ready

    @Test
    fun plan_onlyScheduledDays() {
        val plan = AwayDays.plan(listOf(provider(mask = Schedule.WEEKDAYS)), monday, monday + 6, today, 1)
        val marks = ready(plan).marks
        assertEquals(5, marks.size)
        assertTrue(marks.all { it.status == DayStatus.ABSENT && it.qty == null && it.note == null })
    }

    @Test
    fun plan_skipsBeforeStartDay() {
        val plan = AwayDays.plan(listOf(provider(start = monday + 3)), monday, monday + 6, today, 1)
        assertEquals((monday + 3..monday + 6).toList(), ready(plan).marks.map { it.epochDay })
    }

    @Test
    fun plan_onDemandProvider_none() {
        val plan = AwayDays.plan(listOf(provider(mask = 0)), monday, monday + 6, today, 1)
        assertTrue(ready(plan).marks.isEmpty())
    }

    @Test
    fun plan_archivedProvider_none() {
        val plan = AwayDays.plan(listOf(provider(archived = true)), monday, monday + 6, today, 1)
        assertTrue(ready(plan).marks.isEmpty())
    }

    @Test
    fun plan_rangeLength_30_31_ok_32_tooLong() {
        val p = listOf(provider())
        val end = today
        assertEquals(30, ready(AwayDays.plan(p, end - 29, end, today, 1)).marks.size)
        assertEquals(31, ready(AwayDays.plan(p, end - 30, end, today, 1)).marks.size)
        assertEquals(AwayPlan.Invalid(AwayInvalid.TOO_LONG), AwayDays.plan(p, end - 31, end, today, 1))
    }

    @Test
    fun plan_futureEnd_invalid() {
        assertEquals(AwayPlan.Invalid(AwayInvalid.FUTURE), AwayDays.plan(listOf(provider()), today - 2, today + 1, today, 1))
    }

    @Test
    fun plan_endIsToday_ok() {
        val plan = AwayDays.plan(listOf(provider()), today - 1, today, today, 1)
        assertEquals(2, ready(plan).marks.size)
    }

    @Test
    fun plan_reversedRange_invalid() {
        assertTrue(AwayDays.plan(listOf(provider()), today, today - 1, today, 1) is AwayPlan.Invalid)
    }

    @Test
    fun plan_crossesMonth_reportsBothYearMonths() {
        val oct30 = LocalDate.of(2026, 10, 30).toEpochDay()
        val plan = AwayDays.plan(listOf(provider(id = 4)), oct30, oct30 + 3, today, 1)
        assertEquals(setOf(4L to 202610, 4L to 202611), ready(plan).yearMonths)
    }

    @Test
    fun plan_usesInjectedNowForUpdatedAt() {
        val plan = AwayDays.plan(listOf(provider()), monday, monday + 1, today, 12_345L)
        assertTrue(ready(plan).marks.all { it.updatedAt == 12_345L })
    }

    @Test
    fun bucket_boundaries() {
        listOf(1 to "d1_3", 3 to "d1_3", 4 to "d4_7", 7 to "d4_7", 8 to "d8_14", 14 to "d8_14", 15 to "d15_31", 31 to "d15_31")
            .forEach { (days, bucket) -> assertEquals("days=$days", bucket, AwayDays.bucket(days)) }
    }
}
