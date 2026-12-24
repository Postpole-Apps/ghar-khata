# Release checklist and R8 audit

Spec: `docs/backlog/next-6c.md` (spec 6), issue #206. **Docs only.** No source, build config, version, signing,
workflow, Room schema or backup format change. Audited at `versionName 1.0.2`, `versionCode 3`.

## 1. `assembleRelease` result

Command: `./gradlew assembleRelease` from the repo root, no keystore variables, no secrets, no `google-services.json`.

| Item | Result |
|---|---|
| Build | `BUILD SUCCESSFUL`. `minifyReleaseWithR8` ran; output is `app-release-unsigned.apk` (unsigned because no signing variables) |
| R8 warnings or errors | None printed. No `missing_rules.txt` was produced in `app/build/outputs/mapping/release/`, so R8 found no missing classes |
| Other output | Kotlin deprecation warnings (`hiltViewModel` package move, `LocalLifecycleOwner`, `Icons.Outlined.Chat`, one annotation-target notice) and "Unable to strip libandroidx.graphics.path.so, libdatastore_shared_counter.so". None come from R8 and none affect runtime |
| Crashlytics mapping upload | Not exercised here: the Firebase plugins apply only when `app/google-services.json` exists, and it is absent in this checkout. See section 2, row 9 |

Limit of this audit: it is static (R8 outputs `mapping.txt`, `seeds.txt`, `configuration.txt` read) plus the
build. Nothing was run on a device, so the internal-track smoke test in section 3 is still what proves it.

## 2. Keep-rule audit of `app/proguard-rules.pro`

Current app rules: keep `SourceFile`/`LineNumberTable` (readable stack traces), `-dontwarn` for one Play In-App
Review annotation, and `-keep class com.postpole.gharkhata.data.*Entity { *; }`. Evidence for "covered" comes
from the merged `configuration.txt` and `seeds.txt` of the release build.

| # | Area | What the app does | App rule needed? | Library consumer rule covers it? | Evidence / verdict |
|---|---|---|---|---|---|
| 1 | Room entities | Six `@Entity` classes in `data/` (`ProviderEntity`, `RateChangeEntity`, `DayMarkEntity`, `MonthSettlementEntity`, `MonthAdjustmentEntity`) plus `ProviderInactivePeriodEntity`, accessed through generated DAOs | No. Room generates plain Java (no reflection on entities). The existing `*Entity` keep is a belt-and-braces rule for stable names | Yes for the DB class: `-keep class * extends androidx.room.RoomDatabase { void <init>(); }` (configuration.txt:508) keeps `AppDatabase_Impl`, which is instantiated by name | `seeds.txt` lists `AppDatabase_Impl` and `ProviderEntity` fields; `mapping.txt` shows `ProviderEntity` and `AppDatabase` unrenamed. **OK, no change** |
| 2 | Room converters | `Converters` uses `enum.name` and `valueOf` | No. Generated DAO code calls `Converters` directly (static link, not reflection) | n/a | `valueOf` on enums is retained by R8 when called. Stored text is `name`, which comes from the enum constructor string and is not changed by obfuscation. **OK** |
| 3 | Backup JSON models | `BackupRepository` builds and parses with `org.json` (`JSONObject`/`JSONArray`) using string-literal keys. No Gson/Moshi/kotlinx.serialization, no reflection | No. Field names are literals, not class members, so renaming `BackupRepository` (it is `pc.o` in `mapping.txt`) does not change the file format | n/a (platform classes) | **OK.** Still covered by the smoke step "backup and restore", since a format regression would only show on a real device |
| 4 | Glance widget receiver | `TodayWidgetReceiver : GlanceAppWidgetReceiver`, declared in the manifest | No. AAPT2 generates keep rules for manifest components | Yes. Glance adds `ActionCallbackBroadcastReceiver` keep (configuration.txt:9) | `seeds.txt` and `mapping.txt` show `TodayWidgetReceiver` kept by name. **OK** |
| 5 | WorkManager worker | `ReminderWorker` is `@HiltWorker` (`CoroutineWorker`), built by `HiltWorkerFactory` | No | Yes. `-keepnames @androidx.hilt.work.HiltWorker class * extends androidx.work.ListenableWorker` (configuration.txt:218); WorkManager and Hilt ship their own rules | `seeds.txt` lists `ReminderWorker` and its generated factory. WorkManager's startup initializer is removed in the manifest and replaced by `GharKhataApp` providing the Hilt factory, so there is no reflective default init. **OK** |
| 6 | Hilt entry points | `@AndroidEntryPoint` `MainActivity`; `TodayWidgetEntryPoint` read through `EntryPointAccessors.fromApplication(...)` | No | Yes. `-keep,allowobfuscation,allowshrinking @dagger.hilt.EntryPoint class *` (configuration.txt:235) keeps the interface for the reflective cast | `TodayWidgetEntryPoint` is obfuscated to `dd.h` in `mapping.txt`, which is allowed by that rule. **OK** |
| 7 | Play Billing | `PlayBillingGateway` uses `BillingClient` and `queryPurchasesAsync` (KTX). No reflection in app code | No | Yes. `ProxyBillingActivity`/`ProxyBillingActivityV2` kept (configuration.txt:26-27, 423-424); the library is written to be used without extra rules | **OK.** Purchase and restore are still smoke steps |
| 8 | UMP and Mobile Ads | `ConsentManager` (UMP), `AdsManager`, `AdBanner`; the SDK uses reflection and ServiceLoader-style discovery internally | No | Yes. The Ads SDK ships rules for `ClientApi`, `MobileAds`, `AdActivity`, `AdService`, `MobileAdsInitProvider` and mediation adapters (configuration.txt:31-35, 254, 345-393). UMP ships its own consumer rules | **OK.** With `-PadsShipping=false` the init provider is disabled by manifest placeholder, so nothing here runs |
| 9 | Crashlytics mapping | `mappingFileUploadEnabled = true` and `nativeSymbolUploadEnabled = true` for release, set only when `app/google-services.json` exists | No rule needed. The app keeps `SourceFile,LineNumberTable` and renames the source file so traces are mappable | n/a | The release build here had no `google-services.json`, so upload was not exercised. **Confirm on the real build** (checklist step 2) |
| 10 | Play In-App Review / App Update | `ReviewPolicy`, `InAppUpdate` | `-dontwarn ...NoNullnessRewrite` already present | Libraries ship rules | Release build has no missing-class warnings. **OK** |
| 11 | FileProvider (bill image/PDF) | `androidx.core.content.FileProvider` from the manifest | No (manifest component) | n/a | **OK** |

**Conclusion: no new keep rule is needed, so `app/proguard-rules.pro` is unchanged.** Not proven by this audit:
runtime behaviour of any of the above on a minified build (device-only; see section 3).

## 3. Pre-upload checklist

Do these in order for every release. Version bump is a separate issue and is **not** part of this list.

1. [ ] Version already bumped (`versionCode` higher than the last upload) in its own merged change.
2. [ ] Crashlytics mapping upload is on: `app/google-services.json` is present for the build, so the plugins apply and `mappingFileUploadEnabled = true` takes effect (`app/build.gradle.kts`, "Upload the R8 mapping file"). If the file is missing the build still succeeds but **no mapping is uploaded**; stop and fix before uploading.
3. [ ] Test ads are off for production: do **not** pass `-PtestAds=true`. Release defaults to `USE_TEST_ADS=false`.
4. [ ] `-PadsShipping` chosen on purpose. Default `true` is the ads release (UMP, Mobile Ads, Remove ads row). `-PadsShipping=false` is the ad-free fallback (README, "Build variants"). Check the Play Data safety form matches the chosen variant (`docs/policy-checklist.md`).
5. [ ] Signing variables set in the release environment only (`KEYSTORE_BASE64` or `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Never commit them.
6. [ ] `./gradlew assembleDebug testDebugUnitTest lint` is green, and `./gradlew assembleRelease` has no R8 warnings or errors.
7. [ ] Build the AAB (`./gradlew bundleRelease [-PadsShipping=...]`) and confirm it is signed.
8. [ ] Upload to the **internal** track first and install from the Play link (not a sideloaded APK), on a device or account that is a licence tester.

### Internal-track smoke test (release-type, minified build)

Every step below is something the current app does.

1. [ ] **First launch.** Fresh install: opens to the Providers list without a crash; consent form appears in an EEA/UK setup when ads ship.
2. [ ] **Add provider.** Add a provider (for example a milk delivery) with a daily quantity and rate; it appears in the list.
3. [ ] **Mark day.** Open the provider's month, mark a day delivered, then a different status or quantity; totals update.
4. [ ] **Bill share, text.** Share the bill as text; the chooser opens with the amounts.
5. [ ] **Bill share, image (Pro).** Share the household or provider bill as an image; the file opens in the receiving app.
6. [ ] **Bill share, PDF (Pro).** Same for PDF. As a free user, confirm the Pro gate opens instead of building a file.
7. [ ] **Backup and restore.** Settings > back up to a JSON file, wipe or change data, restore it; data matches. Try the restore undo.
8. [ ] **Language switch.** Settings > Language: English, then Hindi, then System default; strings change and the app does not crash.
9. [ ] **Widget add.** Add the Today widget from the launcher (or the Settings widget row); it shows today's providers and tapping it opens the app.
10. [ ] **Reminder (Pro).** Set a daily reminder time, grant the notification permission, and confirm it fires (set a time a couple of minutes ahead).
11. [ ] **Pro purchase and restore.** In the licence-tester account: buy Pro from the Pro sheet, confirm Pro features unlock; then clear app data (or reinstall) and use Restore purchases; Pro returns.
12. [ ] **Ads (ads release only).** A banner shows with production units only after consent; Privacy options row appears when UMP requires it. Do not tap your own live ads.
13. [ ] Check Crashlytics and logcat for any fatal during the steps above.

## 4. Post-upload checks

1. [ ] **Pre-launch report** in Play Console (Testing > Pre-launch report): no crashes or blocking accessibility or security findings. Triage and note any that are pre-existing.
2. [ ] **Crashlytics, first hour after rollout:** crash-free users and sessions; any new issue shows de-obfuscated frames (if frames are obfuscated like `pc.o`, the mapping upload failed, see pre-upload step 2).
3. [ ] **Staged rollout:** start production at a small percentage (suggested 10%), re-check Crashlytics and Play vitals (crash and ANR rate) after the first day, then raise to 50% and 100%. Halt the rollout if there is any new crash cluster.
4. [ ] Record the release (versionName, versionCode, variant, rollout %) wherever the team tracks releases.
