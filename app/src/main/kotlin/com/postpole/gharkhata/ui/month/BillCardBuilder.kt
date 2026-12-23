package com.postpole.gharkhata.ui.month

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.analytics.guarded
import com.postpole.gharkhata.analytics.guardedSuspend
import com.postpole.gharkhata.analytics.reportNonFatal
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.BillPersonalization
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.ui.provider.labelRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.util.Locale

/** Builds the formatted rows the Pro bill image / PDF prints. Pure apart from string lookups. */
class BillCardBuilder(private val strings: StringSource, private val locale: Locale = Locale.getDefault()) {

    private fun s(resId: Int, vararg args: Any) = strings.get(resId, args)

    fun build(
        provider: ProviderEntity,
        bill: MonthBill,
        settlement: MonthSettlementEntity?,
        personal: BillPersonalization = BillPersonalization.NONE,
    ): BillCardData {
        val ym = YearMonth.of(bill.yearMonth / 100, bill.yearMonth % 100)
        val money = BillTextFormatter::money
        val qty = BillTextFormatter::qty
        val lines = bill.lines.mapNotNull { line ->
            when (line.kind) {
                BillLineKind.RATE_SEGMENT -> {
                    val range = BillTextFormatter.rangeLabel(line.fromEpochDay!!, line.toEpochDay!!, locale)
                    val label = when (provider.billingMode) {
                        BillingMode.PER_UNIT -> s(R.string.bill_line_segment_unit, range, "${qty(line.quantity)} ${provider.unitLabel}", money(line.ratePaise))
                        BillingMode.PER_VISIT -> s(R.string.bill_line_segment_visit, range, qty(line.quantity), money(line.ratePaise))
                        BillingMode.MONTHLY_FIXED -> s(R.string.bill_line_segment_monthly, range, qty(line.quantity), money(line.ratePaise))
                    }
                    BillCardLine(label, money(line.amountPaise))
                }
                BillLineKind.ABSENCES -> BillCardLine(s(R.string.bill_line_absences), qty(line.quantity))
                BillLineKind.PAID_LEAVES ->
                    BillCardLine(s(R.string.bill_line_paid_leaves), if (line.amountPaise != 0L) money(line.amountPaise) else qty(line.quantity))
                BillLineKind.DEDUCTION -> BillCardLine(s(R.string.bill_line_deduction, qty(line.quantity)), money(line.amountPaise))
                BillLineKind.ALREADY_GIVEN -> BillCardLine(s(R.string.bill_line_already_given), money(line.amountPaise))
                BillLineKind.OPENING_DUE -> BillCardLine(s(R.string.bill_line_opening_due), money(line.amountPaise))
                BillLineKind.PREVIOUS_BALANCE -> null
            }
        }
        val totals = buildList {
            add(BillCardLine(s(R.string.bill_month_total, BillTextFormatter.monthName(ym, locale)), money(bill.totalPaise)))
            add(BillCardLine(s(R.string.bill_previous_balance), money(bill.previousBalancePaise)))
            add(BillCardLine(s(R.string.bill_due), money(bill.duePaise), bold = true))
        }
        return BillCardData(
            providerName = provider.name,
            providerType = s(provider.type.labelRes()),
            periodLabel = BillTextFormatter.monthLabel(ym, locale),
            dueText = money(bill.duePaise),
            dueCaption = s(R.string.bill_total_due_range, BillTextFormatter.monthLabel(ym, locale)),
            lines = lines,
            totals = totals,
            paidStamp = settlement?.let {
                s(R.string.bill_paid_stamp, BillTextFormatter.dateLabel(it.paidOnEpochDay, locale), money(it.paidPaise))
            },
            footer = s(R.string.billtext_footer),
            greeting = personal.greeting,
            personalFooter = personal.footer,
        )
    }
}

enum class BillFileFormat(val extension: String, val mime: String, val analytics: String) {
    IMAGE("png", "image/png", "image"),
    PDF("pdf", "application/pdf", "pdf"),
}

/** Result of [shareBillFile]. [RENDER_FAILED]: the image/PDF could not be built or written (a non-fatal was reported). */
enum class BillShareResult { SHARED, NO_APP, RENDER_FAILED }

private val defaultReport: (Throwable) -> Unit = { reportNonFatal("BillShare", null, it) }

/**
 * Renders [data] to a file in the app cache and hands it to the share sheet through FileProvider.
 * No storage permission; the receiving app only gets read access to that one file. Never throws:
 * a render, write or FileProvider failure goes to [report] and returns [BillShareResult.RENDER_FAILED].
 */
suspend fun shareBillFile(
    context: Context, data: BillCardData, format: BillFileFormat, name: String,
    report: (Throwable) -> Unit = defaultReport,
): BillShareResult {
    val file = writeShareFileGuarded(context, name, format, report) { out ->
        when (format) {
            BillFileFormat.IMAGE -> {
                val bmp = BillImageRenderer.toBitmap(data)
                try {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                } finally {
                    bmp.recycle()
                }
            }
            BillFileFormat.PDF -> BillImageRenderer.writePdf(data, out)
        }
    } ?: return BillShareResult.RENDER_FAILED
    return launchFileShare(context, file, format, context.getString(R.string.bill_share_chooser), report)
}

/** Result of [shareHouseholdFile]. */
enum class HouseholdShareResult { SHARED, NO_APP, TOO_LONG_FOR_IMAGE, RENDER_FAILED }

/**
 * Household pack as one PNG or PDF. When the PNG cannot fit its height cap at a readable size, no PNG is
 * written and [HouseholdShareResult.TOO_LONG_FOR_IMAGE] is returned so the caller can fall back to the PDF.
 * Never throws: failures go to [report] and return [HouseholdShareResult.RENDER_FAILED].
 */
suspend fun shareHouseholdFile(
    context: Context, data: HouseholdBillCardData, format: BillFileFormat, name: String,
    report: (Throwable) -> Unit = defaultReport,
): HouseholdShareResult {
    if (format == BillFileFormat.IMAGE && HouseholdBillImageRenderer.pngScale(data.blocks.size, extra = HouseholdBillImageRenderer.extraHeight(data)) == null) {
        return HouseholdShareResult.TOO_LONG_FOR_IMAGE
    }
    val file = writeShareFileGuarded(context, name, format, report) { out ->
        when (format) {
            BillFileFormat.IMAGE -> {
                val bmp = HouseholdBillImageRenderer.toBitmap(data)!!
                try {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                } finally {
                    bmp.recycle()
                }
            }
            BillFileFormat.PDF -> HouseholdBillImageRenderer.writePdf(data, out)
        }
    } ?: return HouseholdShareResult.RENDER_FAILED
    return when (launchFileShare(context, file, format, context.getString(R.string.household_bill_share_chooser), report)) {
        BillShareResult.SHARED -> HouseholdShareResult.SHARED
        BillShareResult.NO_APP -> HouseholdShareResult.NO_APP
        BillShareResult.RENDER_FAILED -> HouseholdShareResult.RENDER_FAILED
    }
}

/** Renders and writes the share file; null (after reporting the throwable) on any failure. Seam for tests. */
internal suspend fun writeShareFileGuarded(
    context: Context, name: String, format: BillFileFormat, report: (Throwable) -> Unit, write: (java.io.OutputStream) -> Unit,
): File? = guardedSuspend<File?>(null, report) { writeShareFile(context, name, format, write) }

private suspend fun writeShareFile(
    context: Context, name: String, format: BillFileFormat, write: (java.io.OutputStream) -> Unit,
): File = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    // Only the newest few files are kept; they are regenerated on every share.
    dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(8)?.forEach { it.delete() }
    val target = File(dir, "$name.${format.extension}")
    val partial = File(dir, "$name.${format.extension}.tmp")
    try {
        partial.outputStream().use(write)
        if (!partial.renameTo(target)) error("rename failed")
    } finally {
        partial.delete() // no half-built file is left behind
    }
    target
}

private fun launchFileShare(
    context: Context, file: File, format: BillFileFormat, chooserTitle: String, report: (Throwable) -> Unit,
): BillShareResult {
    val uri = guarded<android.net.Uri?>(null, report) {
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    } ?: return BillShareResult.RENDER_FAILED
    val send = Intent(Intent.ACTION_SEND).apply {
        type = format.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, chooserTitle)
    val result = launchSafely({ i ->
        if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }, chooser)
    return if (result != LaunchResult.FAILED) BillShareResult.SHARED else BillShareResult.NO_APP
}
