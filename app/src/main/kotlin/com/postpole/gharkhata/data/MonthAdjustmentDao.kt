package com.postpole.gharkhata.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthAdjustmentDao {
    @Query("SELECT * FROM month_adjustments WHERE providerId = :providerId ORDER BY yearMonth")
    fun observeFor(providerId: Long): Flow<List<MonthAdjustmentEntity>>

    @Query("SELECT * FROM month_adjustments WHERE providerId = :providerId AND yearMonth = :yyyymm AND kind = :kind")
    suspend fun get(providerId: Long, yyyymm: Int, kind: AdjustmentKind): MonthAdjustmentEntity?

    /** Replaces the row with the same (providerId, yearMonth, kind), if any. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(adjustment: MonthAdjustmentEntity): Long

    @Query("DELETE FROM month_adjustments WHERE providerId = :providerId AND yearMonth = :yyyymm AND kind = :kind")
    suspend fun delete(providerId: Long, yyyymm: Int, kind: AdjustmentKind)

    // Backup support.
    @Query("SELECT * FROM month_adjustments ORDER BY id")
    suspend fun getAll(): List<MonthAdjustmentEntity>

    @Insert
    suspend fun insertAll(adjustments: List<MonthAdjustmentEntity>)

    @Query("DELETE FROM month_adjustments")
    suspend fun deleteAll()
}
