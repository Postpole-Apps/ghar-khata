package com.postpole.gharkhata.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Populated-store round trip (providers, a month of entries, Hindi day notes, closed and open
 * no-delivery periods), plus empty and corrupt/truncated files. Settings live in DataStore and
 * are not part of the backup file.
 */
@RunWith(RobolectricTestRunner::class)
class BackupFullRoundTripTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: BackupRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = BackupRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun export(): String = ByteArrayOutputStream().also { runBlocking { repo.exportJson(it, now = 42) } }
        .toString(Charsets.UTF_8)

    private suspend fun import(text: String) = repo.importJson(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))

    private class Snapshot(
        val providers: List<ProviderEntity>,
        val rates: List<RateChangeEntity>,
        val marks: List<DayMarkEntity>,
        val settlements: List<MonthSettlementEntity>,
        val adjustments: List<MonthAdjustmentEntity>,
        val periods: List<ProviderInactivePeriodEntity>,
    )

    private suspend fun snapshot() = Snapshot(
        db.providerDao().getAll(),
        db.rateChangeDao().getAll(),
        db.dayMarkDao().getAll(),
        db.monthSettlementDao().getAll(),
        db.monthAdjustmentDao().getAll(),
        db.providerInactivePeriodDao().getAll(),
    )

    private fun assertSame(expected: Snapshot, actual: Snapshot) {
        assertEquals(expected.providers, actual.providers)
        assertEquals(expected.rates, actual.rates)
        assertEquals(expected.marks, actual.marks)
        assertEquals(expected.settlements, actual.settlements)
        assertEquals(expected.adjustments, actual.adjustments)
        assertEquals(expected.periods, actual.periods)
    }

    private suspend fun populate() {
        val start = 20_000L // a month of entries from here
        val milk = db.providerDao().upsert(
            ProviderEntity(
                name = "दूधवाला", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT,
                unitLabel = "L", defaultQty = 1.5, weekendQty = 2.0, scheduleMask = 0b1111111,
                startEpochDay = start, phone = "+91 90000 00001", note = "सुबह 6 बजे", sortOrder = 1, createdAt = 10,
            ),
        )
        val maid = db.providerDao().upsert(
            ProviderEntity(
                name = "Sunita", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED,
                unitLabel = "visit", scheduleMask = 0b0111111, paidLeavesPerMonth = 2,
                startEpochDay = start, sortOrder = 2, createdAt = 20,
            ),
        )
        val cook = db.providerDao().upsert(
            ProviderEntity(
                name = "Cook", type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED,
                unitLabel = "visit", startEpochDay = start, archived = true, archivedOnEpochDay = start + 20,
                sortOrder = 3, createdAt = 30,
            ),
        )
        db.rateChangeDao().insert(RateChangeEntity(providerId = milk, effectiveFromEpochDay = start, amountPaise = 6_000))
        db.rateChangeDao().insert(RateChangeEntity(providerId = milk, effectiveFromEpochDay = start + 15, amountPaise = 6_500))
        db.rateChangeDao().insert(RateChangeEntity(providerId = maid, effectiveFromEpochDay = start, amountPaise = 500_000))
        for (d in 0 until 30) {
            val status = when (d % 4) {
                0 -> DayStatus.PRESENT
                1 -> DayStatus.ABSENT
                2 -> DayStatus.HALF
                else -> DayStatus.EXTRA
            }
            val qty = if (status == DayStatus.EXTRA) 2.5 else null
            val note = if (d % 5 == 0) "आज दूध देर से आया $d" else null
            db.dayMarkDao().upsert(DayMarkEntity(milk, start + d, status, qty = qty, note = note, updatedAt = 100L + d))
        }
        db.dayMarkDao().upsert(DayMarkEntity(maid, start + 3, DayStatus.ABSENT, note = "छुट्टी – बीमार", updatedAt = 7))
        db.monthSettlementDao().upsert(MonthSettlementEntity(milk, 202610, 18_000, 17_000, start + 31, "बाकी अगले महीने"))
        db.monthAdjustmentDao().upsert(
            MonthAdjustmentEntity(
                providerId = maid, yearMonth = 202611, kind = AdjustmentKind.ALREADY_GIVEN,
                amountPaise = 100_000, note = "अग्रिम", recordedOnEpochDay = start + 10,
            ),
        )
        // No-delivery ranges: one closed, one still open.
        db.providerInactivePeriodDao().insert(
            ProviderInactivePeriodEntity(providerId = milk, archivedOnEpochDay = start + 5, restoredOnEpochDay = start + 9),
        )
        db.providerInactivePeriodDao().insert(
            ProviderInactivePeriodEntity(providerId = cook, archivedOnEpochDay = start + 20),
        )
    }

    @Test
    fun populatedStore_roundTripsEveryField_intoCleanStore() = runBlocking {
        populate()
        val before = snapshot()
        assertEquals(31, before.marks.size)
        assertEquals(2, before.periods.size)
        val json = export()

        db.providerDao().deleteAll() // cascades; periods are not cascaded in every schema, so clear explicitly
        db.providerInactivePeriodDao().deleteAll()
        assertEquals(emptyList<ProviderEntity>(), db.providerDao().getAll())

        assertEquals(3, import(json))
        assertSame(before, snapshot())
        // A second export of the restored store is identical: nothing was dropped or reshaped.
        assertEquals(json, export())
    }

    @Test
    fun hindiDayNotes_surviveExactly() = runBlocking {
        populate()
        val notes = db.dayMarkDao().getAll().mapNotNull { it.note }.sorted()
        assertTrue(notes.any { it.contains("छुट्टी") })
        val json = export()
        db.providerDao().deleteAll()
        db.providerInactivePeriodDao().deleteAll()
        import(json)
        assertEquals(notes, db.dayMarkDao().getAll().mapNotNull { it.note }.sorted())
    }

    @Test
    fun emptyBackup_importsAndClearsStore() = runBlocking {
        val emptyJson = export()
        populate()
        assertEquals(0, import(emptyJson))
        assertEquals(0, snapshot().providers.size)
        assertEquals(0, snapshot().marks.size)
        assertEquals(0, snapshot().periods.size)
    }

    @Test
    fun truncatedAndCorruptFiles_rejected_existingDataUntouched() = runBlocking {
        populate()
        val before = snapshot()
        val json = export()
        val bad = listOf(
            json.substring(0, json.length / 2),
            json.substring(0, json.length - 3),
            json.replace("\"day_marks\"", "\"day_marks_x\""),
            json.replace("\"PRESENT\"", "\"BOGUS\""),
            "\u0000\u0001garbage",
        )
        bad.forEach { text ->
            assertThrows(InvalidBackupException::class.java) { runBlocking { import(text) } }
        }
        assertSame(before, snapshot())
    }
}
