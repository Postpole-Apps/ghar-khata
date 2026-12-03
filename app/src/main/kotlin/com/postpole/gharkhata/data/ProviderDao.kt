package com.postpole.gharkhata.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers WHERE archived = 0 ORDER BY sortOrder, name")
    fun observeActive(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getById(id: Long): ProviderEntity?

    @Query("SELECT COUNT(*) FROM providers WHERE archived = 0")
    fun countActive(): Flow<Int>

    @Transaction
    @Query("SELECT * FROM providers WHERE archived = 0 ORDER BY sortOrder, name")
    fun observeActiveWithRates(): Flow<List<ProviderWithRates>>

    /** Uses a true upsert (not REPLACE) so updating a provider never cascade-deletes its children. */
    @Upsert
    suspend fun upsert(provider: ProviderEntity): Long

    /** Un-archives and clears the archive date; the period history is closed by [restore]. */
    @Query("UPDATE providers SET archived = 0, archivedOnEpochDay = NULL WHERE id = :id")
    suspend fun clearArchived(id: Long)

    @Query("UPDATE providers SET archived = 1, archivedOnEpochDay = :onEpochDay WHERE id = :id")
    suspend fun markArchived(id: Long, onEpochDay: Long)

    /** Re-opens a gap that was closed the very day it began (archive, restore and archive again on one day). */
    @Query(
        "UPDATE provider_inactive_periods SET restoredOnEpochDay = NULL " +
            "WHERE providerId = :id AND archivedOnEpochDay = :onEpochDay AND restoredOnEpochDay = :onEpochDay " +
            "AND NOT EXISTS (SELECT 1 FROM provider_inactive_periods WHERE providerId = :id AND restoredOnEpochDay IS NULL)",
    )
    suspend fun reopenPeriod(id: Long, onEpochDay: Long)

    @Query(
        "INSERT INTO provider_inactive_periods (providerId, archivedOnEpochDay, restoredOnEpochDay) " +
            "SELECT :id, :onEpochDay, NULL WHERE NOT EXISTS " +
            "(SELECT 1 FROM provider_inactive_periods WHERE providerId = :id AND restoredOnEpochDay IS NULL)",
    )
    suspend fun openPeriodIfNone(id: Long, onEpochDay: Long)

    @Query("UPDATE provider_inactive_periods SET restoredOnEpochDay = :onEpochDay WHERE providerId = :id AND restoredOnEpochDay IS NULL")
    suspend fun closeOpenPeriod(id: Long, onEpochDay: Long)

    /** Archives on [onEpochDay] (the last billed day) and opens a gap, unless one is already open. */
    @Transaction
    suspend fun archive(id: Long, onEpochDay: Long) {
        markArchived(id, onEpochDay)
        reopenPeriod(id, onEpochDay)
        openPeriodIfNone(id, onEpochDay)
    }

    @Query("UPDATE providers SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    /** Writes 0..n-1 in the given order, atomically. Providers not listed (archived) are untouched. */
    @Transaction
    suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { i, id -> setSortOrder(id, i) }
    }

    /**
     * Makes an archived provider active again, last in the active order, and closes the open gap with
     * [onEpochDay] (the first billed day again). Rates, marks and settlements are untouched.
     */
    @Transaction
    suspend fun restore(id: Long, onEpochDay: Long) {
        clearArchived(id)
        setSortOrder(id, maxSortOrder() + 1)
        closeOpenPeriod(id, onEpochDay)
    }

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM providers")
    suspend fun maxSortOrder(): Int

    @Delete
    suspend fun delete(provider: ProviderEntity)

    // Backup support.
    @Query("SELECT * FROM providers ORDER BY id")
    suspend fun getAll(): List<ProviderEntity>

    @Insert
    suspend fun insertAll(providers: List<ProviderEntity>)

    @Query("DELETE FROM providers")
    suspend fun deleteAll()
}
