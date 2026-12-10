package com.postpole.gharkhata.domain

/** Validation of typed numbers. Never throws; null means invalid (negative, zero, too big, not a number). */
object NumberInput {
    const val MAX_QTY = 999.0
    const val MAX_AMOUNT_PAISE = 999_99_999L * 100 + 99

    /**
     * Maps any Unicode decimal digit (Devanagari, Arabic-Indic, ...) to its Western digit and the Arabic
     * decimal/thousands separators to '.' and ',', so typed input parses the same in every locale.
     */
    fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            when {
                c == '٫' -> sb.append('.')
                c == '٬' -> sb.append(',')
                Character.isDigit(c) -> {
                    val d = Character.digit(c, 10)
                    sb.append(if (d >= 0) ('0' + d) else c)
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private val QTY = Regex("""\d{1,6}([.,]\d{1,6})?""")

    /** A quantity in (0, 999]; accepts "." or "," as the decimal separator. */
    fun parseQty(text: String): Double? {
        val s = normalize(text).trim()
        if (!QTY.matches(s)) return null
        val v = s.replace(',', '.').toDoubleOrNull() ?: return null
        return v.takeIf { it > 0.0 && it <= MAX_QTY }
    }

    /** An amount in paise in (0, 9,99,99,999 rupees]. */
    fun parseAmountPaise(text: String): Long? =
        Money.parse(text)?.takeIf { it > 0 && it <= MAX_AMOUNT_PAISE }

    /** Like [parseAmountPaise] but zero is allowed (blank-able fields such as an opening due). */
    fun parseAmountPaiseOrZero(text: String): Long? =
        Money.parse(text)?.takeIf { it in 0..MAX_AMOUNT_PAISE }
}
