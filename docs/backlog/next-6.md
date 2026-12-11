# Next 6 build issues

Ordered by expected impact on installs, retention and Pro conversion. Each is one issue = one branch `issue-<n>` = one PR to `main`.

Common to all six:
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` (run from the repo root, plain, no `cd`, pipes or absolute paths). Paste the result summary in the PR body.
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `app/src/main/res/values-hi/strings.xml` with identical placeholders, so `StringResourcesParityTest` stays green.
- Do not change `versionCode`/`versionName`, `.github/workflows`, secrets or `google-services.json`.
- None of the six needs a Room schema change, backup-format change, billing change or new permission. If an implementer finds one is needed, stop and comment on the issue instead.
- Before starting, grep the code to confirm the item has not shipped since this file was written.

---

## 1. Today: catch-up chip when yesterday was not marked

**Problem.** A khata only works if days are marked. Users who skip a day often never come back to fill it, so their month bill is wrong and they stop trusting the app. Today already has a Yesterday label and a day selector, but nothing prompts the user to fill a missed day.

**Exact behaviour.**
- On Today, when the selected day is today, there is at least one active provider that has started by yesterday, and none of those providers has a mark for yesterday, show a dismissible chip above the list: "Yesterday isn't marked. Fill it in" / "कल का हिसाब नहीं भरा। अभी भरें".
- Tapping the chip switches the selected day to yesterday. It reuses the existing day selection, with no new screen.
- Dismissing hides the chip until the next calendar day (store the dismissed epoch-day in DataStore settings, not Room).
- The chip never shows when a provider has no active period yesterday (archived, not started, or an inactive period).
- Free feature. No analytics beyond one enum-only event `catchup_chip` with param `action` = `tap` | `dismiss`.

**Acceptance criteria.**
- The chip shows and hides exactly per the rules above.
- Tapping selects yesterday. Dismiss persists for the day.
- Strings exist in English and Hindi.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- Pure function `shouldShowCatchUp(today, providers, marks, dismissedOn)` in `domain/` or `ui/today/`, covering: no providers, provider started today, marks present, archived, inactive period, dismissed today, dismissed yesterday.
- `TodayViewModelTest`: tap switches the day. Dismiss persists.
- A Robolectric UI test in the style of `TodayPrevBillsChipTest` (chip visible, tap works, large font does not clip).

**Do not touch.** Room entities/DAOs/migrations, backup format, billing, widget, reminder worker.

---

## 2. Widget: "All as usual" action

**Problem.** The home-screen widget is the most-seen surface, but it only shows state. Marking still needs an app launch, and every launch is friction. Marking from the widget is the strongest retention lever the app has.

**Exact behaviour.**
- Add one small action button to the existing Today widget, "All as usual" / "सब रोज़ जैसा", shown only when at least one active provider is unmarked today.
- Tapping it runs the same logic as the Today screen's mark-all-as-usual (#78) for today only. It does not overwrite marks that already exist.
- After the action, the widget refreshes (`TodayWidgetUpdater`) and the button disappears when nothing is unmarked.
- No Undo in the widget. The action is also available in the app, where Undo exists, so keep the button label explicit. If there are zero active providers, the button is hidden.

**Acceptance criteria.**
- The button shows and hides per the rules above and works on compact and wide layouts, with dark-mode contrast and large font scale (follow the #45 widget cue work).
- The action writes only missing marks for today.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- Extend `TodayWidgetStateTest` with the `showMarkAll` flag (unmarked, all marked, none active, archived).
- A unit test for the action's repository call: it inserts only missing rows and uses each provider's usual quantity, including the weekend quantity (#87).
- Update `TodayWidgetUpdaterTest` for the refresh after the action.

**Do not touch.** Room schema, backup format, manifest permissions, the reminder worker, Pro gating (this is free).

---

## 3. Pro: personal message on shared bills

**Problem.** Pro currently sells reminders, image/PDF bills, the year summary and the household pack. A custom greeting and footer ("Namaste Sunita ji" / "Please pay by the 5th") is a visible, easy-to-understand reason to upgrade, and shared bills spread the app.

**Exact behaviour.**
- In Settings add a Pro row, "Bill message", with two optional single-line fields, each capped at 80 characters (same cap style as the day note, #129): greeting (first line) and footer (last line).
- Non-Pro users who tap the row see the existing Pro sheet (use `ProGate`/`ProBadge` like the other Pro rows).
- `BillTextFormatter` and `HouseholdBillTextFormatter` add the greeting as the first line and the footer as the last line when set and Pro is active. Blank means nothing is added. Image and PDF cards are not changed in this issue.
- Stored in DataStore settings only. The values are not added to the backup, so no backup-format change is made. The row's helper text says it stays on this phone.
- If Pro lapses, the lines are silently not applied. The stored text is kept.

**Acceptance criteria.**
- Greeting and footer appear in copied and shared text for Pro. Nothing changes for non-Pro or when blank.
- Over-long input is capped. Newlines are stripped.
- Hindi text is saved and shown correctly.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `BillTextFormatterTest` and `HouseholdBillTextFormatterTest`: greeting only, footer only, both, blank, Pro off, 80-char cap, Hindi text.
- `SettingsRepository` round-trip test for the two keys.
- Settings UI test for the Pro-gated row (follow `SettingsShareAppRowTest`).

**Do not touch.** `BackupRepository`/backup JSON (flag in the PR if tempted), billing and entitlement code, Room schema.

---

## 4. Bill preview: share in Hindi or English regardless of app language

**Problem.** Many households run the phone in English but the provider (dudhwala, maid, newspaper vendor) reads Hindi, or the reverse. Today the bill text follows the app language, so users must change the whole app language to send a bill in the other language. That is a barrier for the app's main audience.

**Exact behaviour.**
- On the Bill preview screen add a two-option segmented control, "English | हिन्दी", defaulting to the current app language. It affects only the text that is copied or shared from that screen. It does not change the app language.
- The text is built with a localized resources context for the chosen locale, with numerals and month names in that locale (see #141 locale-safe formatting).
- The choice is remembered per session only (a ViewModel state). Image and PDF output keeps the current behaviour. Say so in the PR.
- Free feature.

**Acceptance criteria.**
- Switching the control changes the preview text, the copied text and the shared text.
- App language and other screens are unchanged.
- No crash on devices where the Hindi locale is unavailable (fall back to the default resources).
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `BillTextFormatterTest`: the same bill formatted with an English and a Hindi `StringSource`, asserting key lines and that no placeholders are left unresolved.
- Extend `LocaleSafetyTest` for non-default locales.
- A UI test for the segmented control that follows `BillCopyTest`.

**Do not touch.** App language setting (#73), Room, backup, billing, image/PDF renderers.

---

## 5. Crash safety: reminder worker and widget updater must never throw

**Problem.** `ReminderWorker.doWork` and the widget update path read from the database and build notifications with no error handling. An unexpected failure (a corrupt row, a database error during a restore, a missing string) would show up as a crash in Crashlytics, and a repeated worker crash can leave reminders silently dead. Crash-free sessions is a Play ranking factor.

**Exact behaviour.**
- Wrap the body of `ReminderWorker.doWork` so any non-cancellation `Exception` is caught and logged to Crashlytics as a non-fatal (no personal data: exception class only), and the worker returns `Result.success()` so the next day's schedule is unaffected. `CancellationException` must be rethrown.
- Do the same for the widget update path (`TodayWidgetUpdater`) and the midnight scheduler receiver: log a non-fatal, leave the previous widget state in place, never throw out of a `BroadcastReceiver`.
- Extract the DB reads into a small function so the failure can be simulated in tests. No behaviour change on the happy path.

**Acceptance criteria.**
- A repository that throws leads to `Result.success()`, no notification, and one non-fatal report.
- A cancelled coroutine still cancels.
- The happy path is identical to today (existing reminder tests pass unchanged).
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- A new `ReminderWorkerTest` (or extend `ReminderControllerTest`) using a throwing fake repository: it asserts `Result.success()`, that nothing is posted, and that `CancellationException` propagates.
- `TodayWidgetUpdaterTest`: a throwing source does not throw and does not clear previous state.

**Do not touch.** Notification channel/ids, reminder schedule times, permissions, Room, Crashlytics/Analytics setup.

---

## 6. Test coverage: SettingsViewModel and YearSummaryViewModel

**Problem.** The domain and Today/Month/Provider view models are well tested, but `SettingsViewModel` (backup, restore, reminder, language, Pro state) and `YearSummaryViewModel` have no direct tests. They hold the restore and export paths, where a regression costs users data or trust, and refactors in items 1-5 will touch them.

**Exact behaviour.** No app behaviour change. Add tests only. Small testability seams (for example an interface or constructor parameter) are allowed only if they leave the runtime behaviour identical. List any in the PR.

**Acceptance criteria.**
- `SettingsViewModel`: tests for backup success and failure state, restore rejection of a bad file (surfaces the reason, as `BackupRejectionTest` does for the repository), undo-restore availability, reminder time change when Pro and when not Pro, and the language change.
- `YearSummaryViewModel`: tests for a year with no data, a partial year, a year that crosses a provider's start or archive date, and the year change boundary (January/December).
- No `Thread.sleep` or `waitFor`. Use `MainDispatcherRule` and fakes (follow #53/#60).
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The new test classes are the deliverable: `SettingsViewModelTest`, `YearSummaryViewModelTest`, under `app/src/test/kotlin/com/postpole/gharkhata/ui/settings/` and `.../ui/month/`.

**Do not touch.** Production logic, Room schema, backup format, billing code, workflows.
