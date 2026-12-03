package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InactivePeriodsTest {
    private fun period(archivedOn: Long, restoredOn: Long? = null) =
        ProviderInactivePeriodEntity(providerId = 1, archivedOnEpochDay = archivedOn, restoredOnEpochDay = restoredOn)

    @Test fun covers_archiveDayFalse_dayAfterTrue() {
        val p = listOf(period(100, 110))
        assertFalse(InactivePeriods.covers(99, p))
        assertFalse(InactivePeriods.covers(100, p))
        assertTrue(InactivePeriods.covers(101, p))
    }

    @Test fun covers_restoreDayFalse_dayBeforeTrue() {
        val p = listOf(period(100, 110))
        assertTrue(InactivePeriods.covers(109, p))
        assertFalse(InactivePeriods.covers(110, p))
        assertFalse(InactivePeriods.covers(111, p))
    }

    @Test fun covers_openPeriod_everyDayAfterArchive() {
        val p = listOf(period(100))
        assertFalse(InactivePeriods.covers(100, p))
        assertTrue(InactivePeriods.covers(101, p))
        assertTrue(InactivePeriods.covers(1_000_000, p))
    }

    @Test fun covers_sameDayArchiveAndRestore_coversNothing() {
        val p = listOf(period(100, 100))
        for (d in 98L..102L) assertFalse(d.toString(), InactivePeriods.covers(d, p))
    }

    @Test fun covers_archiveOnDayThenRestoreNextDay_coversNothing() {
        val p = listOf(period(100, 101))
        for (d in 98L..103L) assertFalse(d.toString(), InactivePeriods.covers(d, p))
    }

    @Test fun covers_multiplePeriods_eachGapOnly() {
        val p = listOf(period(100, 105), period(120))
        assertTrue(InactivePeriods.covers(103, p))
        assertFalse(InactivePeriods.covers(105, p))
        assertFalse(InactivePeriods.covers(110, p))
        assertFalse(InactivePeriods.covers(120, p))
        assertTrue(InactivePeriods.covers(121, p))
    }

    @Test fun covers_noPeriods_false() {
        assertFalse(InactivePeriods.covers(5, emptyList()))
    }

    @Test fun gapRanges_clipsToWindowAndMergesPerPeriod() {
        val p = listOf(period(100, 105), period(120))
        assertEquals(listOf(101L..104L, 121L..130L), InactivePeriods.gapRanges(90, 130, p))
        assertEquals(listOf(103L..104L), InactivePeriods.gapRanges(103, 110, p))
        assertEquals(emptyList<LongRange>(), InactivePeriods.gapRanges(105, 119, p))
    }
}
