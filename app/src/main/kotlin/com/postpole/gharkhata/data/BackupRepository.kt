package com.postpole.gharkhata.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Why a backup file was rejected; [analytics] is the enum-only value logged with `backup_import_rejected`. */
enum class BackupRejectReason(val analytics: String) {
    NOT_BACKUP("not_backup"),
    NEWER_VERSION("newer_version"),
    INVALID_DATA("invalid_data"),
    TOO_LARGE("too_large"),
}

/** The backup file is not valid, is too large, or was written by a newer app version. */
class InvalidBackupException(
    message: String,
    cause: Throwable? = null,
    val reason: BackupRejectReason = BackupRejectReason.INVALID_DATA,
) : Exception(message, cause)

/** Everything a backup file contains. */
internal data class BackupData(
    val providers: List<ProviderEntity>,
    val rateChanges: List<RateChangeEntity>,
    val dayMarks: List<DayMarkEntity>,
    val settlements: List<MonthSettlementEntity>,
    val adjustments: List<MonthAdjustmentEntity> = emptyList(),
    val inactivePeriods: List<ProviderInactivePeriodEntity> = emptyList(),
    /** The file's `exportedAt` (epoch ms) when it carries a usable one; never part of the format. */
    val exportedAt: Long? = null,
) {
    val rowCount: Int
        get() = providers.size + rateChanges.size + dayMarks.size + settlements.size + adjustments.size + inactivePeriods.size
}

/** What a backup file contains, shown before it replaces the current data. */
data class BackupSummary(val providers: Int, val markedDays: Int, val exportedAt: Long?)

/**
 * Versioned JSON backup of all Room data. Works on plain streams; the UI supplies them from the
 * Storage Access Framework, so no storage permission is needed.
 *
 * Format v6 (v2 to v5 are still read; `month_adjustments` is absent before v4 and `inactive_periods` before v5; v6 adds the
 * adjustment kind `OPENING_DUE`, so an older app rejects a v6 file as newer; an
 * older file gets one open period per archived provider that has a date):
 * `{"format":"postpole-backup","version":2,"exportedAt":<ms>,"providers":[…],
 * "rate_changes":[…],"day_marks":[…],"month_settlements":[…],"month_adjustments":[…],"inactive_periods":[…]}`; each row object uses the entity's
 * field names, enums as their names. Add new tables as new top-level arrays and bump
 * [FORMAT_VERSION]; keep reading older versions once the app is released.
 */
@Singleton
class BackupRepository @Inject constructor(
    private val db: AppDatabase,
) {
    /** Writes the backup and returns the number of providers exported. */
    suspend fun exportJson(out: OutputStream, now: Long = System.currentTimeMillis()): Int {
        val data = db.withTransaction {
            BackupData(
                providers = db.providerDao().getAll(),
                rateChanges = db.rateChangeDao().getAll(),
                dayMarks = db.dayMarkDao().getAll(),
                settlements = db.monthSettlementDao().getAll(),
                adjustments = db.monthAdjustmentDao().getAll(),
                inactivePeriods = db.providerInactivePeriodDao().getAll(),
            )
        }
        out.write(encode(data, now))
        out.flush()
        return data.providers.size
    }

    private fun encode(data: BackupData, now: Long): ByteArray = JSONObject()
        .put("format", FORMAT_NAME)
        .put("version", FORMAT_VERSION)
        .put("exportedAt", now)
        .put("providers", JSONArray().apply { data.providers.forEach { put(it.toJson()) } })
        .put("rate_changes", JSONArray().apply { data.rateChanges.forEach { put(it.toJson()) } })
        .put("day_marks", JSONArray().apply { data.dayMarks.forEach { put(it.toJson()) } })
        .put("month_settlements", JSONArray().apply { data.settlements.forEach { put(it.toJson()) } })
        .put("month_adjustments", JSONArray().apply { data.adjustments.forEach { put(it.toJson()) } })
        .put("inactive_periods", JSONArray().apply { data.inactivePeriods.forEach { put(it.toJson()) } })
        .toString(2).toByteArray(Charsets.UTF_8)

    /**
     * Replaces all data with the backup's contents, atomically. The file is fully parsed and
     * validated first, so an invalid file leaves existing data untouched. Returns the provider count.
     */
    suspend fun importJson(input: InputStream): Int = importJsonKeepingPrevious(input).count

    /**
     * Read-only: parses and validates [input] exactly as [importJson] does, writes nothing, and returns
     * what the file holds. Throws [InvalidBackupException] for any file import would reject.
     */
    fun preview(input: InputStream): BackupSummary {
        val data = parse(readBounded(input).toString(Charsets.UTF_8))
        return BackupSummary(data.providers.size, data.dayMarks.size, data.exportedAt)
    }

    /** Result of a restore: the provider [count] and, when there was data, an export of it from just before the replace. */
    class ImportOutcome(val count: Int, val previous: ByteArray?)

    /**
     * Like [importJson], and also returns an export of the data that was replaced (null when the
     * database had no providers). The bytes are only returned after the transaction has committed.
     */
    suspend fun importJsonKeepingPrevious(
        input: InputStream,
        now: Long = System.currentTimeMillis(),
    ): ImportOutcome {
        val data = parse(readBounded(input).toString(Charsets.UTF_8))
        val previous = db.withTransaction {
            val current = BackupData(
                providers = db.providerDao().getAll(),
                rateChanges = db.rateChangeDao().getAll(),
                dayMarks = db.dayMarkDao().getAll(),
                settlements = db.monthSettlementDao().getAll(),
                adjustments = db.monthAdjustmentDao().getAll(),
                inactivePeriods = db.providerInactivePeriodDao().getAll(),
            )
            // Deleting providers cascades to rates, marks and settlements.
            db.providerDao().deleteAll()
            db.providerDao().insertAll(data.providers)
            db.rateChangeDao().insertAll(data.rateChanges)
            db.dayMarkDao().insertAll(data.dayMarks)
            db.monthSettlementDao().insertAll(data.settlements)
            db.monthAdjustmentDao().insertAll(data.adjustments)
            db.providerInactivePeriodDao().insertAll(data.inactivePeriods)
            current.takeIf { it.providers.isNotEmpty() }
        }
        return ImportOutcome(data.providers.size, previous?.let { encode(it, now) })
    }

    /**
     * Pro: attendance (one row per day) and bills (one row per month) for every provider, see
     * [com.postpole.gharkhata.domain.AttendanceCsv]. Returns the number of providers exported.
     */
    suspend fun exportItemsCsv(out: OutputStream, today: Long = java.time.LocalDate.now().toEpochDay()): Int {
        val data = db.withTransaction {
            BackupData(
                providers = db.providerDao().getAll(),
                rateChanges = db.rateChangeDao().getAll(),
                dayMarks = db.dayMarkDao().getAll(),
                settlements = db.monthSettlementDao().getAll(),
                adjustments = db.monthAdjustmentDao().getAll(),
                inactivePeriods = db.providerInactivePeriodDao().getAll(),
            )
        }
        val csv = com.postpole.gharkhata.domain.AttendanceCsv.build(
            data.providers, data.rateChanges, data.dayMarks, data.settlements, today, data.adjustments,
            data.inactivePeriods,
        )
        out.write(csv.toByteArray(Charsets.UTF_8))
        out.flush()
        return data.providers.size
    }

    /** Reads at most [MAX_BYTES]; a longer stream is rejected before any parsing. */
    private fun readBounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_BYTES) {
                throw InvalidBackupException("Backup file is too large", reason = BackupRejectReason.TOO_LARGE)
            }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun invalid(message: String): Nothing = throw InvalidBackupException(message)

    private fun checkDay(day: Long, what: String) {
        if (day !in MIN_EPOCH_DAY..MAX_EPOCH_DAY) invalid("$what out of range")
    }

    private fun checkYearMonth(yearMonth: Int, what: String) {
        if (yearMonth / 100 !in MIN_YEAR..MAX_YEAR || yearMonth % 100 !in 1..12) invalid("$what has an invalid month")
    }

    private fun checkQty(qty: Double, what: String, min: Double) {
        if (!qty.isFinite() || qty < min || qty > MAX_QTY) invalid("$what out of range")
    }

    private fun ProviderEntity.validated(): ProviderEntity {
        if (id < 1) invalid("Provider id must be positive")
        checkQty(defaultQty, "Default quantity", Double.MIN_VALUE)
        weekendQty?.let { checkQty(it, "Weekend quantity", Double.MIN_VALUE) }
        if (scheduleMask !in 0..127) invalid("Invalid schedule")
        if (paidLeavesPerMonth !in 0..MAX_PAID_LEAVES) invalid("Invalid paid leaves")
        checkDay(startEpochDay, "Start date")
        archivedOnEpochDay?.let { checkDay(it, "Archived date") }
        if (createdAt < 0) invalid("Invalid creation time")
        return this
    }

    private fun RateChangeEntity.validated(): RateChangeEntity {
        if (id < 1) invalid("Rate id must be positive")
        checkDay(effectiveFromEpochDay, "Rate date")
        if (amountPaise !in 0..MAX_PAISE) invalid("Rate amount out of range")
        return this
    }

    private fun DayMarkEntity.validated(): DayMarkEntity {
        checkDay(epochDay, "Day mark date")
        qty?.let { checkQty(it, "Day mark quantity", 0.0) }
        if (updatedAt < 0) invalid("Invalid update time")
        return this
    }

    private fun MonthSettlementEntity.validated(): MonthSettlementEntity {
        checkYearMonth(yearMonth, "Settlement")
        if (billedPaise !in -MAX_PAISE..MAX_PAISE) invalid("Billed amount out of range")
        if (paidPaise !in 0..MAX_PAISE) invalid("Paid amount out of range")
        checkDay(paidOnEpochDay, "Paid date")
        return this
    }

    private fun MonthAdjustmentEntity.validated(): MonthAdjustmentEntity {
        if (id < 1) invalid("Adjustment id must be positive")
        checkYearMonth(yearMonth, "Adjustment")
        if (amountPaise !in 1..MAX_PAISE) invalid("Adjustment amount out of range")
        checkDay(recordedOnEpochDay, "Adjustment date")
        return this
    }

    private fun ProviderInactivePeriodEntity.validated(): ProviderInactivePeriodEntity {
        if (id < 1) invalid("Period id must be positive")
        checkDay(archivedOnEpochDay, "Archived date")
        restoredOnEpochDay?.let {
            checkDay(it, "Restored date")
            if (it < archivedOnEpochDay) invalid("Restored before archived")
        }
        return this
    }

    private fun validatePeriods(periods: List<ProviderInactivePeriodEntity>, providerIds: Set<Long>) {
        val ids = HashSet<Long>()
        periods.forEach {
            if (!ids.add(it.id)) invalid("Duplicate period id ${it.id}")
            if (it.providerId !in providerIds) invalid("Period for unknown provider ${it.providerId}")
        }
        periods.groupBy { it.providerId }.values.forEach { own ->
            if (own.count { it.restoredOnEpochDay == null } > 1) invalid("More than one open period")
            val sorted = own.sortedBy { it.archivedOnEpochDay }
            sorted.forEachIndexed { i, p ->
                val next = sorted.getOrNull(i + 1) ?: return@forEachIndexed
                val restored = p.restoredOnEpochDay ?: invalid("Overlapping periods")
                if (restored > next.archivedOnEpochDay) invalid("Overlapping periods")
                if (restored == next.archivedOnEpochDay && p.archivedOnEpochDay == next.archivedOnEpochDay) {
                    invalid("Duplicate period")
                }
            }
        }
    }

    /** Files from before v5: one open period per archived provider with a date, so billing stays stopped. */
    private fun backfillPeriods(providers: List<ProviderEntity>): List<ProviderInactivePeriodEntity> =
        providers.filter { it.archived && it.archivedOnEpochDay != null }
            .mapIndexed { i, p ->
                ProviderInactivePeriodEntity(id = i + 1L, providerId = p.id, archivedOnEpochDay = p.archivedOnEpochDay!!)
            }

    internal fun parse(text: String): BackupData {
        try {
            val root = try {
                JSONObject(text)
            } catch (e: StackOverflowError) {
                throw InvalidBackupException("Malformed backup file", e)
            }
            if (root.optString("format") != FORMAT_NAME) {
                throw InvalidBackupException("Not a backup file", reason = BackupRejectReason.NOT_BACKUP)
            }
            val version = root.getInt("version")
            if (version > FORMAT_VERSION) {
                throw InvalidBackupException("Backup version $version is newer", reason = BackupRejectReason.NEWER_VERSION)
            }
            if (version < MIN_READABLE_VERSION) throw InvalidBackupException("Unsupported backup version $version")

            val providers = root.getJSONArray("providers").map { it.toProvider().validated() }
            val providerIds = HashSet<Long>()
            providers.forEach { if (!providerIds.add(it.id)) throw InvalidBackupException("Duplicate provider id ${it.id}") }

            val rates = root.getJSONArray("rate_changes").map { it.toRate().validated() }
            val rateIds = HashSet<Long>()
            val rateKeys = HashSet<Pair<Long, Long>>()
            rates.forEach {
                if (!rateIds.add(it.id)) throw InvalidBackupException("Duplicate rate id ${it.id}")
                if (!rateKeys.add(it.providerId to it.effectiveFromEpochDay)) {
                    throw InvalidBackupException("Duplicate rate for provider ${it.providerId}")
                }
                if (it.providerId !in providerIds) throw InvalidBackupException("Rate for unknown provider ${it.providerId}")
            }

            val marks = root.getJSONArray("day_marks").map { it.toMark().validated() }
            val markKeys = HashSet<Pair<Long, Long>>()
            marks.forEach {
                if (!markKeys.add(it.providerId to it.epochDay)) throw InvalidBackupException("Duplicate day mark")
                if (it.providerId !in providerIds) throw InvalidBackupException("Mark for unknown provider ${it.providerId}")
            }

            val settlements = root.getJSONArray("month_settlements").map { it.toSettlement().validated() }
            val settlementKeys = HashSet<Pair<Long, Int>>()
            settlements.forEach {
                if (!settlementKeys.add(it.providerId to it.yearMonth)) throw InvalidBackupException("Duplicate settlement")
                if (it.providerId !in providerIds) {
                    throw InvalidBackupException("Settlement for unknown provider ${it.providerId}")
                }
            }
            val adjustments = (root.optJSONArray("month_adjustments") ?: JSONArray()).map { it.toAdjustment().validated() }
            val adjustmentIds = HashSet<Long>()
            val adjustmentKeys = HashSet<Triple<Long, Int, AdjustmentKind>>()
            adjustments.forEach {
                if (!adjustmentIds.add(it.id)) throw InvalidBackupException("Duplicate adjustment id ${it.id}")
                if (!adjustmentKeys.add(Triple(it.providerId, it.yearMonth, it.kind))) {
                    throw InvalidBackupException("Duplicate adjustment")
                }
                if (it.providerId !in providerIds) {
                    throw InvalidBackupException("Adjustment for unknown provider ${it.providerId}")
                }
                if (it.amountPaise <= 0L) throw InvalidBackupException("Adjustment amount must be positive")
            }
            val periodArray = root.optJSONArray("inactive_periods")
            val periods = if (periodArray == null) {
                backfillPeriods(providers)
            } else {
                periodArray.map { it.toPeriod().validated() }.also { validatePeriods(it, providerIds) }
            }
            val exportedAt = if (root.has("exportedAt") && !root.isNull("exportedAt")) {
                root.optLong("exportedAt", -1L).takeIf { it > 0 }
            } else {
                null
            }
            return BackupData(providers, rates, marks, settlements, adjustments, periods, exportedAt)
        } catch (e: JSONException) {
            throw InvalidBackupException("Malformed backup file", e)
        } catch (e: IllegalArgumentException) {
            // Unknown enum value.
            throw InvalidBackupException("Malformed backup file", e)
        }
    }

    private inline fun <T> JSONArray.map(transform: (JSONObject) -> T): List<T> =
        List(length()) { transform(getJSONObject(it)) }

    private fun JSONObject.optNullableString(name: String): String? = if (isNull(name)) null else getString(name)

    private fun ProviderEntity.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("type", type.name)
        .put("billingMode", billingMode.name)
        .put("unitLabel", unitLabel)
        .put("defaultQty", defaultQty)
        .put("weekendQty", weekendQty ?: JSONObject.NULL)
        .put("scheduleMask", scheduleMask)
        .put("paidLeavesPerMonth", paidLeavesPerMonth)
        .put("startEpochDay", startEpochDay)
        .put("archived", archived)
        .put("archivedOnEpochDay", archivedOnEpochDay ?: JSONObject.NULL)
        .put("phone", phone ?: JSONObject.NULL)
        .put("note", note ?: JSONObject.NULL)
        .put("sortOrder", sortOrder)
        .put("createdAt", createdAt)

    private fun JSONObject.toProvider() = ProviderEntity(
        id = getLong("id"),
        name = getString("name"),
        type = ProviderType.valueOf(getString("type")),
        billingMode = BillingMode.valueOf(getString("billingMode")),
        unitLabel = getString("unitLabel"),
        defaultQty = getDouble("defaultQty"),
        weekendQty = if (has("weekendQty") && !isNull("weekendQty")) getDouble("weekendQty") else null,
        scheduleMask = getInt("scheduleMask"),
        paidLeavesPerMonth = getInt("paidLeavesPerMonth"),
        startEpochDay = getLong("startEpochDay"),
        archived = getBoolean("archived"),
        archivedOnEpochDay = if (has("archivedOnEpochDay") && !isNull("archivedOnEpochDay")) getLong("archivedOnEpochDay") else null,
        phone = optNullableString("phone"),
        note = optNullableString("note"),
        sortOrder = getInt("sortOrder"),
        createdAt = getLong("createdAt"),
    )

    private fun RateChangeEntity.toJson() = JSONObject()
        .put("id", id)
        .put("providerId", providerId)
        .put("effectiveFromEpochDay", effectiveFromEpochDay)
        .put("amountPaise", amountPaise)

    private fun JSONObject.toRate() = RateChangeEntity(
        id = getLong("id"),
        providerId = getLong("providerId"),
        effectiveFromEpochDay = getLong("effectiveFromEpochDay"),
        amountPaise = getLong("amountPaise"),
    )

    private fun DayMarkEntity.toJson() = JSONObject()
        .put("providerId", providerId)
        .put("epochDay", epochDay)
        .put("status", status.name)
        .put("qty", qty ?: JSONObject.NULL)
        .put("note", note ?: JSONObject.NULL)
        .put("updatedAt", updatedAt)

    private fun JSONObject.toMark() = DayMarkEntity(
        providerId = getLong("providerId"),
        epochDay = getLong("epochDay"),
        status = DayStatus.valueOf(getString("status")),
        qty = if (isNull("qty")) null else getDouble("qty"),
        note = optNullableString("note"),
        updatedAt = getLong("updatedAt"),
    )

    private fun MonthSettlementEntity.toJson() = JSONObject()
        .put("providerId", providerId)
        .put("yearMonth", yearMonth)
        .put("billedPaise", billedPaise)
        .put("paidPaise", paidPaise)
        .put("paidOnEpochDay", paidOnEpochDay)
        .put("note", note ?: JSONObject.NULL)

    private fun JSONObject.toSettlement() = MonthSettlementEntity(
        providerId = getLong("providerId"),
        yearMonth = getInt("yearMonth"),
        billedPaise = getLong("billedPaise"),
        paidPaise = getLong("paidPaise"),
        paidOnEpochDay = getLong("paidOnEpochDay"),
        note = optNullableString("note"),
    )

    private fun MonthAdjustmentEntity.toJson() = JSONObject()
        .put("id", id)
        .put("providerId", providerId)
        .put("yearMonth", yearMonth)
        .put("kind", kind.name)
        .put("amountPaise", amountPaise)
        .put("note", note ?: JSONObject.NULL)
        .put("recordedOnEpochDay", recordedOnEpochDay)

    private fun JSONObject.toAdjustment() = MonthAdjustmentEntity(
        id = getLong("id"),
        providerId = getLong("providerId"),
        yearMonth = getInt("yearMonth"),
        kind = AdjustmentKind.valueOf(getString("kind")),
        amountPaise = getLong("amountPaise"),
        note = optNullableString("note"),
        recordedOnEpochDay = getLong("recordedOnEpochDay"),
    )

    private fun ProviderInactivePeriodEntity.toJson() = JSONObject()
        .put("id", id)
        .put("providerId", providerId)
        .put("archivedOnEpochDay", archivedOnEpochDay)
        .put("restoredOnEpochDay", restoredOnEpochDay ?: JSONObject.NULL)

    private fun JSONObject.toPeriod() = ProviderInactivePeriodEntity(
        id = getLong("id"),
        providerId = getLong("providerId"),
        archivedOnEpochDay = getLong("archivedOnEpochDay"),
        restoredOnEpochDay = if (isNull("restoredOnEpochDay")) null else getLong("restoredOnEpochDay"),
    )

    companion object {
        const val FORMAT_NAME = "postpole-backup"
        const val FORMAT_VERSION = 6
        private const val MIN_READABLE_VERSION = 2

        /** Largest backup file read (20 MiB); about ten times a heavy household's file. */
        const val MAX_BYTES = 20 * 1024 * 1024

        /** Earliest date the date pickers allow (their default year range is 1900..2100). */
        val MIN_EPOCH_DAY = LocalDate.of(1900, 1, 1).toEpochDay()

        /** Latest date the date pickers allow. */
        val MAX_EPOCH_DAY = LocalDate.of(2100, 12, 31).toEpochDay()

        /** Earliest year of a settlement or adjustment month. */
        const val MIN_YEAR = 1900

        /** Latest year of a settlement or adjustment month. */
        const val MAX_YEAR = 2100

        /** ₹10 billion; keeps qty × rate × 31 days far below Long.MAX. */
        const val MAX_PAISE = 1_000_000_000_000L

        /** Largest quantity per day. */
        const val MAX_QTY = 10_000.0

        /** A month has at most 31 days, so no more paid leaves. */
        const val MAX_PAID_LEAVES = 31
    }
}
