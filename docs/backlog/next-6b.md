# Next 6 build issues (batch b)

Follows `docs/backlog/next-6.md`, which is fully built and merged (#167, #169, #171, #172, #173, #174). Ordered by expected impact on installs, retention and Pro conversion. Each spec is one issue, one branch `issue-<n>`, one PR to `main`.

## Duplicate check (recorded)

- Checked the merged history on `main` (`git log`, back to the initial commit, through #174) and grepped the code for each item below.
- Not shipped, so not duplicates: an app-start guard in `GharKhataApp`; guards around bill image/PDF rendering; Today empty-state presets; a month-end "mark all paid" action; a refreshed Play listing; a policy/Data Safety consistency doc.
- Already shipped, so excluded: `ReminderWorker` and widget updater crash safety (#173), the crash-safe share launcher (#134), restore validation (#101), the restore undo copy (#104), the Hindi/English share language (#172), the Today catch-up chip (#167), the widget "All as usual" action (#169), Pro greeting/footer (#171), empty states on Providers/Month/Bill (#148), the backup nudge (#47), Play In-App Review (#51, #120), the Pro prompt policy (#38), billing pending/acknowledge handling (already in `PlayBillingGateway`).
- Limit of this check: the open and closed GitHub issue list could not be queried from the job that wrote this doc (the `gh issue list` call was not permitted). Every implementer must, before starting, search open and closed issues for the item's keywords and, if it is already covered, comment on the issue and stop.

Common rules for every item (from CLAUDE.md):
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `values-hi/strings.xml`. `StringResourcesParityTest` must stay green.
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` from the repo root, no cd, no pipes. Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`. Do not add `tools:node="remove"` for AD_ID; GA4 and Crashlytics stay on.
- No Room schema, backup-format, billing or security change is proposed in this batch, and none is a required fix. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Crash safety: `GharKhataApp` start-up and long-lived collectors never throw (crash safety)

**Problem.** `GharKhataApp.onCreate` calls `billing.start()`, `ads.start()` and `proPrompts.refreshSettings()` unguarded. It also launches collectors (`billing.isPro.collect { reminders.reconcile() }` and the widget `updateAll` collector) on scopes with no exception handler. One thrown exception on a user's device is an app-process crash at launch or in the background, and Crashlytics reports it as a fatal. Launch crashes cost installs and ratings the most.

**Exact behaviour.**
- Reuse `guarded` / `guardedSuspend` / `reportNonFatal` from `analytics/CrashSafety.kt`. Do not add a new mechanism.
- Wrap each start-up call in `onCreate` so a failure in one (billing, ads, prompts) does not stop the others or the app.
- Inside each launched collector, guard the per-emission work so one failed `reconcile()` or `updateAll` does not cancel the collector. `CancellationException` is always rethrown.
- Non-fatals carry the throwable only, with no personal data and no new analytics events.
- No user-visible strings.

**Acceptance criteria.**
- A forced exception from `billing.start()`, `ads.start()`, `reminders.reconcile()` or `updateAll` leaves the process alive and the later steps still run.
- A failed emission does not stop later emissions from being handled.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Extract the guarded step runner if needed so it is testable without Hilt. Test: first step throws, the rest still run; a collector survives one throwing emission; cancellation propagates. Extend `CrashSafetyTest`.

**Do-not-touch.** Billing logic, entitlement rules, ads/consent behaviour, reminder timing, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 2. Crash safety: bill image and PDF rendering, and file sharing, never throw (crash safety)

**Problem.** Sharing a bill as an image or PDF (`BillImageRenderer`, `HouseholdBillImageRenderer`, `BillCardBuilder`, `HouseholdBillCardBuilder`, the CSV/PDF export and the FileProvider write) allocates bitmaps and writes files. On low-memory phones, with large font scales or full storage, this can throw `OutOfMemoryError`, `IOException` or `IllegalArgumentException`. Share is the app's main viral and Pro action, so a crash here is costly. #134 made the launcher crash-safe, but rendering and file writing before the launch were not covered.

**Exact behaviour.**
- First audit those classes and the Pro export paths for unguarded bitmap, PDF and file work. List what was found in the PR body.
- Guard each with `guardedSuspend` so a failure reports a non-fatal and returns a failure result. The UI shows one snackbar ("Couldn't create the bill. Try again, or share as text.") and the user stays on the screen. Text share is never affected.
- Catch `OutOfMemoryError` only around the bitmap allocation itself and retry once at half resolution before failing.
- Strings (EN/HI): the snackbar text.

**Acceptance criteria.**
- A forced render or write failure shows the snackbar, records a non-fatal and does not crash.
- A successful share is byte-for-byte unchanged in layout and content.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Renderer seam test with a throwing renderer: expects a failure result, not an exception. Test for the half-resolution retry decision (pure function). EN/HI string parity stays green.

**Do-not-touch.** Bill calculation, bill text content, Pro gating, billing, Room schema, backup format, permissions, versionCode/versionName, workflows, secrets.

---

## 3. Today empty state: one-tap provider presets (installs, activation)

**Problem.** A new user lands on Today with "Who serves your home?" and one Add button. Many installs are never activated because the user does not know what to enter. `ProviderPresets.kt` already holds presets for the Add Provider screen, but they are not offered at the moment of first use.

**Exact behaviour.**
- On Today, only while there are zero providers (the existing empty state), show up to 4 preset chips below the body text (for example Milk, Newspaper, Maid, Cook, taken from `ProviderPresets`).
- Tapping a chip opens the existing Add Provider screen pre-filled with that preset, exactly as the preset picker there does. No new creation path and no auto-saving.
- The chips disappear as soon as one provider exists. The free-limit rules are unaffected.
- Reuse existing preset names and strings where they exist; new strings (EN/HI) only for a short heading such as "Start with:".

**Acceptance criteria.**
- Chips show only with zero providers, and open Add Provider pre-filled.
- Large font wraps the chips instead of clipping.
- Existing empty-state behaviour is unchanged otherwise.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** Extend `EmptyStatesTest`: chips visible with no providers, hidden with one, tap passes the right preset id to navigation. Hindi and large-font render check.

**Do-not-touch.** Provider creation and validation logic, free limit, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 4. Providers: "Mark all paid" for last month with Undo (retention, Pro conversion)

**Problem.** At the start of each month the user pays several providers and today has to open each provider's month and tap Mark paid one by one. A one-step month-end action is the habit that brings users back every month. Pairing it with the existing household share pack (Pro) gives a natural upgrade path.

**Exact behaviour.**
- On the Providers list, when last month has at least one unpaid, non-zero bill, show an overflow item "Mark last month paid" (free for everyone).
- A confirm dialog lists the count and total due. Confirming calls the existing per-provider Mark paid logic for each provider with an unpaid bill and shows a snackbar with Undo that reverses exactly those marks.
- Providers already paid, with a zero bill, or still archived without a bill are skipped. Nothing is overwritten.
- Reuse the existing settle function in the repository. If it needs to move into a shared function, behaviour must not change.
- Strings (EN/HI): menu item, dialog title and body (plural), snackbar and Undo.

**Acceptance criteria.**
- One confirm settles every unpaid bill of last month; Undo restores them; paid ones are untouched.
- The menu item is hidden when nothing is unpaid.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** `ProviderListViewModel` cases: none unpaid, some unpaid, zero bills, undo restores only what this action settled. Dialog plural in EN/HI.

**Do-not-touch.** The settlement data model (no schema change), bill calculation, backup format, billing, permissions, versionCode/versionName, workflows, secrets. Keep the existing "carry over unpaid last month" logic from #89 as is.

---

## 5. Play listing refresh for shipped features (installs)

**Problem.** `docs/play-listing*.md`, `play-listing-en-US.md` and `play-listing-hi-IN.md` were last updated around the widget and ads work (#26, #34). Since then the app gained the app-language setting, Hindi/English bill sharing, the "All as usual" widget action, the year summary, mark-days-off range, backup undo, household bill pack, and Pro personalisation. Store listing conversion is the cheapest lever on installs, and the listing under-sells the product.

**Exact behaviour.** Docs only.
- Update the short description, full description and "what's new" draft in the en-US and hi-IN listing docs and in `play-listing.md`, so they match what the code actually does. Verify each claim against the code before writing it.
- Keep Play limits: title 30, short description 80 and full description 4000 characters. State the counts in the doc.
- Do not claim anything about ads, data collection or Pro that contradicts the in-app privacy policy and the ads-era wording from #26/#67. Keep "Privacy options" qualification as is.
- Suggest (as a list in the doc, not an edit of assets) 4 screenshot captions, in EN and HI, for the owner to apply in Play Console.

**Acceptance criteria.**
- The listing docs mention every shipped user-facing feature above, with counts within limits.
- Hindi copy is natural Hindi and not machine-literal; flag anything the owner should re-check.
- No code change.

**Tests.** None (docs). The PR body lists the char counts and the code location that backs each new claim.

**Do-not-touch.** All source, strings.xml, assets, versionCode/versionName, workflows, secrets.

---

## 6. Policy: Data Safety and privacy consistency checklist (policy)

**Problem.** The app ships GA4, Crashlytics, the Google Mobile Ads SDK with UMP consent, the AD_ID permission, Play Billing, Play In-App Review, in-app update, a home-screen widget, notifications and user-created backup files. A mismatch between the Play Console Data Safety form, the in-app privacy link and the real behaviour is a common cause of listing rejection or suspension, and there is no single checklist in the repo to compare against.

**Exact behaviour.** Docs only. Add `docs/policy-checklist.md`.
- Table of every SDK, permission and data flow in the current build, each verified from `AndroidManifest.xml`, `app/build.gradle.kts` and the code: what data, why, whether it is shared, whether it is optional, and whether it is encrypted or deletable.
- A section mapping each row to the Play Data Safety answers it implies (collected/shared, purpose), and a "check in Play Console" list for the owner.
- Confirm: AD_ID and Ad ID collection stay ON, no `tools:node="remove"` exists, UMP consent gates ads, `allowBackup="false"` and what `data_extraction_rules.xml` does, the backup file is created only by the user, and no user data goes to any server of ours.
- List any mismatch found as "Needs owner decision" with the file and line. Do not fix anything in this PR.

**Acceptance criteria.**
- `docs/policy-checklist.md` exists, with each row traceable to a file.
- Any discrepancy is listed, not silently resolved.
- No code change.

**Tests.** None (docs).

**Do-not-touch.** All source, manifest, privacy policy page, billing, Room schema, backup format, versionCode/versionName, workflows, secrets. If a discrepancy would need a manifest or permission change, open a separate issue for the owner.
