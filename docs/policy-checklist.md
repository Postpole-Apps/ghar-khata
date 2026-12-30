# Data Safety and privacy consistency checklist

Spec: `docs/backlog/next-6b.md` (spec 6), issue #189. **Docs only.** Nothing in source, manifest, billing, Room
schema, backup format or workflows was changed. Every row below was read from the files named in it, at the
commit this file was added in (`versionName 1.0.2`, `versionCode 3`, SDK versions from `gradle/libs.versions.toml`).

Compare this file with the Play Console Data safety form and the privacy policy page before each release.
Line numbers drift; search the quoted symbol if a number is off.
Every GA4 event, when it fires and its parameters: `docs/analytics-events.md` (kept in sync by a unit test).

Legend: **Shared** = sent to a third party (Google SDKs count as the SDK provider acting as a service provider or
as an independent party; the Play form wording decides, see section 3).

## 1. Facts to confirm (from the issue)

| Check | Result | Source |
|---|---|---|
| AD_ID permission declared | Yes | `app/src/main/AndroidManifest.xml:11` |
| Ad ID collection stays ON | Yes. No `setAnalyticsCollectionEnabled`, no `google_analytics_adid_collection_enabled=false`, no `AdvertisingIdClient` use anywhere in `app/src` | grep of `app/src` |
| No `tools:node="remove"` on AD_ID / ADSERVICES | Confirmed. The only `tools:node="remove"` is the WorkManager initializer entry (not a permission); the other two matches are comments saying not to add it | manifest lines 7, 25, 84 |
| UMP consent gates ads | Yes. `MainActivity.onCreate` calls `ads.gatherConsent`; `MobileAds.initialize` runs only after `canRequestAds()` is true; withdrawal in Privacy options re-gates via `applyConsent` | `MainActivity.kt:62-63`, `ads/AdsManager.kt:109-125,136`, `ads/ConsentManager.kt:30-72` |
| Privacy options entry point | Settings row shown only when UMP says REQUIRED | `ads/ConsentManager.kt:75-97`, `ui/settings/SettingsScreen.kt:616-620` |
| `allowBackup="false"` | Yes (applies to Android 11 and lower, no Auto Backup) | manifest line 17 |
| `data_extraction_rules.xml` | Excludes `root`, `file`, `database`, `sharedpref`, `external` from both `cloud-backup` and `device-transfer` (Android 12+). So the Room DB and DataStore are not copied by cloud backup or device transfer | `app/src/main/res/xml/data_extraction_rules.xml` |
| Backup file created only by the user | Yes. JSON via `ActivityResultContracts.CreateDocument` (Storage Access Framework, user picks the location); CSV likewise (Pro). Restore via `OpenDocument`. No scheduled or automatic export found. No storage permission declared | `ui/settings/SettingsScreen.kt:160-166,229-231`, `data/BackupRepository.kt:59` |
| No user data to a server of ours | Yes. No own backend, no accounts, no custom HTTP client. Network use is only by Google SDKs (section 2) and user-initiated `wa.me` / share intents | all of `app/src/main/kotlin` (only `https://` literals are `wa.me` links, `BillTextFormatter.kt:159-164`) |
| In-app privacy link | Settings > Privacy policy opens `privacy_policy_url` = `https://pocket-ledger-postpole.web.app/gharkhata/privacy-ads/` | `res/values/app_config.xml:4`, `SettingsScreen.kt:250-251` |

## 2. Inventory: SDKs, permissions and data flows

"Optional" = the user can avoid it inside the app. "Encrypted/deletable" is about what we can verify from code.

### 2a. Permissions and manifest components

| # | Item | What / why | Shared | Optional | Encrypted / deletable | Source |
|---|---|---|---|---|---|---|
| P1 | `INTERNET` | Needed by Firebase, Mobile Ads, UMP, Play Billing, Play review/update | n/a | No | n/a | manifest:10 |
| P2 | `com.google.android.gms.permission.AD_ID` | Lets Firebase Analytics and the Ads SDK read the Advertising ID (Google Ads attribution, ads) | Yes, to Google | Users can reset or delete their Ad ID in Android settings | Handled by Google | manifest:11 |
| P3 | `POST_NOTIFICATIONS` | Local daily reminder (Pro). Runtime prompt on Android 13+ | No (local) | Yes, user chooses; app works without | Local only | manifest:13, `SettingsScreen.kt:185`, `reminder/ReminderWorker.kt` |
| P4 | AdMob `APPLICATION_ID` meta-data | Identifies the ad app | n/a | Not removed in the ad-free build | n/a | manifest:26-28 |
| P5 | `MobileAdsInitProvider` enabled via `${mobileAdsInitEnabled}` | Ad-free build (`-PadsShipping=false`) disables SDK auto-init | n/a | Build-time | n/a | manifest:31-36, `build.gradle.kts:75` |
| P6 | Today widget receiver (Glance), exported | Shows today's marks on the home screen; no extra permission | No (local) | Yes, user adds it | Local | manifest:59-73, `widget/` |
| P7 | `FileProvider` (not exported) over `cache/shared/` | One shared bill image/PDF at a time, handed to the share sheet the user picks; no storage permission | Only to the app the user picks | Yes (user-initiated) | Cache file, unencrypted, trimmed to the 8 newest (`BillCardBuilder.kt:159-161`); cleared on uninstall or by the OS | manifest:88-96, `res/xml/file_paths.xml` |
| P8 | Other intents | `ACTION_DIAL` (no call permission), `ACTION_SEND`/`ACTION_SENDTO` (feedback and share), `https://wa.me/<number>` (plain chat) | Phone number or bill text goes to the app the user chooses, only after a tap | Yes | n/a | `ui/month/DialIntent.kt:25-30`, `SafeLauncher.kt:56`, `SettingsScreen.kt:266,873`, `BillTextFormatter.kt:159-164` |

### 2b. SDKs (`app/build.gradle.kts:165-200`, versions in `gradle/libs.versions.toml`)

| # | SDK | Data / why | Shared | Optional | Encrypted / deletable | Source |
|---|---|---|---|---|---|---|
| S1 | Firebase Analytics (GA4), BoM 34.5.0 | App events with enum-only params (screen views, day marked, bill shared, purchase events, backup counts, etc.), plus automatic data: app instance ID, Ad ID (via AD_ID), device/OS, country/IP-derived region, app version, session info. Purpose: analytics and Google Ads attribution. Only active when `app/google-services.json` exists | Yes, to Google | No in-app opt-out (see D1) | Google-side, in transit TLS. Deletable by user only via Google (reset app instance ID on uninstall) | `analytics/Analytics.kt` (event list), `analytics/FirebaseAnalyticsImpl.kt`, `build.gradle.kts:147-159,194` |
| S2 | Firebase Crashlytics | Crash traces, non-fatal exceptions (`recordNonFatal`), device state, installation ID. Purpose: stability | Yes, to Google | No in-app opt-out (see D1) | Google-side, TLS | `FirebaseAnalyticsImpl.kt:29-31`, `analytics/CrashSafety.kt:48`, `build.gradle.kts:195` |
| S3 | Firebase Remote Config | Fetches ad and Pro-prompt settings keys; sends the app instance ID / device info with the fetch | Yes, to Google | No | Google-side | `ads/AdsSettings.kt:80-105`, `pro/ProPromptSettingsSource.kt:26-35` |
| S4 | Google Mobile Ads SDK 24.6.0 | Banner and interstitial ads: Ad ID, IP, device info, ad interaction. Purpose: advertising. Max content rating PG; child-directed and under-age tags left UNSPECIFIED | Yes, to Google and its ad partners | Yes in EEA/UK via UMP; hidden by Remove ads or Pro; never initialised in the ad-free build | Google-side | `ads/AdsManager.kt:116-126`, `build.gradle.kts:197` |
| S5 | UMP (User Messaging Platform) 3.2.0 | Consent form and stored consent state (stored in app SharedPreferences by the SDK) | Yes, to Google (consent request) | n/a (it is the control) | Consent can be changed in Privacy options | `ads/ConsentManager.kt`, `build.gradle.kts:198` |
| S6 | Play Billing 9.1.0 | One-time products (Pro, Remove ads) purchase state, queried on each launch. Purchase events logged to GA4 with item id, price micros, value, currency | Yes, with Google Play | No for purchases (user-initiated); free use without | Google Play account | `billing/BillingRepository.kt:188-295`, `build.gradle.kts:192` |
| S7 | Play In-App Review 2.0.2 | Play shows its own review sheet; app logs enum-only `review_prompt_requested` | Google Play | Yes (user can dismiss) | Google Play | `review/ReviewPolicy.kt:91,127` |
| S8 | Play In-App Update 2.1.0 | Checks Play for updates, flexible-update prompt; errors go to Crashlytics | Google Play | Yes (dismiss) | n/a | `update/InAppUpdate.kt`, `MainActivity.kt:64-67` |
| S9 | Room, DataStore, WorkManager, Glance | Local only | No | n/a | See 2c | `build.gradle.kts:166-192` |

### 2c. Data stored on the device and flows

| # | Data | Where | Why | Shared | Optional | Encrypted / deletable | Source |
|---|---|---|---|---|---|---|---|
| D1 | Providers: name, type, rates, schedule, **phone**, **note**; day marks; settlements; adjustments; inactive periods | Room DB in app-private storage | Core function | No | Phone and note are optional fields | **Not encrypted** by the app (relies on Android app sandbox / device encryption). Deleted on uninstall or "clear data"; per-provider delete/archive in app | `data/ProviderEntity.kt:12-33`, `data/AppDatabase.kt` |
| D2 | Settings, Pro/entitlement cache, ad frequency counters, reminder time | DataStore in app-private storage | Preferences, caps | No | n/a | Not encrypted; deleted on uninstall. Pro is re-verified with Play each launch | `data/SettingsRepository.kt`, `ads/AdsManager.kt:90-105` |
| D3 | User backup file (JSON, includes phone and notes, unencrypted plain text) | User-chosen location (SAF) | User backup/restore | Not by us. If the user picks Drive or another cloud provider, that provider receives it | Yes, only when user taps Back up | Not encrypted. Deletable by the user wherever they saved it | `SettingsScreen.kt:229`, `BackupRepository.kt:59-90,340-357` |
| D4 | CSV export (Pro) | User-chosen location | Export | As D3 | Yes | Not encrypted | `SettingsScreen.kt:163,231`, `BackupRepository.kt:131` |
| D5 | Restore-undo copy of the previous data | `cache/restore-undo/`, 24 h TTL | Undo a restore | No | Created automatically on a restore | Not encrypted; expires after 24 h; excluded from backup/transfer; OS may clear | `data/RestoreUndoStore.kt:14-20` |
| D6 | Shared bill image/PDF | `cache/shared/` | Share sheet | Only to chosen app | Yes | See P7 | `ui/month/BillCardBuilder.kt:159-177` |
| D7 | Reminder notification | Local WorkManager notification | Reminder (Pro) | No | Yes | n/a | `reminder/ReminderWorker.kt` |
| D8 | Clipboard copy of bill text | System clipboard | "Copy" button | Other apps can read the clipboard | Yes, tap only | n/a | `ui/month/BillPreviewScreen.kt:222-226` |

Analytics params are documented in code as enum-only; none of the events in `analytics/Analytics.kt` carries
provider names, phone numbers, notes or bill amounts (purchase events carry price for the Pro or Remove ads
product only). `setUserProperty` exists on the interface but has **no call sites** in `app/src/main`.

## 3. Mapping to Play Data safety answers

Suggested answers implied by section 2. The owner makes the final call in Play Console.

| Play data type | Collected | Shared | Purpose | Optional | Rows |
|---|---|---|---|---|---|
| Device or other IDs (Advertising ID, app instance ID, Crashlytics installation ID) | Yes | Yes | Analytics, Advertising or marketing, Fraud prevention/security/compliance (ads SDK), App functionality (Remote Config) | Not optional for analytics/crash; ads consent optional where UMP applies | P2, S1-S5 |
| App activity: app interactions (events, screen views) | Yes | Yes (Google) | Analytics | No | S1 |
| App info and performance: crash logs, diagnostics | Yes | Yes (Google) | Analytics (stability) | No | S2 |
| Approximate location (derived from IP by Google SDKs, not GPS) | Yes (SDK-derived) | Yes | Analytics, Advertising | No | S1, S4 |
| Purchase history | Handled by Google Play; GA4 gets purchase events | Yes (Google) | Analytics, App functionality | n/a | S6 |
| Device or other IDs / app info for ads (IP, device model, OS, ad interactions) | Yes | Yes | Advertising | Via UMP where required | S4 |
| Personal info (name, phone, notes of providers), financial figures | **No, not collected.** Stays on the device or in the user's own file; not transmitted to us or any SDK | n/a | n/a | n/a | D1, D3, D4 |
| Files and docs, Contacts, Photos | Not collected | n/a | n/a | n/a | no permission declared |

Other form answers that follow:

- **Data encrypted in transit:** Yes (Google SDKs use TLS). There is no own server.
- **Users can request deletion:** The app has no account and no server data of ours; local data is deleted by
  uninstall or clearing storage. For GA4 / Crashlytics data the owner should state the Google process in the policy.
- **Data safety "all data processed ephemerally / optional":** do not claim optional for analytics (D1 below).
- **Ads:** "Contains ads" = Yes. Advertising ID declaration in App content = Yes (Ads purpose).
- **Target audience:** adults. The ads code sets no child-directed tag (`AdsManager.kt:121-122`), consistent with that.

## 4. Check in Play Console (owner)

- [ ] Data safety form: "Collects data" = Yes; "Shares data" = Yes. Declare the rows in section 3, including Advertising ID (Analytics, Advertising).
- [ ] Data safety: do **not** declare provider names, phones, notes, financial info as collected (D1).
- [ ] App content > Advertising ID: declared, uses = Advertising and Analytics. Matches AD_ID in manifest.
- [ ] App content > Ads: "Contains ads" = Yes (default ads build). If you ever ship `-PadsShipping=false`, AD_ID, AdMob app id and the Ads SDK stay in the app (D3), so keep the declarations.
- [ ] Privacy policy URL in Play listing equals `privacy_policy_url` in `app_config.xml`, and the page is live and publicly reachable (not a PDF, no login).
- [ ] The policy page names: GA4, Crashlytics, Remote Config, AdMob and UMP, Advertising ID, Play Billing; says no data is sent to our servers; explains backup files are created by the user and not encrypted; covers deletion.
- [ ] The notifications row: POST_NOTIFICATIONS has no Play declaration, but listing copy must not promise anything beyond a local reminder.
- [ ] Target audience and content: not designed for children; matches the ad tags.
- [ ] Release the Data safety form changes before, or together with, the app version that changes behaviour.
- [ ] Re-read this file whenever a dependency or permission is added.

## 5. Needs owner decision

Nothing below was changed in this PR. Items needing a manifest, permission or code change should become their own issue.

| # | Finding | File and line | Why it matters |
|---|---|---|---|
| D1 | **Analytics and Crashlytics have no in-app opt-out and are not gated by UMP.** Collection starts as soon as `google-services.json` is present; UMP gates only the Mobile Ads SDK. There is no `setAnalyticsCollectionEnabled`, `setCrashlyticsCollectionEnabled`, or `setConsent` call. In the EEA/UK, Firebase can read the UMP/TCF string, but that is SDK behaviour, not something this app enforces or tests. | `analytics/FirebaseAnalyticsImpl.kt:14-31,48-56`; `ads/ConsentManager.kt` (consent used only for ads) | Data safety must not mark analytics "optional". The in-app Privacy options text says "ad and data consent choices" (`res/values/strings.xml:31`); confirm that wording is accurate. Decide whether to add consent-gated collection (would be a code change, separate issue). |
| D2 | **Remote Config is fetched regardless of UMP consent and in the Pro-prompt path even when ads are not shipping.** Only the ads fetch is guarded by `adsShipping`. | `ads/AdsSettings.kt:100`; `ads/AdsManager.kt:94-96`; `pro/ProPromptSettingsSource.kt:35` | Add Remote Config / app instance ID to the policy page and Data safety (section 3). |
| D3 | **Ad-free fallback build still ships AD_ID, the AdMob app id and the Ads/UMP libraries.** Only auto-init is disabled. | `AndroidManifest.xml:11,26-28,31-36`; `build.gradle.kts:196-198` | Data safety answers must stay as in the ads build (Ad ID). That matches the CLAUDE.md rule, but the in-app wording "no ad-related copy" and "No ads" must not be read as "no ad SDK data". |
| D4 | **Privacy page URL slug is `privacy-ads`.** Not verified here (out of repo, and this task has no network check). If that page covers ads only, it might not describe GA4, Crashlytics and backup files. | `app/src/main/res/values/app_config.xml:4` | The policy URL must match all behaviour listed in section 2. Owner should open the page and compare with section 4. |
| D5 | **Backup, CSV and restore-undo files are plain, unencrypted text containing provider phone numbers and notes.** User-created, so not "collection", but the policy and the backup screen should say a backup file holds personal details and is not encrypted. Auto-backup is off, so the only copies are ones the user makes. | `data/BackupRepository.kt:340-357`; `data/RestoreUndoStore.kt:14-20` | Wording only; no behaviour mismatch found. A format change (encryption) is out of scope and would touch the backup format. |
| D6 | **Cached bill share files and the restore-undo copy are not deleted on app exit.** Share files keep the newest 8 until the next share; the undo copy expires on next read after 24 h (deleted lazily by `savedAtMillis`). | `ui/month/BillCardBuilder.kt:161`; `data/RestoreUndoStore.kt:58-72` | Policy should not claim data is removed immediately. They are in `cacheDir`, private to the app and excluded from backup. |
| D7 | **Mobile Ads content-rating tag source is Remote Config.** The Remote Config key `ads_max_content_rating` defaults to PG, but Google can change it remotely; child-directed and under-age flags are intentionally UNSPECIFIED. | `ads/AdsManager.kt:116-122`, `ads/AdsSettings.kt:26,43,123` | Confirm with the Play target-audience answers (adults only). |

No mismatch was found for: AD_ID permission and Ad ID collection (ON), absence of `tools:node="remove"` on
permissions, UMP gating of the Ads SDK, `allowBackup="false"` together with `data_extraction_rules.xml`, the
user-only backup file, or absence of servers of ours.
