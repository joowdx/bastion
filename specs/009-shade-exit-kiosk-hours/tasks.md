# Tasks: Notification-Shade Exit and Kiosk Hours

**Input**: Design documents from `/specs/009-shade-exit-kiosk-hours/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/admin-ui.md,
quickstart.md

**Tests**: Pure decision code needs JVM tests (constitution V): schedule maths, the deciders,
on-device exits, planner features, the config codec and reconcile against fakes. Write each test
first and watch it fail. On-device scenarios are checked with quickstart.md. Existing tests MUST
keep passing.

**Paths**:

- Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`, abbreviated `…/`.
- Tests live under `app/src/test/java/com/bastion/kiosk/`, abbreviated `test/…/`.

**Story order**:
1. US1, the shade exit (P1), comes first. Its first release carries the device gates
   (quickstart §0).
2. US2 builds on US1, because it needs the shade exit to exist.
3. US3, kiosk hours (P2), is independent of the gates and can run alongside US1 and US2 once
   Phase 2 is done.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story this task belongs to (US1–US3 in spec.md)

---

## Phase 1: Setup

**Purpose**: Record the baseline and add the permissions.

- [X] T001 Run `./gradlew assembleDebug testDebugUnitTest lint` on the current HEAD. Record the
  exit code and the test count as the baseline under "Build gate" in
  `specs/009-shade-exit-kiosk-hours/quickstart.md`.
- [X] T002 [P] Add the permissions to `app/src/main/AndroidManifest.xml` (research R5):
  - `<uses-permission android:name="android.permission.USE_EXACT_ALARM" />`;
  - `<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" android:maxSdkVersion="32" />`.
  - `POST_NOTIFICATIONS` is already declared.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: The config fields, the stored schedule state and the switch source that every story
uses.

- [X] T003 [P] Write `test/…/schedule/KioskHoursTest.kt` for data-model.md `KioskHours.enabled`,
  `KioskHours.start`, `KioskHours.end` and `KioskHours.days`. Cover:
  - the defaults: off, 08:00, 18:00, Mon–Fri;
  - `isValid()` rejects an empty `days`, `start == end`, and values outside 0–1439;
  - an overnight window (`end < start`) is valid;
  - an off schedule (`enabled = false`) is checked by the same rules.
- [X] T004 Implement `…/schedule/KioskHours.kt` so T003 passes. It holds data-model.md
  `KioskHours.enabled`, `KioskHours.start`, `KioskHours.end` and `KioskHours.days`, with their
  defaults and `isValid()`.
- [X] T005 Extend `test/…/config/ConfigCodecTest.kt` for data-model.md `KioskConfig.shadeExit`
  (`shade_exit`) and `KioskConfig.kioskHours` (`kiosk_hours.enabled`, `kiosk_hours.start` and
  `kiosk_hours.end` as `HH:MM`, `kiosk_hours.days` as `mon,tue,…`). Cover:
  - a round trip;
  - missing keys decode to the defaults;
  - `25:00`, an unknown day name, an empty day list, or start equal to end is a decode error;
  - nothing from `ScheduleState` is ever written (FR-022).
- [X] T006 Add data-model.md `KioskConfig.shadeExit` and `KioskConfig.kioskHours` to
  `…/config/KioskConfig.kt`. Persist them in `…/config/KioskConfigStore.kt`
  (`toConfig`/`putConfig`). Encode and decode them in `…/config/ConfigCodec.kt` under the
  data-model.md keys for `KioskHours.enabled`, `KioskHours.start`, `KioskHours.end` and
  `KioskHours.days`, so T005 passes. Check that `ImportPreview` lists the new values, and
  extend `test/…/config/ImportPreviewTest.kt` if it compares fields.
- [X] T007 Add data-model.md `ScheduleState.hold` (`ScheduleHold.active`, `ScheduleHold.until`) and
  `ScheduleState.skipped` (`SkippedStart.at`, `SkippedStart.problems`) to `KioskConfigStore`:
  - getters and setters, plus a `scheduleState: Flow<ScheduleState>`;
  - they are kept out of `exportBundle()`.
- [X] T008 In `…/policy/KioskController.kt`, add `enum class SwitchSource { MANUAL, SCHEDULE, BOOT }`.
  - `start(source: SwitchSource = MANUAL)` and `stop(source = MANUAL, leaveLockTask = null)`.
  - `handleBootIfNeeded` passes `BOOT`.
  - Every existing caller keeps compiling with the `MANUAL` default: the admin UI, recovery,
    `onDisabled` and the session admin (research R8).
  - No behaviour changes yet.

**Checkpoint**: the build and all tests pass, and both new settings round-trip through export and
import.

---

## Phase 3: User Story 1: Exit from the notification shade (Priority: P1) 🎯 MVP

**Goal**: With the setting on, swipe down during kiosk, tap "Exit kiosk", enter the PIN, and reach
the admin screen with no key pressed.

**Independent test**: quickstart §1.

### Tests

- [X] T009 [P] [US1] Extend `test/…/policy/KioskPlannerTest.kt`. While active:
  - `shadeExit = true` gives the features `SYSTEM_INFO | NOTIFICATIONS | HOME`, with and without
    full screen and the status bar setting;
  - `shadeExit = false` keeps today's features;
  - the off plan is unchanged;
  - `statusBarDisabled` is unchanged (research R1, data-model.md PolicyPlan).
- [X] T010 [P] [US1] Write `test/…/exit/ExitNotifierTest.kt` against a `FakeExitNotifier`/recording
  seam. Cover:
  - `KioskController.start` posts the exit notification only when `shadeExit` is on;
  - every stop route cancels it (FR-010);
  - a config change during kiosk that turns the setting off cancels it.
  - Use `test/…/policy/FakeKioskPolicy.kt` and the existing controller test pattern
    (`StopRunnerTest`, `PlanApplierTest`).

### Implementation

- [X] T011 [US1] Change `features()` in `…/policy/KioskPlanner.kt` so T009 passes.
- [X] T012 [US1] Add `grantPermission(pkg: String, permission: String)` to `…/policy/KioskPolicy.kt`.
  - Don't reuse `setAppPermissionsGranted`: it grants every runtime permission the package
    declares, which is too broad for Bastion itself.
  - Implement it in `…/policy/DpmKioskPolicy.kt` with `setPermissionGrantState(...,
    PERMISSION_GRANT_STATE_GRANTED)`, and add it to `FakeKioskPolicy`.
  - The on plan calls it for `com.bastion.kiosk` / `POST_NOTIFICATIONS` when `shadeExit` is on and
    the API is 33 or higher (research R3). Apply it in `…/policy/PlanApplier.kt` next to the
    existing permission grants.
- [X] T013 [US1] Create `…/exit/ExitNotifier.kt`: an interface plus the Android implementation.
  - Channels `kiosk_exit` (LOW) and `kiosk_hours` (HIGH), as in contracts/admin-ui.md
    "Notifications".
  - `showExit()` posts an ongoing notification: title "Kiosk is on", text "Tap to exit with the
    admin PIN". Its content intent is a `PendingIntent.getActivity` for `SessionPinActivity`,
    immutable (research R4).
  - `hideExit()`.
  - `showWarning(startAt)` posts "Kiosk starts in 1 minute" on `kiosk_hours`, and
    `hideWarning()` removes it (contracts/admin-ui.md "Warning notification"). US3 uses both.
  - `usable(): Boolean`: notifications are enabled and the `kiosk_exit` channel importance isn't
    NONE (research R3).
- [X] T014 [US1] Wire `ExitNotifier` into `…/policy/KioskController.kt` so T010 passes:
  - after the on plan, `showExit()` if `shadeExit`;
  - in the off plan or stop, `hideExit()`;
  - in `reapply()` (config change during kiosk), show or hide to match.
- [X] T015 [US1] In `…/ui/KioskHomeActivity.kt`, override `onNewIntent`. An intent with
  `CATEGORY_HOME` marks the next `onSingleAppResume` as a Home press. The relaunch then happens
  without calling `RelaunchTracker.onAppEnded` (research R1, plan Risks). Add the case to
  `test/…/policy/RelaunchTrackerTest.kt` if the logic moves into a pure helper. Otherwise cover it
  in quickstart G5.
- [X] T016 [P] [US1] Add the "Exit from the notification shade" row to the Exit group in
  `…/ui/admin/pages/KioskPage.kt`:
  - it shows in both modes;
  - its summary and footer follow contracts/admin-ui.md "Kiosk › Exit group";
  - the "not usable" causes come from `ExitNotifier.usable()` and `KnoxOptions.hideSystemBars`;
  - the "Allow" action calls T012's grant.
  - Add the new fields to `AdminUi` in `…/ui/admin/AdminModel.kt`, plus dark and light previews
    with the row on.
- [X] T017 [P] [US1] In `…/ui/admin/pages/DisplayPage.kt`, the "Show status bar" summary reads
  "Clock and battery only" while `shadeExit` is on, as in contracts/admin-ui.md "Display".
- [ ] T018 [US1] Gate release:
  - bump the version;
  - cut a release containing Phase 1, Phase 2 and T009–T017, following README "Cut a release";
  - the owner runs quickstart §0 G1–G5 on the tablet and records each result in quickstart.md.
  - **If G1 or G2 fails, stop US1 and US2 and report to the owner.** US3 can still go ahead.
- [ ] T019 [US1] Apply the G3 outcome (research R2):
  - If the shade opens with full screen on, note "G3 pass, no change" in research.md R2.
  - If it doesn't:
    - add `keepStatusBarVisible` to `…/policy/PolicyPlan.kt`, set while active and `shadeExit`,
      with a test in `KioskPlannerTest`;
    - honour it in `…/ui/Immersive.kt`, so the status bar shows and the navigation bar stays
      hidden;
    - add the Full screen row note from contracts/admin-ui.md "Display".

**Checkpoint**: quickstart §1 passes on a release build.

---

## Phase 4: User Story 2: Start single-app kiosk without the key combo (Priority: P1)

**Goal**: The shade exit satisfies the on-device exit that single-app mode requires, and losing the
last on-device exit brings Bastion's screen forward.

**Independent test**: quickstart §2.

### Tests

- [X] T020 [P] [US2] Write `test/…/exit/OnDeviceExitsTest.kt` for data-model.md
  `OnDeviceExits.available`. Cover:
  - each combination of combo on, shade exit on and shade usable;
  - multi-app mode needs nothing;
  - single-app mode needs a non-empty set.

### Implementation

- [X] T021 [US2] Implement `…/exit/OnDeviceExits.kt` so T020 passes.
- [X] T022 [US2] Rename `StartProblem.COMBO_SERVICE_OFF` to `NO_DEVICE_EXIT`. Use
  `OnDeviceExits` in both `KioskController.startProblems` (`…/policy/KioskController.kt`) and
  `…/ui/admin/AdminModel.kt` line ~68. The text becomes "Turn on the exit key combo or Exit from the
  notification shade." (FR-008, contracts/admin-ui.md). Update the matching item in
  `…/ui/setup/SetupSection.kt` so it names both choices and is done when either exit is available.
- [X] T023 [US2] In `…/ui/KioskHomeActivity.kt` `onSingleAppResume`, show the lost-exit fallback only
  when `OnDeviceExits.available` is empty (FR-009). The message names the corner taps on that screen
  and says which exit stopped. In `…/exit/ComboKeyService.kt` `onUnbind`, open
  `KioskHomeActivity` with `comboLost = true` only when the shade exit isn't usable either.
- [X] T024 [US2] Create `…/exit/NotificationStateReceiver.kt` for
  `NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED` and
  `ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED`, and register it in the manifest. While single-app
  kiosk is active and `OnDeviceExits.available` is empty, it opens `KioskHomeActivity` with the
  lost-exit flag (research R9).

**Checkpoint**: quickstart §2 passes.

---

## Phase 5: User Story 3: Kiosk hours (Priority: P2)

**Goal**: Kiosk mode starts and stops by itself at the set times. A manual action holds until the
next scheduled change. The schedule survives reboots and clock changes.

**Independent test**: quickstart §3.

### Tests

- [ ] T025 [P] [US3] Write `test/…/schedule/ScheduleCalcTest.kt` for data-model.md `ScheduleCalc`.
  Cover:
  - `inWindow` and `nextChange` inside, before and after a same-day window;
  - an overnight window that belongs to its start day: Friday only, 22:00–06:00, is in the window
    on Saturday at 05:59 and out of it on Sunday at 05:59;
  - unselected days;
  - a DST spring gap: the start moves forward;
  - a DST autumn overlap: the earlier offset is used;
  - a week wrap;
  - schedule off gives null.
- [ ] T026 [P] [US3] Write `test/…/schedule/ScheduleDeciderTest.kt` for data-model.md
  `ScheduleHold.active` and `ScheduleHold.until`. Cover:
  - a valid hold wins;
  - an expired hold (`now ≥ until`) is ignored;
  - hours off gives null.
- [ ] T027 [P] [US3] Extend `test/…/boot/BootDeciderTest.kt`. Cover:
  - `scheduled = true/false` overrides each `BootBehavior`;
  - `scheduled = null` keeps today's results;
  - a scheduled start that isn't startable gives `STAY_OFF`, not `OPEN_ADMIN` (data-model.md
    BootDecider).
- [ ] T028 [P] [US3] Write `test/…/schedule/KioskScheduleTest.kt` against `FakeAlarmScheduler`, a
  fake switcher and `FakeExitNotifier`. Cover:
  - `reconcile()` starts when desired and off;
  - it stops when desired-off and on;
  - it does nothing when they match;
  - it schedules the next change and the warning at start − 1 min, and only while off;
  - it cancels alarms when hours are off;
  - a failed start writes data-model.md `SkippedStart`, hides the warning, and stays off;
  - `SkippedStart` is cleared by the next successful start, by any manual start, and when kiosk
    hours are turned off (data-model.md `ScheduleState.skipped`);
  - `recordManual(active, now)` writes a hold only against the schedule, and clears it otherwise
    (research R8), then reschedules the alarms;
  - a start that returns `null` (another switch is running) sets a RETRY alarm 30 s out, and the
    retry reconciles again (FR-014);
  - `reconcile(now, afterBoot = true)` sets the alarms again, since a reboot clears them;
  - a duplicate or late alarm is harmless (research R7).

### Implementation

- [ ] T029 [US3] Implement `…/schedule/ScheduleCalc.kt` with `java.time` so T025 passes.
- [ ] T030 [US3] Implement `…/schedule/ScheduleDecider.kt` so T026 passes.
- [ ] T031 [US3] Add the `scheduled: Boolean?` input to `…/boot/BootDecider.kt` so T027 passes.
- [ ] T032 [US3] Create `…/schedule/AlarmScheduler.kt`: an interface, an Android implementation and
  `test/…/schedule/FakeAlarmScheduler.kt`.
  - `set(kind, atMillis)` uses `setExactAndAllowWhileIdle(RTC_WAKEUP)` with an immutable broadcast
    `PendingIntent` per kind (CHANGE, WARNING, RETRY). `cancel(kind)` cancels it.
  - `exact(): Boolean`. On API 31–32 it returns `canScheduleExactAlarms()`; otherwise true. When it
    is false, `set` falls back to `setWindow` (research R5), and the Startup page shows the note
    from contracts/admin-ui.md "Startup › Kiosk hours" (T036).
- [ ] T033 [US3] Implement `…/schedule/KioskSchedule.kt` so T028 passes.
  - `reconcile(now)` reads the config and `ScheduleState`, asks `ScheduleDecider`, calls
    `KioskController.start(SCHEDULE)` or `stop(SCHEDULE)`, then sets alarms.
  - It also has `recordManual(active, now)`, and implements data-model.md `ScheduleHold.active`,
    `ScheduleHold.until`, `SkippedStart.at` and `SkippedStart.problems` as T028 tests them.
  - Every run happens under a single mutex, off the main thread.
  - When a reconcile starts kiosk or skips a start, it calls `ExitNotifier.hideWarning()`.
  - A `null` start result sets the RETRY alarm.
- [ ] T034 [US3] Create `…/schedule/ScheduleReceiver.kt` for the alarm intents,
  `Intent.ACTION_TIME_CHANGED` and `Intent.ACTION_TIMEZONE_CHANGED`. It uses `goAsync()` and the app
  scope. A WARNING alarm calls `ExitNotifier.showWarning(...)` only while kiosk isn't active
  (FR-016); everything else, RETRY included, calls `reconcile()`. Register the receiver in `app/src/main/AndroidManifest.xml`,
  not exported, with the time intent filters (research R7).
- [ ] T035 [US3] Hook the schedule in:
  - `KioskController.start`/`stop` with `MANUAL` call `KioskSchedule.recordManual` after a
    successful switch.
  - While kiosk hours are on, `handleBootIfNeeded` hands the whole boot decision to
    `KioskSchedule.reconcile(now, afterBoot = true)`. That runs under reconcile's mutex, passes
    `ScheduleDecider.desired(...)` to `BootDecider` as `scheduled`, records `SkippedStart` when the
    start isn't possible, and sets the alarms again. With hours off, boot stays as it is today.
  - Turning kiosk hours off clears `SkippedStart` and the hold.
  - The `MY_PACKAGE_REPLACED` path in `…/boot/BootReceiver.kt` calls `reconcile()`.
  - `…/BastionApp.kt` collects `config.kioskHours.distinctUntilChanged()` and calls `reconcile()`
    for changes only. It drops the first value, so it doesn't race the boot path.
- [ ] T036 [P] [US3] Add the "Kiosk hours" group to `…/ui/admin/pages/StartupPage.kt`:
  - the switch, Starts and Ends rows with the Material 3 time picker in a dialog;
  - day chips with 48 dp targets and spoken labels;
  - validation messages (FR-013);
  - the inexact-alarms note while `AlarmScheduler.exact()` is false (T032);
  - footers from contracts/admin-ui.md "Startup › Kiosk hours";
  - the note on the "After a reboot" group while hours are on;
  - dark and light previews.
- [ ] T037 [P] [US3] Add the next-change, hold and skipped-start line to the kiosk status card in
  `…/ui/admin/AdminHome.kt` (FR-019, FR-020, contracts/admin-ui.md "Admin home"). Feed it from
  `ScheduleState` and `ScheduleCalc.nextChange` through `AdminUi`. Add the summary text to
  `…/ui/admin/AdminCategories.kt` for Startup ("Kiosk hours Mon–Fri 08:00–18:00"), and extend
  `test/…/ui/admin/AdminCategoriesTest.kt`.

**Checkpoint**: quickstart §3 steps 1–7 pass. Step 8, the 7-day run, starts.

---

## Phase 6: Polish and cross-cutting

- [ ] T038 [P] Update `README.md` "Exits" and "Startup":
  - describe the shade exit and its privacy trade-off;
  - describe kiosk hours;
  - say that single-app mode needs the key combo or the shade exit.
- [ ] T039 Fill in quickstart.md §6, the design check: for each screen, record the result against
  the listed principles from the previews and the build (constitution Development Workflow).
- [ ] T040 Run `./gradlew assembleDebug testDebugUnitTest lint`, check the exit code is 0, and record
  the test count under "Build gate" in quickstart.md, next to the T001 baseline.
- [ ] T041 Cut the release. The owner runs quickstart §1–§5 and the SC-003 7-day run on the tablet.

---

## Dependencies

- Phase 1 → Phase 2 → each story.
- **US1**: T009/T010 → T011–T014 → T015–T017 → T018 (owner gate) → T019.
- **US2**: needs T013 (`ExitNotifier.usable`) and T018 passing. T020 → T021 → T022–T024.
- **US3**: needs only Phase 2, plus T013 for the warning notification. T025–T028 → T029–T031 →
  T032 → T033 → T034–T037.
- **Polish**: after the stories that ship.

## Parallel examples

- After Phase 2: T009, T010, T020, T025, T026, T027 and T028 (all test files).
- In US1: T016 with T017. In US3: T036 with T037.
- US3 (T025–T037) can run in parallel with US1's wait for the owner's gate (T018).

## Implementation strategy

1. **MVP**: Phase 1, Phase 2 and US1 up to T018. This gives the owner a release with the shade
   exit to gate on the tablet.
2. **Then**: T019 and US2. That ships the button-free exit fully.
3. **Then**: US3 (kiosk hours) and Polish, in the same release or the next one.
