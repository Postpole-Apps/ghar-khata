package com.postpole.gharkhata.analytics

import com.postpole.gharkhata.data.BackupRejectReason
import com.postpole.gharkhata.data.DayStatus
import com.postpole.gharkhata.data.ProviderType
import org.junit.Assert.fail

/**
 * Shared privacy rules for analytics, used by [AnalyticsPrivacyTest] and by view model tests that
 * record events with a fake [Analytics]. Policy: docs/policy-checklist.md (no personal data in GA4).
 */
object AnalyticsPrivacy {
    /** Firebase limit for event and parameter names. */
    const val MAX_NAME_LENGTH = 40

    val SNAKE_CASE = Regex("^[a-z][a-z0-9]*(_[a-z0-9]+)*$")

    val BANNED_WORDS = listOf("name", "phone", "mobile", "note", "email", "amount", "rate", "address", "contact")

    /**
     * Known, reviewed exceptions to [BANNED_WORDS]. None carries personal data:
     *  - `rate_change_removed`: no params, just a count of removals (kept: renaming would split GA4 history).
     *  - `rate_app_tapped`: no params; "rate" means rating the app on Play, not a price rate.
     *  - `screen_name`: Firebase's standard key; the value is a fixed route id, never user text.
     */
    val BANNED_WORD_EXCEPTIONS = setOf(
        AnalyticsEvents.RATE_CHANGE_REMOVED, AnalyticsEvents.RATE_APP_TAPPED, AnalyticsParams.SCREEN_NAME,
    )

    /** Fixed allowlist of string values per param key. Keys not listed here must carry numbers or booleans. */
    val ALLOWED_STRINGS: Map<String, Set<String>> = mapOf(
        AnalyticsParams.STATUS to DayStatus.entries.map { it.name }.toSet() + setOf("short", "full", "on", "off"),
        AnalyticsParams.PROVIDER_TYPE to ProviderType.entries.map { it.name }.toSet(),
        AnalyticsParams.FORMAT to setOf(
            "text", "text_all", "image", "image_all", "pdf", "pdf_all", "whatsapp", "year_text",
        ),
        AnalyticsParams.REASON to BackupRejectReason.entries.map { it.analytics }.toSet(),
        AnalyticsParams.RANGE_BUCKET to setOf("d1_3", "d4_7", "d8_14", "d15_31"),
        AnalyticsParams.SOURCE to setOf(AdPaywallSources.SETTINGS_ROW),
        AnalyticsParams.LANGUAGE to setOf("system", "en", "hi"),
    )

    fun bannedWordIn(name: String): String? =
        if (name in BANNED_WORD_EXCEPTIONS) null else BANNED_WORDS.firstOrNull { name.contains(it) }

    /** Throws an AssertionError if any param key or value could carry personal or free text. */
    fun assertPrivate(event: String, params: Map<String, Any>) {
        params.forEach { (key, value) ->
            when (value) {
                is Boolean, is Int, is Long, is Double, is Float -> Unit
                is String -> {
                    val allowed = ALLOWED_STRINGS[key]
                    if (allowed == null) {
                        fail("Event '$event' param '$key' is a String but has no allowlist: '$value'")
                    } else if (value !in allowed) {
                        fail("Event '$event' param '$key' has non-enumerated value '$value'")
                    }
                }
                else -> fail("Event '$event' param '$key' has unsupported type ${value::class.simpleName}")
            }
        }
    }

    fun assertAllPrivate(recorded: List<Pair<String, Map<String, Any>>>) =
        recorded.forEach { (event, params) -> assertPrivate(event, params) }
}
