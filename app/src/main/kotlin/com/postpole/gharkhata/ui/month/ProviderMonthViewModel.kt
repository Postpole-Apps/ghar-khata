package com.postpole.gharkhata.ui.month

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MAX_DAY_NOTE_LENGTH
import com.postpole.gharkhata.data.AdjustmentKind
import com.postpole.gharkhata.data.MonthAdjustmentEntity
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.domain.BillCalculator
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.InactivePeriods
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.domain.MonthComparison
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.domain.usualQty
import com.postpole.gharkhata.pro.NoProPrompts
import com.postpole.gharkhata.pro.ProPromptScreen
import com.postpole.gharkhata.pro.ProPromptTrigger
import com.postpole.gharkhata.pro.ProPrompts
import com.postpole.gharkhata.review.NoReviewPrompter
import com.postpole.gharkhata.review.ReviewPrompter
import com.postpole.gharkhata.ui.today.TodayViewModel
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

enum class DayCellKind { BEFORE_START, INACTIVE, FUTURE, UNSCHEDULED, PRESENT, ABSENT, HALF, CHANGED, EXTRA }

/** One calendar day. [qty] is set for CHANGED and EXTRA cells. */
data class DayCell(
    val epochDay: Long,
    val kind: DayCellKind,
    val scheduled: Boolean,
    val mark: DayMarkEntity?,
    val qty: Double? = null,
) {
    val editable: Boolean
        get() = kind != DayCellKind.BEFORE_START && kind != DayCellKind.INACTIVE && kind != DayCellKind.FUTURE
    val delivered: Boolean
        get() = kind == DayCellKind.PRESENT || kind == DayCellKind.CHANGED ||
            kind == DayCellKind.EXTRA || kind == DayCellKind.HALF
}

data class MonthState(
    val yearMonth: Int,
    val todayEpochDay: Long,
    val loaded: Boolean = false,
    val provider: ProviderEntity? = null,
    val bill: MonthBill? = null,
    val cells: List<DayCell> = emptyList(),
    val settlement: MonthSettlementEntity? = null,
    /** The "already given" record for the visible month, if any. */
    val alreadyGiven: MonthAdjustmentEntity? = null,
    /** Days from the billing start to today (or month end) that were scheduled or marked. */
    val countedDays: Int = 0,
    val deliveredDays: Int = 0,
    val absentDays: Int = 0,
    val totalQty: Double = 0.0,
    val absences: Double = 0.0,
    val paidLeavesUsed: Double = 0.0,
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
    /** Rate or salary in force today, for the header subtitle. Null before any rate exists. */
    val ratePaise: Long? = null,
    /** This month's attendance total against last calendar month's; null hides the Bill preview card. */
    val comparison: MonthComparison? = null,
    /** Days of the billed range that are in an archive gap (not billed, not counted), as merged ranges. */
    val unbilledRanges: List<LongRange> = emptyList(),
    /** The provider's archive gaps; used to ignore taps on gap days. */
    val inactivePeriods: List<ProviderInactivePeriodEntity> = emptyList(),
) {
    /** A past month ([canGoNext] means it is before the current one) in which the user marked a day. */
    val isClosedWithMarks: Boolean
        get() = loaded && provider != null && canGoNext && cells.any { it.mark != null }

    val yearMonthValue: YearMonth get() = YearMonth.of(yearMonth / 100, yearMonth % 100)

    /** Loaded provider whose visible month has no logged day yet: the Month screen shows a how-to hint. */
    val hasNoEntries: Boolean
        get() = loaded && provider != null && cells.none { it.mark != null }

    /** Nothing billable: no rate segments and nothing due. The Bill screen shows a message and disables sharing. */
    val nothingToBill: Boolean
        get() = bill != null && bill.duePaise == 0L && bill.lines.none { it.kind == BillLineKind.RATE_SEGMENT }

    /** The month is already marked paid, so changing days changes a bill the user has settled. */
    val settled: Boolean get() = settlement != null

    /** Days "Mark days off" may touch: the shown month, from the billing start to today. Null when none. */
    val markableRange: LongRange?
        get() {
            val p = provider ?: return null
            val from = maxOf(yearMonthValue.atDay(1).toEpochDay(), p.startEpochDay)
            val to = minOf(yearMonthValue.atEndOfMonth().toEpochDay(), todayEpochDay)
            return if (from <= to) from..to else null
        }

    /** Stored marks "Reset month to usual" clears: editable days of the shown month that have a mark. */
    val resetTargets: List<DayMarkEntity>
        get() = cells.filter { it.editable }.mapNotNull { it.mark }

    /** First and last billed day, or null when the month is entirely before the start / in the future. */
    val billedRange: LongRange?
        get() {
            val p = provider ?: return null
            val ym = yearMonthValue
            val from = maxOf(ym.atDay(1).toEpochDay(), p.startEpochDay)
            val to = minOf(ym.atEndOfMonth().toEpochDay(), todayEpochDay)
            return if (from <= to) from..to else null
        }
}

/** The marks a "Mark days off" batch replaced, by day; null means the day had no stored mark. */
data class RangeOffUndo(val providerId: Long, val previous: Map<Long, DayMarkEntity?>)

/** The exact rows "Reset month to usual" removed. */
data class MonthResetUndo(val providerId: Long, val previous: List<DayMarkEntity>)

@HiltViewModel
class ProviderMonthViewModel internal constructor(
    savedState: SavedStateHandle,
    private val repository: ProviderRepository,
    private val analytics: Analytics,
    private val todayProvider: () -> Long,
    private val prompts: ProPrompts = NoProPrompts,
    private val review: ReviewPrompter = NoReviewPrompter,
) : ViewModel() {

    @Inject
    constructor(
        savedState: SavedStateHandle,
        repository: ProviderRepository,
        analytics: Analytics,
        prompts: ProPrompts,
        review: ReviewPrompter,
    ) : this(savedState, repository, analytics, { LocalDate.now().toEpochDay() }, prompts, review)

    private val _autoProSheet = MutableStateFlow(false)

    /** The automatic Pro sheet (bill milestone) is open on this screen. */
    val autoProSheet: StateFlow<Boolean> = _autoProSheet

    /**
     * Free-limit gate for "Duplicate" (same rule as adding a provider). Logs the limit event and returns false
     * when the free active-provider limit is reached.
     */
    suspend fun canDuplicate(isPro: Boolean): Boolean {
        if (com.postpole.gharkhata.ui.provider.canAddActiveProvider(repository.countActive().first(), isPro)) return true
        analytics.logEvent(AnalyticsEvents.PROVIDER_LIMIT_REACHED)
        return false
    }

    fun openAutoProSheet() { _autoProSheet.value = true }

    fun closeAutoProSheet() { _autoProSheet.value = false }

    val providerId: Long = savedState.get<Long>("id") ?: 0L
    private val todayEpochDay: Long = todayProvider()
    private val currentMonth: Int = LocalDate.ofEpochDay(todayEpochDay).let { it.year * 100 + it.monthValue }
    private val selected = MutableStateFlow(
        (savedState.get<Int>("yyyymm") ?: 0).takeIf { it in 190001..999912 && it % 100 in 1..12 } ?: currentMonth,
    )

    val state: StateFlow<MonthState> = combine(
        selected,
        repository.observeAll().map { all -> all.firstOrNull { it.id == providerId } },
        repository.observeRates(providerId),
        repository.observeMarks(providerId, Long.MIN_VALUE, Long.MAX_VALUE),
        combine(
            repository.observeSettlements(providerId),
            repository.observeAdjustments(providerId),
            repository.observeInactivePeriods(providerId),
        ) { s, a, per -> Triple(s, a, per) },
    ) { ym, provider, rates, marks, (settlements, adjustments, periods) ->
        if (provider == null) return@combine MonthState(ym, todayEpochDay, loaded = true)
        build(provider, rates, marks, settlements, adjustments, periods, ym)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthState(selected.value, todayEpochDay))

    init {
        // The first closed month shown with marked days counts as the first full month summary.
        viewModelScope.launch {
            state.first { it.isClosedWithMarks }
            review.onMonthSummaryViewed()
        }
    }

    private fun build(
        provider: ProviderEntity,
        rates: List<com.postpole.gharkhata.data.RateChangeEntity>,
        marks: List<DayMarkEntity>,
        settlements: List<MonthSettlementEntity>,
        adjustments: List<MonthAdjustmentEntity>,
        periods: List<ProviderInactivePeriodEntity>,
        ym: Int,
    ): MonthState {
        val bill = BillCalculator.compute(provider, rates, marks, ym, todayEpochDay, settlements, adjustments, periods)
        val month = YearMonth.of(ym / 100, ym % 100)
        val markByDay = marks.associateBy { it.epochDay }
        val cells = (1..month.lengthOfMonth()).map { dom ->
            cellFor(provider, month.atDay(dom).toEpochDay(), markByDay[month.atDay(dom).toEpochDay()], todayEpochDay, periods)
        }
        val inRange = cells.filter {
            it.epochDay >= provider.startEpochDay && it.epochDay <= todayEpochDay && it.kind != DayCellKind.INACTIVE
        }
        val counted = inRange.filter { it.scheduled || it.mark != null }
        val startMonth = YearMonth.from(LocalDate.ofEpochDay(provider.startEpochDay))
        val lastMonth = month.minusMonths(1)
        // Full last month against month-to-date this month; computed from the marks already in memory.
        val comparison = if (lastMonth < startMonth) null else MonthComparison.compute(
            provider, bill,
            BillCalculator.compute(provider, rates, marks, lastMonth.year * 100 + lastMonth.monthValue, todayEpochDay, settlements, adjustments, periods),
        )
        return MonthState(
            yearMonth = ym,
            todayEpochDay = todayEpochDay,
            loaded = true,
            provider = provider,
            bill = bill,
            cells = cells,
            settlement = settlements.firstOrNull { it.yearMonth == ym },
            alreadyGiven = adjustments.firstOrNull { it.yearMonth == ym && it.kind == AdjustmentKind.ALREADY_GIVEN },
            countedDays = counted.size,
            deliveredDays = counted.count { it.delivered },
            absentDays = counted.count { it.kind == DayCellKind.ABSENT },
            totalQty = bill.lines.filter { it.kind == BillLineKind.RATE_SEGMENT }.sumOf { it.quantity },
            absences = bill.lines.firstOrNull { it.kind == BillLineKind.ABSENCES }?.quantity ?: 0.0,
            paidLeavesUsed = bill.lines.firstOrNull { it.kind == BillLineKind.PAID_LEAVES }?.quantity ?: 0.0,
            canGoPrevious = month > startMonth,
            canGoNext = ym < currentMonth,
            ratePaise = rates.filter { it.effectiveFromEpochDay <= todayEpochDay }
                .maxByOrNull { it.effectiveFromEpochDay }?.amountPaise,
            comparison = comparison,
            inactivePeriods = periods,
            unbilledRanges = InactivePeriods.gapRanges(
                maxOf(month.atDay(1).toEpochDay(), provider.startEpochDay),
                minOf(month.atEndOfMonth().toEpochDay(), todayEpochDay),
                periods,
            ),
        )
    }

    fun previousMonth() {
        val s = state.value
        if (s.canGoPrevious) selected.value = s.yearMonthValue.minusMonths(1).let { it.year * 100 + it.monthValue }
    }

    fun nextMonth() {
        val s = state.value
        if (s.canGoNext) selected.value = s.yearMonthValue.plusMonths(1).let { it.year * 100 + it.monthValue }
    }

    /**
     * Stores the day. A scheduled day that ends up PRESENT at the default quantity with no note is the
     * default again, so its row is removed. PRESENT on an unscheduled day is stored as EXTRA.
     */
    fun saveDay(epochDay: Long, status: DayStatus, qty: Double?, note: String?) {
        val provider = state.value.provider ?: return
        if (epochDay > todayEpochDay) return
        if (InactivePeriods.covers(epochDay, state.value.inactivePeriods)) return
        val scheduled = TodayViewModel.isScheduledOn(provider, epochDay)
        val stored = if (status == DayStatus.PRESENT && !scheduled) DayStatus.EXTRA else status
        val cleanNote = note?.trim()?.take(MAX_DAY_NOTE_LENGTH)?.trim()?.ifEmpty { null }
        val storedQty = if (provider.billingMode == BillingMode.PER_UNIT && stored != DayStatus.ABSENT) qty else null
        viewModelScope.launch {
            val isDefault = scheduled && stored == DayStatus.PRESENT &&
                (storedQty == null || storedQty == Schedule.usualQty(provider, epochDay)) && cleanNote == null
            if (isDefault) {
                repository.clearMark(provider.id, epochDay)
            } else {
                repository.setMark(DayMarkEntity(provider.id, epochDay, stored, storedQty, cleanNote, System.currentTimeMillis()))
            }
            analytics.logEvent(AnalyticsEvents.DAY_MARKED, mapOf(AnalyticsParams.STATUS to stored.name))
        }
    }

    private val _rangeOffUndo = MutableStateFlow<RangeOffUndo?>(null)

    /** The last "Mark days off" batch, with each day's previous mark. Drives its Undo snackbar. */
    val rangeOffUndo: StateFlow<RangeOffUndo?> = _rangeOffUndo

    fun clearRangeOffUndo() { _rangeOffUndo.value = null }

    /**
     * Marks every editable day in [fromDay]..[toDay] absent (quantity 0), clipped to the shown month, the
     * billing start, today and archive gaps. Remembers each day's previous mark so [undoRangeOff] restores
     * them exactly. Returns the number of days marked (0 when nothing in the range is editable).
     */
    fun markRangeOff(fromDay: Long, toDay: Long): Int {
        val s = state.value
        val bounds = s.markableRange ?: return 0
        val from = maxOf(minOf(fromDay, toDay), bounds.first)
        val to = minOf(maxOf(fromDay, toDay), bounds.last)
        val targets = s.cells.filter { it.editable && it.epochDay in from..to }
        if (targets.isEmpty()) return 0
        val now = System.currentTimeMillis()
        _rangeOffUndo.value = RangeOffUndo(providerId, targets.associate { it.epochDay to it.mark })
        viewModelScope.launch {
            repository.setMarks(targets.map { DayMarkEntity(providerId, it.epochDay, DayStatus.ABSENT, null, null, now) })
            analytics.logEvent(AnalyticsEvents.DAY_MARKED, mapOf(AnalyticsParams.STATUS to DayStatus.ABSENT.name))
        }
        return targets.size
    }

    /** Puts back each day's previous mark (or clears it if there was none). */
    fun undoRangeOff() {
        val undo = _rangeOffUndo.value ?: return
        _rangeOffUndo.value = null
        viewModelScope.launch {
            repository.setMarks(undo.previous.values.filterNotNull())
            repository.clearMarks(undo.previous.filterValues { it == null }.keys.map { undo.providerId to it })
        }
    }

    private val _resetUndo = MutableStateFlow<MonthResetUndo?>(null)

    /** The last "Reset month to usual" batch with its exact previous rows. Drives its Undo snackbar. */
    val resetUndo: StateFlow<MonthResetUndo?> = _resetUndo

    fun clearResetUndo() { _resetUndo.value = null }

    /**
     * Clears the stored marks (and their notes) of every editable, marked day of the shown month so they
     * follow the schedule's usual quantity again. Writes no rows. Keeps the previous rows for [undoResetMonth].
     * Returns the number of days reset (0 when nothing was eligible).
     */
    fun resetMonthToUsual(): Int {
        val targets = state.value.resetTargets
        if (targets.isEmpty()) return 0
        _resetUndo.value = MonthResetUndo(providerId, targets)
        viewModelScope.launch {
            repository.clearMarks(targets.map { providerId to it.epochDay })
            analytics.logEvent(AnalyticsEvents.MONTH_RESET_TO_USUAL, mapOf(AnalyticsParams.ITEM_COUNT to targets.size))
        }
        return targets.size
    }

    /** Puts back exactly the rows [resetMonthToUsual] removed. */
    fun undoResetMonth() {
        val undo = _resetUndo.value ?: return
        _resetUndo.value = null
        viewModelScope.launch {
            repository.setMarks(undo.previous)
            analytics.logEvent(AnalyticsEvents.MONTH_RESET_UNDONE)
        }
    }

    /** Drops the day's mark so it follows the schedule and default quantity again. */
    fun resetDay(epochDay: Long) {
        viewModelScope.launch { repository.clearMark(providerId, epochDay) }
    }

    /**
     * Records a payment for the selected month. `billedPaise` is a snapshot of the month's total due at
     * this moment (including what was carried in), `paidPaise` what was paid. The difference, positive
     * (short) or negative (overpaid), carries into the next month's previous balance via [BillCalculator].
     * Returns false when nothing was saved (no provider yet, or a negative amount).
     * [offerPro] is true only for the Month screen: once the settlement is saved the automatic Pro sheet may
     * open there. Bill preview passes false and shows it on return instead.
     */
    fun markPaid(paidPaise: Long, paidOnEpochDay: Long, note: String?, offerPro: Boolean = false): Boolean {
        val s = state.value
        val bill = s.bill ?: return false
        if (s.provider == null || paidPaise < 0) return false
        val settlement = MonthSettlementEntity(
            providerId = providerId,
            yearMonth = s.yearMonth,
            billedPaise = bill.duePaise,
            paidPaise = paidPaise,
            paidOnEpochDay = paidOnEpochDay,
            note = note?.trim()?.ifEmpty { null },
        )
        viewModelScope.launch {
            repository.saveSettlement(settlement)
            review.onSettlementSaved()
            analytics.logEvent(AnalyticsEvents.SETTLEMENT_SAVED, mapOf(AnalyticsParams.STATUS to if (paidPaise < bill.duePaise) "short" else "full"))
            prompts.recordBillMilestone()
            if (offerPro && prompts.reserve(ProPromptTrigger.BILL_MILESTONE, ProPromptScreen.PROVIDER_MONTH)) {
                _autoProSheet.value = true
            }
        }
        return true
    }

    /**
     * Removes the visible month's payment record (a correction, not a settle event: no analytics, no Pro
     * offer). No-op when there is nothing to clear. The bill recomputes from the settlements flow.
     */
    fun clearPayment() {
        val s = state.value
        if (s.provider == null || s.settlement == null) return
        val ym = s.yearMonth
        viewModelScope.launch { repository.deleteSettlement(providerId, ym) }
    }

    /**
     * Records (or replaces) the one "already given" amount for the visible month. A real save (new row or a
     * changed amount / note) logs `already_given_saved` and records one bill milestone; saving the same values
     * again is a no-op. No Pro sheet or `reserve` here: the Month screen owns the automatic sheet. Returns
     * false when nothing was saved (no provider yet, or the amount is not positive).
     */
    fun saveAlreadyGiven(paise: Long, note: String?): Boolean {
        val s = state.value
        if (s.provider == null || paise <= 0) return false
        val cleanNote = note?.trim()?.ifEmpty { null }
        val existing = s.alreadyGiven
        if (existing != null && existing.amountPaise == paise && existing.note == cleanNote) return true
        val row = MonthAdjustmentEntity(
            providerId = providerId,
            yearMonth = s.yearMonth,
            kind = AdjustmentKind.ALREADY_GIVEN,
            amountPaise = paise,
            note = cleanNote,
            recordedOnEpochDay = todayEpochDay,
        )
        viewModelScope.launch {
            repository.saveAdjustment(row)
            analytics.logEvent(AnalyticsEvents.ALREADY_GIVEN_SAVED)
            prompts.recordBillMilestone()
        }
        return true
    }

    /** Removes the visible month's already-given row (a correction: no analytics, no milestone). */
    fun clearAlreadyGiven() {
        val s = state.value
        if (s.provider == null || s.alreadyGiven == null) return
        val ym = s.yearMonth
        viewModelScope.launch { repository.deleteAlreadyGiven(providerId, ym) }
    }

    /** Logs the tap (type only, never the number or name) before the screen opens the dialer. */
    fun onCallTapped() {
        val type = state.value.provider?.type ?: return
        analytics.logEvent(AnalyticsEvents.PROVIDER_CALL_TAPPED, mapOf(AnalyticsParams.PROVIDER_TYPE to type.name))
    }

    /** Logs the tap (type only, never the number, name or any text) before the screen opens the chat. */
    fun onWhatsAppTapped() {
        val type = state.value.provider?.type ?: return
        analytics.logEvent(AnalyticsEvents.PROVIDER_WHATSAPP_TAPPED, mapOf(AnalyticsParams.PROVIDER_TYPE to type.name))
    }

    fun onDialFailed(e: Exception) = analytics.recordNonFatal(e)

    /** Image/PDF build or write failed: one non-fatal (throwable only, no bill data). */
    fun onShareRenderFailed(e: Throwable) = com.postpole.gharkhata.analytics.reportNonFatal("BillShare", analytics, e)

    fun onShared(channel: String) {
        analytics.logEvent(AnalyticsEvents.BILL_SHARED, mapOf(AnalyticsParams.FORMAT to channel))
        viewModelScope.launch { prompts.recordBillMilestone() }
    }

    /**
     * Bill preview showed a non-null comparison card. Records one bill milestone per process, the first time
     * only. No Pro sheet or `reserve` here: the Month screen's policy owns the automatic sheet.
     */
    fun onComparisonShown() {
        if (!comparisonMilestoneRecorded.compareAndSet(false, true)) return
        viewModelScope.launch { prompts.recordBillMilestone() }
    }

    /** Copy to clipboard: not a share, so no BILL_SHARED and no milestone. */
    fun onCopied() = analytics.logEvent(AnalyticsEvents.BILL_COPIED)

    companion object {
        private val comparisonMilestoneRecorded = AtomicBoolean(false)

        /** Tests only: forget that this process already recorded the comparison milestone. */
        internal fun resetComparisonMilestoneForTest() = comparisonMilestoneRecorded.set(false)

        /** What a day looks like in the calendar grid. */
        fun cellFor(
            p: ProviderEntity,
            epochDay: Long,
            mark: DayMarkEntity?,
            today: Long,
            periods: List<ProviderInactivePeriodEntity> = emptyList(),
        ): DayCell {
            val scheduled = TodayViewModel.isScheduledOn(p, epochDay)
            if (epochDay < p.startEpochDay) return DayCell(epochDay, DayCellKind.BEFORE_START, scheduled, mark)
            if (epochDay <= today && InactivePeriods.covers(epochDay, periods)) {
                return DayCell(epochDay, DayCellKind.INACTIVE, scheduled, mark)
            }
            if (epochDay > today) return DayCell(epochDay, DayCellKind.FUTURE, scheduled, mark)
            val kind = when (mark?.status) {
                null -> if (scheduled) DayCellKind.PRESENT else DayCellKind.UNSCHEDULED
                DayStatus.ABSENT -> DayCellKind.ABSENT
                DayStatus.HALF -> DayCellKind.HALF
                DayStatus.EXTRA -> DayCellKind.EXTRA
                DayStatus.PRESENT ->
                    if (p.billingMode == BillingMode.PER_UNIT && mark.qty != null && mark.qty != Schedule.usualQty(p, epochDay)) DayCellKind.CHANGED
                    else DayCellKind.PRESENT
            }
            val qty = if (kind == DayCellKind.CHANGED || kind == DayCellKind.EXTRA) mark?.qty ?: Schedule.usualQty(p, epochDay) else null
            return DayCell(epochDay, kind, scheduled, mark, qty)
        }
    }
}
