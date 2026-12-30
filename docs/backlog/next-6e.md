# Next 6 build issues (batch e)

Follows `docs/backlog/next-6.md` (built: #167, #169, #171, #172, #173, #174), `next-6b.md` (built: #181, #183, #185, #187, #188, #189), `next-6c.md` (built: #197, #199, #201, #203, #205, #206) and `next-6d.md` (built: #215, #216, #217, #218, #219, #220). Ordered by expected impact on installs, retention, crash safety, policy and Pro conversion, all at no running cost. Each spec is one issue, one branch `issue-<n>`, one PR to `main`. All six are independent of each other and of any unmerged issue.

## Duplicate check (recorded 2026-12-30)

- Checked `git log` on `main` (initial commit through the merge of #226, which is the merge of #219) and read or grepped `app/src/main`, `app/src/test`, `docs/` and both `strings.xml` files for each item below.
- Not shipped, so not duplicates:
  - Analytics for the Today catch-up chip and the daily reminder: `AnalyticsEvents` has no catch-up or reminder-toggle event (the only reminder events are `reminder_blocked_hint_shown` and `reminder_notification_settings_opened`).
  - Stale Pro summary lines in Settings: `settings_pro_hero_subtitle` ("unlimited providers, bill image or PDF, CSV") and `settings_pro_hero_subtitle_no_ads` do not mention the household image/PDF, the greeting/footer, the year summary or the reminder, which the Pro sheet (#219) now lists.
  - Dialog text fields surviving process death: #220 covers only the Provider edit form. Other dialogs with typed input (rate change, settlement, already given, days off, away) were not part of it; the implementer audits them (see spec 3).
  - Tests for damaged `RestoreUndoStore` cache files (cache file, not DataStore). #215 only covered the settings DataStore. `RestoreUndoStoreTest` and `RestoreUndoTest` cover round trip, TTL, directory-is-a-file, tmp leftovers and a corrupt copy at undo, but not garbage, empty or truncated files at the store level or a zero `lastModified()`. The store already never throws, so this is tests only (spec 4).
  - A test that keeps the Play listing copy inside the Play limits: the limits are written as headings in `docs/play-listing-en-US.md` but no test reads them.
  - A catalogue of analytics events for the owner, kept in sync by a test: `docs/` has none; `AnalyticsPrivacyTest` checks names and call sites only.
- Already shipped, so excluded: corrupt settings DataStore (#215), Rate row (#216), analytics for reset/duplicate/last-month-paid (#217), restore preview (#218), full Pro sheet list (#219), provider form process death (#220), mark last month paid (#187), reset month (#197), duplicate provider (#199), household total (#201), analytics privacy test (#203), accessibility pass (#205), release checklist and R8 audit (#206), policy checklist (#189), Play listing refresh (#188), start-up/worker/widget/share crash safety (#173, #181, #183), in-app update, feedback and share rows, backup nudge and undo restore, week start, app language, share language, Pro greeting/footer. A reminder that is already quiet when the user opened Today that day is also shipped (`ReminderCopy` uses `lastTodayOpenEpochDay`), so it is not proposed again.
- Open and closed GitHub issues: **not queried, and not re-checked on review either.** `gh issue list` needs approval in the jobs that wrote and revised this doc, so this check covers merged history and the code only. Every implementer must, before starting, search open and closed issues for the item's keywords and, if it is already covered, comment on the issue and stop.

Common rules for every item (from CLAUDE.md):
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `values-hi/strings.xml`. `StringResourcesParityTest` must stay green.
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` from the repo root, no cd, no pipes. Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`. Do not add `tools:node="remove"` for AD_ID; GA4 and Crashlytics stay on.
- No Room schema, backup-format, billing, permission or exported-component change is proposed in this batch, and none is a required fix. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Analytics: events for the catch-up chip and the reminder (retention funnel data)

**Problem.** The owner needs to know whether the "Yesterday not marked" chip (#167) brings people back and whether the Pro reminder is switched on and kept on. Neither logs anything, so the next backlog is guesswork. #203 made adding events safe.

**Exact behaviour.**
- Add events `catch_up_marked` (user marks yesterday from the chip, `item_count` = providers marked), `catch_up_dismissed` (chip dismissed for the day) and `reminder_toggled` (parameter `status` = `on` or `off`).
- Log from the view model after the action succeeds, next to the neighbouring events. Nothing is logged when a dialog is cancelled or the action fails.
- Numbers and short enums only: no names, amounts, times or notes.
- Constants go in `AnalyticsEvents` and must pass `AnalyticsPrivacyTest` unchanged (snake_case, at most 40 characters, banned words absent). Extend its call-site checks with the new events.
- No user-visible strings.

**Acceptance criteria.**
- Each action logs exactly one event with the expected parameters; cancelled or failed actions log nothing.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** View model tests with the recording fake: catch-up mark logs count, dismiss logs once, reminder on and off log the right `status`; `AnalyticsPrivacyTest` passes.

**Files touched.** `analytics/Analytics.kt`, `ui/today/TodayViewModel.kt`, `ui/settings/SettingsViewModel.kt`, existing view model tests, `AnalyticsPrivacyTest` call-site list.

**Do-not-touch.** `FirebaseAnalyticsImpl` behaviour, consent, AD_ID, `google-services.json`, billing, reminder scheduling, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 2. Settings: Pro summary lines match what Pro really includes (Pro conversion)

**Problem.** The Settings Pro hero shows a one-line summary. Both variants list fewer features than the Pro sheet (#219) does, so the first thing a free user reads about Pro undersells it.

**Exact behaviour.**
- Read the Pro sheet benefit list (`ui/pro/ProSheet.kt`) and the gating (`ProGate`, `isPro`). Add only features that are gated today; change no gating.
- Rewrite `settings_pro_hero_subtitle` and `settings_pro_hero_subtitle_no_ads` (EN and HI) to a short line that names the strongest items (unlimited providers, bill image or PDF, your own greeting and footer, CSV, year summary), without growing past two lines at 200% font.
- Do not change prices, purchase flow, prompt policy or the active-state line ("Thank you! Everything is unlocked.").
- Update `docs/play-listing*.md` only if they claim a different Pro list; otherwise leave them.

**Acceptance criteria.**
- The summary matches the sheet in EN and HI and wraps at 200% font without clipping; one TalkBack element.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Compose test of the hero in EN and HI for both variants; existing Settings and Pro tests still pass (re-record screenshots only if pixels intentionally change, and say so).

**Files touched.** `ui/settings/SettingsScreen.kt` (only if the layout needs it), both `strings.xml`, tests.

**Do-not-touch.** `billing/`, `ProGate` rules, `ProPromptPolicy`, free/Pro boundaries, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 3. Dialogs: typed text survives rotation and process death (retention, crash safety)

**Problem.** #220 made the Provider edit form survive process death, but other dialogs with typed input (rate change, settlement, already given, days off, away, bill greeting and footer) may hold text in plain `remember`. A user who switches to a calculator or the dialer to check a number and returns after the app was killed loses what was typed.

**Exact behaviour.**
- First audit: list every dialog or sheet with a text or number field and whether its state uses `rememberSaveable`, a `SavedStateHandle`, or plain `remember`. Put the table in the PR. If all are already saved, comment on the issue and stop.
- Switch the plain-`remember` ones to `rememberSaveable` (or a view model `SavedStateHandle` where the view model already owns the state). Keep values as strings or primitives.
- A saved dialog state applies only to the same provider and month; cancel and confirm clear it.
- No new screens or strings.

**Acceptance criteria.**
- Typing into each changed dialog, then recreating the activity, shows the same text.
- Cancel and confirm clear it; reopening starts empty.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Compose tests using `StateRestorationTester` for each changed dialog: typed text restored, cleared after cancel.

**Files touched.** The affected `ui/month/*Dialog.kt`, `ui/today/AwayDialog.kt`, `ui/month/BillPersonalization*` files as found by the audit, and their tests.

**Do-not-touch.** Validation and save logic, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 4. Crash safety: tests that pin how the restore-undo cache behaves on damaged files (crash safety)

**Problem.** `RestoreUndoStore` keeps the pre-restore copy in `cacheDir/restore-undo/before-restore.json`. Android or a cleaner app can truncate or damage cache files. This is a **tests-only** spec: the code is already safe, and the gap is that the damaged-file cases are not pinned by tests.

**What the code does today (verified, do not change).**
- `savedAtMillis()`, `open()`, `save()` and `clear()` all catch `Exception` and never throw. Settings only calls `savedAtMillis()`, which looks at `lastModified()` and never parses the content, so a damaged file cannot crash Settings.
- The store never inspects or validates file content and has no reporter (its internal constructor is `(dir, clock)`). A garbage, empty or truncated `before-restore.json` therefore still reads as available: `savedAtMillis()` and `open()` are non-null. Corruption only shows when `RestoreUndo.undo()` parses the bytes through `BackupRepository.importJson`: an `InvalidBackupException` or `IOException` returns `UndoResult.Failed`, leaves the data untouched and keeps the copy.
- An expired file (24 hours or more, or `lastModified() <= 0`) is deleted and reads as none.

**Existing coverage (do not duplicate).** `RestoreUndoStoreTest`: round trip, TTL boundaries, save null, idempotent clear, none when absent, overwrite, directory that is a file on save, failed save clears the older copy, leftover tmp file ignored. `RestoreUndoTest`: `undo_corruptCopy_failed_dataUntouched_copyKept_noEvent`, `undo_afterExpiry_unavailable_dataUntouched_noEvent` and the other restore/undo flows.

**Exact behaviour.** Production code does not change: no reporter, no constructor change, no content check, no deleting of damaged files. Only add the missing tests below. If a test shows a read that throws, stop and comment on the issue instead of widening scope.

**Acceptance criteria.**
- With garbage bytes, an empty file and a truncated file written as `before-restore.json`, `savedAtMillis()` and `open()` do not throw and return non-null (the store does not validate content).
- A file whose `lastModified()` is 0 reads as none and is deleted.
- When the store directory path is a regular file, `savedAtMillis()` and `open()` return null and do not throw.
- A valid fresh copy still round-trips.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Add to `RestoreUndoStoreTest` (temp directory, internal constructor, fake clock) one test per case above. Optionally add one `RestoreUndoTest` case that an empty `before-restore.json` makes `undo()` return `Failed` with the copy kept, if `undo_corruptCopy_...` does not already cover empty content.

**Files touched.** `RestoreUndoStoreTest.kt`, optionally `RestoreUndoTest.kt` (both under `app/src/test/kotlin/com/postpole/gharkhata/data/`). No production file.

**Do-not-touch.** `RestoreUndoStore.kt` and `RestoreUndo.kt`, backup JSON format and version, restore and undo semantics, Room schema, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 5. Play listing: a test that keeps the copy inside Play limits (installs, policy)

**Problem.** A listing that exceeds the Play Console limits (title 30, short description 80, full description 4000) is rejected at upload, and the next copy refresh (like #188) can silently overshoot. The headings in `docs/play-listing-en-US.md` carry the counts by hand, so they can drift from the text.

**Exact behaviour.**
- First read `docs/play-listing-en-US.md`, `docs/play-listing-hi-IN.md` and `docs/play-listing.md`. Describe in the PR how each section is laid out.
- Add a JVM unit test that reads those files from the repo and checks, per locale: title at most 30 characters, short description at most 80, full description at most 4000, counted in code points, and that the count in each heading equals the real count.
- If a file currently fails, fix the heading count or the text minimally and say so in the PR. Do not rewrite the listing copy.
- The test must find the docs from the Gradle test working directory without depending on the machine; if that is not reliable, stop and comment instead of adding a fragile test.

**Acceptance criteria.**
- The test fails if any limit is exceeded or a heading count is wrong, and passes on `main` after any minimal fix.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The new test itself, plus a small test of the parser on an inline sample (over-limit, exact-limit, wrong count).

**Files touched.** A new test under `app/src/test/.../docs/`, and at most the heading counts in `docs/play-listing-*.md`.

**Do-not-touch.** App code, store listing meaning and claims, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 6. Docs: analytics events catalogue kept in sync by a test (policy, retention)

**Problem.** The app now logs more than 40 GA4 events. Nothing says what each one means, which screen logs it or which parameters it carries, so reading GA4 and checking the Data Safety answers both depend on the code. A new event can also ship without anyone updating the policy checklist.

**Exact behaviour.**
- Add `docs/analytics-events.md` with one table row per constant in `AnalyticsEvents`: name, when it fires, parameters (names only), which free or Pro path it is on.
- Add a JVM unit test that reads the constants from `AnalyticsEvents` (by reflection) and fails if any constant is missing from the doc, or the doc lists a name that no longer exists.
- Link the catalogue from `docs/policy-checklist.md` with one line. Change no other doc.
- Describe only what the code does today. No code behaviour change.

**Acceptance criteria.**
- Every event constant appears exactly once in the doc and vice versa; the test says which name is missing.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The sync test, plus a parser test on an inline sample (missing name, extra name, duplicate row).

**Files touched.** New `docs/analytics-events.md`, a new test under `app/src/test/.../analytics/`, one line in `docs/policy-checklist.md`.

**Do-not-touch.** `Analytics.kt` behaviour and constants, consent, AD_ID, GA4/Crashlytics setup, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

**Order note.** If spec 1 is merged first, include its three new events in the catalogue.
