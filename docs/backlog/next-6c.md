# Next 6 build issues (batch c)

Follows `docs/backlog/next-6.md` (built: #167, #169, #171, #172, #173, #174) and `docs/backlog/next-6b.md` (built: #181, #183, #185, #187, #188, #189). Ordered by expected impact on retention, installs, Pro conversion, crash safety and Play readiness. Each spec is one issue, one branch `issue-<n>`, one PR to `main`. All six are independent of each other and of any unmerged issue.

## Duplicate check (recorded 2026-12-24)

- Checked `git log` on `main` (initial commit through merge of #193) and grepped `app/src/main`, `app/src/test`, `README.md` and `docs/` for each item below.
- Not shipped, so not duplicates: a Month "reset month to usual" action (the only bulk writers today are `TodayViewModel.markAllUsual`, which clears the marks of one selected day, `ProviderMonthViewModel.markRangeOff` for absent ranges and the Today "I was away" flow); a provider duplicate action; a household total card on Providers (the total exists only inside the share pack and the #187 dialog); an analytics privacy guard test (`NoOpAnalyticsTest` and `CrashSafetyTest` do not check event or parameter names); a large-font and TalkBack pass on Providers list, Provider edit and Settings (existing a11y tests cover Today, Month, Year summary and a few rows only); a release-build (R8) audit doc.
- Already shipped, so excluded: crash safety for start-up, workers, widget and share rendering (#173, #181, #183); empty-state presets (#185); mark last month paid (#187); Play listing refresh (#188); policy checklist (#189); in-app update (`update/InAppUpdate.kt`); Settings feedback email row; backup nudge and undo restore (#47, #104); week start, app language, share language, Pro greeting/footer (#118, #73, #172, #171).
- Limit of this check: the open and closed GitHub issue list could not be queried from the job that wrote this doc (`gh issue list` needs approval there). Every implementer must, before starting, search open and closed issues for the item's keywords and, if it is already covered, comment on the issue and stop.

Common rules for every item (from CLAUDE.md):
- Every new user-facing string goes into both `app/src/main/res/values/strings.xml` and `values-hi/strings.xml`. `StringResourcesParityTest` must stay green.
- Gradle check: `./gradlew assembleDebug testDebugUnitTest lint` from the repo root, no cd, no pipes. Paste the result summary in the PR body.
- Never change versionCode/versionName, `.github/workflows`, secrets or `google-services.json`. Do not add `tools:node="remove"` for AD_ID; GA4 and Crashlytics stay on.
- No Room schema, backup-format, billing or security change is proposed in this batch, and none is a required fix. If an implementer finds one is needed, stop and comment on the issue instead of guessing.

---

## 1. Month: "Reset month to usual" with Undo (retention)

**How marks work (the model this spec relies on).** A day with no stored mark already counts as the provider's usual quantity when it is scheduled and active (`BillCalculator` falls back to `Schedule.usualQty` for unmarked days). Stored marks are only exceptions: absent, changed quantity, extra, no-delivery or a note. `TodayViewModel.markAllUsual` therefore clears the stored marks of the selected day and writes no rows. This spec follows the same model and never writes "usual" rows.

**Problem.** A user who tapped many days wrongly, or used "I was away" and changed their mind, must clear them one by one on the Month grid. The only bulk clear is Today's "mark all as usual", which works on a single day. People give up and the bill stays wrong.

**Exact behaviour.**
- On Provider Month, add an overflow item "Reset month to usual" (free). It applies to the shown month and this provider only.
- Eligible days: editable cells (the same `editable` rule `markRangeOff` uses: from billing start, up to today, outside archive gaps) that currently have a stored mark. Unmarked days are untouched because they are already usual.
- A confirm dialog shows the count ("Clear 6 marked days back to usual?"). Confirm calls `repository.clearMarks` for those days only (no new rows). Notes on those days are cleared with the mark, and the dialog body says so.
- Then a snackbar "6 days reset" with Undo. Undo restores exactly the previous `DayMarkEntity` rows (same pattern as `RangeOffUndo` / `undoRangeOff`: keep the previous marks, then `setMarks` them back).
- If the month is already marked paid, show the existing settled-edit warning copy in the dialog; do not block.
- The item is hidden or disabled when the month has no eligible marked day.
- Strings (EN/HI): menu item, dialog title and body (plural), snackbar (plural). Undo reuses `today_undo_action`.
- Accessibility: dialog and snackbar readable at 200% font; the menu item has a normal content description.
- Analytics: reuse an existing event if one fits. Any new event or parameter carries no personal data (see spec 4).

**Acceptance criteria.**
- One confirm clears only stored marks in the shown month; unmarked, future, pre-start and archived days are untouched; no rows are created.
- After confirm, the bill and Month grid show the usual quantity for those days. Undo brings back the exact previous marks (status, quantity, note).
- EN and HI strings present; large font does not clip.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `ProviderMonthViewModelTest` cases: nothing marked (nothing eligible), some marked, marks outside the shown month kept, future and pre-start days kept, no rows inserted, undo restores status, quantity and note exactly, other providers unaffected.
- Compose test: dialog plural in EN and HI; menu item hidden with nothing to reset.

**Do-not-touch.** Room schema, backup format, bill calculation, billing, permissions, the "mark all as usual" behaviour on Today, versionCode/versionName, workflows, secrets.

---

## 2. Providers: "Duplicate provider" (retention, activation)

**Problem.** Households often have several near-identical providers (two milk vendors, two maids, a morning and an evening paper). Today each needs a full Add Provider form, which is slow and puts users off after the first one.

**Exact behaviour.**
- In the provider row overflow (or on the Edit Provider screen overflow, whichever already holds provider actions), add "Duplicate". It opens the existing Add Provider screen pre-filled from the source: type, billing mode, unit, usual quantities, weekend quantity, schedule, paid leaves, current rate. The name is prefilled as "<name> 2" (EN and HI use the same pattern) and phone, notes and opening balance are left blank.
- Nothing is saved until the user taps Save, so this is a pre-fill, not a new creation path. Validation, the free-provider limit and the Pro prompt behave exactly as for a new provider.
- When the free limit is reached, tapping Duplicate shows the same limit prompt Add shows today.
- Strings (EN/HI): menu item, and the name suffix format string.

**Acceptance criteria.**
- Duplicate opens Add pre-filled as above; Back discards with the existing discard-changes dialog.
- Saved result is a new provider with a new id; the source is unchanged; rate history of the source is not copied (only the current rate).
- Free-limit behaviour is unchanged.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `ProviderEditViewModelTest`: pre-fill from a source provider (fields copied, phone/notes/balance blank, name suffix); save creates a new row; limit reached path.
- Compose test: overflow item present, EN and HI labels.

**Do-not-touch.** Room schema, backup format, provider creation and validation rules, free limit, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 3. Providers: household total card for this month (retention, Pro conversion)

**Problem.** The Providers list shows each provider but never the number users care about most: what the whole household owes this month so far. That figure exists only inside the Pro share pack and the last-month dialog (#187). Showing it free gives the list a reason to be opened, and the Share pack row beneath it is a natural Pro upsell.

**Exact behaviour.**
- On the Providers list, above the rows, show one card: "This month so far" and the total due across active providers (sum of each provider's current-month bill, using the same calculation as the household formatter; do not reimplement billing). Include the count of providers.
- Hidden when there are no active providers or the total is zero.
- When last month still has unpaid bills (existing logic from #89), add a second line "Last month unpaid: ₹X" using the existing value.
- Tapping the card does nothing new. If the Pro share row is visible, leave it as is.
- Amounts use the existing `Money` formatting and locale-safe digits (see `LocaleSafetyTest`).
- Accessibility: the card is one TalkBack element reading "This month so far, ₹X across N providers".
- Strings (EN/HI): title, provider-count plural, last-month line, content description.

**Acceptance criteria.**
- The total matches the sum of the Month screen totals for the same providers.
- Card updates after a mark; hidden for zero providers or zero total.
- EN and HI strings present; large font wraps rather than clips.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.**
- `ProviderListViewModelTest`: zero providers, one provider, several providers, archived excluded, last-month unpaid line present or absent.
- Compose test: card text and merged semantics in EN and HI.

**Do-not-touch.** Bill calculation, settlement data model, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 4. Policy safety net: analytics events and parameters carry no personal data (crash safety, Play readiness)

**Problem.** `docs/policy-checklist.md` tells the owner what the Data Safety form should say. One future event with a provider name, phone number, note or rupee amount as a parameter would silently break that promise, and nothing in CI would notice.

**Exact behaviour.** Tests plus a small seam, no behaviour change.
- Add `AnalyticsPrivacyTest` that checks every constant in `AnalyticsEvents` (and every parameter key constant, if there is an `AnalyticsParams` object or equivalent) against rules: lowercase snake_case, at most 40 characters (the Firebase limit), no name containing `name`, `phone`, `mobile`, `note`, `email`, `amount`, `rate`, `address`, `contact`.
- Add a recording fake `Analytics` and, for the main call sites already covered by view model tests (day marked, bill shared, settlement saved, provider added, backup events), assert that logged parameter values are only numbers, booleans or short enumerated strings (a fixed allowlist per key), never free text.
- If a violation is found, do not silently rename events in production. List it in the PR body and either fix it in a separate minimal commit (when the event is unused or the value is clearly free text) or comment on the issue.
- No user-visible strings.

**Acceptance criteria.**
- `AnalyticsPrivacyTest` exists and fails if a banned word or an over-length name is introduced.
- No event is renamed or removed unless a violation required it, and that is called out.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** The deliverable is the test: at least one case per rule, plus the recording-fake assertions for at least 5 call sites.

**Do-not-touch.** GA4 and Crashlytics setup, AD_ID and Ad ID collection, consent behaviour, `google-services.json`, Room schema, backup format, billing, versionCode/versionName, workflows, secrets.

---

## 5. Accessibility: TalkBack and large-font pass on Providers, Provider edit and Settings (Play readiness, installs)

**Problem.** Today, Month and Year summary have accessibility tests (#135, #159, Today tests). Providers list, Provider edit and Settings do not, and they hold icon-only buttons, switches inside rows, pills and the Pro badge. Play pre-launch reports flag missing labels and small targets, and low ratings from users with large fonts are hard to win back.

**Exact behaviour.**
- Audit these screens at font scale 1.0 and 2.0, in English and Hindi, for: icon-only buttons without a content description, interactive elements under 48dp, rows where a switch or button is announced separately from its label, status pills announced without context, text clipped or overlapping at 2.0.
- List what was found in the PR body.
- Fix each finding with the smallest change (content description, `Modifier.semantics { }`, `toggleable` on the whole row, `minimumInteractiveComponentSize`, letting text wrap). New description strings go into EN and HI.
- Do not redesign layouts or change colours, copy or behaviour beyond labels and wrapping.

**Acceptance criteria.**
- No icon-only control on the three screens lacks a description.
- Interactive elements meet 48dp; Settings switch rows are one toggleable element with the row label.
- At font scale 2.0 no text is clipped in EN or HI.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** New `ProvidersAccessibilityTest`, `ProviderEditAccessibilityTest` and `SettingsAccessibilityTest` in the style of `MonthAccessibilityTest` and `YearSummaryAccessibilityTest`: size and description assertions plus a 2.0 font-scale render without exceptions, in EN and HI. Existing golden/screenshot tests must still pass; re-record only if a change intentionally alters pixels, and say so in the PR.

**Do-not-touch.** Business logic, navigation, copy wording, theme colours, Room schema, backup format, billing, permissions, versionCode/versionName, workflows, secrets.

---

## 6. Release readiness: R8/minified release audit and checklist (crash safety, Play readiness)

**Problem.** Release builds run with `isMinifyEnabled = true`, but CI and unit tests exercise debug builds. A missing keep rule (Room, Hilt, Glance, Play Billing, UMP, serialization used by backup) shows up only as a release crash after upload, which is the worst place to find it. The repo has signing notes in `README.md` but no pre-upload checklist.

**Exact behaviour.** Mostly docs, plus rule fixes only when proven necessary.
- Run `./gradlew assembleRelease` from the repo root (it builds unsigned without keystore variables) and record whether R8 emits warnings or errors. Never add secrets to run it.
- Audit `app/proguard-rules.pro` against reflection and codegen use in the app: Room entities and converters, the backup JSON models, Glance widget receivers, WorkManager workers, Hilt entry points, Billing, UMP and Mobile Ads, Crashlytics mapping. For each, state in the doc whether a keep rule is needed, whether a library consumer rule already covers it, and the evidence.
- Add `docs/release-checklist.md`: pre-upload steps (version bump is a separate issue, mapping upload enabled, test ads off for production, `-PadsShipping` choice, internal-track smoke test list: first launch, add provider, mark day, bill share text/image/PDF, backup and restore, language switch, widget add, reminder, Pro purchase and restore in the licence-tester account), and the post-upload checks (pre-launch report, Crashlytics first-hour check, staged rollout percentage).
- If an audit finding clearly needs a new keep rule, add it in a separate minimal commit with a comment saying why, and call it out in the PR body. Otherwise change no code.

**Acceptance criteria.**
- `docs/release-checklist.md` exists and every smoke step is something the current app can do.
- The PR body states the `assembleRelease` result and each audited area's verdict.
- No change to build config, versions or signing.
- `./gradlew assembleDebug testDebugUnitTest lint` is green.

**Tests.** None required for docs. A keep-rule fix, if any, needs a one-line explanation of how it was verified.

**Do-not-touch.** `versionCode`/`versionName`, signing config, `.github/workflows`, `ci-templates/`, secrets, `google-services.json`, AD_ID handling, billing logic, Room schema, backup format.
