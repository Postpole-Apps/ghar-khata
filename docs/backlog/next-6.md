# Next 6 build issues

Ordered by expected impact on installs, retention and Pro conversion. Each spec is one issue, one branch `issue-<n>`, one PR to `main`.

Common rules for every item (from CLAUDE.md and the issue template):
- Before starting, grep the code and closed issues (#115-#147, #157) to confirm the item is not already shipped. If it is, comment on the issue and stop.
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` (English) and `values-hi/strings.xml` (Hindi). `StringResourcesParityTest` must stay green.
- Gradle check for every item: `./gradlew assembleDebug testDebugUnitTest lint` (run from the repo root, no cd, no pipes). Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`.
- None of these items needs a Room schema, backup-format, billing or permission change. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Today: "Yesterday not marked" catch-up chip (retention)

**Problem.** If the user forgets to open the app for a day, the missed day is silently blank and the bill is short. Nothing on Today points at it, so the khata drifts out of date and people stop trusting it.

**Exact behaviour.**
- On Today, if at least one active provider was scheduled yesterday (per `TodayViewModel.isScheduledOn`) and has no mark for yesterday, show one chip/card above the list: "Yesterday isn't marked for N providers" with a "Fix now" action.
- "Fix now" opens the existing day mark sheet for the first affected provider for yesterday's date. No new marking logic.
- Hidden when nothing is missing, when the provider started after yesterday, or when it was inactive/archived yesterday.
- Dismissing hides the chip until the next calendar day (in-memory only; no new persisted state).
- Strings (EN/HI): chip text as a plural (`N` providers), action label, dismiss content description.

**Acceptance criteria.**
- The chip shows only in the cases above and disappears once yesterday is marked.
- The action opens the existing sheet for the right provider and date.
- English and Hindi strings present; large font does not clip.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `TodayViewModel` unit tests: missing, all marked, started today, inactive yesterday, archived, not scheduled yesterday.
- A Compose test for chip visibility and the plural text in EN and HI.

**Do-not-touch.** Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets. No changes to how marks are stored or billed.

---

## 2. Widget: "All as usual" action (retention)

**Problem.** The widget already lets the user tap one provider chip at a time (`CycleChipAction`), but marking a whole morning's deliveries takes one tap per provider. A single "all as usual" tap from the home screen is the strongest daily-habit lever.

**Exact behaviour.**
- Add a button to `TodayWidget` that marks every provider scheduled today and not yet marked with its usual quantity. It reuses the same code path as the in-app "Mark all as usual" action (`TodayViewModel` mark-all-usual logic, moved into a shared repository/use-case function if needed, without changing behaviour).
- Providers already marked (including no-delivery) are never overwritten.
- After the action, call `TodayWidgetUpdater.refresh` so the widget redraws.
- Hide the button when nothing is left to mark.
- Strings (EN/HI): button label and content description.

**Acceptance criteria.**
- One tap marks only unmarked, scheduled providers; existing marks are untouched.
- Widget redraws; the Today screen reflects the marks on next open.
- Hindi and English strings present.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- Unit test for the shared mark-all function: skips marked days, skips unscheduled providers, skips inactive/archived.
- `TodayWidgetStateTest` case for button visibility.

**Do-not-touch.** Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets. Do not change the in-app mark-all behaviour.

---

## 3. Pro: personal greeting and footer on shared bills (Pro conversion)

**Problem.** Pro currently offers images, PDF and reminders, but users sharing bills with a helper or vendor cannot add their own touch. A personal line is a cheap, visible reason to go Pro.

**Exact behaviour.**
- In Settings (Pro only, behind the existing `ProGate`), two optional text fields: greeting (max 60 chars) and footer (max 80 chars).
- Stored in DataStore via `SettingsRepository`. The values are deliberately kept out of the backup, so there is no backup-format change.
- `BillTextFormatter`, the bill card image and the household formatter prepend the greeting and append the footer when set and the user is Pro. Non-Pro users see the field locked with the usual Pro badge and the bill is unchanged.
- Blank or whitespace-only values are treated as unset.
- Strings (EN/HI): field labels, hints, helper text.

**Acceptance criteria.**
- With Pro and values set, shared text and image include them; clearing the fields removes them.
- Without Pro, shared output is byte-identical to today.
- Length caps enforced.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- Formatter tests: greeting only, footer only, both, blank, Pro off, Hindi locale.
- Repository test for the DataStore round trip and the caps.

**Do-not-touch.** Room schema, backup format (the new keys must not be exported), billing, permissions, versionCode/versionName, workflows, secrets. Flag in the PR if backup is touched for any reason.

---

## 4. Bill preview: share in Hindi or English regardless of app language (installs)

**Problem.** Households often have the app in one language but the helper or vendor reads another. Today the shared bill follows the app language only, so users retype or screenshot-and-translate.

**Exact behaviour.**
- On the Bill preview screen, add a two-option selector (English / हिन्दी) that defaults to the current app language.
- The choice changes the language of the shared text and the image (labels, month name, number format) for this share only. It is not persisted and does not change the app language.
- Formatting stays locale-safe (see #141 and `LocaleSafetyTest`): digits and currency render consistently.
- Strings (EN/HI): selector label and the two option names.

**Acceptance criteria.**
- Switching the selector updates the preview and the shared output; the app language is unchanged.
- No crash or missing-string fallback in either language.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `BillTextFormatterTest` and `HouseholdBillTextFormatterTest`: same bill rendered in EN and HI, asserting labels and numbers.
- A Compose test for the selector default and switching.

**Do-not-touch.** Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets. Do not change calculation logic.

---

## 5. Crash safety: `ReminderWorker` and the widget updater never throw (polish)

**Problem.** `ReminderWorker.doWork` reads several flows and builds a notification with no error handling, and `TodayWidgetUpdater.refresh` calls Glance and `MidnightScheduler` unguarded. An exception in either surfaces as a Crashlytics crash or a permanently failing periodic job, with no user benefit.

**Exact behaviour.**
- Wrap the body of `ReminderWorker.doWork` so that any non-cancellation exception is recorded as a non-fatal (through the existing analytics/crash reporting seam, with no personal data) and the worker returns `Result.success()` so the next scheduled run still happens.
- `CancellationException` must be rethrown.
- Do the same in `TodayWidgetUpdater.refresh` and its callers (`TodayWidgetReceiver`, `MidnightScheduler`): log and swallow non-cancellation errors so a bad widget update never crashes the app process.
- No user-visible strings are added.

**Acceptance criteria.**
- A forced exception from the repository, from `NotificationManager`, or from Glance leaves the worker or updater returning normally.
- Cancellation still propagates.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- Worker test with a fake `ProviderRepository` that throws: expects `Result.success()` and a recorded non-fatal.
- Cancellation test: `CancellationException` is rethrown.
- `TodayWidgetUpdaterTest` case for a throwing refresh dependency.

**Do-not-touch.** Reminder timing and copy, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 6. Test coverage: `SettingsViewModel` and `YearSummaryViewModel` (polish)

**Problem.** Settings and the year summary drive backup, restore, language, week start, reminders and exports, but the view models have little or no direct unit coverage (the existing year tests cover the domain and formatter, not the view model state). Regressions here hit trust directly.

**Exact behaviour.** Tests only, with no behaviour change. If a test exposes a real bug, fix it in a separate minimal commit and call it out in the PR body.
- `SettingsViewModel`: initial state from settings, toggling reminders, changing language and week start, the restore-undo window state, and Pro versus non-Pro gating of the reminder controls.
- `YearSummaryViewModel`: loading state, an empty year, a year with partial data, year navigation bounds, and the CSV/text export state.
- Use the existing `MainDispatcherRule` and the fakes in `ProviderTestFakes.kt`; add small fakes only when needed.

**Acceptance criteria.**
- New test classes `SettingsViewModelTest` and `YearSummaryViewModelTest` exist and run in `testDebugUnitTest`.
- No production code changes, except any fix called out above.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The deliverable is the tests themselves: at least 8 cases per view model covering the states above, with no sleeps (use the test dispatcher).

**Do-not-touch.** Production behaviour, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.
