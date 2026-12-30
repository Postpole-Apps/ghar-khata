package com.postpole.gharkhata.analytics

/** Event and parameter names. Values mirror Firebase's standard names where one exists. */
object AnalyticsEvents {
    const val APP_OPEN = "app_open"
    const val FIRST_LAUNCH = "first_launch"
    const val SCREEN_VIEW = "screen_view"
    const val PRO_SCREEN_VIEW = "pro_screen_view"
    const val PURCHASE_STARTED = "purchase_started"
    const val PURCHASE = "purchase"
    const val PURCHASE_RESTORED = "purchase_restored"
    const val BACKUP_EXPORTED = "backup_exported"
    const val BACKUP_IMPORTED = "backup_imported"
    /** Param: reason (enum only). One per rejected restore; never message text, names, sizes or counts. */
    const val BACKUP_IMPORT_REJECTED = "backup_import_rejected"
    /** No params. One per successful undo of a restore. */
    const val BACKUP_RESTORE_UNDONE = "backup_restore_undone"
    const val PROVIDER_ADDED = "provider_added"
    const val PROVIDER_LIMIT_REACHED = "provider_limit_reached"
    /** Param: provider_type (enum only). One per real restore of an archived provider. */
    const val PROVIDER_RESTORED = "provider_restored"
    /** No params. One per successful removal of a rate change; never on a refused one. */
    const val RATE_CHANGE_REMOVED = "rate_change_removed"
    /** No params. Fires on Save only, and only when the order actually changed. */
    const val PROVIDERS_REORDERED = "providers_reordered"
    const val DAY_MARKED ="day_marked"
    const val DAY_MARK_UNDONE = "day_mark_undone"
    /** Param: range_bucket. One per apply of "I was away", never one per day. */
    const val AWAY_DAYS_MARKED = "away_days_marked"
    /** No params. One per undo of "I was away". */
    const val AWAY_DAYS_UNDONE = "away_days_undone"
    /** No params. One per "Mark all as usual" that cleared at least one mark. */
    const val TODAY_MARKED_ALL_USUAL = "today_marked_all_usual"
    /** Param: item_count (days reset). One per "Reset month to usual" that cleared at least one mark. */
    const val MONTH_RESET_TO_USUAL = "month_reset_to_usual"
    /** No params. One per undo of "Reset month to usual". */
    const val MONTH_RESET_UNDONE = "month_reset_undone"
    /** No params. One per saved copy made via Duplicate; never when the form is opened or discarded. */
    const val PROVIDER_DUPLICATED = "provider_duplicated"
    /** Param: item_count (providers settled). One per "Mark last month paid" that settled at least one. */
    const val LAST_MONTH_MARKED_PAID = "last_month_marked_paid"
    const val BILL_SHARED = "bill_shared"
    /** No params. Copy of the bill text to the clipboard; not a share milestone. */
    const val BILL_COPIED = "bill_copied"
    const val SETTLEMENT_SAVED = "settlement_saved"
    /** No params. One per save of an "already given" amount that inserts or changes the row (not Clear, not a no-op). */
    const val ALREADY_GIVEN_SAVED = "already_given_saved"
    const val PROVIDER_CALL_TAPPED = "provider_call_tapped"
    const val PROVIDER_WHATSAPP_TAPPED = "provider_whatsapp_tapped"

    // Automatic Pro prompts. Enum-only params: trigger, surface, method.
    const val PRO_PROMPT_SHOWN = "pro_prompt_shown"
    const val PRO_PROMPT_DISMISSED = "pro_prompt_dismissed"
    const val PRO_PROMPT_CTA_TAP = "pro_prompt_cta_tap"

    // Play In-App Review. Enum-only param: trigger (first_month_summary | first_settlement), see ReviewTriggers.
    const val REVIEW_PROMPT_REQUESTED = "review_prompt_requested"

    // Remove ads (ads-era). Pro keeps its own events above; these never fire for Pro and vice versa.
    const val REMOVE_ADS_PAYWALL_VIEW = "remove_ads_paywall_view"
    const val REMOVE_ADS_PURCHASE_START = "remove_ads_purchase_start"
    const val REMOVE_ADS_PURCHASE_SUCCESS = "remove_ads_purchase_success"
    const val REMOVE_ADS_PURCHASE_FAIL = "remove_ads_purchase_fail"
    const val AD_PAYWALL_ENTRY = "ad_paywall_entry"

    // Settings language picker. Enum-only param: language (system, en or hi).
    const val SETTINGS_LANGUAGE_CHANGED = "settings_language_changed"

    /** No params. One per successful launch of the Share Ghar Khata chooser from Settings. */
    const val APP_SHARED = "app_shared"

    /** No params. One per tap on the Settings "Rate Ghar Khata" row. */
    const val RATE_APP_TAPPED = "rate_app_tapped"

    /** No params. Once per Settings visit, the first time the "Notifications are off" row is on screen. */
    const val REMINDER_BLOCKED_HINT_SHOWN = "reminder_blocked_hint_shown"

    /** No params. One per tap on the "Notifications are off" row. */
    const val REMINDER_NOTIFICATION_SETTINGS_OPENED = "reminder_notification_settings_opened"

    /** Param: item_count (providers marked). One per successful save of yesterday's mark from the catch-up chip. */
    const val CATCH_UP_MARKED = "catch_up_marked"

    /** No params. One per dismissal of the catch-up chip for the day. */
    const val CATCH_UP_DISMISSED = "catch_up_dismissed"

    /** Param: status (`on` or `off`). One per successful switch of the Pro reminder; never the time. */
    const val REMINDER_TOGGLED = "reminder_toggled"
}

object AnalyticsParams {
    const val SCREEN_NAME = "screen_name"
    const val VALUE = "value"
    const val CURRENCY = "currency"
    const val ITEM_ID = "item_id"
    const val ITEM_COUNT = "item_count"
    /** Enum-only: text, text_all, image, pdf, whatsapp, image_all or pdf_all (the *_all ones are the household pack). */
    const val FORMAT = "format"
    const val PROVIDER_TYPE = "provider_type"
    const val STATUS = "status"

    /** Enum-only: d1_3, d4_7, d8_14 or d15_31. Never a count, date or id. */
    const val RANGE_BUCKET = "range_bucket"
    const val PRICE_MICROS = "price_micros"

    /** Enum-only entry point, see [AdPaywallSources]. Never free text. */
    const val SOURCE = "source"

    /** Enum-only auto Pro prompt trigger, see ProPromptTrigger. */
    const val TRIGGER = "trigger"

    /** Enum-only auto Pro prompt surface: `card` or `sheet`. */
    const val SURFACE = "surface"

    /** Enum-only dismissal method: `close`, `not_now` or `swipe`. */
    const val METHOD = "method"

    /** Enum-only failure reason, see [PurchaseFailReasons]. */
    const val REASON = "reason"

    /** Enum-only app language choice: `system`, `en` or `hi`. Never a locale tag or device language. */
    const val LANGUAGE = "language"
}

object ReviewTriggers {
    const val FIRST_MONTH_SUMMARY = "first_month_summary"
    const val FIRST_SETTLEMENT = "first_settlement"
}

object AdPaywallSources {
    const val SETTINGS_ROW = "settings_row"
}

object PurchaseFailReasons {
    const val CANCELED = "canceled"
    const val LAUNCH_FAILED = "launch_failed"
    const val BILLING_ERROR = "billing_error"
    const val ALREADY_OWNED = "already_owned"
}

/**
 * App-facing analytics + crash reporting seam. Backed by Firebase when the app has a
 * google-services.json, otherwise [NoOpAnalytics]. Never put personal data in params.
 */
interface Analytics {
    /** Values may be String, Long, Int, Double or Boolean. */
    fun logEvent(name: String, params: Map<String, Any> = emptyMap())

    fun setUserProperty(name: String, value: String?)

    fun logScreenView(screenName: String)

    /** Records a handled exception (Crashlytics non-fatal). */
    fun recordNonFatal(throwable: Throwable)
}

/** Used when Firebase isn't configured: every call is safe and does nothing. */
object NoOpAnalytics : Analytics {
    override fun logEvent(name: String, params: Map<String, Any>) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) = Unit
}
