package com.postpole.gharkhata.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What a [MonthAdjustmentEntity] row means. [ALREADY_GIVEN] deducts from a month's bill; [OPENING_DUE] adds an amount
 * already owed when the khata started, on the month of the provider's start date. Keep it extensible.
 */
enum class AdjustmentKind { ALREADY_GIVEN, OPENING_DUE }

/** A personal record of an amount adjusting one month's bill. At most one row per provider, month and kind. */
@Entity(
    tableName = "month_adjustments",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["providerId", "yearMonth", "kind"], unique = true)],
)
data class MonthAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val providerId: Long,
    /** yyyymm, e.g. 202611. */
    val yearMonth: Int,
    val kind: AdjustmentKind,
    /** Always > 0. */
    val amountPaise: Long,
    val note: String? = null,
    val recordedOnEpochDay: Long,
)
