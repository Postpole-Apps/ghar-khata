package com.postpole.gharkhata.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One spell away for a provider. The archive day is the last billed day; the restore day is the first billed
 * day of the next spell. Days strictly between are neither billed nor counted.
 */
@Entity(
    tableName = "provider_inactive_periods",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("providerId"),
        Index(value = ["providerId", "archivedOnEpochDay"], unique = true),
    ],
)
data class ProviderInactivePeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val providerId: Long,
    /** Last billed day of this spell (the archive day). */
    val archivedOnEpochDay: Long,
    /** First billed day of the next spell; null while the provider is still archived. */
    val restoredOnEpochDay: Long? = null,
)
