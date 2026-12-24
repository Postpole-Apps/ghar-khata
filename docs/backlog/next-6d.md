# Next 6 build issues (batch d)

Follows `docs/backlog/next-6.md` (built: #167, #169, #171, #172, #173, #174), `next-6b.md` (built: #181, #183, #185, #187, #188, #189) and `next-6c.md` (built: #197, #199, #201, #203, #205, #206). Ordered by expected impact on installs, retention, crash safety, policy and Pro conversion, all at no running cost. Each spec is one issue, one branch `issue-<n>`, one PR to `main`. All six are independent of each other and of any unmerged issue.

## Duplicate check (recorded 2026-12-24)

- Checked `git log` on `main` (initial commit through the merge of #212) and grepped `app/src/main`, `app/src/test`, `README.md` and `docs/` for each item below.
- Not shipped, so not duplicates:
  - A `ReplaceFileCorruptionHandler` for the settings DataStore (`di/AppModule.kt` builds it with `PreferenceDataStoreFactory.create { ... }` and no handler; no `CorruptionHandler` anywhere in `app/src/main`).
  - A manual "Rate Ghar Khata" row in Settings (the only rating path is the Play In-App Review prompt in `review/`; Settings has "Share Ghar Khata" and "Send feedback" rows only).
  - Analytics events for the features shipped in batch c: `AnalyticsEvents` has no event for reset month, duplicate provider or mark last month paid.
  - A restore preview with counts before the confirm dialog (`backup_import_confirm_message` is static text).
  - Full Pro feature list in the Pro sheet (`pro_benefit_*` has no line for the household pack or the bill greeting/footer, although both are Pro).
  - Provider edit form surviving process death (the form lives in a `MutableStateFlow` in `ProviderEditViewModel`; `SavedStateHandle` is only injected).
- Already shipped, so excluded: crash safety for start-up, workers, widget and share rendering (#173, #181, #183); empty-state presets (#185); mark last month paid (#187); Play listing refresh (#188); policy checklist (#189); reset month to usual (#197); duplicate provider (#199); household total card (#201); analytics privacy test (#203); accessibility pass on Providers, Provider edit and Settings (#205); release checklist and R8 audit (#206); in-app update; Settings feedback row; share-app row; backup nudge and undo restore (#47, #104); week start, app language, share language, Pro greeting/footer (#118, #73, #172, #171); free "Made with Ghar Khata" bill footer.
- Limit of this check: the open and closed GitHub issue list could not be queried from the job that wrote this doc (`gh issue list` needs approval there). Every implementer must, before starting, search open and closed issues for the item's keywords and, if it is already covered, comment on the issue and stop.

Common rules for every item (from CLAUDE.md):
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `values-hi/strings.xml`. `StringResourcesParityTest` must stay green.
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` from the repo root, no cd, no pipes. Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`. Do not add `tools:node="remove"` for AD_ID; GA4 and Crashlytics stay on.
- No Room schema, backup-format, billing, permission or exported-component change is proposed in this batch, and none is a required fix. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Crash safety: a corrupt settings DataStore resets to defaults instead of crashing (crash safety)

**Problem.** The settings DataStore is created in `AppModule` with no corruption handler. If the preferences file is corrupt (interrupted write, storage error, bad restore by a cleaner app), every read of `dataStore.data` throws `CorruptionException`. `SettingsRepository` is read on the launch path (theme, language, reminder, entitlements cache), so the app would crash on every start with no way out except clearing app data, which also deletes the khata.

**Exact behaviour.**
- Create the DataStore with `corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }`.
- A corrupt file therefore reads as defaults. Room data, backups and the Play purchase are not touched. Pro stays correct because `BillingRepository` re-queries Play on start; the implementer confirms this by reading the code and states it in the PR.
- Report the corruption once as a non-fatal via `reportNonFatal` from `analytics/CrashSafety.kt` (throwable only, no new event, no personal data).
- If other DataStore or `SharedPreferences`-style stores exist (`ProPromptSettingsSource`, review policy), check whether they share this file and give them the same handling only if they use their own file.
- No user-visible strings.

**Acceptance criteria.**
- Reading settings from a file containing garbage bytes yields defaults and does not throw.
- A valid file is read unchanged.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Unit test that builds the DataStore on a temp file via the same factory (extract the construction into a small internal function so the test and `AppModule` share it): garbage bytes give defaults and a later write succeeds; valid file round-trips; the non-fatal reporter is called once.

**Files touched.** `di/AppModule.kt` (or a small new `data/SettingsDataStore.kt`), a new test under `app/src/test/.../data/`.

**Do-not-touch.** Room schema, backup format, billing logic, permissions, GA4/Crashlytics setup, versionCode/versionName, workflows, secrets.

---

## 2. Settings: "Rate Ghar Khata" row (installs, ratings)

**Problem.** Play ranking leans on ratings, but the only rating path is the In-App Review prompt, which Play throttles and which never shows for users who did not trigger the policy. Happy users who would rate have no way to do it. Feedback and Share rows already exist, so the gap is obvious.

**Exact behaviour.**
- In Settings, in the About group next to the Send feedback and Share rows, add "Rate Ghar Khata" with subtitle "Opens the Play Store".
- Tap opens `market://details?id=com.postpole.gharkhata` and falls back to `https://play.google.com/store/apps/details?id=com.postpole.gharkhata` when no handler exists. Use the existing crash-safe launcher (`ui/month/SafeLauncher.kt`) and its failure snackbar pattern. If both fail, show a snackbar "Couldn't open the Play Store."
- No permission, no `<queries>` entry and no new component. If the implementer finds one is needed, stop and comment.
- Free for everyone. Does not touch `ReviewPolicy`.
- Analytics: one event `rate_app_tapped` with no parameters (see spec 3 rules).
- Strings (EN/HI): title, subtitle, failure snackbar.

**Acceptance criteria.**
- The row opens the Play listing, or shows the snackbar when nothing can handle the intent; it never crashes.
- One TalkBack element with title and subtitle (follow #205's row semantics); at 200% font the row wraps.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Intent-building unit test (market URI, https fallback URI, package id equals `BuildConfig.APPLICATION_ID`); Compose test of the row in EN and HI; a launcher test where the first and second launch both fail and the failure callback runs once.

**Files touched.** `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt` (event), `analytics/Analytics.kt` (constant), both `strings.xml`, new tests.

**Do-not-touch.** `ReviewPolicy` and the In-App Review flow, billing, permissions, manifest, Room schema, backup format, versionCode/versionName, workflows, secrets.

---

## 3. Analytics: events for the batch-c features (policy-safe funnel data)

**Problem.** GA4 is how the owner learns which features retain users and lead to Pro. Reset month (#197), duplicate provider (#199) and mark last month paid (#187) shipped with no event, so their adoption cannot be measured and the next backlog is guesswork. #203 added `AnalyticsPrivacyTest`, which now makes new events safe to add.

**Exact behaviour.**
- Add three events: `month_reset_to_usual`, `provider_duplicated`, `last_month_marked_paid`, plus `month_reset_undone` for the undo of the first.
- Parameters, numbers or short enums only: `item_count` (days reset, or providers paid). No names, amounts, notes or phone numbers.
- Log from the view model after the successful action, in the same place the neighbouring events (`AWAY_DAYS_MARKED`, `AWAY_DAYS_UNDONE`) are logged. Log `provider_duplicated` when the copy is saved, not when the form opens.
- Add the new constants to `AnalyticsEvents`; they must pass `AnalyticsPrivacyTest` unchanged (snake_case, at most 40 characters, banned words absent). Extend its recording-fake call-site checks with these events.
- Add a short "Events" note in `docs/policy-checklist.md` only if that file already lists events; otherwise change no docs.
- No user-visible strings. GA4 and Crashlytics setup, consent and AD_ID stay as they are.

**Acceptance criteria.**
- Each action logs exactly one event with the expected parameters; cancelled dialogs and failed saves log nothing.
- `AnalyticsPrivacyTest` passes with the new constants.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** View model tests with the recording fake: reset (confirm logs, cancel does not, undo logs the undo event), duplicate (save logs, discard does not), last month paid (logs count, nothing to pay logs nothing).

**Files touched.** `analytics/Analytics.kt`, `ui/month/ProviderMonthViewModel.kt`, `ui/provider/ProviderEditViewModel.kt`, `ui/provider/ProviderListViewModel.kt`, existing view model tests, `AnalyticsPrivacyTest` call-site list.

**Do-not-touch.** `FirebaseAnalyticsImpl` behaviour, consent, AD_ID, `google-services.json`, billing, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 4. Backup restore: show what is in the file before replacing data (retention, crash safety)

**Problem.** Restore replaces all current data. The confirm dialog says so but does not say what the chosen file contains. A user who picked an old or wrong backup finds out only after it is applied (undo exists for 24 hours, but many will not know why their data "went missing"). Restore anxiety also stops people from trusting backup at all.

**Exact behaviour.**
- After the user picks a file and before the confirm dialog, read the file through the existing validation path (the `parse` and checks behind `importJsonKeepingPrevious`, run without writing) and show the counts in the confirm message: number of providers, number of marked days, and the backup date if the file carries one. Do not add a field to the format; if the file has no date, omit that line.
- Add a read-only function on `BackupRepository` that returns a small summary object and shares the same parse and validation code as import, so a file the preview accepts is exactly a file import accepts.
- A file that fails validation shows the existing rejection message (see `BackupRejectionTest`) at this step, with no confirm dialog.
- Large files obey the same size and count limits as #101; the preview never allocates more than import does.
- Strings (EN/HI): the summary line (plurals for providers and days). The existing warning and 24-hour undo text stay.

**Acceptance criteria.**
- The confirm dialog shows correct counts for a known backup; a rejected file never reaches the dialog.
- The preview writes nothing: database and undo copy are unchanged until the user confirms.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** `BackupRepositoryTest`: summary counts for a fixture, the same file accepted by preview and import, a bad file rejected by both with the same reason, preview leaves the database unchanged. Compose test: dialog text in EN and HI including plurals.

**Files touched.** `data/BackupRepository.kt` (read-only function), `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsScreen.kt`, both `strings.xml`, tests.

**Do-not-touch.** Backup JSON format and version, restore and undo semantics, Room schema, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 5. Pro sheet: list every shipped Pro feature (Pro conversion)

**Problem.** The Pro sheet benefit list (`pro_benefit_*`) names unlimited providers, bill image/PDF, CSV, the daily reminder, the year summary and no ads. Pro also unlocks the household pack (#91) and the personal bill greeting and footer (#171), which are shown only at the locked entry points. A user deciding whether to pay sees a shorter list than they actually get, which costs conversion for nothing.

**Exact behaviour.**
- Before editing, list in the PR every place Pro is checked (`isPro`, `ProGate`, `pro_feature_*`) and confirm which features are really Pro. Add only features that are gated today. Do not change any gating.
- Add benefit lines to the Pro sheet for the household pack ("All bills as one image or PDF", reuse `pro_feature_household_pack` if its text fits) and for the personal greeting and footer on shared bills.
- Drive the list from one list of benefit items shared by the sheet, so a feature is added in one place only.
- Keep `pro_always_free` accurate. Do not change prices, the price note, purchase flow or prompt policy.
- Update `docs/play-listing*.md` only if they claim a different Pro list; otherwise leave them.
- Strings (EN/HI): new benefit lines.

**Acceptance criteria.**
- The sheet lists each gated Pro feature once, in EN and HI, readable at 200% font and by TalkBack.
- No purchase, restore or entitlement code changes.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Compose test that every benefit item renders in EN and HI; a unit test that the benefit list contains the household pack and greeting/footer; existing `ProSheetDismissTest` and screenshot tests still pass (re-record only if pixels intentionally change, and say so).

**Files touched.** `ui/pro/ProSheet.kt`, both `strings.xml`, tests.

**Do-not-touch.** `billing/`, `ProGate` rules, `ProPromptPolicy`, free/Pro boundaries, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 6. Provider edit: unsaved form survives process death (retention, crash safety)

**Problem.** `ProviderEditViewModel` keeps the form in a `MutableStateFlow`. It survives rotation but not process death: a user who fills a long Add Provider form, switches to the phone dialer or WhatsApp to copy a number, and returns after Android killed the app, finds an empty form. This is common on low-RAM phones, which are a large part of the target audience.

**Exact behaviour.**
- First confirm the gap: check whether the form is already saved through `SavedStateHandle`. If it is, comment on the issue and stop.
- Save the editable form fields (name, type, billing mode, unit, quantities, schedule, paid leaves, rate text, phone, notes, opening balance text) in `SavedStateHandle` as primitives or strings, restore them in `init`, and clear them on successful save or on the existing discard action.
- Restored state applies to the same provider id only. A restored form for a different id is ignored.
- The existing discard-changes dialog logic (`ProviderEditDiscardDialogTest`) keeps working: a restored form counts as changed.
- No new screens or strings.

**Acceptance criteria.**
- Typing into the form, then recreating the view model with the same `SavedStateHandle`, shows the same values.
- Save and discard clear the saved state; opening Add afterwards starts empty.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** `ProviderEditViewModelTest`: restore for a new provider, restore for an edited provider, different id ignored, cleared after save, cleared after discard, invalid or missing saved values fall back to defaults without throwing.

**Files touched.** `ui/provider/ProviderEditViewModel.kt`, `ui/provider/ProviderEditViewModelTest.kt`.

**Do-not-touch.** Validation rules, free provider limit, save logic, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.
