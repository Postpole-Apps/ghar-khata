package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Why this month ran differently from last month; the UI maps each key to one short string. */
enum class ComparisonReason { RATE_CHANGED, QTY_UP, QTY_DOWN, ABSENCES_UP, ABSENCES_DOWN }

/**
 * This month's attendance total against last calendar month's, for one provider. Pure: callers pass the two
 * bills already computed by [BillCalculator]; nothing here reads Room or sums across providers.
 *
 * [deltaTotalPaise] compares the *attendance* totals only: previous balance, payments and an "already given"
 * deduction are all left out, so they never look like a month that "ran hotter".
 */
data class MonthComparison(
    /** The month compared against, yyyymm. */
    val lastYearMonth: Int,
    val deltaTotalPaise: Long,
    /** Sum of RATE_SEGMENT quantities, this month minus last. */
    val deltaQuantity: Double,
    /** From the ABSENCES line (0 when missing), this month minus last. */
    val deltaAbsences: Double,
    /** At most two, in this priority: rate, quantity, absences. */
    val reasons: List<ComparisonReason>,
) {
    companion object {
        private const val EPS = 1e-9

        /**
         * @param last last calendar month's bill, or null when it could not be computed.
         * @return null (hide the card) when last month is before the provider's start month, is missing,
         *   or both months are empty with nothing to say about quantity or absences.
         */
        fun compute(provider: ProviderEntity, current: MonthBill, last: MonthBill?): MonthComparison? {
            if (last == null) return null
            val startMonth = YearMonth.from(LocalDate.ofEpochDay(provider.startEpochDay))
            val lastMonth = YearMonth.of(last.yearMonth / 100, last.yearMonth % 100)
            if (lastMonth < startMonth) return null

            val deltaTotal = attendanceTotal(current) - attendanceTotal(last)
            val deltaQty = qty(current) - qty(last)
            val deltaAbs = absences(current) - absences(last)
            val quiet = abs(deltaQty) < EPS && abs(deltaAbs) < EPS
            if (attendanceTotal(current) == 0L && attendanceTotal(last) == 0L && quiet) return null

            val reasons = buildList {
                if (rateChanged(current, last)) add(ComparisonReason.RATE_CHANGED)
                // For PER_VISIT / MONTHLY_FIXED the quantity is visits or scheduled days, which would
                // confuse next to a unit label; those providers get absence reasons only.
                if (provider.billingMode == BillingMode.PER_UNIT) {
                    if (deltaQty > EPS) add(ComparisonReason.QTY_UP) else if (deltaQty < -EPS) add(ComparisonReason.QTY_DOWN)
                }
                if (deltaAbs > EPS) add(ComparisonReason.ABSENCES_UP) else if (deltaAbs < -EPS) add(ComparisonReason.ABSENCES_DOWN)
            }.take(2)
            return MonthComparison(last.yearMonth, deltaTotal, deltaQty, deltaAbs, reasons)
        }

        /** The bill's total before any "already given" deduction (negative line) or opening due (one-off). */
        private fun attendanceTotal(b: MonthBill): Long =
            b.totalPaise - b.lines.filter { it.kind == BillLineKind.ALREADY_GIVEN || it.kind == BillLineKind.OPENING_DUE }.sumOf { it.amountPaise }

        private fun qty(b: MonthBill): Double =
            b.lines.filter { it.kind == BillLineKind.RATE_SEGMENT }.sumOf { it.quantity }

        private fun absences(b: MonthBill): Double =
            b.lines.firstOrNull { it.kind == BillLineKind.ABSENCES }?.quantity ?: 0.0

        /** Any rate this month other than the one in force at the end of last month. */
        private fun rateChanged(current: MonthBill, last: MonthBill): Boolean {
            val lastFinal = last.lines.lastOrNull { it.kind == BillLineKind.RATE_SEGMENT }?.ratePaise ?: return false
            return current.lines.any { it.kind == BillLineKind.RATE_SEGMENT && it.ratePaise != lastFinal }
        }
    }
}
