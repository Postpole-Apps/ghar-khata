# Analytics events catalogue

One row per constant in `AnalyticsEvents` (`app/src/main/kotlin/com/postpole/gharkhata/analytics/Analytics.kt`).
Kept in sync by `AnalyticsEventsCatalogueTest`: every constant must appear exactly once in the first column
below, and no row may name an event that no longer exists. Policy context: `docs/policy-checklist.md`.

Parameters are names only (all values are enum-like or counts, never names, phone numbers, notes or amounts
of providers; purchase events carry the price of the Pro or Remove ads product). "Free / Pro" says which path
logs the event: **Both** = free and Pro users, **Pro** = only reachable once Pro is active, **Free** = free
users only. Add a row here in the same change as a new constant.

| Event | When it fires | Parameters | Free / Pro |
|---|---|---|---|
| `app_open` | Every app process start (`GharKhataApp`) | none | Both |
| `first_launch` | Once per install, first start | none | Both |
| `screen_view` | A navigation route is shown (`MainViewModel` via `logScreenView`; sent as Firebase's standard screen_view) | screen_name | Both |
| `pro_screen_view` | The Pro sheet is shown | trigger (only when opened from an automatic prompt) | Both |
| `purchase_started` | Pro purchase flow launched | item_id, price_micros, value, currency, trigger (auto prompt only) | Free |
| `purchase` | Pro purchase completed in the purchase flow | item_id, price_micros, value, currency, trigger (auto prompt only) | Free |
| `purchase_restored` | Pro found already owned on a billing refresh | item_id, price_micros, value, currency | Both |
| `backup_exported` | A JSON backup was written (not CSV) | format, item_count | Both |
| `backup_imported` | A backup restore succeeded | item_count | Both |
| `backup_import_rejected` | A restore file was rejected | reason | Both |
| `backup_restore_undone` | A restore was successfully undone | none | Both |
| `provider_added` | A new provider was saved (also on Duplicate) | provider_type | Both |
| `provider_limit_reached` | Add, Duplicate or Restore blocked by the free active-provider limit | none | Free |
| `provider_restored` | An archived provider was restored | provider_type | Both |
| `rate_change_removed` | A rate change was removed (not when refused) | none | Both |
| `providers_reordered` | Order saved and actually changed | none | Both |
| `day_marked` | A day mark was saved (Today, catch-up chip, month screen) | status | Both |
| `day_mark_undone` | A mark was undone, or marks restored after "Mark all as usual" undo | status | Both |
| `away_days_marked` | "I was away" applied (one per apply) | range_bucket | Both |
| `away_days_undone` | "I was away" undone | none | Both |
| `today_marked_all_usual` | "Mark all as usual" cleared at least one mark | none | Both |
| `month_reset_to_usual` | "Reset month to usual" cleared at least one mark | item_count | Both |
| `month_reset_undone` | "Reset month to usual" undone | none | Both |
| `provider_duplicated` | A copy made with Duplicate was saved | none | Both |
| `last_month_marked_paid` | "Mark last month paid" settled at least one provider | item_count | Both |
| `bill_shared` | A bill share was launched (text, image, PDF, WhatsApp, household pack, year summary) | format, item_count (year summary only) | Both (image and PDF are Pro) |
| `bill_copied` | Bill text copied to the clipboard | none | Both |
| `settlement_saved` | A settlement was saved (bill screen, or "Mark last month paid") | status | Both |
| `already_given_saved` | An "already given" amount was inserted or changed | none | Both |
| `provider_call_tapped` | Call button tapped on a provider | provider_type | Both |
| `provider_whatsapp_tapped` | WhatsApp button tapped on a provider | provider_type | Both |
| `pro_prompt_shown` | An automatic Pro prompt (card or sheet) was shown | trigger, surface | Free |
| `pro_prompt_dismissed` | An automatic Pro prompt was dismissed | trigger, surface, method | Free |
| `pro_prompt_cta_tap` | The CTA of an automatic Pro prompt was tapped | trigger, surface | Free |
| `review_prompt_requested` | Play In-App Review was requested | trigger | Both |
| `remove_ads_paywall_view` | The Remove ads offer was shown (once per view) | none | Free |
| `remove_ads_purchase_start` | Remove ads purchase flow launched | item_id, price_micros, value, currency | Free |
| `remove_ads_purchase_success` | Remove ads purchase completed in the purchase flow | item_id, price_micros, value, currency | Free |
| `remove_ads_purchase_fail` | Remove ads purchase failed to launch | item_id, price_micros, value, currency, reason | Free |
| `ad_paywall_entry` | Remove ads opened from the Settings row | source | Free |
| `settings_language_changed` | App language changed in Settings | language | Both |
| `app_shared` | The Share Ghar Khata chooser was launched from Settings | none | Both |
| `rate_app_tapped` | The Settings "Rate Ghar Khata" row was tapped | none | Both |
| `reminder_blocked_hint_shown` | The "Notifications are off" row was first shown in a Settings visit | none | Pro |
| `reminder_notification_settings_opened` | The "Notifications are off" row was tapped | none | Pro |
| `catch_up_marked` | Yesterday's mark saved from the catch-up chip | item_count | Both |
| `catch_up_dismissed` | The catch-up chip was dismissed for the day | none | Both |
| `reminder_toggled` | The Pro reminder was switched on or off (never the time) | status | Pro |
