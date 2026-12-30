package com.postpole.gharkhata.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: BackupRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = BackupRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun export(): String = ByteArrayOutputStream().also { runBlocking { repo.exportJson(it, now = 1) } }
        .toString(Charsets.UTF_8)

    private suspend fun importText(text: String) = repo.importJson(ByteArrayInputStream(text.toByteArray()))

    private fun provider(name: String) = ProviderEntity(
        name = name,
        type = ProviderType.MILK,
        billingMode = BillingMode.PER_UNIT,
        unitLabel = "L",
        defaultQty = 1.5,
        scheduleMask = 0b1111111,
        startEpochDay = 20_000,
        phone = "98xx",
        createdAt = 5,
    )

    @Test
    fun roundTrip_restoresAllTablesExactly() = runBlocking {
        val id = db.providerDao().upsert(provider("Milk \"quoted\" ₹ 日本語\nnewline"))
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 20_000, amountPaise = 6000))
        db.dayMarkDao().upsert(DayMarkEntity(id, 20_001, DayStatus.PRESENT, qty = 2.0, updatedAt = 9))
        db.dayMarkDao().upsert(DayMarkEntity(id, 20_002, DayStatus.ABSENT, updatedAt = 9))
        db.dayMarkDao().upsert(DayMarkEntity(id, 20_003, DayStatus.PRESENT, qty = 2.0, note = "extra 1L for \"guests\" ₹", updatedAt = 9))
        db.monthSettlementDao().upsert(MonthSettlementEntity(id, 202611, 18000, 18000, 20_030, "paid"))
        db.monthAdjustmentDao().upsert(MonthAdjustmentEntity(providerId = id, yearMonth = 202611, kind = AdjustmentKind.ALREADY_GIVEN, amountPaise = 5000, note = "cash", recordedOnEpochDay = 20_020))
        db.monthAdjustmentDao().upsert(MonthAdjustmentEntity(providerId = id, yearMonth = 202610, kind = AdjustmentKind.OPENING_DUE, amountPaise = 15050, note = null, recordedOnEpochDay = 20_010))
        val providers = db.providerDao().getAll()
        val rates = db.rateChangeDao().getAll()
        val marks = db.dayMarkDao().getAll()
        val settlements = db.monthSettlementDao().getAll()
        val adjustments = db.monthAdjustmentDao().getAll()
        assertEquals(2, adjustments.size)
        val json = export()
        assertTrue(json.contains("\"OPENING_DUE\""))

        db.providerDao().deleteAll()
        db.providerDao().upsert(provider("other data that must be replaced"))
        val count = importText(json)

        assertEquals(1, count)
        assertEquals(providers, db.providerDao().getAll())
        assertEquals(rates, db.rateChangeDao().getAll())
        assertEquals(marks, db.dayMarkDao().getAll())
        assertEquals(settlements, db.monthSettlementDao().getAll())
        assertEquals(adjustments, db.monthAdjustmentDao().getAll())
    }

    @Test
    fun roundTrip_emptyDatabase() = runBlocking {
        val json = export()
        db.providerDao().upsert(provider("x"))
        assertEquals(0, importText(json))
        assertEquals(emptyList<ProviderEntity>(), db.providerDao().getAll())
    }

    @Test
    fun export_isVersionedAndNamed() {
        val json = export()
        assertEquals(true, json.contains("\"format\": \"postpole-backup\""))
        assertEquals(true, json.contains("\"version\": 6"))
    }

    @Test
    fun invalidImport_leavesExistingDataUntouched() = runBlocking {
        db.providerDao().upsert(provider("keep"))
        val empty = """"rate_changes":[],"day_marks":[],"month_settlements":[]"""
        val p = """{"id":1,"name":"a","type":"MILK","billingMode":"PER_UNIT","unitLabel":"L","defaultQty":1.0,""" +
            """"scheduleMask":0,"paidLeavesPerMonth":0,"startEpochDay":1,"archived":false,"phone":null,""" +
            """"note":null,"sortOrder":0,"createdAt":1}"""
        listOf(
            "not json",
            """{"format":"other","version":2,"providers":[],$empty}""",
            """{"format":"postpole-backup","version":999,"providers":[],$empty}""",
            """{"format":"postpole-backup","version":1,"items":[]}""",
            """{"format":"postpole-backup","version":2,$empty}""",
            """{"format":"postpole-backup","version":2,"providers":[{"id":1,"name":"a"}],$empty}""",
            """{"format":"postpole-backup","version":2,"providers":[$p,$p],$empty}""",
            """{"format":"postpole-backup","version":2,"providers":[${p.replace("MILK", "NOPE")}],$empty}""",
            """{"format":"postpole-backup","version":2,"providers":[],"rate_changes":[{"id":1,"providerId":7,""" +
                """"effectiveFromEpochDay":1,"amountPaise":1}],"day_marks":[],"month_settlements":[]}""",
        ).forEach { bad ->
            assertThrows(bad, InvalidBackupException::class.java) { runBlocking { importText(bad) } }
        }
        assertEquals(listOf("keep"), db.providerDao().getAll().map { it.name })
    }

    @Test
    fun import_olderFormatV2ProviderWithoutArchivedOnEpochDay_restoresNull() = runBlocking {
        val p = """{"id":1,"name":"a","type":"MILK","billingMode":"PER_UNIT","unitLabel":"L","defaultQty":1.0,""" +
            """"scheduleMask":0,"paidLeavesPerMonth":0,"startEpochDay":1,"archived":true,"phone":null,""" +
            """"note":null,"sortOrder":0,"createdAt":1}"""
        val text = """{"format":"postpole-backup","version":2,"providers":[$p],""" +
            """"rate_changes":[],"day_marks":[],"month_settlements":[]}"""
        assertEquals(1, importText(text))
        val restored = db.providerDao().getAll().single()
        assertEquals("a", restored.name)
        assertEquals(true, restored.archived)
        assertEquals(null, restored.archivedOnEpochDay)
    }

    @Test
    fun backup_v2WithoutWeekendQty_importsAsNull() = runBlocking {
        val p = """{"id":1,"name":"a","type":"MILK","billingMode":"PER_UNIT","unitLabel":"L","defaultQty":1.0,""" +
            """"scheduleMask":0,"paidLeavesPerMonth":0,"startEpochDay":1,"archived":false,"archivedOnEpochDay":null,""" +
            """"phone":null,"note":null,"sortOrder":0,"createdAt":1}"""
        val text = """{"format":"postpole-backup","version":2,"providers":[$p],""" +
            """"rate_changes":[],"day_marks":[],"month_settlements":[]}"""
        assertEquals(1, importText(text))
        assertEquals(null, db.providerDao().getAll().single().weekendQty)
    }

    @Test
    fun backup_roundTrip_preservesWeekendQty() = runBlocking {
        db.providerDao().upsert(provider("Milk").copy(weekendQty = 2.5))
        val json = export()
        db.providerDao().deleteAll()
        assertEquals(1, importText(json))
        assertEquals(2.5, db.providerDao().getAll().single().weekendQty)
    }

    @Test
    fun csv_withNoProviders_isHeaderOnly() = runBlocking {
        val out = ByteArrayOutputStream()
        assertEquals(0, repo.exportItemsCsv(out))
        assertEquals(com.postpole.gharkhata.domain.AttendanceCsv.HEADER + "\r\n", out.toString(Charsets.UTF_8))
    }

    private val p1 = """{"id":1,"name":"a","type":"MILK","billingMode":"PER_UNIT","unitLabel":"L","defaultQty":1.0,""" +
        """"scheduleMask":0,"paidLeavesPerMonth":0,"startEpochDay":1,"archived":false,"phone":null,""" +
        """"note":null,"sortOrder":0,"createdAt":1}"""

    private fun adj(id: Long = 1, provider: Long = 1, kind: String = "ALREADY_GIVEN", amount: Long = 100) =
        """{"id":$id,"providerId":$provider,"yearMonth":202611,"kind":"$kind","amountPaise":$amount,"note":null,"recordedOnEpochDay":5}"""

    private fun v4(vararg adjustments: String) =
        """{"format":"postpole-backup","version":4,"providers":[$p1],"rate_changes":[],"day_marks":[],""" +
            """"month_settlements":[],"month_adjustments":[${adjustments.joinToString(",")}]}"""

    @Test
    fun olderBackupWithoutAdjustments_importsWithEmptyList() = runBlocking {
        val v3 = """{"format":"postpole-backup","version":3,"providers":[$p1],"rate_changes":[],"day_marks":[],"month_settlements":[]}"""
        assertEquals(1, importText(v3))
        assertEquals(emptyList<MonthAdjustmentEntity>(), db.monthAdjustmentDao().getAll())
    }

    @Test
    fun invalidAdjustments_areRejected() = runBlocking {
        db.providerDao().upsert(provider("keep"))
        listOf(
            v4(adj(amount = 0)),
            v4(adj(amount = -5)),
            v4(adj(provider = 9)),
            v4(adj(kind = "BONUS")),
            v4(adj(id = 1), adj(id = 1, kind = "ALREADY_GIVEN")),
            v4(adj(id = 1), adj(id = 2)), // same provider, month, kind
        ).forEach { bad ->
            assertThrows(bad, InvalidBackupException::class.java) { runBlocking { importText(bad) } }
        }
        assertEquals(listOf("keep"), db.providerDao().getAll().map { it.name })
        assertEquals(1, importText(v4(adj())))
    }

    // ---- rejection reasons and value rules (#101) ----

    private val ok = LocalDate.of(2026, 11, 15).toEpochDay()

    private fun prov(
        id: String = "1", qty: String = "1.5", weekend: String = "null", mask: String = "127",
        leaves: String = "0", start: String = "$ok", archivedOn: String = "null", created: String = "5",
    ) = """{"id":$id,"name":"a","type":"MILK","billingMode":"PER_UNIT","unitLabel":"L","defaultQty":$qty,""" +
        """"weekendQty":$weekend,"scheduleMask":$mask,"paidLeavesPerMonth":$leaves,"startEpochDay":$start,""" +
        """"archived":false,"archivedOnEpochDay":$archivedOn,"phone":null,"note":null,"sortOrder":0,"createdAt":$created}"""

    private fun rateJson(id: String = "1", from: String = "$ok", paise: String = "6000") =
        """{"id":$id,"providerId":1,"effectiveFromEpochDay":$from,"amountPaise":$paise}"""

    private fun markJson(day: String = "$ok", qty: String = "2.0", updated: String = "9") =
        """{"providerId":1,"epochDay":$day,"status":"PRESENT","qty":$qty,"note":null,"updatedAt":$updated}"""

    private fun settlementJson(ym: String = "202611", billed: String = "18000", paid: String = "18000", on: String = "$ok") =
        """{"providerId":1,"yearMonth":$ym,"billedPaise":$billed,"paidPaise":$paid,"paidOnEpochDay":$on,"note":null}"""

    private fun adjJson(id: String = "1", ym: String = "202611", amount: String = "100", on: String = "$ok") =
        """{"id":$id,"providerId":1,"yearMonth":$ym,"kind":"ALREADY_GIVEN","amountPaise":$amount,"note":null,"recordedOnEpochDay":$on}"""

    private fun file(
        provider: String = prov(), rate: String = rateJson(), mark: String = markJson(),
        settlement: String = settlementJson(), adjustment: String = adjJson(), version: Int = 4,
        format: String = "postpole-backup",
    ) = """{"format":"$format","version":$version,"providers":[$provider],"rate_changes":[$rate],"day_marks":[$mark],""" +
        """"month_settlements":[$settlement],"month_adjustments":[$adjustment]}"""

    private fun counts(): List<Int> = runBlocking {
        listOf(
            db.providerDao().getAll().size, db.rateChangeDao().getAll().size, db.dayMarkDao().getAll().size,
            db.monthSettlementDao().getAll().size, db.monthAdjustmentDao().getAll().size,
            db.providerInactivePeriodDao().getAll().size,
        )
    }

    private fun assertRejected(text: String, reason: BackupRejectReason = BackupRejectReason.INVALID_DATA) =
        assertRejected(ByteArrayInputStream(text.toByteArray()), reason, text.take(300))

    /** Asserts the import is rejected with [reason] and every table is unchanged. */
    private fun assertRejected(input: java.io.InputStream, reason: BackupRejectReason, label: String) {
        runBlocking { db.providerDao().upsert(provider("keep")) }
        val before = counts()
        val e = assertThrows(label, InvalidBackupException::class.java) { runBlocking { repo.importJson(input) } }
        assertEquals(label, reason, e.reason)
        assertEquals(label, before, counts())
        assertEquals(label, listOf("keep"), runBlocking { db.providerDao().getAll() }.map { it.name })
        runBlocking { db.providerDao().deleteAll() }
    }

    private fun assertAccepted(text: String) = runBlocking {
        db.providerDao().deleteAll()
        assertEquals(text.take(300), 1, importText(text))
    }

    @Test fun validBuilderFile_imports() = assertAccepted(file())

    @Test fun notBackup_reasonNotBackup() {
        assertRejected(file(format = "other"), BackupRejectReason.NOT_BACKUP)
        assertRejected("""{"version":4,"providers":[]}""", BackupRejectReason.NOT_BACKUP)
    }

    @Test fun newerVersion_reasonNewer() = assertRejected(file(version = 7), BackupRejectReason.NEWER_VERSION)

    @Test fun v6_openingDueKind_imports() {
        assertAccepted(file(version = 6, adjustment = adjJson().replace("ALREADY_GIVEN", "OPENING_DUE")))
        assertEquals(AdjustmentKind.OPENING_DUE, runBlocking { db.monthAdjustmentDao().getAll() }.single().kind)
    }

    @Test fun v5_fileStillImports_withoutOpeningDue() {
        assertAccepted(file(version = 5))
        assertEquals(AdjustmentKind.ALREADY_GIVEN, runBlocking { db.monthAdjustmentDao().getAll() }.single().kind)
    }

    @Test fun v6_unknownAdjustmentKind_isInvalidData() =
        assertRejected(file(version = 6, adjustment = adjJson().replace("ALREADY_GIVEN", "SOMETHING_NEW")))

    @Test fun olderThanMinimum_reasonInvalid() = assertRejected(file(version = 1))

    @Test fun malformedJson_reasonInvalid() {
        assertRejected("not json")
        assertRejected("""{"format":"postpole-backup","version":4,""")
    }

    /** Streams [size] zero bytes in small, odd-sized chunks without ever holding them in memory. */
    private fun zeros(size: Long) = object : java.io.InputStream() {
        private var left = size
        override fun read(): Int = if (left > 0) { left--; 0 } else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0L) return -1
            val n = minOf(len.toLong(), left, 4099L).toInt()
            java.util.Arrays.fill(b, off, off + n, 0)
            left -= n
            return n
        }
    }

    @Test fun tooLarge_rejectedWithoutParsing() {
        val max = BackupRepository.MAX_BYTES.toLong()
        assertRejected(zeros(max + 1), BackupRejectReason.TOO_LARGE, "max+1")
        assertRejected(zeros(max), BackupRejectReason.INVALID_DATA, "max")
        assertRejected(zeros(max - 1), BackupRejectReason.INVALID_DATA, "max-1")
    }

    @Test fun deeplyNestedJson_rejected_noStackOverflow() =
        assertRejected("""{"a":""" + "[".repeat(200_000))

    @Test fun providerStartDay_bounds() {
        val min = BackupRepository.MIN_EPOCH_DAY
        val max = BackupRepository.MAX_EPOCH_DAY
        assertEquals(LocalDate.of(1900, 1, 1).toEpochDay(), min)
        assertEquals(LocalDate.of(2100, 12, 31).toEpochDay(), max)
        assertRejected(file(provider = prov(start = "${min - 1}")))
        assertRejected(file(provider = prov(start = "${max + 1}")))
        assertRejected(file(provider = prov(start = "-9000000000")))
        assertRejected(file(provider = prov(archivedOn = "${max + 1}")))
        assertAccepted(file(provider = prov(start = "$min")))
        assertAccepted(file(provider = prov(start = "$max")))
        assertAccepted(file(provider = prov(archivedOn = "$max")))
    }

    @Test fun providerScheduleMask_bounds() {
        assertRejected(file(provider = prov(mask = "-1")))
        assertRejected(file(provider = prov(mask = "128")))
        assertAccepted(file(provider = prov(mask = "0")))
        assertAccepted(file(provider = prov(mask = "127")))
    }

    @Test fun providerQty_zeroNegativeNaNInfinityTooBig_rejected() {
        listOf("0", "-1", "\"NaN\"", "\"Infinity\"", "\"-Infinity\"", "10000.5", "1e300", "1e999").forEach {
            assertRejected(file(provider = prov(qty = it)))
        }
        assertAccepted(file(provider = prov(qty = "10000.0")))
    }

    @Test fun weekendQty_zero_rejected() {
        listOf("0", "-2", "\"NaN\"", "10001").forEach { assertRejected(file(provider = prov(weekend = it))) }
        assertAccepted(file(provider = prov(weekend = "10000")))
    }

    @Test fun paidLeaves_32_rejected_31_accepted() {
        assertRejected(file(provider = prov(leaves = "32")))
        assertRejected(file(provider = prov(leaves = "-1")))
        assertAccepted(file(provider = prov(leaves = "30")))
        assertAccepted(file(provider = prov(leaves = "31")))
    }

    @Test fun providerCreatedAt_negative_rejected() = assertRejected(file(provider = prov(created = "-1")))

    @Test fun ids_zeroOrNegative_rejected() {
        listOf("0", "-1").forEach { id ->
            assertRejected(file(provider = prov(id = id)))
            assertRejected(file(rate = rateJson(id = id)))
            assertRejected(file(adjustment = adjJson(id = id)))
        }
    }

    @Test fun rateAmount_negativeAndOverCap_rejected() {
        assertRejected(file(rate = rateJson(paise = "-1")))
        assertRejected(file(rate = rateJson(paise = "${BackupRepository.MAX_PAISE + 1}")))
        assertAccepted(file(rate = rateJson(paise = "0")))
        assertAccepted(file(rate = rateJson(paise = "${BackupRepository.MAX_PAISE}")))
    }

    @Test fun rateDate_outOfRange_rejected() {
        assertRejected(file(rate = rateJson(from = "${BackupRepository.MIN_EPOCH_DAY - 1}")))
        assertRejected(file(rate = rateJson(from = "${BackupRepository.MAX_EPOCH_DAY + 1}")))
        assertAccepted(file(rate = rateJson(from = "${BackupRepository.MIN_EPOCH_DAY}")))
    }

    @Test fun dayMark_negativeQty_nanQty_outOfRangeDay_rejected() {
        assertRejected(file(mark = markJson(qty = "-0.5")))
        assertRejected(file(mark = markJson(qty = "\"NaN\"")))
        assertRejected(file(mark = markJson(qty = "\"Infinity\"")))
        assertRejected(file(mark = markJson(qty = "10000.5")))
        assertRejected(file(mark = markJson(day = "${BackupRepository.MIN_EPOCH_DAY - 1}")))
        assertRejected(file(mark = markJson(day = "${BackupRepository.MAX_EPOCH_DAY + 1}")))
        assertRejected(file(mark = markJson(updated = "-1")))
        assertAccepted(file(mark = markJson(qty = "0.0")))
        assertAccepted(file(mark = markJson(qty = "null")))
        assertAccepted(file(mark = markJson(qty = "10000.0", day = "${BackupRepository.MAX_EPOCH_DAY}")))
    }

    @Test fun settlementYearMonth_invalid_rejected() {
        listOf("202600", "202613", "189912", "210101", "99999912", "0", "-202611").forEach {
            assertRejected(file(settlement = settlementJson(ym = it)))
        }
        listOf("202611", "190001", "210012").forEach { assertAccepted(file(settlement = settlementJson(ym = it))) }
    }

    @Test fun adjustmentYearMonth_invalid_rejected() {
        listOf("202600", "202613", "189912", "210101", "99999912").forEach {
            assertRejected(file(adjustment = adjJson(ym = it)))
        }
        listOf("190001", "210012").forEach { assertAccepted(file(adjustment = adjJson(ym = it))) }
    }

    @Test fun adjustmentAmount_zeroAndOverCap_rejected() {
        assertRejected(file(adjustment = adjJson(amount = "0")))
        assertRejected(file(adjustment = adjJson(amount = "${BackupRepository.MAX_PAISE + 1}")))
        assertRejected(file(adjustment = adjJson(on = "${BackupRepository.MAX_EPOCH_DAY + 1}")))
        assertAccepted(file(adjustment = adjJson(amount = "1")))
        assertAccepted(file(adjustment = adjJson(amount = "${BackupRepository.MAX_PAISE}")))
    }

    @Test fun settlementAmounts_overCap_rejected() {
        val cap = BackupRepository.MAX_PAISE
        assertRejected(file(settlement = settlementJson(billed = "${cap + 1}")))
        assertRejected(file(settlement = settlementJson(billed = "${-cap - 1}")))
        assertRejected(file(settlement = settlementJson(paid = "${cap + 1}")))
        assertRejected(file(settlement = settlementJson(on = "${BackupRepository.MAX_EPOCH_DAY + 1}")))
        assertAccepted(file(settlement = settlementJson(billed = "${-cap}", paid = "$cap")))
    }

    @Test fun paidNegative_rejected() = assertRejected(file(settlement = settlementJson(paid = "-1")))

    @Test fun export_thenImport_acceptsBoundaryValues() = runBlocking {
        val id = db.providerDao().upsert(
            provider("edge").copy(
                defaultQty = BackupRepository.MAX_QTY, weekendQty = BackupRepository.MAX_QTY, paidLeavesPerMonth = 31,
                startEpochDay = BackupRepository.MIN_EPOCH_DAY, archivedOnEpochDay = BackupRepository.MAX_EPOCH_DAY,
            ),
        )
        db.rateChangeDao().insert(
            RateChangeEntity(providerId = id, effectiveFromEpochDay = BackupRepository.MAX_EPOCH_DAY, amountPaise = BackupRepository.MAX_PAISE),
        )
        db.dayMarkDao().upsert(DayMarkEntity(id, BackupRepository.MIN_EPOCH_DAY, DayStatus.PRESENT, qty = BackupRepository.MAX_QTY, updatedAt = 0))
        db.monthSettlementDao().upsert(
            MonthSettlementEntity(id, 210012, -BackupRepository.MAX_PAISE, BackupRepository.MAX_PAISE, BackupRepository.MAX_EPOCH_DAY, null),
        )
        db.monthAdjustmentDao().upsert(
            MonthAdjustmentEntity(
                providerId = id, yearMonth = 190001, kind = AdjustmentKind.ALREADY_GIVEN,
                amountPaise = BackupRepository.MAX_PAISE, recordedOnEpochDay = BackupRepository.MIN_EPOCH_DAY,
            ),
        )
        val before = listOf(
            db.providerDao().getAll(), db.rateChangeDao().getAll(), db.dayMarkDao().getAll(),
            db.monthSettlementDao().getAll(), db.monthAdjustmentDao().getAll(),
        )
        val json = export()

        val fresh = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            assertEquals(1, BackupRepository(fresh).importJson(ByteArrayInputStream(json.toByteArray())))
            val after = listOf(
                fresh.providerDao().getAll(), fresh.rateChangeDao().getAll(), fresh.dayMarkDao().getAll(),
                fresh.monthSettlementDao().getAll(), fresh.monthAdjustmentDao().getAll(),
            )
            assertEquals(before, after)
        } finally {
            fresh.close()
        }
    }

    // ---- archive gaps (#105) ----

    private fun archivedProv(id: Int, archived: Boolean = true, archivedOn: String = "$ok") =
        prov(id = "$id", archivedOn = archivedOn).replace("\"archived\":false", "\"archived\":$archived")

    private fun periodJson(id: Int, providerId: Int, archivedOn: Long, restoredOn: Long?) =
        """{"id":$id,"providerId":$providerId,"archivedOnEpochDay":$archivedOn,"restoredOnEpochDay":${restoredOn ?: "null"}}"""

    private fun v5(providers: String, vararg periods: String) =
        """{"format":"postpole-backup","version":5,"providers":[$providers],"rate_changes":[],"day_marks":[],""" +
            """"month_settlements":[],"month_adjustments":[],"inactive_periods":[${periods.joinToString(",")}]}"""

    @Test fun v5_roundTrip_keepsClosedAndOpenPeriods() = runBlocking {
        val a = db.providerDao().upsert(provider("A"))
        db.providerDao().archive(a, 20_100)
        db.providerDao().restore(a, 20_110)
        db.providerDao().archive(a, 20_120)
        val before = db.providerInactivePeriodDao().getAll()
        assertEquals(2, before.size)
        val json = export()

        db.providerDao().deleteAll()
        assertEquals(0, db.providerInactivePeriodDao().getAll().size)
        importText(json)

        assertEquals(before, db.providerInactivePeriodDao().getAll())
    }

    @Test fun v4_archivedProvider_backfillsOpenPeriod() = runBlocking {
        val v4 = file(provider = archivedProv(1), version = 4).replace(""","month_adjustments":[${adjJson()}]""", "")
        assertEquals(1, importText(v4))
        val periods = db.providerInactivePeriodDao().getAll()
        assertEquals(1, periods.size)
        assertEquals(ok, periods.single().archivedOnEpochDay)
        assertEquals(null, periods.single().restoredOnEpochDay)
    }

    @Test fun v4_activeProvider_getsNoPeriod() = runBlocking {
        importText(file(version = 4))
        assertEquals(0, db.providerInactivePeriodDao().getAll().size)
    }

    @Test fun v5_missingArray_backfillsLikeOlderFiles() = runBlocking {
        val noArray = v5(archivedProv(1)).replace(""","inactive_periods":[]""", "")
        importText(noArray)
        assertEquals(1, db.providerInactivePeriodDao().getAll().size)
    }

    @Test fun v5_overlappingPeriods_rejected() = runBlocking {
        db.providerDao().upsert(provider("keep"))
        listOf(
            v5(prov(), periodJson(1, 1, ok, ok + 10), periodJson(2, 1, ok + 5, ok + 20)), // overlap
            v5(prov(), periodJson(1, 1, ok, null), periodJson(2, 1, ok + 5, null)), // two open
            v5(prov(), periodJson(1, 1, ok, null), periodJson(2, 1, ok + 5, ok + 8)), // open one is not last
            v5(prov(), periodJson(1, 1, ok, ok), periodJson(2, 1, ok, ok + 3)), // same archive day twice
            v5(prov(), periodJson(1, 1, ok + 5, ok)), // restored before archived
            v5(prov(), periodJson(0, 1, ok, null)), // id < 1
            v5(prov(), periodJson(1, 1, ok, null), periodJson(1, 1, ok + 9, null)), // duplicate id
            v5(prov(), periodJson(1, 9, ok, null)), // unknown provider
            v5(prov(), periodJson(1, 1, -30_000L, null)), // before 1900
            v5(prov(), periodJson(1, 1, ok, 99_999_999L)), // after 2100
        ).forEach { bad ->
            assertThrows(bad, InvalidBackupException::class.java) { runBlocking { importText(bad) } }
        }
        assertEquals(listOf("keep"), db.providerDao().getAll().map { it.name })
    }

    @Test fun v5_touchingAndSameDayPeriods_accepted() = runBlocking {
        val json = v5(prov(), periodJson(1, 1, ok, ok + 5), periodJson(2, 1, ok + 5, ok + 5), periodJson(3, 1, ok + 9, null))
        assertEquals(1, importText(json))
        assertEquals(3, db.providerInactivePeriodDao().getAll().size)
    }

    @Test fun olderV2AndV3Backups_stillImport() {
        val v2 = """{"format":"postpole-backup","version":2,"providers":[$p1],"rate_changes":[],"day_marks":[],"month_settlements":[]}"""
        assertAccepted(v2)
        assertAccepted(v2.replace("\"version\":2", "\"version\":3"))
    }

    @Test fun emptyBackup_stillImports() = runBlocking {
        db.providerDao().upsert(provider("old"))
        val empty = """{"format":"postpole-backup","version":4,"providers":[],"rate_changes":[],"day_marks":[],""" +
            """"month_settlements":[],"month_adjustments":[]}"""
        assertEquals(0, importText(empty))
        assertEquals(0, counts()[0])
    }

    private suspend fun seed(name: String) {
        val id = db.providerDao().upsert(provider(name))
        db.rateChangeDao().insert(RateChangeEntity(providerId = id, effectiveFromEpochDay = 20_000, amountPaise = 6000))
        db.dayMarkDao().upsert(DayMarkEntity(id, 20_001, DayStatus.PRESENT, qty = 2.0, updatedAt = 9))
        db.monthSettlementDao().upsert(MonthSettlementEntity(id, 202611, 18000, 18000, 20_030, "paid"))
    }

    private val incoming = """{"format":"postpole-backup","version":4,"providers":[$p1],"rate_changes":[],"day_marks":[],""" +
        """"month_settlements":[],"month_adjustments":[]}"""

    @Test fun keepingPrevious_returnsExportOfPreviousData_andNewCount() = runBlocking {
        seed("Old")
        val before = export()
        val outcome = repo.importJsonKeepingPrevious(ByteArrayInputStream(incoming.toByteArray()), now = 1)
        assertEquals(1, outcome.count)
        assertEquals(before, outcome.previous!!.toString(Charsets.UTF_8))
        // Importing the returned bytes brings the original data back.
        repo.importJson(ByteArrayInputStream(outcome.previous))
        assertEquals(before, export())
    }

    @Test fun keepingPrevious_emptyDatabase_returnsNull() = runBlocking {
        val outcome = repo.importJsonKeepingPrevious(ByteArrayInputStream(incoming.toByteArray()))
        assertEquals(1, outcome.count)
        assertEquals(null, outcome.previous)
    }

    @Test fun keepingPrevious_invalidFile_throws_dataUntouched() = runBlocking {
        seed("Keep")
        val before = export()
        assertThrows(InvalidBackupException::class.java) {
            runBlocking { repo.importJsonKeepingPrevious(ByteArrayInputStream("{}".toByteArray())) }
        }
        assertEquals(before, export())
    }

    @Test fun importJson_stillReturnsCount_andIsUnchanged() = runBlocking {
        seed("A")
        val json = export()
        assertEquals(1, importText(json))
        assertEquals(json, export())
    }

    private fun preview(text: String) = repo.preview(ByteArrayInputStream(text.toByteArray()))

    private suspend fun twoProviderFixture(): String {
        val a = db.providerDao().upsert(provider("A"))
        val b = db.providerDao().upsert(provider("B"))
        db.dayMarkDao().upsert(DayMarkEntity(a, 20_001, DayStatus.PRESENT, updatedAt = 9))
        db.dayMarkDao().upsert(DayMarkEntity(a, 20_002, DayStatus.ABSENT, updatedAt = 9))
        db.dayMarkDao().upsert(DayMarkEntity(b, 20_001, DayStatus.PRESENT, updatedAt = 9))
        val json = export()
        db.providerDao().deleteAll()
        return json
    }

    @Test fun preview_countsProvidersAndMarkedDays_andDate() = runBlocking {
        val summary = preview(twoProviderFixture())
        assertEquals(BackupSummary(providers = 2, markedDays = 3, exportedAt = 1L), summary)
    }

    @Test fun preview_fileWithoutDate_hasNullExportedAt() = runBlocking {
        val json = twoProviderFixture().replace("\"exportedAt\"", "\"somethingElse\"")
        assertEquals(null, preview(json).exportedAt)
        assertEquals(2, preview(json).providers)
    }

    @Test fun preview_andImport_acceptTheSameFile() = runBlocking {
        val json = twoProviderFixture()
        val summary = preview(json)
        assertEquals(summary.providers, importText(json))
    }

    @Test fun preview_andImport_rejectBadFilesWithTheSameReason() {
        val bad = mapOf(
            "not json at all" to BackupRejectReason.INVALID_DATA,
            file(format = "other") to BackupRejectReason.NOT_BACKUP,
            """{"format":"postpole-backup","version":99,"providers":[]}""" to BackupRejectReason.NEWER_VERSION,
            """{"format":"postpole-backup","version":6,"providers":[{"id":0}]}""" to BackupRejectReason.INVALID_DATA,
        )
        bad.forEach { (text, reason) ->
            val fromPreview = assertThrows(InvalidBackupException::class.java) { preview(text) }
            val fromImport = assertThrows(InvalidBackupException::class.java) { runBlocking { importText(text) } }
            assertEquals(text.take(80), reason, fromPreview.reason)
            assertEquals(text.take(80), fromImport.reason, fromPreview.reason)
        }
    }

    @Test fun preview_tooLarge_rejectedLikeImport() {
        val big = object : java.io.InputStream() {
            private var left = BackupRepository.MAX_BYTES + 1L
            override fun read(): Int = if (left-- > 0) 'a'.code else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                val n = minOf(len.toLong(), left).toInt()
                left -= n
                return n
            }
        }
        val e = assertThrows(InvalidBackupException::class.java) { repo.preview(big) }
        assertEquals(BackupRejectReason.TOO_LARGE, e.reason)
    }

    @Test fun preview_writesNothing() = runBlocking {
        val json = twoProviderFixture()
        seed("current")
        val before = export()
        val countsBefore = counts()
        preview(json)
        assertEquals(before, export())
        assertEquals(countsBefore, counts())
    }
}
