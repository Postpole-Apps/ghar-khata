package com.postpole.gharkhata.ui.month

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Language of one bill share (text, image, PDF). Chosen on the Bill preview; never persisted, never changes the app language. */
enum class ShareLanguage(val tag: String) {
    ENGLISH("en"),
    HINDI("hi"),
    ;

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
        /** The option matching [locale]'s language; English when the app language is neither. */
        fun fromLocale(locale: Locale): ShareLanguage =
            entries.firstOrNull { it.tag == locale.language } ?: ENGLISH
    }
}

/** A context whose resources resolve in [locale], leaving [base] (and the app language) untouched. */
fun localizedContext(base: Context, locale: Locale): Context {
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    return base.createConfigurationContext(config)
}

/** String lookups in [locale], independent of the app language. */
fun localizedStrings(base: Context, locale: Locale): StringSource {
    val ctx = localizedContext(base, locale)
    return StringSource { id, args -> ctx.getString(id, *args) }
}
