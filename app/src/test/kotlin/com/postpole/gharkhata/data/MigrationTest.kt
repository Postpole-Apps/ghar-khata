package com.postpole.gharkhata.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate1To2_keepsRowsAndAddsNullArchivedOnEpochDay() {
        helper.createDatabase(DB, 1).apply {
            execSQL(
                "INSERT INTO providers (id, name, type, billingMode, unitLabel, defaultQty, scheduleMask, " +
                    "paidLeavesPerMonth, startEpochDay, archived, phone, note, sortOrder, createdAt) " +
                    "VALUES (7, 'Milk', 'MILK', 'PER_UNIT', 'L', 1.5, 127, 0, 20000, 1, NULL, NULL, 0, 5)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2)

        db.query("SELECT id, name, archived, archivedOnEpochDay FROM providers").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(7, c.getInt(0))
            assertEquals("Milk", c.getString(1))
            assertEquals(1, c.getInt(2))
            assertTrue(c.isNull(3))
        }
        db.close()
    }

    @Test
    fun migration_addsNullableWeekendQty_andKeepsRows() {
        helper.createDatabase(DB, 2).apply {
            execSQL(
                "INSERT INTO providers (id, name, type, billingMode, unitLabel, defaultQty, scheduleMask, " +
                    "paidLeavesPerMonth, startEpochDay, archived, archivedOnEpochDay, phone, note, sortOrder, createdAt) " +
                    "VALUES (7, 'Milk', 'MILK', 'PER_UNIT', 'L', 1.5, 127, 0, 20000, 0, NULL, NULL, NULL, 0, 5)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        db.query("SELECT id, name, defaultQty, weekendQty FROM providers").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(7, c.getInt(0))
            assertEquals("Milk", c.getString(1))
            assertEquals(1.5, c.getDouble(2), 0.0)
            assertTrue(c.isNull(3))
        }
        db.close()
    }

    @Test
    fun migration3To4_createsAdjustmentsTable_andKeepsRows() {
        helper.createDatabase(DB, 3).apply {
            execSQL(
                "INSERT INTO providers (id, name, type, billingMode, unitLabel, defaultQty, weekendQty, scheduleMask, " +
                    "paidLeavesPerMonth, startEpochDay, archived, archivedOnEpochDay, phone, note, sortOrder, createdAt) " +
                    "VALUES (7, 'Maid', 'MAID', 'MONTHLY_FIXED', 'day', 1.0, NULL, 127, 0, 20000, 0, NULL, NULL, NULL, 0, 5)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 4, true, MIGRATION_3_4)

        db.execSQL(
            "INSERT INTO month_adjustments (providerId, yearMonth, kind, amountPaise, note, recordedOnEpochDay) " +
                "VALUES (7, 202611, 'ALREADY_GIVEN', 200000, NULL, 20500)",
        )
        db.query("SELECT name FROM providers WHERE id = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Maid", c.getString(0))
        }
        db.query("SELECT amountPaise FROM month_adjustments").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(200000L, c.getLong(0))
        }
        db.close()
    }

    private fun insertV4Provider(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Int, archived: Int, archivedOn: String) {
        db.execSQL(
            "INSERT INTO providers (id, name, type, billingMode, unitLabel, defaultQty, weekendQty, scheduleMask, " +
                "paidLeavesPerMonth, startEpochDay, archived, archivedOnEpochDay, phone, note, sortOrder, createdAt) " +
                "VALUES ($id, 'P$id', 'MILK', 'PER_UNIT', 'L', 1.0, NULL, 127, 0, 19000, $archived, $archivedOn, NULL, NULL, 0, 5)",
        )
    }

    @Test
    fun migrate4To5_backfillsOpenPeriodForArchivedProvider_keepsRows() {
        helper.createDatabase(DB, 4).apply {
            insertV4Provider(this, 1, 1, "20000")
            insertV4Provider(this, 2, 0, "NULL")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 5, true, MIGRATION_4_5)

        db.query("SELECT providerId, archivedOnEpochDay, restoredOnEpochDay FROM provider_inactive_periods").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals(20000L, c.getLong(1))
            assertTrue(c.isNull(2))
        }
        db.query("SELECT id, archived, archivedOnEpochDay FROM providers ORDER BY id").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals(1, c.getInt(1))
            assertEquals(20000L, c.getLong(2))
            c.moveToNext()
            assertEquals(0, c.getInt(1))
            assertTrue(c.isNull(2))
        }
        db.close()
    }

    @Test
    fun migrate4To5_archivedWithoutDate_setsUpgradeDayAndInsertsPeriod() {
        helper.createDatabase(DB, 4).apply {
            insertV4Provider(this, 1, 1, "NULL")
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 5, true, MIGRATION_4_5)

        var column = 0L
        db.query("SELECT archivedOnEpochDay FROM providers WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(!c.isNull(0))
            column = c.getLong(0)
        }
        db.query("SELECT archivedOnEpochDay, restoredOnEpochDay FROM provider_inactive_periods WHERE providerId = 1").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals(column, c.getLong(0))
            assertTrue(c.isNull(1))
        }
        db.close()
    }

    private companion object {
        const val DB = "migration-test"
    }
}
