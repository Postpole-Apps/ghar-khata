package com.postpole.gharkhata.ui.month

import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.DayMarkEntity
import com.postpole.gharkhata.data.MonthSettlementEntity
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.domain.BillPersonalization
import com.postpole.gharkhata.domain.MonthBill
import java.time.YearMonth
import java.util.Locale

/** One provider's computed bill for the shared month (callers run `BillCalculator`). */
class HouseholdBillItem(
    val provider: ProviderEntity,
    val bill: MonthBill,
    val settlement: MonthSettlementEntity?,
    val marks: List<DayMarkEntity> = emptyList(),
)

/**
 * Builds one plain-text message with every provider's bill for a month ("payday pack"). No Android types
 * beyond string resources, so it is unit-testable.
 */
class HouseholdBillTextFormatter(private val strings: StringSource, private val locale: Locale = Locale.getDefault()) {

    private val single = BillTextFormatter(strings, locale)

    private fun s(resId: Int, vararg args: Any) = strings.get(resId, args)

    /** Null when no provider has anything to share, so the caller can show a Toast instead of the sharer. */
    fun format(
        yearMonth: Int,
        items: List<HouseholdBillItem>,
        personal: BillPersonalization = BillPersonalization.NONE,
    ): String? {
        val shown = included(items)
        if (shown.isEmpty()) return null
        val ym = YearMonth.of(yearMonth / 100, yearMonth % 100)
        return buildString {
            personal.greeting?.let {
                appendLine(it)
                appendLine()
            }
            appendLine(s(R.string.household_billtext_title, BillTextFormatter.monthLabel(ym, locale)))
            appendLine()
            for (item in shown) {
                appendLine(single.format(item.provider, item.bill, item.settlement, includeFooter = false, marks = item.marks))
                appendLine()
            }
            appendLine(s(R.string.household_billtext_grand_due, BillTextFormatter.money(grandDuePaise(shown))))
            appendLine()
            appendLine(s(R.string.billtext_footer))
            append(s(R.string.billtext_footer_play))
            personal.footer?.let {
                appendLine()
                appendLine()
                append(it)
            }
        }
    }

    companion object {
        /** Providers with nothing to bill that month (no total, no carry, no payment) are left out. */
        internal fun included(items: List<HouseholdBillItem>) =
            items.filter { it.bill.totalPaise != 0L || it.bill.previousBalancePaise != 0L || it.settlement != null }
                .sortedWith(compareBy({ it.provider.sortOrder }, { it.provider.id }))

        /** Sum over providers of what is still owed: the bill's due minus what was paid that month. */
        internal fun grandDuePaise(items: List<HouseholdBillItem>): Long =
            items.sumOf { it.bill.duePaise - (it.settlement?.paidPaise ?: 0L) }
    }
}
