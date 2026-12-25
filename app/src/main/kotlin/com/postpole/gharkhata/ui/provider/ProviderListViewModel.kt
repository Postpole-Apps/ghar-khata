package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.analytics.NoOpAnalytics
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.MonthAdjustmentEntity
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderInactivePeriodEntity
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.data.ProviderWithRates
import com.postpole.gharkhata.domain.BillCalculator
import com.postpole.gharkhata.domain.InactivePeriods
import com.postpole.gharkhata.domain.PreviousMonthBills
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.domain.BillPersonalization
import com.postpole.gharkhata.ui.month.HouseholdBillCardBuilder
import com.postpole.gharkhata.ui.month.HouseholdBillCardData
import com.postpole.gharkhata.ui.month.HouseholdBillItem
import com.postpole.gharkhata.ui.month.HouseholdBillTextFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.postpole.gharkhata.pro.NoProPrompts
import com.postpole.gharkhata.pro.ProDismissMethod
import com.postpole.gharkhata.pro.ProPromptScreen
import com.postpole.gharkhata.pro.ProPromptTrigger
import com.postpole.gharkhata.pro.ProPrompts
import com.postpole.gharkhata.review.NoReviewPrompter
import com.postpole.gharkhata.review.ReviewPrompter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** One cell of the per-provider 30-day delivery strip. */
enum class StripDay { DELIVERED, ABSENT, HALF, NONE }

data class ProviderRow(
    val provider: ProviderEntity,
    /** This month's running total through today, in paise (BillCalculator). */
    val monthTotalPaise: Long,
    /** Rate (or monthly amount) in force today, in paise; null if none. */
    val ratePaise: Long?,
    /** Last [STRIP_DAYS] days ending today, oldest first. */
    val strip: List<StripDay>,
    /** Carried balance from earlier months (positive = due, negative = credit), this provider only. */
    val previousBalancePaise: Long = 0L,
    /** monthTotalPaise + previousBalancePaise - paid in this month's settlement. */
    val netDuePaise: Long = monthTotalPaise,
    /** This month has a settlement and nothing is left due. */
    val isCurrentMonthSettled: Boolean = false,
)

/** One provider's unpaid bill for last month (due includes any carried balance). */
data class UnpaidBill(val providerId: Long, val duePaise: Long)

/** What "Mark last month paid" settled, so Undo can reverse exactly that. */
data class LastMonthSettled(val yearMonth: Int, val providerIds: List<Long>, val totalPaise: Long)

data class ProviderListState(
    val active: List<ProviderRow> = emptyList(),
    val archived: List<ProviderEntity> = emptyList(),
    val isPro: Boolean = false,
    /** The first emission with real data has arrived. */
    val loaded: Boolean = false,
    /** What the user typed in the search field; only applied while [showSearch]. */
    val query: String = "",
    /** Last month's unpaid, positive bills of active providers. */
    val lastMonthUnpaid: List<UnpaidBill> = emptyList(),
) {
    val lastMonthUnpaidTotalPaise: Long get() = lastMonthUnpaid.sumOf { it.duePaise }

    /** This month so far across active providers: the sum of each row's BillCalculator total. */
    val householdMonthTotalPaise: Long get() = active.sumOf { it.monthTotalPaise }

    /** The "This month so far" card shows only with active providers and a non-zero total. */
    val showHouseholdTotal: Boolean get() = active.isNotEmpty() && householdMonthTotalPaise != 0L

    val canAdd: Boolean get() = canAddActiveProvider(active.size, isPro)

    /** The search field is shown only with more than [SEARCH_THRESHOLD] active providers. */
    val showSearch: Boolean get() = active.size > SEARCH_THRESHOLD

    private val needle: String get() = query.trim()

    /** Active providers after the case-insensitive name filter; all of them when not searching. */
    val visibleActive: List<ProviderRow>
        get() = if (showSearch && needle.isNotEmpty()) {
            active.filter { it.provider.name.contains(needle, ignoreCase = true) }
        } else {
            active
        }

    /** A search is in effect and matched nothing. */
    val noMatch: Boolean get() = showSearch && needle.isNotEmpty() && visibleActive.isEmpty()
}

const val STRIP_DAYS = 30

/** The Providers list gets a search field above this many active providers. */
const val SEARCH_THRESHOLD = 5

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProviderListViewModel internal constructor(
    private val repository: ProviderRepository,
    private val proStatus: ProStatus,
    private val prompts: ProPrompts = NoProPrompts,
    private val analytics: Analytics = NoOpAnalytics,
    private val review: ReviewPrompter = NoReviewPrompter,
    private val today: () -> Long = { LocalDate.now().toEpochDay() },
) : ViewModel() {

    @Inject
    constructor(
        repository: ProviderRepository,
        proStatus: ProStatus,
        prompts: ProPrompts,
        analytics: Analytics,
        review: ReviewPrompter,
    ) : this(repository, proStatus, prompts, analytics, review, { LocalDate.now().toEpochDay() })

    /**
     * Persists [idsInOrder] (active providers, top to bottom) as sortOrder 0..n-1. Does nothing, and logs
     * nothing, when it matches the order currently shown.
     */
    fun saveOrder(idsInOrder: List<Long>) {
        val current = state.value.active.map { it.provider.id }
        if (idsInOrder == current) return
        viewModelScope.launch {
            repository.reorder(idsInOrder)
            analytics.logEvent(AnalyticsEvents.PROVIDERS_REORDERED)
        }
    }

    /** Restores an archived provider, last in the active order. Same free-limit gate as adding one. */
    suspend fun restore(id: Long): RestoreResult {
        val p = repository.getProvider(id)
        if (p == null || !p.archived) return RestoreResult.NOT_ARCHIVED
        if (!canAddActiveProvider(repository.countActive().first(), proStatus.isPro.value)) {
            analytics.logEvent(AnalyticsEvents.PROVIDER_LIMIT_REACHED)
            return RestoreResult.LIMIT_REACHED
        }
        repository.restoreProvider(id, today())
        analytics.logEvent(AnalyticsEvents.PROVIDER_RESTORED, mapOf(AnalyticsParams.PROVIDER_TYPE to p.type.name))
        return RestoreResult.RESTORED
    }

    private fun activeRows(today: Long): Flow<List<ProviderRow>> {
        val date = LocalDate.ofEpochDay(today)
        val yearMonth = date.year * 100 + date.monthValue
        val monthStart = date.withDayOfMonth(1).toEpochDay()
        val from = minOf(monthStart, today - (STRIP_DAYS - 1))
        return repository.observeActiveWithRates().flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    list.map { pr ->
                        combine(
                            repository.observeMarks(pr.provider.id, from, today),
                            repository.observeSettlements(pr.provider.id),
                            repository.observeAdjustments(pr.provider.id),
                            repository.observeInactivePeriods(pr.provider.id),
                        ) { marks, settlements, adjustments, periods ->
                            row(pr, marks, settlements, adjustments, periods, yearMonth, today)
                        }
                    },
                ) { it.toList() }
            }
        }
    }

    private fun row(
        pr: ProviderWithRates,
        marks: List<DayMarkEntity>,
        settlements: List<MonthSettlementEntity>,
        adjustments: List<MonthAdjustmentEntity>,
        periods: List<ProviderInactivePeriodEntity>,
        yearMonth: Int,
        today: Long,
    ): ProviderRow {
        val bill = BillCalculator.compute(pr.provider, pr.rates, marks, yearMonth, today, settlements, adjustments, periods)
        val rate = pr.rates.filter { it.effectiveFromEpochDay <= today }.maxByOrNull { it.effectiveFromEpochDay }?.amountPaise
        val current = settlements.firstOrNull { it.yearMonth == yearMonth }
        val netDue = bill.totalPaise + bill.previousBalancePaise - (current?.paidPaise ?: 0L)
        return ProviderRow(
            provider = pr.provider,
            monthTotalPaise = bill.totalPaise,
            ratePaise = rate,
            strip = strip(pr.provider, marks, today, periods),
            previousBalancePaise = bill.previousBalancePaise,
            netDuePaise = netDue,
            isCurrentMonthSettled = current != null && netDue == 0L,
        )
    }

    private val query = MutableStateFlow("")

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun clearQuery() {
        query.value = ""
    }

    /** Active providers whose last month is unpaid with a positive amount due (settled, zero and credit are left out). */
    private fun unpaidLastMonth(today: Long): Flow<List<UnpaidBill>> {
        val ym = previousYearMonth(LocalDate.ofEpochDay(today))
        return repository.observeActiveWithRates().flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    list.map { pr ->
                        combine(
                            repository.observeMarks(pr.provider.id, Long.MIN_VALUE, Long.MAX_VALUE),
                            repository.observeSettlements(pr.provider.id),
                            repository.observeAdjustments(pr.provider.id),
                            repository.observeInactivePeriods(pr.provider.id),
                        ) { marks, settlements, adjustments, periods ->
                            if (settlements.any { it.yearMonth == ym }) {
                                null
                            } else {
                                val bill = BillCalculator.compute(pr.provider, pr.rates, marks, ym, today, settlements, adjustments, periods)
                                if (bill.duePaise > 0L) UnpaidBill(pr.provider.id, bill.duePaise) else null
                            }
                        }
                    },
                ) { it.filterNotNull() }
            }
        }
    }

    val state: StateFlow<ProviderListState> = combine(
        activeRows(today()),
        repository.observeAll().map { all -> all.filter { it.archived } },
        proStatus.isPro,
        query,
        unpaidLastMonth(today()),
    ) { active, archived, isPro, q, unpaid ->
        ProviderListState(active, archived, isPro, loaded = true, query = q, lastMonthUnpaid = unpaid)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProviderListState())

    /**
     * Marks last month paid in full for every provider currently unpaid with a positive bill. Existing
     * settlements are never overwritten. Returns null when nothing was settled; the result feeds [undoMarkLastMonthPaid].
     */
    suspend fun markLastMonthPaid(): LastMonthSettled? {
        val today = today()
        val ym = previousYearMonth(LocalDate.ofEpochDay(today))
        val done = state.value.lastMonthUnpaid.filter { repository.settleInFull(it.providerId, ym, it.duePaise, today) }
        if (done.isEmpty()) return null
        // Same follow-ups as ProviderMonthViewModel.markPaid: one analytics event per settlement, then the
        // review and Pro-milestone hooks (once per action, so one tap counts as one milestone).
        repeat(done.size) {
            analytics.logEvent(AnalyticsEvents.SETTLEMENT_SAVED, mapOf(AnalyticsParams.STATUS to "full"))
        }
        analytics.logEvent(AnalyticsEvents.LAST_MONTH_MARKED_PAID, mapOf(AnalyticsParams.ITEM_COUNT to done.size))
        review.onSettlementSaved()
        prompts.recordBillMilestone()
        return LastMonthSettled(ym, done.map { it.providerId }, done.sumOf { it.duePaise })
    }

    /** Removes exactly the settlements [markLastMonthPaid] created. */
    suspend fun undoMarkLastMonthPaid(result: LastMonthSettled) {
        result.providerIds.forEach { repository.deleteSettlement(it, result.yearMonth) }
    }

    /**
     * The text of every active provider's bill for [yearMonth] (yyyymm), or null when there is nothing to
     * share (the screen then shows a Toast). Archived providers are not included.
     */
    suspend fun buildShareText(
        yearMonth: Int,
        formatter: HouseholdBillTextFormatter,
        personal: BillPersonalization = BillPersonalization.NONE,
    ): String? = formatter.format(yearMonth, householdItems(yearMonth), personal)

    /** Same data as [buildShareText], for the Pro image / PDF card; null when there is nothing to share. */
    suspend fun buildShareCard(
        yearMonth: Int,
        builder: HouseholdBillCardBuilder,
        personal: BillPersonalization = BillPersonalization.NONE,
    ): HouseholdBillCardData? = builder.build(yearMonth, householdItems(yearMonth), personal)

    private suspend fun householdItems(yearMonth: Int): List<HouseholdBillItem> {
        val today = today()
        return repository.observeActiveWithRates().first().map { pr ->
            val marks = repository.observeMarks(pr.provider.id, Long.MIN_VALUE, Long.MAX_VALUE).first()
            val settlements = repository.observeSettlements(pr.provider.id).first()
            val adjustments = repository.observeAdjustments(pr.provider.id).first()
            val periods = repository.getInactivePeriods(pr.provider.id)
            HouseholdBillItem(
                pr.provider,
                BillCalculator.compute(pr.provider, pr.rates, marks, yearMonth, today, settlements, adjustments, periods),
                settlements.firstOrNull { it.yearMonth == yearMonth },
                marks.filter { !it.note.isNullOrBlank() },
            )
        }
    }

    /** Image and PDF of the pack are Pro; the screen opens the existing hard gate when this is false. */
    suspend fun canShareFile(): Boolean = proStatus.isPro.first()

    /** The share sheet was launched: one `bill_shared` (format=text_all, no names or amounts) and one milestone. */
    fun onBillsShared() {
        analytics.logEvent(AnalyticsEvents.BILL_SHARED, mapOf(AnalyticsParams.FORMAT to "text_all"))
        viewModelScope.launch { prompts.recordBillMilestone() }
    }

    /**
     * A Pro image or PDF of the pack was handed to the chooser: one `bill_shared` (format=image_all or
     * pdf_all, no names or amounts) and one milestone. [format] is `image_all` or `pdf_all`.
     */
    fun onBillsFileShared(format: String) {
        analytics.logEvent(AnalyticsEvents.BILL_SHARED, mapOf(AnalyticsParams.FORMAT to format))
        viewModelScope.launch { prompts.recordBillMilestone() }
    }

    /** Image/PDF build or write failed: one non-fatal (throwable only, no bill data). */
    fun onShareRenderFailed(e: Throwable) = com.postpole.gharkhata.analytics.reportNonFatal("BillShare", analytics, e)

    /** Play Billing price for the card; null until loaded. */
    val price: StateFlow<String?> = prompts.price

    private val cardGranted = MutableStateFlow(false)
    private val cardClosed = MutableStateFlow(false)
    private var cardShownLogged = false

    init {
        // Once per visit to the screen's view model: ask the policy with the real provider count.
        viewModelScope.launch {
            val s = state.first { it.loaded }
            val atFreeLimit = s.active.size >= FREE_ACTIVE_PROVIDER_LIMIT
            cardGranted.value = !s.isPro && prompts.reserve(
                ProPromptTrigger.MARKED_DAYS_MILESTONE, ProPromptScreen.PROVIDER_LIST, freeLimitCardShowing = atFreeLimit,
            )
        }
    }

    /** The marked-days card shows: granted by the policy, not closed, and never next to the 3/3 FreeLimitCard. */
    val showCard: StateFlow<Boolean> = combine(cardGranted, cardClosed, state) { granted, closed, s ->
        granted && !closed && !s.isPro && s.active.size < FREE_ACTIVE_PROVIDER_LIMIT
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** The card was drawn: starts its cooldown. Logged once per view model. */
    fun onCardShown() {
        if (cardShownLogged) return
        cardShownLogged = true
        viewModelScope.launch { prompts.onShown(ProPromptTrigger.MARKED_DAYS_MILESTONE) }
    }

    /** "See Pro": opens the sheet; the card goes away for this visit without counting as a dismissal. */
    fun onCardCta() {
        prompts.onCtaTap(ProPromptTrigger.MARKED_DAYS_MILESTONE)
        cardClosed.value = true
    }

    fun onCardDismissed(method: ProDismissMethod) {
        cardClosed.value = true
        viewModelScope.launch { prompts.onDismissed(ProPromptTrigger.MARKED_DAYS_MILESTONE, method) }
    }

    companion object {
        /** yyyymm of the month the share sheet starts on: last month on days 1–5, else this month. */
        fun defaultShareYearMonth(today: LocalDate): Int {
            val ym = if (today.dayOfMonth in PreviousMonthBills.WINDOW_DAYS) YearMonth.from(today).minusMonths(1) else YearMonth.from(today)
            return ym.year * 100 + ym.monthValue
        }

        /** yyyymm of the calendar month before [yearMonth]'s today. */
        fun previousYearMonth(today: LocalDate): Int =
            YearMonth.from(today).minusMonths(1).let { it.year * 100 + it.monthValue }

        internal fun strip(
            provider: ProviderEntity,
            marks: List<DayMarkEntity>,
            today: Long,
            periods: List<ProviderInactivePeriodEntity> = emptyList(),
        ): List<StripDay> {
            val byDay = marks.associateBy { it.epochDay }
            return (today - (STRIP_DAYS - 1)..today).map { d ->
                if (d < provider.startEpochDay || InactivePeriods.covers(d, periods)) {
                    StripDay.NONE
                } else {
                    when (byDay[d]?.status) {
                        DayStatus.ABSENT -> StripDay.ABSENT
                        DayStatus.HALF -> StripDay.HALF
                        DayStatus.PRESENT, DayStatus.EXTRA -> StripDay.DELIVERED
                        null -> if (Schedule.isScheduled(provider.scheduleMask, d)) StripDay.DELIVERED else StripDay.NONE
                    }
                }
            }
        }
    }
}
