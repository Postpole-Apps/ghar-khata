package com.postpole.gharkhata.domain

/**
 * Crash-safe parsing and range checks for typed numbers (quantity, rate, amount). Nothing here throws:
 * invalid text, negatives, zero where not allowed and out-of-range values all come back as null.
 * Both "." and "," are accepted as the decimal separator ("1,5" is 1.5).
 */
object NumberInput {
    /** Largest quantity accepted in any quantity field. */
    const val MAX_QTY = 999.0

    /** Largest rate / amount in whole rupees (9,99,99,999). */
    const val MAX_RUPEES = 99_999_999L

    /** [MAX_RUPEES] in paise. */
    const val MAX_PAISE = MAX_RUPEES * 100

    private val DECIMAL = Regex("""\d+(\.\d+)?""")

    /** Longest digit string we try to convert; anything longer is out of range anyway. */
    private const val MAX_LENGTH = 15

    /** A quantity in (0, [MAX_QTY]]; null when blank, non-numeric, negative, zero or too large. */
    fun parseQuantity(text: String): Double? {
        val s = text.trim().replace(',', '.')
        if (s.length > MAX_LENGTH || !DECIMAL.matches(s)) return null
        val v = s.toDoubleOrNull() ?: return null
        return v.takeIf { it > 0.0 && it <= MAX_QTY }
    }

    /**
     * An amount in paise within 0..[MAX_PAISE]; null when blank, invalid, negative or too large.
     * Zero is returned as 0 so callers decide whether it is allowed.
     */
    fun parseAmountPaise(text: String): Long? {
        val paise = Money.parse(text) ?: return null
        return paise.takeIf { it in 0..MAX_PAISE }
    }
}
