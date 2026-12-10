package com.postpole.gharkhata.domain

/** Validation of typed numbers. Never throws; null means invalid (negative, zero, too big, not a number). */
object NumberInput {
    const val MAX_QTY = 999.0
    const val MAX_AMOUNT_PAISE = 999_99_999L * 100 + 99

    private val QTY = Regex("""\d{1,6}([.,]\d{1,6})?""")

    /** A quantity in (0, 999]; accepts "." or "," as the decimal separator. */
    fun parseQty(text: String): Double? {
        val s = ascii(text).trim()
        if (!QTY.matches(s)) return null
        val v = s.replace(',', '.').toDoubleOrNull() ?: return null
        return v.takeIf { it > 0.0 && it <= MAX_QTY }
    }

    /**
     * Maps native digits (Devanagari, Arabic-Indic, ...) to Western digits and Arabic decimal/thousands
     * separators to '.' and ',', so input typed on any keyboard parses the same. Locale-independent.
     */
    fun ascii(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            when {
                c == '٫' -> sb.append('.')
                c == '٬' -> sb.append(',')
                c.code > 127 && Character.isDigit(c) -> {
                    val d = Character.digit(c, 10)
                    sb.append(if (d >= 0) ('0' + d) else c)
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** An amount in paise in (0, 9,99,99,999 rupees]. */
    fun parseAmountPaise(text: String): Long? =
        Money.parse(text)?.takeIf { it > 0 && it <= MAX_AMOUNT_PAISE }

    /** Like [parseAmountPaise] but zero is allowed (blank-able fields such as an opening due). */
    fun parseAmountPaiseOrZero(text: String): Long? =
        Money.parse(text)?.takeIf { it in 0..MAX_AMOUNT_PAISE }
}
