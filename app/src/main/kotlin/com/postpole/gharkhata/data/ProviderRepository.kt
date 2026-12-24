package com.postpole.gharkhata.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** App-facing API over the provider, rate, day-mark and settlement DAOs. */
@Singleton
class ProviderRepository @Inject constructor(
    private val providers: ProviderDao,
    private val rates: RateChangeDao,
    private val marks: DayMarkDao,
    private val settlements: MonthSettlementDao,
    private val adjustments: MonthAdjustmentDao,
    private val periods: ProviderInactivePeriodDao,
) {
    fun observeActive(): Flow<List<ProviderEntity>> = providers.observeActive()
    fun observeAll(): Flow<List<ProviderEntity>> = providers.observeAll()
    fun observeActiveWithRates(): Flow<List<ProviderWithRates>> = providers.observeActiveWithRates()
    fun countActive(): Flow<Int> = providers.countActive()
    suspend fun getProvider(id: Long): ProviderEntity? = providers.getById(id)
    suspend fun saveProvider(provider: ProviderEntity): Long = providers.upsert(provider)
    suspend fun archiveProvider(id: Long, onEpochDay: Long) = providers.archive(id, onEpochDay)
    suspend fun restoreProvider(id: Long, onEpochDay: Long) = providers.restore(id, onEpochDay)
    fun observeAllInactivePeriods(): Flow<List<ProviderInactivePeriodEntity>> = periods.observeAll()
    fun observeInactivePeriods(providerId: Long): Flow<List<ProviderInactivePeriodEntity>> = periods.observeFor(providerId)
    suspend fun getInactivePeriods(providerId: Long): List<ProviderInactivePeriodEntity> = periods.getFor(providerId)
    suspend fun reorder(idsInOrder: List<Long>) = providers.reorder(idsInOrder)
    suspend fun nextSortOrder(): Int = providers.maxSortOrder() + 1
    suspend fun deleteProvider(provider: ProviderEntity) = providers.delete(provider)

    fun observeRates(providerId: Long): Flow<List<RateChangeEntity>> = rates.observeFor(providerId)
    suspend fun addRate(rate: RateChangeEntity): Long = rates.insert(rate)

    /** Removes one rate change. Refuses (false) when it is missing or is the provider's earliest rate. */
    suspend fun removeRate(providerId: Long, rateId: Long): Boolean {
        val all = rates.observeFor(providerId).first()
        val target = all.firstOrNull { it.id == rateId } ?: return false
        if (all.minOf { it.effectiveFromEpochDay } == target.effectiveFromEpochDay) return false
        rates.deleteById(providerId, rateId)
        return true
    }

    suspend fun rateOn(providerId: Long, epochDay: Long): Long? = rates.rateOn(providerId, epochDay)

    fun observeMarksForDay(epochDay: Long): Flow<List<DayMarkEntity>> = marks.observeForDay(epochDay)
    fun observeMarks(providerId: Long, fromDay: Long, toDay: Long): Flow<List<DayMarkEntity>> =
        marks.observeRange(providerId, fromDay, toDay)
    suspend fun setMark(mark: DayMarkEntity) = marks.upsert(mark)
    suspend fun setMarks(newMarks: List<DayMarkEntity>) = marks.upsertAll(newMarks)
    suspend fun clearMark(providerId: Long, epochDay: Long) = marks.clear(providerId, epochDay)

    /** Inserts [newMarks] without overwriting existing days; returns only the rows actually inserted, in order. */
    suspend fun markAway(newMarks: List<DayMarkEntity>): List<DayMarkEntity> {
        val ids = marks.insertIgnore(newMarks)
        return newMarks.filterIndexed { i, _ -> ids[i] != -1L }
    }

    /** Clears `(providerId, epochDay)` keys in one transaction. */
    suspend fun clearMarks(keys: List<Pair<Long, Long>>) = marks.clearAll(keys)

    fun observeSettlements(providerId: Long): Flow<List<MonthSettlementEntity>> =
        settlements.observeFor(providerId)
    fun observeAllSettlements(): Flow<List<MonthSettlementEntity>> = settlements.observeAll()
    suspend fun getSettlement(providerId: Long, yyyymm: Int): MonthSettlementEntity? =
        settlements.get(providerId, yyyymm)
    suspend fun saveSettlement(s: MonthSettlementEntity) = settlements.upsert(s)
    suspend fun deleteSettlement(providerId: Long, yyyymm: Int) = settlements.delete(providerId, yyyymm)

    /**
     * Marks [yyyymm] paid in full for one provider: a settlement whose paid amount equals the billed snapshot
     * [duePaise]. Never overwrites an existing settlement; returns true only when a row was written.
     */
    suspend fun settleInFull(providerId: Long, yyyymm: Int, duePaise: Long, paidOnEpochDay: Long): Boolean {
        if (settlements.get(providerId, yyyymm) != null) return false
        settlements.upsert(MonthSettlementEntity(providerId, yyyymm, duePaise, duePaise, paidOnEpochDay, null))
        return true
    }

    fun observeAdjustments(providerId: Long): Flow<List<MonthAdjustmentEntity>> = adjustments.observeFor(providerId)
    suspend fun getAlreadyGiven(providerId: Long, yyyymm: Int): MonthAdjustmentEntity? =
        adjustments.get(providerId, yyyymm, AdjustmentKind.ALREADY_GIVEN)
    suspend fun getOpeningDue(providerId: Long): MonthAdjustmentEntity? =
        adjustments.observeFor(providerId).first().firstOrNull { it.kind == AdjustmentKind.OPENING_DUE }
    suspend fun deleteOpeningDue(providerId: Long, yyyymm: Int) =
        adjustments.delete(providerId, yyyymm, AdjustmentKind.OPENING_DUE)
    suspend fun saveAdjustment(a: MonthAdjustmentEntity) { adjustments.upsert(a) }
    suspend fun deleteAlreadyGiven(providerId: Long, yyyymm: Int) =
        adjustments.delete(providerId, yyyymm, AdjustmentKind.ALREADY_GIVEN)
}
