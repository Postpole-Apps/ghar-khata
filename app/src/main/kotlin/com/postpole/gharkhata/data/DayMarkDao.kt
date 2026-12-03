package com.postpole.gharkhata.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DayMarkDao {
    @Query("SELECT * FROM day_marks WHERE epochDay = :epochDay")
    fun observeForDay(epochDay: Long): Flow<List<DayMarkEntity>>

    @Query(
        "SELECT * FROM day_marks WHERE providerId = :providerId " +
            "AND epochDay BETWEEN :fromDay AND :toDay ORDER BY epochDay",
    )
    fun observeRange(providerId: Long, fromDay: Long, toDay: Long): Flow<List<DayMarkEntity>>

    @Upsert
    suspend fun upsert(mark: DayMarkEntity)

    @Upsert
    suspend fun upsertAll(marks: List<DayMarkEntity>)

    /** Removes the exception, returning the day to the provider's default. */
    @Query("DELETE FROM day_marks WHERE providerId = :providerId AND epochDay = :epochDay")
    suspend fun clear(providerId: Long, epochDay: Long)

    /** Inserts only rows that don't exist yet; a clash returns -1 and leaves the stored row untouched. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(marks: List<DayMarkEntity>): List<Long>

    /** Clears every `(providerId, epochDay)` key in one transaction. */
    @Transaction
    suspend fun clearAll(keys: List<Pair<Long, Long>>) {
        keys.forEach { (providerId, epochDay) -> clear(providerId, epochDay) }
    }

    // Backup support.
    @Query("SELECT * FROM day_marks ORDER BY providerId, epochDay")
    suspend fun getAll(): List<DayMarkEntity>

    @Insert
    suspend fun insertAll(marks: List<DayMarkEntity>)

    @Query("DELETE FROM day_marks")
    suspend fun deleteAll()
}
