package com.postpole.gharkhata.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderInactivePeriodDao {
    @Query("SELECT * FROM provider_inactive_periods WHERE providerId = :providerId ORDER BY archivedOnEpochDay")
    fun observeFor(providerId: Long): Flow<List<ProviderInactivePeriodEntity>>

    @Query("SELECT * FROM provider_inactive_periods WHERE providerId = :providerId ORDER BY archivedOnEpochDay")
    suspend fun getFor(providerId: Long): List<ProviderInactivePeriodEntity>

    @Query("SELECT * FROM provider_inactive_periods ORDER BY id")
    fun observeAll(): Flow<List<ProviderInactivePeriodEntity>>

    @Query("SELECT * FROM provider_inactive_periods WHERE providerId = :providerId AND restoredOnEpochDay IS NULL LIMIT 1")
    suspend fun openPeriod(providerId: Long): ProviderInactivePeriodEntity?

    @Query(
        "UPDATE provider_inactive_periods SET restoredOnEpochDay = :onEpochDay " +
            "WHERE providerId = :providerId AND restoredOnEpochDay IS NULL",
    )
    suspend fun closeOpen(providerId: Long, onEpochDay: Long)

    @Insert
    suspend fun insert(period: ProviderInactivePeriodEntity): Long

    // Backup support.
    @Query("SELECT * FROM provider_inactive_periods ORDER BY id")
    suspend fun getAll(): List<ProviderInactivePeriodEntity>

    @Insert
    suspend fun insertAll(periods: List<ProviderInactivePeriodEntity>)

    @Query("DELETE FROM provider_inactive_periods")
    suspend fun deleteAll()
}
