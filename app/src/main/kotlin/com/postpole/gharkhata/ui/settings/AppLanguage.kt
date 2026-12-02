package com.postpole.gharkhata.ui.settings

import androidx.core.os.LocaleListCompat

/** In-app language choice. [analyticsValue] is the enum-only value logged on change. */
enum class AppLanguage(val analyticsValue: String, private val tag: String) {
    SYSTEM("system", ""),
    ENGLISH("en", "en"),
    HINDI("hi", "hi"),
    ;

    fun toLocaleList(): LocaleListCompat =
        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)

    companion object {
        /** Maps a stored locale list to a choice; empty or unknown tags fall back to [SYSTEM]. */
        fun fromLocales(locales: LocaleListCompat): AppLanguage {
            if (locales.isEmpty) return SYSTEM
            return fromTag(locales[0]?.language)
        }

        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it != SYSTEM && it.tag == tag } ?: SYSTEM
    }
}
