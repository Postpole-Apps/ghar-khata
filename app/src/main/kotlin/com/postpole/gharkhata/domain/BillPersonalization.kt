package com.postpole.gharkhata.domain

/**
 * The Pro personal greeting and footer printed on shared bills. [NONE] (and any blank value) prints nothing,
 * so output for free users is unchanged. Never part of the backup.
 */
data class BillPersonalization(val greeting: String? = null, val footer: String? = null) {

    companion object {
        const val GREETING_MAX = 60
        const val FOOTER_MAX = 80

        val NONE = BillPersonalization()

        /** Single-line, trimmed, capped at [max]; null when blank. */
        fun clean(raw: String?, max: Int): String? =
            raw.orEmpty().replace(Regex("\\s+"), " ").trim().take(max).trimEnd().ifEmpty { null }

        /** The values to print: only Pro users get them. */
        fun of(isPro: Boolean, greeting: String?, footer: String?): BillPersonalization =
            if (!isPro) NONE else BillPersonalization(clean(greeting, GREETING_MAX), clean(footer, FOOTER_MAX))
    }
}
