# Next 6 build issues (batch f)

Follows `docs/backlog/next-6.md` (built: #167, #169, #171, #172, #173, #174), `next-6b.md` (built: #181, #183, #185, #187, #188, #189), `next-6c.md` (built: #197, #199, #201, #203, #205, #206), `next-6d.md` (built: #215, #216, #217, #218, #219, #220) and `next-6e.md` (built: #231, #232, #233, #234, #235, #236). Ordered by expected impact on installs, retention, crash safety, policy and Pro conversion, all at no running cost. Each spec is one issue, one branch `issue-<n>`, one PR to `main`. All six are independent of each other and of any unmerged issue.

## Duplicate check (recorded 2026-12-30)

- Checked `git log` on `main` (initial commit through the merge of #242, which is the merge of #236) and read or grepped `app/src/main`, `app/src/test`, `docs/`, `AndroidManifest.xml` and both `strings.xml` files for each item below.
- Not shipped, so not duplicates:
  - Manifest policy guard: no test reads `AndroidManifest.xml` (the only test mentioning "manifest" is `ReminderWorkerTest`, unrelated). Permissions, exported components, `allowBackup` and the AD_ID rule are held only by comments and `docs/policy-checklist.md` (spec 1).
  - GA4 user properties: `Analytics.setUserProperty` exists and `FirebaseAnalyticsImpl` forwards it, but nothing in `app/src/main` ever calls it (spec 2).
  - Events for year summary and widget pin: `AnalyticsEvents` has no year summary, widget or CSV-view event. `bill_shared` and `backup_exported` exist; the implementer checks in spec 3 whether they already cover the year share and CSV export before adding anything.
  - View model write actions with a throwing repository: `SettingsViewModel` already catches export/import/undo failures and records non-fatals, but no test pins that mark, undo, settlement or away actions survive a repository that throws. Spec 4 starts with an audit and may find nothing to change.
  - Pro list versus Play listing: `docs/play-listing-en-US.md` line "Unlimited providers, bill as image or PDF, ..." is hand-written. #219 drove the Pro sheet from one list and #232 updated the Settings summary, but no test ties the listing to the `ProBenefit` list (spec 5). `PlayListingLimitsTest` (#235) checks length only.
  - Stale file references in docs: `docs/policy-checklist.md` and `docs/release-checklist.md` cite files and `file:line` locations. No test checks that the cited files exist (spec 6). `AnalyticsEventsCatalogueTest` (#236) checks event names only.
- Already shipped, so excluded: analytics for catch-up and reminder (#231), Pro hero summary (#232), dialog state restoration (#233), restore-undo damaged-file tests (#234), Play listing limits test (#235), analytics events catalogue (#236), corrupt settings DataStore (#215), Rate row (#216), reset/duplicate/last-month-paid events (#217), restore preview (#218), Pro sheet list (#219), provider form process death (#220), analytics privacy test (#203), accessibility pass (#205), release checklist and R8 audit (#206), policy checklist (#189), start-up/worker/widget/share crash safety (#173, #181, #183). External launches (dial, WhatsApp, share, rate, notification settings, year share) are already guarded by `startActivitySafely` or try/catch, so no "unguarded startActivity" spec is proposed.
- Open and closed GitHub issues: **not queried.** `gh issue list` needs approval in the job that wrote this doc, so this check covers merged history and the code only. Every implementer must, before starting, search open and closed issues for the item's keywords and, if it is already covered, comment on the issue and stop.

Common rules for every item (from CLAUDE.md):
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `values-hi/strings.xml`. `StringResourcesParityTest` must stay green. (No spec below needs a new string.)
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` from the repo root, no cd, no pipes. Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`. Do not add `tools:node="remove"` for AD_ID; GA4 and Crashlytics stay on.
- No Room schema, backup-format, billing, permission or exported-component change is proposed in this batch, and none is a required fix. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Policy: a test that guards the manifest (policy, installs)

**Problem.** A new permission, an exported component, a re-enabled `allowBackup` or a removed AD_ID declaration would change the Play Data safety answers and could get an update rejected. Today only comments in `AndroidManifest.xml` and the policy checklist hold these rules, so a dependency or a quick edit can break them without any test failing.

**Exact behaviour.**
- Add a JVM unit test that parses `app/src/main/AndroidManifest.xml` (the source file, not the merged one) and asserts:
  - `uses-permission` entries are exactly `INTERNET`, `com.google.android.gms.permission.AD_ID` and `POST_NOTIFICATIONS`.
  - No element has `tools:node="remove"` on a permission (AD_ID stays on).
  - `android:allowBackup="false"` on `<application>`.
  - The only `android:exported="true"` components are `MainActivity` and `widget.TodayWidgetReceiver`; every provider and service is `exported="false"`.
  - `FileProvider` has `grantUriPermissions="true"` and is not exported.
- The assertion messages name the offending element and point at `docs/policy-checklist.md`.
- Locate the file from the Gradle test working directory the way `PlayListingLimitsTest` locates docs. If that is not reliable, stop and comment instead of adding a fragile test.
- Describe only today's manifest. Change no manifest line.

**Acceptance criteria.**
- The test passes on `main` unchanged and fails, with a clear message, if any listed rule is broken (shown by the parser tests below).
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The guard test itself, plus parser tests on inline manifest samples (extra permission, removed AD_ID, extra exported receiver, allowBackup true).

**Files touched.** A new test under `app/src/test/kotlin/com/postpole/gharkhata/policy/`. No other file.

**Do-not-touch.** `AndroidManifest.xml`, `docs/policy-checklist.md` content, consent, AD_ID, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 2. Analytics: GA4 user properties for Pro state, language and provider count (Pro conversion, retention)

**Problem.** GA4 can only split retention and conversion by event parameters today. `setUserProperty` exists in `Analytics` and `FirebaseAnalyticsImpl` but is never called, so the owner cannot compare free versus Pro users, Hindi versus English users, or one-provider versus many-provider users without hand-joining events.

**Exact behaviour.**
- Set three user properties, each a short enum, never free text:
  - `pro_state`: `free`, `remove_ads` or `pro` (read from the same entitlement state the app already uses; no billing change).
  - `app_language`: `system`, `en` or `hi` (the stored app language choice).
  - `provider_bucket`: `0`, `1`, `2_3`, `4_6` or `7_plus` (active providers).
- Set them once at start-up after the entitlement and settings are read, and again when a value changes (entitlement change, language change, provider count crossing a bucket). Skip the call when the value is unchanged since the last call this process.
- Property names are 24 characters or fewer, snake_case, and not GA4-reserved; values are 36 characters or fewer.
- All calls go through `Analytics`, so they obey existing consent and the no-op build. A thrown exception never reaches the UI (reuse the existing safe wrappers).
- Add the property names and value sets to `docs/analytics-events.md` under one short heading, because #236 made that doc the owner's reference. Keep `AnalyticsEventsCatalogueTest` green.
- No names, amounts, phone numbers or provider text in any value.

**Acceptance criteria.**
- With the recording fake, each property is set once at start and again only on change, with the exact values above.
- `AnalyticsPrivacyTest` and `AnalyticsEventsCatalogueTest` pass (extend the privacy test's banned-word check to property names and values).
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Bucket mapping unit test (0, 1, 2, 3, 4, 6, 7, 50); a test with the recording fake for start-up, a change and an unchanged repeat; a test that an `Analytics` that throws does not crash the start-up path.

**Files touched.** A small `analytics/UserProperties.kt` (mapping and de-duplication), `GharKhataApp.kt` or `MainViewModel.kt` (wiring, whichever already owns start-up state), `docs/analytics-events.md`, tests.

**Do-not-touch.** `FirebaseAnalyticsImpl` behaviour, consent, AD_ID, `google-services.json`, billing, entitlement logic, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 3. Analytics: year summary and widget funnel events (Pro conversion, retention)

**Problem.** The year summary (Pro) and the home-screen widget are two of the main reasons to install and to upgrade, but the owner cannot see how many people open the year summary, share it, or ask to pin the widget. Only the generic `screen_view` and the bill share event exist.

**Exact behaviour.**
- First audit: grep `AnalyticsEvents` and the call sites for what `screen_view`, `bill_shared`, `backup_exported` (CSV) and `pro_prompt_*` already record for these actions. Put a short table in the PR. For any action that is already covered, do not add an event.
- For what is not covered, add at most three events: `year_summary_shared` (parameter `format` = `text`), `widget_pin_requested` (the Settings row tap; parameter `status` = `requested` or `unsupported`) and `year_summary_gate_tapped` only if the free-user tap on the locked year summary is not already a `pro_prompt_*` event.
- Log from the view model or the existing callback after the action is accepted, next to neighbouring events. Nothing is logged when the share launch fails or the user cancels.
- Numbers and short enums only: no names, amounts or notes. Constants go in `AnalyticsEvents` and pass `AnalyticsPrivacyTest`; add each name to `docs/analytics-events.md` so `AnalyticsEventsCatalogueTest` stays green.
- If the audit finds everything covered, comment on the issue and stop.

**Acceptance criteria.**
- Each new action logs exactly one event with the expected parameters; failed or cancelled actions log nothing.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** View model tests with the recording fake for each new event, including the failure and cancel paths; `AnalyticsPrivacyTest` call-site list extended; catalogue test green.

**Files touched.** `analytics/Analytics.kt` (constants only), `ui/month/YearSummaryViewModel.kt` and/or `ui/settings/SettingsViewModel.kt`, `docs/analytics-events.md`, existing view model tests, `AnalyticsPrivacyTest`.

**Do-not-touch.** `FirebaseAnalyticsImpl` behaviour, consent, AD_ID, `google-services.json`, billing, pro gating, widget code, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 4. Crash safety: write actions survive a failing repository (crash safety, retention)

**Problem.** A Room write can throw (disk full, a locked or damaged database, a cancelled transaction). `SettingsViewModel` already catches and reports export, import and undo-restore failures, but it is not pinned that the everyday write actions (mark a day, undo a mark, mark all usual, away days, settlement, already given, mark last month paid, reset month) do the same. An uncaught exception in `viewModelScope` ends the process, and a user who loses the app while marking attendance does not come back.

**Exact behaviour.**
- First audit: for each view model action above, note whether the repository call is inside a try/catch (or a `CoroutineExceptionHandler`) that reports through `Analytics.recordNonFatal` and leaves the UI in a usable state. Put the table in the PR.
- Add tests with a fake repository that throws `IOException` and `IllegalStateException` for each action: the view model does not crash, `recordNonFatal` is called once, the UI state is not left in a loading or half-applied state, and no success event or snackbar is emitted.
- Only where the audit finds an unguarded call, add a minimal guard in the view model: catch `Exception` (not `CancellationException`, which is rethrown), report through the existing non-fatal wrapper, and emit no success feedback. No new strings: reuse the existing generic error snackbar if one exists, otherwise emit nothing.
- If all actions are already guarded, the PR is tests only, and says so.

**Acceptance criteria.**
- Every audited action has a throwing-repository test that passes.
- No success analytics event is logged when the write throws.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** One parameterised test per view model (`TodayViewModel`, `ProviderMonthViewModel`, `ProviderListViewModel`) over the actions above, using the existing recording analytics fake and `MainDispatcherRule`.

**Files touched.** The view model tests under `app/src/test/.../ui/today`, `ui/month` and `ui/provider`; the matching view model files only where the audit finds a gap.

**Do-not-touch.** Repository and DAO behaviour, validation rules, Undo semantics, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 5. Docs: a test that keeps the Play listing Pro list in line with the app (installs, Pro conversion)

**Problem.** The Play listing is the first thing a possible Pro buyer reads. The Pro line in `docs/play-listing-en-US.md` and `docs/play-listing-hi-IN.md` is written by hand, while the app's Pro list comes from `ProBenefit` (#219). A feature can be added to or dropped from Pro in the app and the listing can keep promising the old list, which is both a conversion and a policy (accuracy of claims) risk.

**Exact behaviour.**
- First read `ui/pro/ProSheet.kt` (the `ProBenefit` list) and the Pro lines in `docs/play-listing-en-US.md` and `docs/play-listing-hi-IN.md`. Describe in the PR how each Pro benefit maps to a listing phrase.
- Add a JVM unit test with a small explicit map from each `ProBenefit` to one or more keywords that must appear in the English listing's Pro line (for example the benefit for CSV export must find "CSV"; for greeting and footer must find "greeting"). The test fails if a `ProBenefit` has no entry in the map (so a new benefit forces a listing decision) or its keyword is missing from the listing.
- For the Hindi listing, assert only that the Pro line is non-empty and contains the same ASCII tokens that must stay in Latin script (for example "CSV", "PDF"); do not translate-check.
- If the listing and the app currently disagree, fix the listing sentence minimally and say so in the PR. Do not rewrite listing copy and do not change what Pro includes.
- Locate the docs from the Gradle test working directory the way `PlayListingLimitsTest` does; if that is not reliable, stop and comment.

**Acceptance criteria.**
- Adding a `ProBenefit` without a keyword entry fails the test with the benefit's name.
- Removing a keyword from the listing fails the test with the file and keyword.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The sync test, plus a parser test on an inline listing sample (keyword present, keyword missing, empty Pro line).

**Files touched.** A new test under `app/src/test/kotlin/com/postpole/gharkhata/docs/`; at most one sentence in `docs/play-listing-*.md` if the audit finds a mismatch.

**Do-not-touch.** `ProBenefit` contents and gating, billing, `ProGate`, store listing meaning beyond the minimal fix, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 6. Docs: a test that keeps file references in the policy and release checklists real (policy)

**Problem.** `docs/policy-checklist.md` and `docs/release-checklist.md` cite source files, some with `file:line` (for example `manifest:13`, `SettingsScreen.kt:160-166`, `BillCardBuilder.kt:159-161`). Those checklists are what the owner trusts before every Data safety or release submission. Files get renamed or deleted, and a stale reference silently turns a reviewed claim into an unverified one.

**Exact behaviour.**
- Add a JVM unit test that reads both checklists, extracts backticked references that look like repo paths (contain a `/` or end in a known extension such as `.kt`, `.xml`, `.md`, `.kts`) and checks that each file exists. The optional `:line` or `:start-end` suffix is stripped for the existence check, and its line number must not exceed the file's line count.
- References with a bare file name and no directory (for example `SettingsScreen.kt`) pass if exactly one file with that name exists under the repo (excluding `build/`), and fail with the list of matches if there are none or several.
- Ignore references inside fenced code blocks, URLs, and a small explicit allow-list in the test for generated or external paths (for example `app/google-services.json`, `local.properties`), each with a one-line reason.
- The failure message names the doc, the line in the doc and the missing reference.
- If a reference is already stale on `main`, fix that single reference in the doc and list each fix in the PR. Do not rewrite checklist content or change any claim.
- Locate the repo root from the Gradle test working directory the way `PlayListingLimitsTest` does; stop and comment if it is not reliable.

**Acceptance criteria.**
- The test passes on `main` after any stale-reference fixes and fails, with a clear message, when a referenced file is renamed or a line number is past the end of the file.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The repo test itself, plus a parser test on an inline sample (existing path, missing path, line past the end, bare name with two matches, reference inside a code fence).

**Files touched.** A new test under `app/src/test/kotlin/com/postpole/gharkhata/docs/`; at most single-reference fixes in `docs/policy-checklist.md` and `docs/release-checklist.md`.

**Do-not-touch.** App code, checklist meaning and claims, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.
