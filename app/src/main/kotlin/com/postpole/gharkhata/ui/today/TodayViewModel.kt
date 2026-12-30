package com.postpole.gharkhata.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MAX_DAY_NOTE_LENGTH
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.domain.AwayDays
import com.postpole.gharkhata.domain.AwayInvalid
import com.postpole.gharkhata.domain.AwayPlan
import com.postpole.gharkhata.domain.BackupNudge
import com.postpole.gharkhata.domain.PrevBillsCue
import com.postpole.gharkhata.domain.PreviousMonthBills
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.domain.InactivePeriods
import com.postpole.gharkhata.domain.ProviderBillInput
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.domain.WeekStart
import com.postpole.gharkhata.domain.usualQty
import com.postpole.gharkhata.ui.provider.ProStatus
import com.postpole.gharkhata.ui.provider.canAddActiveProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** One provider on the selected day. [mark] is the stored exception, null = follows the schedule. */
data class TodayRow(
    val provider: ProviderEntity,
    val mark: DayMarkEntity?,
    val scheduled: Boolean,
    /** The day's usual quantity (Schedule.usualQty); weekend amount on Saturday and Sunday when set. */
    val usualQty: Double = provider.defaultQty,
) {
    /** What the household sees: a scheduled day with no mark is present; EXTRA counts as present. */
    val status: DayStatus get() = mark?.status ?: DayStatus.PRESENT
    val qty: Double get() = mark?.qty ?: usualQty
    val note: String? get() = mark?.note

    /** Half days exist only for per-visit and monthly providers. */
    val canHalf: Boolean get() = provider.billingMode != BillingMode.PER_UNIT
}

/**
 * The last change made on Today, kept so a snackbar can revert it. [previous] is the stored mark before the change
 * (null = it followed the schedule); [newStatus] null means the change was a reset to usual.
 */
data class UndoableMark(
    val providerId: Long,
    val providerName: String,
    val epochDay: Long,
    val previous: DayMarkEntity?,
    val newStatus: DayStatus?,
)

/** Result of [TodayViewModel.previewAway]: days that would be newly marked, or why the range is rejected. */
sealed interface AwayPreview {
    data class Ready(val days: Int, val settledAffected: Boolean) : AwayPreview
    data class Invalid(val reason: AwayInvalid) : AwayPreview
}

data class TodayState(
    val epochDay: Long,
    val todayEpochDay: Long,
    val rows: List<TodayRow> = emptyList(),
    /** Active providers neither scheduled nor marked on [epochDay]: candidates for "Add extra delivery". */
    val extraCandidates: List<ProviderEntity> = emptyList(),
    val activeCount: Int = 0,
    /** All active providers, for the "I was away" checklist. */
    val activeProviders: List<ProviderEntity> = emptyList(),
    val isPro: Boolean = false,
    /** Days 1–5 only: providers with a carry from earlier months. Replaces the next-bills chip. */
    val prevBills: PrevBillsCue? = null,
    /** Quiet "save a copy" card at the top of the sheet (see [BackupNudge]). */
    val showBackupNudge: Boolean = false,
    /** Visible [rows] whose provider has a settlement (marked paid) for the month of [epochDay]. */
    val settledCount: Int = 0,
    /** Active providers scheduled yesterday with no mark for yesterday (empty = chip hidden or dismissed). */
    val catchUp: List<ProviderEntity> = emptyList(),
) {
    val noProviders: Boolean get() = activeCount == 0
    val canAddProvider: Boolean get() = canAddActiveProvider(activeCount, isPro)
    val canGoNext: Boolean get() = epochDay < todayEpochDay

    /** Rows that carry a stored mark (anything different from the default). */
    val changes: Int get() = rows.count { it.mark != null }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel internal constructor(
    private val repository: ProviderRepository,
    proStatus: ProStatus,
    private val analytics: Analytics,
    private val settings: SettingsRepository,
    private val clock: () -> Long,
) : ViewModel() {

    @Inject
    constructor(
        repository: ProviderRepository,
        proStatus: ProStatus,
        analytics: Analytics,
        settings: SettingsRepository,
    ) : this(repository, proStatus, analytics, settings, System::currentTimeMillis)

    private val todayEpochDay: Long = LocalDate.now().toEpochDay()
    private val selected = MutableStateFlow(todayEpochDay)

    /** Display-only choice for the first column of the day strip. */
    val weekStart: StateFlow<WeekStart> = settings.weekStart
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekStart.SYSTEM)

    /** Calendar day on which the catch-up chip was dismissed (in-memory only), so it returns the next day. */
    private val catchUpDismissedOn = MutableStateFlow<Long?>(null)

    private val _pendingUndo = MutableStateFlow<UndoableMark?>(null)

    /** The most recent change on the selected day, or null. Drives the Undo snackbar. */
    val pendingUndo: StateFlow<UndoableMark?> = _pendingUndo

    val state: StateFlow<TodayState> = combine(
        selected,
        repository.observeActive(),
        selected.flatMapLatest { repository.observeMarksForDay(it) },
        proStatus.isPro,
        combine(
            observePrevBills(),
            observeBackupTimes(),
            repository.observeAllInactivePeriods(),
            repository.observeAllSettlements(),
            combine(repository.observeMarksForDay(todayEpochDay - 1), catchUpDismissedOn) { m, d -> m to d },
        ) { prevBills, backup, periods, settlements, yesterday ->
            Extras(prevBills, backup, periods, settlements, yesterday.first, yesterday.second)
        },
    ) { day, providers, marks, isPro, extras ->
        val (prevBills, backup, allPeriods, allSettlements) = extras
        val dayMonth = yearMonthOf(day)
        val settledIds = allSettlements.filter { it.yearMonth == dayMonth }.map { it.providerId }.toSet()
        val periodsByProvider = allPeriods.groupBy { it.providerId }
        val byProvider = marks.associateBy { it.providerId }
        // A day in an archive gap is not billed or counted, so the provider is not listed (even with a mark).
        val rows = providers.mapNotNull { p ->
            val mark = byProvider[p.id]
            val periods = periodsByProvider[p.id].orEmpty()
            val scheduled = isScheduledOn(p, day, periods)
            if (InactivePeriods.covers(day, periods)) null
            else if (scheduled || mark != null) TodayRow(p, mark, scheduled, Schedule.usualQty(p, day)) else null
        }.sortedWith(compareBy({ it.provider.sortOrder }, { it.provider.id }))
        val shown = rows.map { it.provider.id }.toSet()
        TodayState(
            epochDay = day,
            todayEpochDay = todayEpochDay,
            rows = rows,
            extraCandidates = providers.filter {
                it.id !in shown && day >= it.startEpochDay && !InactivePeriods.covers(day, periodsByProvider[it.id].orEmpty())
            },
            activeCount = providers.size,
            activeProviders = providers,
            isPro = isPro,
            prevBills = prevBills,
            settledCount = rows.count { it.provider.id in settledIds },
            catchUp = if (extras.dismissedOn == todayEpochDay) emptyList() else {
                val marked = extras.yesterdayMarks.map { it.providerId }.toSet()
                providers.filter {
                    it.id !in marked && isScheduledOn(it, todayEpochDay - 1, periodsByProvider[it.id].orEmpty())
                }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            },
            // Hidden until the stored timestamps have loaded, so the card never flashes for a recent backup.
            showBackupNudge = backup != null && BackupNudge.shouldShow(
                nowMillis = System.currentTimeMillis(),
                lastBackupAtMillis = backup.first,
                dismissedAtMillis = backup.second,
                hasProviders = providers.isNotEmpty(),
                firstDataAtMillis = providers.minOfOrNull { it.createdAt },
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState(todayEpochDay, todayEpochDay))

    private data class Extras(
        val prevBills: PrevBillsCue?,
        val backup: Pair<Long?, Long?>?,
        val periods: List<ProviderInactivePeriodEntity>,
        val settlements: List<MonthSettlementEntity>,
        val yesterdayMarks: List<DayMarkEntity>,
        val dismissedOn: Long?,
    )

    /** (last backup, last dismiss); null until DataStore has answered. */
    private fun observeBackupTimes(): Flow<Pair<Long?, Long?>?> =
        combine(settings.lastBackupAtMillis, settings.lastBackupNudgeDismissedAtMillis) { b, d -> (b to d) as Pair<Long?, Long?>? }
            .onStart { emit(null) }

    /** Re-evaluates whenever rates, marks or settlements change, so settling clears the cue without a restart. */
    private fun observePrevBills(): Flow<PrevBillsCue?> {
        return repository.observeActiveWithRates().flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(null)
            } else {
                combine(
                    list.map { pr ->
                        combine(
                            repository.observeMarks(pr.provider.id, pr.provider.startEpochDay, todayEpochDay),
                            repository.observeSettlements(pr.provider.id),
                            repository.observeAdjustments(pr.provider.id),
                            repository.observeInactivePeriods(pr.provider.id),
                        ) { marks, settlements, adjustments, periods ->
                            ProviderBillInput(pr, marks, settlements, adjustments, periods)
                        }
                    },
                ) { PreviousMonthBills.compute(todayEpochDay, it.toList()) }
            }
        }
    }

    /** Dismiss on the catch-up chip: hidden until the next calendar day. Not persisted. */
    fun dismissCatchUp() {
        if (catchUpDismissedOn.value == todayEpochDay) return
        catchUpDismissedOn.value = todayEpochDay
        analytics.logEvent(AnalyticsEvents.CATCH_UP_DISMISSED)
    }

    /**
     * Saves the day mark sheet for yesterday. Unlike [write], a usual present day is stored as an explicit PRESENT
     * mark (an ordinary mark row), because "no mark" is exactly what the catch-up chip looks for.
     */
    fun saveYesterday(provider: ProviderEntity, status: DayStatus, qty: Double?, note: String?) {
        val day = todayEpochDay - 1
        val stored = if (status == DayStatus.PRESENT && !isScheduledOn(provider, day)) DayStatus.EXTRA else status
        val storedQty = if (provider.billingMode == BillingMode.PER_UNIT && stored != DayStatus.ABSENT) qty else null
        val cleanNote = note?.trim()?.take(MAX_DAY_NOTE_LENGTH)?.trim()?.ifEmpty { null }
        viewModelScope.launch {
            repository.setMark(DayMarkEntity(provider.id, day, stored, storedQty, cleanNote, clock()))
            analytics.logEvent(AnalyticsEvents.DAY_MARKED, mapOf(AnalyticsParams.STATUS to stored.name))
            analytics.logEvent(AnalyticsEvents.CATCH_UP_MARKED, mapOf(AnalyticsParams.ITEM_COUNT to 1))
        }
    }

    /** Called when Today is on screen: remembers the real date so the daily reminder can stay quiet. */
    fun recordTodayOpened() {
        val now = LocalDate.now().toEpochDay()
        viewModelScope.launch { settings.setLastTodayOpenEpochDay(now) }
    }

    /** "Not now" on the backup card: hides it for 14 days. */
    fun dismissBackupNudge() {
        viewModelScope.launch { settings.setLastBackupNudgeDismissedAtMillis(System.currentTimeMillis()) }
    }

    /** Moves to [epochDay]; future dates are ignored. */
    fun selectDate(epochDay: Long) {
        if (epochDay <= todayEpochDay && epochDay != selected.value) {
            _pendingUndo.value = null
            _pendingAwayUndo.value = emptyList()
            _pendingUsualUndo.value = emptyList()
            selected.value = epochDay
        }
    }

    /** Reverts the most recent change (restores the previous stored mark, or the schedule default). No-op if none. */
    fun undoLast() {
        val undo = _pendingUndo.value ?: return
        _pendingUndo.value = null
        viewModelScope.launch {
            val previous = undo.previous
            if (previous != null) repository.setMark(previous) else repository.clearMark(undo.providerId, undo.epochDay)
            analytics.logEvent(
                AnalyticsEvents.DAY_MARK_UNDONE,
                mapOf(AnalyticsParams.STATUS to (previous?.status?.name ?: UNDO_DEFAULT)),
            )
        }
    }

    /** The snackbar timed out or was dismissed. */
    fun clearUndo() {
        _pendingUndo.value = null
    }

    private val _pendingAwayUndo = MutableStateFlow<List<Pair<Long, Long>>>(emptyList())

    /** `(providerId, epochDay)` of the rows the last "I was away" inserted. Drives its Undo snackbar. */
    val pendingAwayUndo: StateFlow<List<Pair<Long, Long>>> = _pendingAwayUndo

    /** The away snackbar timed out or was dismissed. */
    fun clearAwayUndo() {
        _pendingAwayUndo.value = emptyList()
    }

    private val _pendingUsualUndo = MutableStateFlow<List<DayMarkEntity>>(emptyList())

    /** The stored marks the last "Mark all as usual" cleared, so Undo can put each back exactly. */
    val pendingUsualUndo: StateFlow<List<DayMarkEntity>> = _pendingUsualUndo

    /** The "back to usual" snackbar timed out or was dismissed. */
    fun clearUsualUndo() {
        _pendingUsualUndo.value = emptyList()
    }

    /** Clears every stored mark on the selected day (no new rows) and offers one Undo for the batch. */
    fun markAllUsual() {
        val day = selected.value
        viewModelScope.launch {
            val previous = repository.observeMarksForDay(day).first()
            if (previous.isEmpty()) return@launch
            repository.clearMarks(previous.map { it.providerId to day })
            if (selected.value == day) {
                _pendingUndo.value = null
                _pendingAwayUndo.value = emptyList()
                _pendingUsualUndo.value = previous
            }
            analytics.logEvent(AnalyticsEvents.TODAY_MARKED_ALL_USUAL)
        }
    }

    /** Puts back every mark the last "Mark all as usual" cleared. */
    fun undoAllUsual() {
        val marks = _pendingUsualUndo.value
        if (marks.isEmpty()) return
        _pendingUsualUndo.value = emptyList()
        viewModelScope.launch {
            marks.forEach { repository.setMark(it) }
            analytics.logEvent(AnalyticsEvents.DAY_MARK_UNDONE, mapOf(AnalyticsParams.STATUS to UNDO_DEFAULT))
        }
    }

    /** What "I was away" would write for [providerIds] over [fromDay]..[toDay], without writing anything. */
    suspend fun previewAway(fromDay: Long, toDay: Long, providerIds: Set<Long>): AwayPreview {
        val ready = when (val plan = planAway(fromDay, toDay, providerIds)) {
            is AwayPlan.Invalid -> return AwayPreview.Invalid(plan.reason)
            is AwayPlan.Ready -> plan
        }
        val fresh = withoutExisting(ready.marks, fromDay, toDay)
        val months = fresh.map { it.providerId to yearMonthOf(it.epochDay) }.toSet()
        val settled = months.any { (id, ym) -> repository.getSettlement(id, ym) != null }
        return AwayPreview.Ready(days = fresh.size, settledAffected = settled)
    }

    /** Marks the planned days absent (keeping any existing mark) and offers Undo for exactly the inserted rows. */
    fun applyAway(fromDay: Long, toDay: Long, providerIds: Set<Long>) {
        viewModelScope.launch {
            val plan = planAway(fromDay, toDay, providerIds) as? AwayPlan.Ready ?: return@launch
            val inserted = repository.markAway(plan.marks)
            if (inserted.isEmpty()) return@launch
            _pendingUndo.value = null
            _pendingUsualUndo.value = emptyList()
            _pendingAwayUndo.value = inserted.map { it.providerId to it.epochDay }
            analytics.logEvent(
                AnalyticsEvents.AWAY_DAYS_MARKED,
                mapOf(AnalyticsParams.RANGE_BUCKET to AwayDays.bucket((toDay - fromDay + 1).toInt())),
            )
        }
    }

    /** Removes only the rows the last away action inserted. */
    fun undoAway() {
        val keys = _pendingAwayUndo.value
        if (keys.isEmpty()) return
        _pendingAwayUndo.value = emptyList()
        viewModelScope.launch {
            repository.clearMarks(keys)
            analytics.logEvent(AnalyticsEvents.AWAY_DAYS_UNDONE)
        }
    }

    private suspend fun planAway(fromDay: Long, toDay: Long, providerIds: Set<Long>): AwayPlan {
        val providers = repository.observeActive().first().filter { it.id in providerIds }
        return AwayDays.plan(providers, fromDay, toDay, todayEpochDay, clock())
    }

    private suspend fun withoutExisting(marks: List<DayMarkEntity>, fromDay: Long, toDay: Long): List<DayMarkEntity> {
        val existing = marks.map { it.providerId }.toSet().flatMap { id ->
            repository.observeMarks(id, fromDay, toDay).first().map { id to it.epochDay }
        }.toSet()
        return marks.filter { (it.providerId to it.epochDay) !in existing }
    }

    private fun yearMonthOf(epochDay: Long): Int = LocalDate.ofEpochDay(epochDay).let { it.year * 100 + it.monthValue }

    /** Chip tap: Present → Absent → Half → Present (no Half for per-unit). */
    fun cycleStatus(row: TodayRow) {
        val next = nextStatus(row.status, row.provider.billingMode)
        // An unscheduled day has no default to fall back on, so "present" there is an extra delivery.
        val stored = if (next == DayStatus.PRESENT && !row.scheduled) DayStatus.EXTRA else next
        write(row.provider, row.scheduled, stored, row.mark?.qty, row.mark?.note, row.mark)
    }

    /** Qty dialog save (per-unit). Delivered, so PRESENT on a scheduled day and EXTRA otherwise. */
    fun setQty(row: TodayRow, qty: Double, note: String?) {
        if (qty <= 0.0) return
        val status = if (row.scheduled) DayStatus.PRESENT else DayStatus.EXTRA
        write(row.provider, row.scheduled, status, qty, note?.trim()?.ifEmpty { null }, row.mark)
    }

    /** Reset: drops the mark so the day follows the schedule and default qty again. */
    fun reset(row: TodayRow) {
        val day = selected.value
        val previous = row.mark
        viewModelScope.launch {
            repository.clearMark(row.provider.id, day)
            publishUndo(UndoableMark(row.provider.id, row.provider.name, day, previous, newStatus = null))
        }
    }

    /** Adds an EXTRA delivery (default qty) for a provider that isn't scheduled on the selected day. */
    fun addExtra(provider: ProviderEntity) {
        write(provider, scheduled = false, DayStatus.EXTRA, Schedule.usualQty(provider, selected.value), null, previous = null)
    }

    private fun write(provider: ProviderEntity, scheduled: Boolean, status: DayStatus, qty: Double?, note: String?, previous: DayMarkEntity?) {
        val day = selected.value
        viewModelScope.launch {
            val isDefault = scheduled && status == DayStatus.PRESENT &&
                (qty == null || qty == Schedule.usualQty(provider, day)) && note.isNullOrBlank()
            if (isDefault) {
                repository.clearMark(provider.id, day)
            } else {
                repository.setMark(
                    DayMarkEntity(
                        providerId = provider.id,
                        epochDay = day,
                        status = status,
                        qty = qty,
                        note = note,
                        updatedAt = clock(),
                    ),
                )
            }
            publishUndo(UndoableMark(provider.id, provider.name, day, previous, status))
            analytics.logEvent(AnalyticsEvents.DAY_MARKED, mapOf(AnalyticsParams.STATUS to status.name))
        }
    }

    /** Replaces any pending undo, unless the user has already moved to another date. */
    private fun publishUndo(undo: UndoableMark) {
        if (selected.value == undo.epochDay) {
            _pendingAwayUndo.value = emptyList()
            _pendingUsualUndo.value = emptyList()
            _pendingUndo.value = undo
        }
    }

    companion object {
        private const val UNDO_DEFAULT = "default"

        /** Scheduled on [epochDay]: on or after the start, on a scheduled weekday and not in an archive gap. */
        fun isScheduledOn(
            p: ProviderEntity,
            epochDay: Long,
            periods: List<ProviderInactivePeriodEntity> = emptyList(),
        ): Boolean = epochDay >= p.startEpochDay && Schedule.isScheduled(p.scheduleMask, epochDay) &&
            !InactivePeriods.covers(epochDay, periods)

        /** Present → Absent → Half → Present; per-unit skips Half. EXTRA behaves like Present. */
        fun nextStatus(current: DayStatus, mode: BillingMode): DayStatus = when (current) {
            DayStatus.PRESENT, DayStatus.EXTRA -> DayStatus.ABSENT
            DayStatus.ABSENT -> if (mode == BillingMode.PER_UNIT) DayStatus.PRESENT else DayStatus.HALF
            DayStatus.HALF -> DayStatus.PRESENT
        }
    }
}
