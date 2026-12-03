package com.postpole.gharkhata.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GharKhataDaoTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun provider(name: String = "Milkman", archived: Boolean = false, sortOrder: Int = 0) = ProviderEntity(
        name = name,
        type = ProviderType.MILK,
        billingMode = BillingMode.PER_UNIT,
        unitLabel = "L",
        startEpochDay = 20_000,
        archived = archived,
        sortOrder = sortOrder,
        createdAt = 1,
    )

    private suspend fun newProvider(name: String = "Milkman") = db.providerDao().upsert(provider(name))

    @Test
    fun rateOn_picksLatestRateNotAfterDay_andIgnoresLaterRate() = runBlocking {
        val id = newProvider()
        val dao = db.rateChangeDao()
        dao.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 100, amountPaise = 5000))
        dao.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 200, amountPaise = 6000))
        dao.insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 300, amountPaise = 7000))

        assertNull(dao.rateOn(id, 99))
        assertEquals(5000L, dao.rateOn(id, 100))
        assertEquals(5000L, dao.rateOn(id, 199))
        assertEquals(6000L, dao.rateOn(id, 250))
        assertEquals(7000L, dao.rateOn(id, 1000))
    }

    @Test
    fun rateDeleteById_removesOnlyThatRate_forThatProvider() = runBlocking {
        val a = newProvider("A")
        val b = newProvider("B")
        val dao = db.rateChangeDao()
        val a1 = dao.insert(RateChangeEntity(providerId = a, effectiveFromEpochDay = 100, amountPaise = 5000))
        val a2 = dao.insert(RateChangeEntity(providerId = a, effectiveFromEpochDay = 200, amountPaise = 6000))
        val b1 = dao.insert(RateChangeEntity(providerId = b, effectiveFromEpochDay = 100, amountPaise = 9000))

        // Wrong provider: nothing happens.
        dao.deleteById(b, a2)
        assertEquals(2, dao.observeFor(a).first().size)

        dao.deleteById(a, a2)
        assertEquals(listOf(a1), dao.observeFor(a).first().map { it.id })
        assertEquals(listOf(b1), dao.observeFor(b).first().map { it.id })
    }

    @Test
    fun deletingProvider_cascadesToRatesMarksAndSettlements() = runBlocking {
        val id = newProvider()
        val other = newProvider("Other")
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 1, amountPaise = 1))
        db.dayMarkDao().upsert(DayMarkEntity(id, 10, DayStatus.ABSENT, updatedAt = 1))
        db.monthSettlementDao().upsert(MonthSettlementEntity(id, 202611, 100, 100, 5))
        db.dayMarkDao().upsert(DayMarkEntity(other, 10, DayStatus.ABSENT, updatedAt = 1))

        db.providerDao().delete(db.providerDao().getById(id)!!)

        assertEquals(emptyList<RateChangeEntity>(), db.rateChangeDao().getAll())
        assertEquals(listOf(other), db.dayMarkDao().getAll().map { it.providerId })
        assertEquals(emptyList<MonthSettlementEntity>(), db.monthSettlementDao().getAll())
    }

    @Test
    fun updatingProvider_keepsItsChildren() = runBlocking {
        val id = newProvider()
        db.dayMarkDao().upsert(DayMarkEntity(id, 10, DayStatus.ABSENT, updatedAt = 1))
        db.providerDao().upsert(db.providerDao().getById(id)!!.copy(name = "Renamed"))
        assertEquals("Renamed", db.providerDao().getById(id)!!.name)
        assertEquals(1, db.dayMarkDao().getAll().size)
    }

    @Test
    fun observeForDay_returnsOnlyThatDate() = runBlocking {
        val a = newProvider("A")
        val b = newProvider("B")
        val dao = db.dayMarkDao()
        dao.upsert(DayMarkEntity(a, 10, DayStatus.ABSENT, updatedAt = 1))
        dao.upsert(DayMarkEntity(b, 10, DayStatus.EXTRA, qty = 2.0, updatedAt = 1))
        dao.upsert(DayMarkEntity(a, 11, DayStatus.HALF, updatedAt = 1))

        assertEquals(setOf(a, b), dao.observeForDay(10).first().map { it.providerId }.toSet())
        assertEquals(listOf(DayStatus.HALF), dao.observeForDay(11).first().map { it.status })
        assertEquals(emptyList<DayMarkEntity>(), dao.observeForDay(12).first())
        assertEquals(listOf(10L, 11L), dao.observeRange(a, 10, 11).first().map { it.epochDay })
        assertEquals(listOf(11L), dao.observeRange(a, 11, 20).first().map { it.epochDay })
    }

    @Test
    fun upsertMark_overwrites_andClearRestoresNoMark() = runBlocking {
        val id = newProvider()
        val dao = db.dayMarkDao()
        dao.upsert(DayMarkEntity(id, 10, DayStatus.ABSENT, updatedAt = 1))
        dao.upsert(DayMarkEntity(id, 10, DayStatus.PRESENT, qty = 2.5, note = "x", updatedAt = 2))

        val marks = dao.observeForDay(10).first()
        assertEquals(1, marks.size)
        assertEquals(DayStatus.PRESENT, marks.single().status)
        assertEquals(2.5, marks.single().qty!!, 0.0)

        dao.clear(id, 10)
        assertEquals(emptyList<DayMarkEntity>(), dao.observeForDay(10).first())
    }

    @Test
    fun observeActive_hidesArchived_ordersBySortOrderThenName_andCounts() = runBlocking {
        val dao = db.providerDao()
        dao.upsert(provider("Zed", sortOrder = 0))
        dao.upsert(provider("Amy", sortOrder = 1))
        dao.upsert(provider("Bob", sortOrder = 0))
        val gone = dao.upsert(provider("Gone"))

        assertEquals(4, dao.countActive().first())
        dao.archive(gone, 20_100)

        assertEquals(listOf("Bob", "Zed", "Amy"), dao.observeActive().first().map { it.name })
        assertEquals(4, dao.observeAll().first().size)
        assertEquals(3, dao.countActive().first())
    }

    @Test
    fun reorder_writesSequentialSortOrder() = runBlocking {
        val dao = db.providerDao()
        val a = dao.upsert(provider("A"))
        val b = dao.upsert(provider("B"))
        val c = dao.upsert(provider("C"))

        dao.reorder(listOf(c, a, b))

        assertEquals(listOf(0, 1, 2), listOf(c, a, b).map { dao.getById(it)!!.sortOrder })
        assertEquals(listOf("C", "A", "B"), dao.observeActive().first().map { it.name })
    }

    @Test
    fun reorder_doesNotTouchArchived() = runBlocking {
        val dao = db.providerDao()
        val a = dao.upsert(provider("A", sortOrder = 5))
        val b = dao.upsert(provider("B", sortOrder = 6))
        val old = dao.upsert(provider("Old", archived = true, sortOrder = 9))

        dao.reorder(listOf(b, a))

        assertEquals(9, dao.getById(old)!!.sortOrder)
        assertEquals(0, dao.getById(b)!!.sortOrder)
        assertEquals(1, dao.getById(a)!!.sortOrder)
    }

    @Test
    fun maxSortOrder_emptyTable_isMinusOne() = runBlocking {
        val dao = db.providerDao()
        assertEquals(-1, dao.maxSortOrder())
        dao.upsert(provider("A", sortOrder = 4))
        assertEquals(4, dao.maxSortOrder())
    }

    @Test
    fun observeActive_followsSavedOrder() = runBlocking {
        val dao = db.providerDao()
        val a = dao.upsert(provider("Amy"))
        val z = dao.upsert(provider("Zed"))
        assertEquals(listOf("Amy", "Zed"), dao.observeActive().first().map { it.name })

        dao.reorder(listOf(z, a))

        assertEquals(listOf("Zed", "Amy"), dao.observeActive().first().map { it.name })
    }

    @Test
    fun settlements_upsertGetDelete() = runBlocking {
        val id = newProvider()
        val dao = db.monthSettlementDao()
        dao.upsert(MonthSettlementEntity(id, 202611, 1000, 500, 7))
        dao.upsert(MonthSettlementEntity(id, 202611, 1000, 1000, 8, "done"))

        assertEquals(1000L, dao.get(id, 202611)!!.paidPaise)
        assertEquals(1, dao.observeFor(id).first().size)
        dao.delete(id, 202611)
        assertNull(dao.get(id, 202611))
    }

    @Test
    fun insertIgnore_keepsExistingMark_andReturnsMinusOne() = runBlocking {
        val id = newProvider()
        val dao = db.dayMarkDao()
        val half = DayMarkEntity(id, 10, DayStatus.HALF, qty = 2.0, note = "kept", updatedAt = 1)
        dao.upsert(half)

        val ids = dao.insertIgnore(
            listOf(DayMarkEntity(id, 10, DayStatus.ABSENT, updatedAt = 9), DayMarkEntity(id, 11, DayStatus.ABSENT, updatedAt = 9)),
        )

        assertEquals(-1L, ids[0])
        assertEquals(true, ids[1] != -1L)
        assertEquals(half, dao.observeRange(id, 10, 10).first().single())
        assertEquals(2, dao.getAll().size)
    }

    @Test
    fun clearMarks_removesOnlyGivenKeys() = runBlocking {
        val a = newProvider("A")
        val b = newProvider("B")
        val dao = db.dayMarkDao()
        dao.upsert(DayMarkEntity(a, 10, DayStatus.ABSENT, updatedAt = 1))
        dao.upsert(DayMarkEntity(a, 11, DayStatus.ABSENT, updatedAt = 1))
        dao.upsert(DayMarkEntity(b, 10, DayStatus.ABSENT, updatedAt = 1))

        dao.clearAll(listOf(a to 10L, b to 10L))

        assertEquals(listOf(a to 11L), dao.getAll().map { it.providerId to it.epochDay })
    }

    @Test
    fun providerWithRates_loadsRateHistory() = runBlocking {
        val id = newProvider()
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 1, amountPaise = 10))
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 2, amountPaise = 20))
        val loaded = db.providerDao().observeActiveWithRates().first().single()
        assertEquals(2, loaded.rates.size)
    }

    @Test
    fun restore_clearsArchived_andArchivedOn_andMovesToEnd() = runBlocking {
        val dao = db.providerDao()
        val a = dao.upsert(provider("A", sortOrder = 0))
        val b = dao.upsert(provider("B", sortOrder = 1))
        val c = dao.upsert(provider("C", sortOrder = 2))
        dao.archive(a, 20_100)
        assertNotNull(dao.getById(a)!!.archivedOnEpochDay)

        dao.restore(a, 20_110)

        val restored = dao.getById(a)!!
        assertEquals(false, restored.archived)
        assertNull(restored.archivedOnEpochDay)
        assertEquals(3, restored.sortOrder)
        assertEquals(1, dao.getById(b)!!.sortOrder)
        assertEquals(2, dao.getById(c)!!.sortOrder)
        assertEquals(listOf(b, c, a), dao.observeActive().first().map { it.id })
    }

    @Test
    fun restore_keepsRatesMarksSettlements() = runBlocking {
        val id = newProvider()
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 1, amountPaise = 5000))
        db.dayMarkDao().upsert(DayMarkEntity(id, 10, DayStatus.ABSENT, updatedAt = 1))
        db.monthSettlementDao().upsert(MonthSettlementEntity(id, 202611, 100, 100, 5))
        db.providerDao().archive(id, 20_100)

        db.providerDao().restore(id, 20_110)

        assertEquals(1, db.rateChangeDao().getAll().size)
        assertEquals(1, db.dayMarkDao().getAll().size)
        assertEquals(1, db.monthSettlementDao().getAll().size)
    }

    @Test
    fun archive_writesColumnAndOpenPeriod() = runBlocking {
        val dao = db.providerDao()
        val id = dao.upsert(provider("A"))

        dao.archive(id, 20_100)

        val p = dao.getById(id)!!
        assertEquals(true, p.archived)
        assertEquals(20_100L, p.archivedOnEpochDay)
        val period = db.providerInactivePeriodDao().openPeriod(id)!!
        assertEquals(20_100L, period.archivedOnEpochDay)
        assertNull(period.restoredOnEpochDay)
    }

    @Test
    fun archive_whenAlreadyArchived_doesNotInsertSecondOpenPeriod() = runBlocking {
        val dao = db.providerDao()
        val id = dao.upsert(provider("A"))

        dao.archive(id, 20_100)
        dao.archive(id, 20_105)

        val rows = db.providerInactivePeriodDao().getFor(id)
        assertEquals(1, rows.size)
        assertEquals(20_100L, rows.single().archivedOnEpochDay)
    }

    @Test
    fun restore_clearsColumn_closesPeriodWithRestoreDay_movesToEnd() = runBlocking {
        val dao = db.providerDao()
        val a = dao.upsert(provider("A", sortOrder = 0))
        val b = dao.upsert(provider("B", sortOrder = 1))
        dao.archive(a, 20_100)

        dao.restore(a, 20_110)

        val restored = dao.getById(a)!!
        assertEquals(false, restored.archived)
        assertNull(restored.archivedOnEpochDay)
        assertEquals(2, restored.sortOrder)
        assertEquals(listOf(b, a), dao.observeActive().first().map { it.id })
        val period = db.providerInactivePeriodDao().getFor(a).single()
        assertEquals(20_100L, period.archivedOnEpochDay)
        assertEquals(20_110L, period.restoredOnEpochDay)
        assertNull(db.providerInactivePeriodDao().openPeriod(a))
    }

    @Test
    fun restore_withoutOpenPeriod_stillUnarchives() = runBlocking {
        val dao = db.providerDao()
        val id = dao.upsert(provider("A", archived = true))

        dao.restore(id, 20_110)

        assertEquals(false, dao.getById(id)!!.archived)
        assertEquals(emptyList<ProviderInactivePeriodEntity>(), db.providerInactivePeriodDao().getFor(id))
    }

    @Test
    fun archiveRestoreArchive_sameDay_reopensTheSameGap() = runBlocking {
        val dao = db.providerDao()
        val id = dao.upsert(provider("A"))

        dao.archive(id, 20_100)
        dao.restore(id, 20_100)
        dao.archive(id, 20_100)

        val rows = db.providerInactivePeriodDao().getFor(id)
        assertEquals(1, rows.size)
        assertNull(rows.single().restoredOnEpochDay)
    }

    @Test
    fun secondCycle_keepsTheFirstGap() = runBlocking {
        val dao = db.providerDao()
        val id = dao.upsert(provider("A"))

        dao.archive(id, 20_100)
        dao.restore(id, 20_110)
        dao.archive(id, 20_120)

        val rows = db.providerInactivePeriodDao().getFor(id)
        assertEquals(listOf(20_100L to 20_110L, 20_120L to null), rows.map { it.archivedOnEpochDay to it.restoredOnEpochDay })
    }
}
