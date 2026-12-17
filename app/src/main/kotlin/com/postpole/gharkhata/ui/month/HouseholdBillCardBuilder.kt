package com.postpole.gharkhata.ui.month

import com.postpole.gharkhata.R
import com.postpole.gharkhata.domain.BillPersonalization
import com.postpole.gharkhata.ui.provider.labelRes
import java.time.YearMonth
import java.util.Locale

/** One provider's compact block on the household card. */
data class HouseholdCardBlock(
    val name: String,
    val typeLabel: String,
    val dueText: String,
    val paidStamp: String?,
)

/** Everything the household payday card prints, already formatted. Built by [HouseholdBillCardBuilder]. */
data class HouseholdBillCardData(
    val title: String,
    /** Header for pages after the first of a PDF. */
    val continuedTitle: String,
    val blocks: List<HouseholdCardBlock>,
    val grandTotal: String,
    val footer: String,
    val footerPlay: String,
    /** Pro personal greeting (first page) and footer (last page); null = none, layout unchanged. */
    val greeting: String? = null,
    val personalFooter: String? = null,
)

/**
 * Builds the data for the Pro household image / PDF: same providers, order and skip rules as
 * [HouseholdBillTextFormatter]. No Android types beyond string resources, so it is unit-testable.
 */
class HouseholdBillCardBuilder(private val strings: StringSource, private val locale: Locale = Locale.getDefault()) {

    private fun s(resId: Int, vararg args: Any) = strings.get(resId, args)

    /** Null when no provider has anything to share (the caller shows a Toast instead). */
    fun build(
        yearMonth: Int,
        items: List<HouseholdBillItem>,
        personal: BillPersonalization = BillPersonalization.NONE,
    ): HouseholdBillCardData? {
        val shown = HouseholdBillTextFormatter.included(items)
        if (shown.isEmpty()) return null
        val ym = YearMonth.of(yearMonth / 100, yearMonth % 100)
        val title = s(R.string.household_billtext_title, BillTextFormatter.monthLabel(ym, locale))
        return HouseholdBillCardData(
            title = title,
            continuedTitle = s(R.string.household_card_continued, title),
            blocks = shown.map { item ->
                HouseholdCardBlock(
                    name = item.provider.name,
                    typeLabel = s(item.provider.type.labelRes()),
                    dueText = BillTextFormatter.money(item.bill.duePaise),
                    paidStamp = item.settlement?.let {
                        s(R.string.bill_paid_stamp, BillTextFormatter.dateLabel(it.paidOnEpochDay, locale), BillTextFormatter.money(it.paidPaise))
                    },
                )
            },
            grandTotal = s(R.string.household_billtext_grand_due, BillTextFormatter.money(HouseholdBillTextFormatter.grandDuePaise(shown))),
            footer = s(R.string.billtext_footer),
            footerPlay = s(R.string.billtext_footer_play),
            greeting = personal.greeting,
            personalFooter = personal.footer,
        )
    }
}
