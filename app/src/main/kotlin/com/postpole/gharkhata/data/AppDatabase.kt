package com.postpole.gharkhata.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ProviderEntity::class,
        RateChangeEntity::class,
        DayMarkEntity::class,
        MonthSettlementEntity::class,
        MonthAdjustmentEntity::class,
        ProviderInactivePeriodEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao
    abstract fun rateChangeDao(): RateChangeDao
    abstract fun dayMarkDao(): DayMarkDao
    abstract fun monthSettlementDao(): MonthSettlementDao
    abstract fun monthAdjustmentDao(): MonthAdjustmentDao
    abstract fun providerInactivePeriodDao(): ProviderInactivePeriodDao
}

/** v1 -> v2: remember the day a provider was archived (shown on the Providers list). */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE providers ADD COLUMN archivedOnEpochDay INTEGER")
    }
}

/** v2 -> v3: optional usual quantity for Saturday and Sunday. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE providers ADD COLUMN weekendQty REAL")
    }
}

/** v3 -> v4: per-month adjustments (the amount already given against a month's bill). */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `month_adjustments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`providerId` INTEGER NOT NULL, `yearMonth` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                "`amountPaise` INTEGER NOT NULL, `note` TEXT, `recordedOnEpochDay` INTEGER NOT NULL, " +
                "FOREIGN KEY(`providerId`) REFERENCES `providers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_month_adjustments_providerId_yearMonth_kind` " +
                "ON `month_adjustments` (`providerId`, `yearMonth`, `kind`)",
        )
    }
}

/**
 * v4 -> v5: period history of archived spells, so an archived provider stops billing. A provider archived
 * without a recorded date gets the upgrade day (days before the upgrade stay billed). One open period per
 * currently archived provider.
 */
val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `provider_inactive_periods` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`providerId` INTEGER NOT NULL, `archivedOnEpochDay` INTEGER NOT NULL, `restoredOnEpochDay` INTEGER, " +
                "FOREIGN KEY(`providerId`) REFERENCES `providers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_provider_inactive_periods_providerId` ON `provider_inactive_periods` (`providerId`)")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_provider_inactive_periods_providerId_archivedOnEpochDay` " +
                "ON `provider_inactive_periods` (`providerId`, `archivedOnEpochDay`)",
        )
        db.execSQL(
            "UPDATE providers SET archivedOnEpochDay = CAST(strftime('%s', 'now', 'localtime') / 86400 AS INTEGER) " +
                "WHERE archived = 1 AND archivedOnEpochDay IS NULL",
        )
        db.execSQL(
            "INSERT INTO provider_inactive_periods (providerId, archivedOnEpochDay, restoredOnEpochDay) " +
                "SELECT id, archivedOnEpochDay, NULL FROM providers WHERE archived = 1 AND archivedOnEpochDay IS NOT NULL",
        )
    }
}
