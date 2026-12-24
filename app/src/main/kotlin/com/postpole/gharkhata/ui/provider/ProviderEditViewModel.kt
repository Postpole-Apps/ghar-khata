package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.AnalyticsEvents
import com.postpole.gharkhata.analytics.AnalyticsParams
import com.postpole.gharkhata.data.BackupRepository
import com.postpole.gharkhata.data.AdjustmentKind
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.MonthAdjustmentEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.data.RateChangeEntity
import com.postpole.gharkhata.domain.Money
import com.postpole.gharkhata.domain.NumberInput
import com.postpole.gharkhata.domain.RateHistory
import com.postpole.gharkhata.domain.RateHistoryRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

const val NEW_PROVIDER_ID = 0L

/** Text-field backed form state; numbers stay strings until [ProviderEditViewModel.save] validates them. */
data class ProviderForm(
    val type: ProviderType = ProviderType.MILK,
    val name: String = "",
    val billingMode: BillingMode = BillingMode.PER_UNIT,
    val unitLabel: String = "L",
    val defaultQty: String = "1",
    /** Blank = no special Saturday/Sunday amount. PER_UNIT only. */
    val weekendQty: String = "",
    /** Rupees: rate per unit/visit, or the monthly amount for MONTHLY_FIXED. */
    val rate: String = "",
    val scheduleMask: Int = 0,
    val paidLeaves: String = "0",
    val startEpochDay: Long = 0,
    val phone: String = "",
    val note: String = "",
    /** Rupees already due when the khata started; blank = none. Stored as an OPENING_DUE adjustment. */
    val openingDue: String = "",
)

enum class FormError { NAME_REQUIRED, RATE_INVALID, QTY_INVALID, WEEKEND_QTY_INVALID, LEAVES_INVALID, OPENING_DUE_INVALID }

sealed interface SaveResult {
    data object Saved : SaveResult
    data class Invalid(val errors: Set<FormError>) : SaveResult

    /** Free user already has [FREE_ACTIVE_PROVIDER_LIMIT] active providers; show the Pro sheet. */
    data object LimitReached : SaveResult

    /** Rate on an existing provider changed; ask for an "Effective from" date and call save again. */
    data object NeedsEffectiveFrom : SaveResult
}

@HiltViewModel
class ProviderEditViewModel internal constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ProviderRepository,
    private val proStatus: ProStatus,
    private val analytics: Analytics,
    private val today: () -> Long,
) : ViewModel() {

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        repository: ProviderRepository,
        proStatus: ProStatus,
        analytics: Analytics,
    ) : this(savedStateHandle, repository, proStatus, analytics, { LocalDate.now().toEpochDay() })

    val providerId: Long = savedStateHandle.get<Long>("id") ?: NEW_PROVIDER_ID
    val isNew: Boolean get() = providerId == NEW_PROVIDER_ID

    private val presetForm = ProviderForm(startEpochDay = today()).applyPreset(
        savedStateHandle.get<String>("type")?.let { t -> ProviderType.entries.firstOrNull { it.name == t } }
            ?: ProviderType.MILK,
    )

    /** Unsaved form restored after process death (same provider id only); null when there is none. */
    private val restoredDraft: ProviderForm? = readDraft(presetForm)

    private val _form = MutableStateFlow(restoredDraft ?: presetForm)
    val form: StateFlow<ProviderForm> = _form.asStateFlow()

    /** Snapshot of the form as last loaded; null until an existing provider's load has arrived. */
    private val original = MutableStateFlow<ProviderForm?>(if (isNew) presetForm else null)

    /** True when the form differs from what was loaded (or the opening preset); false before the first load. */
    val isDirty: StateFlow<Boolean> = combine(_form, original) { f, o -> o != null && f != o }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _errors = MutableStateFlow<Set<FormError>>(emptySet())
    val errors: StateFlow<Set<FormError>> = _errors.asStateFlow()

    private val _archived = MutableStateFlow(false)
    val archived: StateFlow<Boolean> = _archived.asStateFlow()

    private val _loaded = MutableStateFlow(isNew)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _openingDueLocked = MutableStateFlow(false)

    /** True when the month holding the opening due is already marked paid; the field is then read-only. */
    val openingDueLocked: StateFlow<Boolean> = _openingDueLocked.asStateFlow()

    /** Save is enabled only while every field is valid (a blank new form is invalid). */
    val saveEnabled: StateFlow<Boolean> = combine(_form, _openingDueLocked) { f, _ -> validate(f).isEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Errors for the current text, shown live as the user types (blank untouched fields stay quiet). */
    val liveErrors: StateFlow<Set<FormError>> = combine(_form, _errors, _openingDueLocked) { f, shown, _ ->
        val blanks = buildSet {
            if (f.name.isBlank()) add(FormError.NAME_REQUIRED)
            if (f.rate.isBlank()) add(FormError.RATE_INVALID)
            if (f.defaultQty.isBlank()) add(FormError.QTY_INVALID)
        }
        // Blank required fields only complain after a save attempt; anything else invalid shows at once.
        validate(f) - (blanks - shown)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private var existing: ProviderEntity? = null
    private var originalRatePaise: Long? = null

    /** The rate (or monthly amount) stored for this provider before any unsaved edit; null for a new provider. */
    val currentRatePaise: Long? get() = originalRatePaise

    /** 1st of the current month: the default for "Effective from". */
    val defaultEffectiveFrom: Long get() = LocalDate.ofEpochDay(today()).withDayOfMonth(1).toEpochDay()

    private val _rateHistory = MutableStateFlow<List<RateHistoryRow>>(emptyList())

    /** Rates of this provider, newest first (empty for a new provider). */
    val rateHistory: StateFlow<List<RateHistoryRow>> = _rateHistory.asStateFlow()

    /** Id of the provider this Add form is pre-filled from ("Duplicate"); null for a plain Add or an Edit. */
    private val duplicateFromId: Long? =
        if (isNew) savedStateHandle.get<Long>("from")?.takeIf { it != NEW_PROVIDER_ID } else null
    private var duplicatePrefilled = false

    /** True when this Add form was opened via "Duplicate"; the screen then calls [prefillFromSource] once. */
    val isDuplicate: Boolean get() = duplicateFromId != null

    /**
     * Pre-fills the form from the duplicate source: everything except phone, notes and opening balance, with the
     * name from [nameFormat] (e.g. "%1$s 2") and only the source's current rate. Nothing is stored; the form stays
     * dirty against its blank preset so Back asks to discard. No-op unless opened via Duplicate, and only once.
     */
    suspend fun prefillFromSource(nameFormat: String) {
        val source = duplicateFromId ?: return
        if (duplicatePrefilled) return
        duplicatePrefilled = true
        // A restored draft already holds the user's (prefilled and edited) values; don't overwrite them.
        if (restoredDraft != null) return
        val p = repository.getProvider(source) ?: return
        val rate = RateHistory.currentRatePaise(repository.observeRates(source).first(), today())
        updateForm {
            it.copy(
                type = p.type,
                name = String.format(nameFormat, p.name),
                billingMode = p.billingMode,
                unitLabel = p.unitLabel,
                defaultQty = formatQty(p.defaultQty),
                weekendQty = p.weekendQty?.let(::formatQty).orEmpty(),
                rate = rate?.let(::paiseToInput).orEmpty(),
                scheduleMask = p.scheduleMask,
                paidLeaves = p.paidLeavesPerMonth.toString(),
                phone = "",
                note = "",
                openingDue = "",
            )
        }
    }

    init {
        if (!isNew) {
            viewModelScope.launch {
                val p = repository.getProvider(providerId)
                if (p != null) {
                    existing = p
                    originalRatePaise = RateHistory.currentRatePaise(repository.observeRates(providerId).first(), today())
                    _archived.value = p.archived
                    val openingRow = repository.getOpeningDue(providerId)
                    _openingDueLocked.value =
                        openingRow != null && repository.getSettlement(providerId, openingRow.yearMonth) != null
                    val loadedForm = ProviderForm(
                        type = p.type,
                        name = p.name,
                        billingMode = p.billingMode,
                        unitLabel = p.unitLabel,
                        defaultQty = formatQty(p.defaultQty),
                        weekendQty = p.weekendQty?.let(::formatQty).orEmpty(),
                        rate = originalRatePaise?.let(::paiseToInput).orEmpty(),
                        scheduleMask = p.scheduleMask,
                        paidLeaves = p.paidLeavesPerMonth.toString(),
                        startEpochDay = p.startEpochDay,
                        phone = p.phone.orEmpty(),
                        note = p.note.orEmpty(),
                        openingDue = openingRow?.amountPaise?.let(::paiseToInput).orEmpty(),
                    )
                    original.value = loadedForm
                    // A restored draft wins over the stored provider so unsaved edits survive process death.
                    _form.value = readDraft(loadedForm) ?: loadedForm
                }
                _loaded.value = true
            }
            viewModelScope.launch {
                combine(repository.observeRates(providerId), repository.observeSettlements(providerId)) { r, st ->
                    RateHistory.rows(r, st, today())
                }.collect { _rateHistory.value = it }
            }
        }
    }

    /** Selecting a type fills that type's defaults; the user can still edit every field. */
    fun selectType(type: ProviderType) = updateForm { it.applyPreset(type) }

    /** Updates the form and mirrors it into [SavedStateHandle] so it survives process death. */
    private fun updateForm(transform: (ProviderForm) -> ProviderForm) {
        _form.update(transform)
        writeDraft(_form.value)
    }

    /** Drops the saved unsaved-form state; call when the user discards their edits. */
    fun discardDraft() {
        DRAFT_KEYS.forEach { savedStateHandle.remove<Any>(it) }
    }

    private fun writeDraft(f: ProviderForm) {
        savedStateHandle[DRAFT_ID] = providerId
        savedStateHandle[DRAFT_TYPE] = f.type.name
        savedStateHandle[DRAFT_NAME] = f.name
        savedStateHandle[DRAFT_MODE] = f.billingMode.name
        savedStateHandle[DRAFT_UNIT] = f.unitLabel
        savedStateHandle[DRAFT_QTY] = f.defaultQty
        savedStateHandle[DRAFT_WEEKEND_QTY] = f.weekendQty
        savedStateHandle[DRAFT_RATE] = f.rate
        savedStateHandle[DRAFT_MASK] = f.scheduleMask
        savedStateHandle[DRAFT_LEAVES] = f.paidLeaves
        savedStateHandle[DRAFT_START] = f.startEpochDay
        savedStateHandle[DRAFT_PHONE] = f.phone
        savedStateHandle[DRAFT_NOTE] = f.note
        savedStateHandle[DRAFT_OPENING_DUE] = f.openingDue
    }

    /** Raw read that treats a failure as absent; callers type-check with `as?`. */
    private fun draftValue(key: String): Any? = try {
        savedStateHandle.get<Any>(key)
    } catch (_: Exception) {
        null
    }

    /** The saved draft laid over [base], or null if none was saved for this provider id. */
    private fun readDraft(base: ProviderForm): ProviderForm? {
        if (draftValue(DRAFT_ID) != providerId) return null
        fun str(key: String, default: String): String = draftValue(key) as? String ?: default
        return ProviderForm(
            type = ProviderType.entries.firstOrNull { it.name == draftValue(DRAFT_TYPE) } ?: base.type,
            name = str(DRAFT_NAME, base.name),
            billingMode = BillingMode.entries.firstOrNull { it.name == draftValue(DRAFT_MODE) } ?: base.billingMode,
            unitLabel = str(DRAFT_UNIT, base.unitLabel),
            defaultQty = str(DRAFT_QTY, base.defaultQty),
            weekendQty = str(DRAFT_WEEKEND_QTY, base.weekendQty),
            rate = str(DRAFT_RATE, base.rate),
            scheduleMask = draftValue(DRAFT_MASK) as? Int ?: base.scheduleMask,
            paidLeaves = str(DRAFT_LEAVES, base.paidLeaves),
            startEpochDay = draftValue(DRAFT_START) as? Long ?: base.startEpochDay,
            phone = str(DRAFT_PHONE, base.phone),
            note = str(DRAFT_NOTE, base.note),
            openingDue = str(DRAFT_OPENING_DUE, base.openingDue),
        )
    }

    fun update(transform: (ProviderForm) -> ProviderForm) {
        updateForm(transform)
        if (_errors.value.isNotEmpty()) _errors.value = validate(_form.value)
    }

    fun toggleDay(bit: Int) = update { it.copy(scheduleMask = it.scheduleMask xor bit) }

    private fun validate(f: ProviderForm): Set<FormError> = buildSet {
        if (f.name.isBlank()) add(FormError.NAME_REQUIRED)
        if (NumberInput.parseAmountPaise(f.rate) == null) add(FormError.RATE_INVALID)
        if (f.billingMode != BillingMode.MONTHLY_FIXED && NumberInput.parseQty(f.defaultQty) == null) {
            add(FormError.QTY_INVALID)
        }
        if (f.billingMode == BillingMode.PER_UNIT && f.weekendQty.isNotBlank() &&
            NumberInput.parseQty(f.weekendQty) == null
        ) {
            add(FormError.WEEKEND_QTY_INVALID)
        }
        val leaves = f.paidLeaves.trim().ifEmpty { "0" }.toIntOrNull()
        if (leaves == null || leaves < 0) add(FormError.LEAVES_INVALID)
        // Skipped when locked: the stored amount is shown read-only and never rewritten.
        if (!_openingDueLocked.value && f.openingDue.isNotBlank() &&
            NumberInput.parseAmountPaiseOrZero(f.openingDue) == null
        ) {
            add(FormError.OPENING_DUE_INVALID)
        }
    }

    private fun yearMonthOf(epochDay: Long): Int =
        YearMonth.from(LocalDate.ofEpochDay(epochDay)).let { it.year * 100 + it.monthValue }

    /**
     * Writes, moves or clears the OPENING_DUE row after the provider row is stored. A row whose month is already
     * settled is left alone (the settlement snapshot already includes it).
     */
    private suspend fun saveOpeningDue(providerId: Long, f: ProviderForm) {
        val row = repository.getOpeningDue(providerId)
        if (row != null && repository.getSettlement(providerId, row.yearMonth) != null) return
        val paise = Money.parse(f.openingDue)?.takeIf { it > 0 }
        if (paise == null) {
            if (row != null) repository.deleteOpeningDue(providerId, row.yearMonth)
            return
        }
        val ym = yearMonthOf(f.startEpochDay)
        if (row != null && row.yearMonth != ym) repository.deleteOpeningDue(providerId, row.yearMonth)
        repository.saveAdjustment(
            MonthAdjustmentEntity(
                id = if (row != null && row.yearMonth == ym) row.id else 0,
                providerId = providerId,
                yearMonth = ym,
                kind = AdjustmentKind.OPENING_DUE,
                amountPaise = paise,
                note = null,
                recordedOnEpochDay = today(),
            ),
        )
    }

    /**
     * Validates and stores the provider. For an existing provider whose rate changed, [effectiveFrom]
     * (epoch day) is required; without it [SaveResult.NeedsEffectiveFrom] is returned and nothing is written.
     */
    suspend fun save(effectiveFrom: Long? = null): SaveResult {
        val f = _form.value
        val errors = validate(f)
        _errors.value = errors
        if (errors.isNotEmpty()) return SaveResult.Invalid(errors)
        val paise = Money.parse(f.rate)!!
        val qty = NumberInput.parseQty(f.defaultQty) ?: 1.0
        val leaves = f.paidLeaves.trim().ifEmpty { "0" }.toInt()
        // Only PER_UNIT has a weekend amount; blank or equal to the weekday usual means "no special amount".
        val weekendQty = if (f.billingMode == BillingMode.PER_UNIT) {
            NumberInput.parseQty(f.weekendQty)?.takeIf { it != qty }
        } else {
            null
        }
        val prev = existing

        if (prev == null) {
            if (!canAddActiveProvider(repository.countActive().first(), proStatus.isPro.value)) {
                analytics.logEvent(AnalyticsEvents.PROVIDER_LIMIT_REACHED)
                return SaveResult.LimitReached
            }
            val id = repository.saveProvider(
                ProviderEntity(
                    name = f.name.trim(),
                    type = f.type,
                    billingMode = f.billingMode,
                    unitLabel = f.unitLabel.trim(),
                    defaultQty = qty,
                    weekendQty = weekendQty,
                    scheduleMask = f.scheduleMask,
                    paidLeavesPerMonth = leaves,
                    startEpochDay = f.startEpochDay,
                    phone = f.phone.trim().ifEmpty { null },
                    note = f.note.trim().ifEmpty { null },
                    createdAt = System.currentTimeMillis(),
                    sortOrder = repository.nextSortOrder(),
                ),
            )
            repository.addRate(RateChangeEntity(providerId = id, effectiveFromEpochDay = f.startEpochDay, amountPaise = paise))
            saveOpeningDue(id, f)
            analytics.logEvent(AnalyticsEvents.PROVIDER_ADDED, mapOf(AnalyticsParams.PROVIDER_TYPE to f.type.name))
            discardDraft()
            return SaveResult.Saved
        }

        val rateChanged = paise != originalRatePaise
        if (rateChanged && effectiveFrom == null) return SaveResult.NeedsEffectiveFrom
        repository.saveProvider(
            prev.copy(
                name = f.name.trim(),
                type = f.type,
                billingMode = f.billingMode,
                unitLabel = f.unitLabel.trim(),
                defaultQty = qty,
                weekendQty = weekendQty,
                scheduleMask = f.scheduleMask,
                paidLeavesPerMonth = leaves,
                startEpochDay = f.startEpochDay,
                phone = f.phone.trim().ifEmpty { null },
                note = f.note.trim().ifEmpty { null },
            ),
        )
        if (rateChanged && effectiveFrom != null) {
            repository.addRate(RateChangeEntity(providerId = prev.id, effectiveFromEpochDay = effectiveFrom, amountPaise = paise))
            originalRatePaise = RateHistory.currentRatePaise(repository.observeRates(prev.id).first(), today())
        }
        saveOpeningDue(prev.id, f)
        discardDraft()
        return SaveResult.Saved
    }

    /**
     * Removes a rate change (never the earliest). Returns false, logging nothing, when it was refused.
     * An unedited rate field follows the rate now in force.
     */
    suspend fun removeRate(rateId: Long): Boolean {
        if (!repository.removeRate(providerId, rateId)) return false
        analytics.logEvent(AnalyticsEvents.RATE_CHANGE_REMOVED)
        val before = originalRatePaise
        val now = RateHistory.currentRatePaise(repository.observeRates(providerId).first(), today())
        if (now != null && Money.parse(_form.value.rate) == before) {
            updateForm { it.copy(rate = paiseToInput(now)) }
            // The rate followed the stored one, so it is not an unsaved edit; other edits stay dirty.
            original.update { o -> o?.copy(rate = paiseToInput(now)) }
        }
        originalRatePaise = now
        return true
    }

    /** Hides the provider from the active list; all its data stays for old months. Frees a free-tier slot. */
    suspend fun archive() {
        val p = existing ?: return
        repository.archiveProvider(p.id, today())
        _archived.value = true
    }

    /** Makes an archived provider active again (last in order). Same free-limit gate as adding one. */
    suspend fun unarchive(): RestoreResult {
        val id = existing?.id ?: return RestoreResult.NOT_ARCHIVED
        val current = repository.getProvider(id)
        if (current == null || !current.archived) return RestoreResult.NOT_ARCHIVED
        if (!canAddActiveProvider(repository.countActive().first(), proStatus.isPro.value)) {
            analytics.logEvent(AnalyticsEvents.PROVIDER_LIMIT_REACHED)
            return RestoreResult.LIMIT_REACHED
        }
        repository.restoreProvider(id, today())
        existing = current.copy(archived = false)
        _archived.value = false
        analytics.logEvent(AnalyticsEvents.PROVIDER_RESTORED, mapOf(AnalyticsParams.PROVIDER_TYPE to current.type.name))
        return RestoreResult.RESTORED
    }

    /** Permanently deletes the provider and (by cascade) its rates, marks and settlements. */
    suspend fun delete() {
        val p = existing ?: return
        repository.deleteProvider(p)
    }

    private fun ProviderForm.applyPreset(type: ProviderType): ProviderForm {
        val p = ProviderPresets.forType(type)
        return copy(
            type = type,
            billingMode = p.billingMode,
            unitLabel = p.unitLabel,
            defaultQty = formatQty(p.defaultQty),
            weekendQty = "",
            scheduleMask = p.scheduleMask,
            paidLeaves = p.paidLeavesPerMonth.toString(),
        )
    }

    private fun formatQty(q: Double): String = if (q % 1.0 == 0.0) q.toLong().toString() else q.toString()

    private fun paiseToInput(p: Long): String =
        if (p % 100 == 0L) (p / 100).toString() else "${p / 100}.${(p % 100).toString().padStart(2, '0')}"

    private companion object {
        const val DRAFT_ID = "draft_id"
        const val DRAFT_TYPE = "draft_type"
        const val DRAFT_NAME = "draft_name"
        const val DRAFT_MODE = "draft_mode"
        const val DRAFT_UNIT = "draft_unit"
        const val DRAFT_QTY = "draft_qty"
        const val DRAFT_WEEKEND_QTY = "draft_weekend_qty"
        const val DRAFT_RATE = "draft_rate"
        const val DRAFT_MASK = "draft_mask"
        const val DRAFT_LEAVES = "draft_leaves"
        const val DRAFT_START = "draft_start"
        const val DRAFT_PHONE = "draft_phone"
        const val DRAFT_NOTE = "draft_note"
        const val DRAFT_OPENING_DUE = "draft_opening_due"
        val DRAFT_KEYS = listOf(
            DRAFT_ID, DRAFT_TYPE, DRAFT_NAME, DRAFT_MODE, DRAFT_UNIT, DRAFT_QTY, DRAFT_WEEKEND_QTY, DRAFT_RATE,
            DRAFT_MASK, DRAFT_LEAVES, DRAFT_START, DRAFT_PHONE, DRAFT_NOTE, DRAFT_OPENING_DUE,
        )
    }
}
