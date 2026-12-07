# Tasks: Quiet Other Apps While Kiosk Is On

**Input**: Design documents from `/specs/006-quiet-background-apps/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/adb-commands.md,
contracts/admin-ui.md, quickstart.md

**Depends on 007**: build `specs/007-smooth-kiosk-transitions` first. Tasks here that touch
`KioskController` (T031, T036 and the animation setting in `applyPlan`) apply to the structure
007 leaves after its T007, T008 and T018. See plan.md "Coordination with 007".

**Tests**: Pure decision code needs JVM tests (constitution V). That covers command rendering and
validation, batches, parsers, the planner, protected-app rules, the run orchestrator, the setup
reducer, status text and the config codec. Write each test first and watch it fail. On-device
scenarios are checked with quickstart.md. Existing tests MUST keep passing.

**Paths**:

- Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`, abbreviated `…/`.
- Tests live under `app/src/test/java/com/bastion/kiosk/`, abbreviated `test/…/`.
- Test fixtures live under `app/src/test/resources/`, abbreviated `fixtures/`.

**Story order**: US1, US2 and US3 are all P1. US3 (setup) comes first because nothing can run on
a device without it, then US1 (quiet), then US2 (restore).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story this task belongs to (US1–US5 in spec.md)

---

## Phase 1: Setup

**Purpose**: Gate the design on the device, and add the manifest entries and fixtures.

- [ ] T001 Owner runs quickstart.md §0 (Q0.1–Q0.6) on the test tablet and records the results in
  research.md R1.
  - If Q0.3 fails (a dialog appears over the kiosk app), stop. Add the BSSID fallback from
    research R1 to plan.md before continuing.
  - If Q0.4 shows Auto Blocker blocks the write, T041's Samsung hint is required, not optional.
- [X] T002 [P] In `app/src/main/AndroidManifest.xml`:
  - Declare `android.permission.WRITE_SECURE_SETTINGS` with `tools:ignore="ProtectedPermissions"`.
  - Declare `.appcontrol.AppControlJob` as a service with
    `android:permission="android.permission.BIND_JOB_SERVICE"` and `exported="false"`.
- [X] T003 [P] Add fixtures in `fixtures/appcontrol/`:
  - `appops_ignore.txt`, `appops_allow.txt`, `appops_default.txt` (`No operations.` plus
    `Default mode: allow`), `appops_uid_mode.txt` (`Uid mode: …` prefix), `appops_error.txt`;
  - `ps_sample.txt`, with names that have `:remote` suffixes, kernel threads and the header row;
  - `batch_ok.txt` and `batch_missing_marker.txt`.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: Command types, transport, stored key, settings access, the device-local store and the
two settings. Every story needs these.

- [X] T004 [P] Write `test/…/appcontrol/AppCommandTest.kt`, covering contracts/adb-commands.md:
  - exact rendering of `GetBackgroundMode`, `SetBackgroundMode` (each `AppOpMode`) and
    `ForceStop`;
  - `PackageName` rejects spaces, `;`, `&`, `|`, `$`, backticks, quotes, newlines, `..`, a
    leading digit, a single segment and more than 255 characters.
- [X] T005 [P] Write `test/…/appcontrol/AppBatchTest.kt`:
  - rendering with `; echo @@B<n>; ` markers;
  - splitting `batch_ok.txt` into per-command outputs;
  - `batch_missing_marker.txt`: that command and later ones fail;
  - more than 25 commands and an empty batch are rejected.
- [X] T006 [P] Write `test/…/appcontrol/ParsersTest.kt` against the T003 fixtures:
  - app-op mode parsed as `ignore`, `allow` or default;
  - a uid-mode prefix is handled;
  - the error text gives a per-app failure;
  - `ps` names have their `:suffix` stripped, and the result is limited to a given installed set.
- [X] T007 Implement `…/appcontrol/AppCommand.kt` so T004 and T005 pass:
  - `PackageName` (value class with validation) and `AppOpMode`;
  - sealed `AppCommand` implementing `ShellCommand`;
  - `AppBatch` with `render()` and `split(output)`.
- [X] T008 Implement `…/appcontrol/Parsers.kt` so T006 passes.
- [X] T009 Change the shell seam to typed commands:
  - Add `sealed interface ShellCommand { val shell: String }` in `…/provision/AdbShell.kt`, and
    make `AdbShell.run` take it.
  - Make `AllowedCommand` in `…/provision/AllowedCommand.kt` implement it, and add
    `GRANT_SECURE_SETTINGS` and `LIST_PROCESSES` as in contracts/adb-commands.md.
  - Add `runBatch(batch: AppBatch): List<Result<String>>` to `AdbShell`.
  - Update `test/…/provision/FakeAdbShell.kt` so outputs and errors can be keyed by
    `ShellCommand`, and so it can script batch outputs.
- [X] T010 Update `…/provision/LibAdbShell.kt`:
  - `run(ShellCommand)`;
  - `runBatch` as one `shell:` stream split with `AppBatch.split`;
  - the keys come from a supplied `AdbKeys`, so it can be the stored key (research R3).

  `LoopbackOnlyTest` MUST still pass unchanged.
- [X] T011 [P] Implement `…/provision/StoredAdbKey.kt` (data-model.md StoredAdbKey):
  - an RSA-2048 PKCS#8 key encrypted with AES-256-GCM under AndroidKeyStore alias
    `bastion_adb_wrap`, stored in `noBackupFilesDir/adb_key.bin` as `iv || ciphertext`;
  - `exists()`, `loadOrCreate()` and `delete()`.

  Add `AdbKeys.fromPrivateKey(key)` in `…/provision/AdbKeys.kt`, which makes a fresh one-day
  certificate for an existing key.
- [X] T012 [P] Add `…/appcontrol/SecureSettings.kt` and `test/…/appcontrol/FakeSecureSettings.kt`:
  - interface `SecureSettings` with `canWrite()`, `get(name): String?` and
    `put(name, value: String?): Boolean`;
  - an implementation over `Settings.Global`;
  - name constants for `adb_wifi_enabled`, `adb_allowed_connection_time` and the three
    animation scales.
- [X] T013 Implement `…/appcontrol/RestrictionStore.kt`, a DataStore named
  `bastion_app_control`, plus `test/…/appcontrol/FakeRestrictionStore.kt`. Fields:
  - data-model.md RestrictionRecord: `RestrictionRecord.restricted` (package → `allow`/`default`),
    `RestrictionRecord.animationScales`, `RestrictionRecord.previousConnectionTime`,
    `RestrictionRecord.debuggingOnSince`;
  - the stored part of data-model.md RunStatus: `RunStatus.lastKind`, `RunStatus.lastFinishedAt`,
    the counts, `RunStatus.failedApps` and `RunStatus.failure`.

  Each record entry is written or removed on its own, so a crash never loses one.
- [X] T014 [P] Add the two settings: data-model.md `Hardening.quietOtherApps` and
  `Hardening.noAnimations`, both default `false`.
  - Add them to `…/config/KioskConfig.kt`.
  - Add store keys, `toConfig` and `putConfig` in `…/config/KioskConfigStore.kt`.
  - Add `hardening("quiet_other_apps", …)` and `hardening("no_animations", …)` in
    `…/config/ConfigCodec.kt`.
  - Update `test/…/config/ConfigCodecTest.kt` (encode writes every setting; round trip; record
    and key never exported) and `PlanApplierTest`'s `allOn`.

**Checkpoint**: `./gradlew testDebugUnitTest` passes. Commands can only be built from the typed
set.

---

## Phase 3: User Story 3: Set it up once (Priority: P1)

**Goal**: New devices get setup during self-provisioning. Older devices get it from "Set up app
control". Both end with `WRITE_SECURE_SETTINGS` granted, a stored paired key, the authorisation
timeout off, and Wireless debugging as it was.

**Independent Test**: quickstart.md §1.

- [X] T015 [P] [US3] Extend `test/…/provision/SelfProvisionFlowTest.kt` for an app-control mode.
  - The steps are Prepare, then Pair, then Connect, then Grant, then Done; there are no
    Check/Provision steps.
  - Failure at Grant retries from Grant.
  - "Step N of 4" numbering.
- [X] T016 [P] [US3] Extend `test/…/provision/SelfProvisionerTest.kt`:
  - after `SET_OWNER`, `GRANT_SECURE_SETTINGS` runs, as does `AlreadyOwner`;
  - in app-control mode only `GRANT_SECURE_SETTINGS` runs after connect;
  - the stored key is kept, not discarded, on Done;
  - the timeout is set to `0` and data-model.md `RestrictionRecord.previousConnectionTime` is
    saved first.
- [X] T017 [US3] Add the app-control mode to `…/provision/SelfProvisionFlow.kt` so T015 passes.
- [X] T018 [US3] Update `…/provision/SelfProvisioner.kt` and `…/provision/SelfProvisionSession.kt`
  so T016 passes. Use `StoredAdbKey.loadOrCreate()` instead of `AdbKeys.generate()`, which
  reverses 003 R6 (research R3).
  - After the grant, write `adb_allowed_connection_time=0` through `SecureSettings`. Save the
    earlier value first.
  - At Prepare, remember the `adb_wifi_enabled` value. At Done, put it back.
- [X] T019 [US3] Add the app-control mode to `…/ui/setup/SelfProvisionActivity.kt`, with an
  intent extra to open it, per contracts/admin-ui.md "Set up app control".
  - Prepare tells the admin to tick "Always allow on this network".
  - Grant shows the authorisation-timeout line.
  - Each step shows `Progress(label)` and disables its button until the step ends (FR-018).
- [X] T020 [US3] Add `…/appcontrol/AppControlSetup.kt`, which derives data-model.md
  `AppControlSetup.canWriteSecureSettings`, `AppControlSetup.hasKey`, `AppControlSetup.ready` and
  `AppControlSetup.needsRepair`. Android 9–10 always counts as not ready (plan Target Platform).
- [X] T021 [US3] Add the "Performance" group to `…/ui/admin/pages/HardeningPage.kt`, per
  contracts/admin-ui.md:
  - both `SwitchRow`s, disabled with "Needs one-time setup." and a **Set up app control** button
    when not ready (FR-012);
  - add both to `hardeningFlags` in `…/ui/admin/AdminCategories.kt`, and update
    `test/…/ui/admin/AdminCategoriesTest.kt` to 11 flags;
  - add the new `AdminActions` method to `…/ui/admin/PreviewAdmin.kt`.

**Checkpoint**: on an already-provisioned device, setup completes, and both rows become available.

---

## Phase 4: User Story 1: Quiet other apps during kiosk (Priority: P1)

**Goal**: After kiosk starts, running apps outside the kiosk are closed and every quiet-set app is
background-restricted. Kiosk start is never slower.

**Independent Test**: quickstart.md §2 and §4.

- [X] T022 [P] [US1] Write `test/…/appcontrol/ProtectedAppsTest.kt` for the pure rule in
  data-model.md ProtectedApps:
  - Bastion, kiosk packages and the file picker are always protected;
  - so are IMEs, WebView, gms/gsf, dialer and SMS holders, the previous launcher, persistent
    apps, device admins and uid < 10000.
- [X] T023 [P] [US1] Write `test/…/appcontrol/QuietPlannerTest.kt` for the quiet path:
  - data-model.md `QuietPlan.stop` covers only running quiet-set apps;
  - `QuietPlan.restrict` skips apps already `ignore` and apps already recorded;
  - the setting off, or not ready, gives an empty plan (US1 scenario 2);
  - `QuietPlan.needsAdb` is false for an animations-only change.
- [X] T024 [US1] Implement `…/appcontrol/ProtectedApps.kt`:
  - a pure rule that T022 tests;
  - an Android gatherer (`InputMethodManager`, `WebView.getCurrentWebViewPackage`, `RoleManager`
    or `TelecomManager`, `DevicePolicyManager.activeAdmins`, `PackageManager` flags and uids;
    research R8).
- [X] T025 [US1] Implement `…/appcontrol/QuietPlanner.kt` for the quiet path so T023 passes.
- [X] T026 [P] [US1] Write `test/…/appcontrol/AppControlRunnerTest.kt` for the quiet run, with
  `FakeAdbShell`, `FakeSecureSettings`, `FakeRestrictionStore` and a fake port finder and clock:
  - It writes `adb_wifi_enabled=1` only if it was `0`, and stores
    `RestrictionRecord.debuggingOnSince` before writing.
  - It always writes `0` at the end if it turned it on, including on failure and timeout.
  - The setting snapping back to `0` gives `NETWORK_NOT_TRUSTED`.
  - An unauthorised connect gives `UNAUTHORISED`.
  - Each app's earlier mode is recorded before its `ignore` is sent.
  - One app failing doesn't stop the others (FR-017).
  - Batches hold at most 25 commands.
  - The 45 s hard timeout holds.
  - It walks through data-model.md `RunStatus.phase` steps in order.
- [X] T027 [US1] Implement `…/appcontrol/AppControlRunner.kt` so T026 passes (research R1, R4–R6,
  R9). The connection goes through `AdbPortFinder` and `LibAdbShell` with the stored key.
- [X] T028 [US1] Implement `…/appcontrol/AppControl.kt`, a process singleton created in
  `…/BastionApp.kt`. It holds:
  - the runner;
  - a `StateFlow` for data-model.md `RunStatus.phase`;
  - a `Mutex` so only one run happens at a time;
  - `schedule(reason)`, `scheduleResweep()` (10 minutes) and `scheduleDebuggingOff()` (60 s).
- [X] T029 [US1] Implement `…/appcontrol/AppControlJob.kt` (research R7):
  - a `JobService` with a Wi-Fi network requirement, persisted;
  - extras pick a run or the debugging-off watchdog;
  - `onStartJob` launches on the app scope; `onStopJob` cancels and asks to reschedule.
- [X] T030 [US1] In `…/BastionApp.kt`:
  - collect `store.state.active` combined with the kiosk packages, `quietOtherApps` and
    `noAnimations`, distinct, and call `AppControl.schedule` on each change;
  - on start, turn off Wireless debugging at once if `RestrictionRecord.debuggingOnSince` is
    older than 45 s (research R9);
  - schedule a run if the record isn't empty or kiosk is active.

  When kiosk starts, also schedule the 10-minute re-sweep (spec SC-001).
- [X] T031 [US1] Confirm `KioskController.start()` in `…/policy/KioskController.kt` adds no wait.
  Scheduling happens only in the collector (FR-008, SC-002). Add a comment pointing to research R7.

**Checkpoint**: quickstart.md §2 passes on the tablet. Wireless debugging is off within 60 s.

---

## Phase 5: User Story 2: Back to normal when kiosk stops (Priority: P1)

**Goal**: Every way out lifts exactly the restrictions Bastion added, and retries until done.

**Independent Test**: quickstart.md §3.

- [X] T032 [P] [US2] Extend `test/…/appcontrol/QuietPlannerTest.kt` for the release path. Kiosk
  off, setting off, an app added to the kiosk, or an app becoming protected each puts the app in
  data-model.md `QuietPlan.release`. An app uninstalled while recorded goes in `QuietPlan.drop`.
  Apps that were `ignore` beforehand never appear (US2 scenario 2).
- [X] T033 [P] [US2] Extend `test/…/appcontrol/AppControlRunnerTest.kt` for the restore run:
  - it sets each recorded app back to its recorded `allow`/`default`, and removes the entry only
    after success;
  - a failure leaves the entry and status `owed > 0`;
  - `NO_WIFI` leaves everything owed.
- [X] T034 [US2] Implement the release and drop path in `…/appcontrol/QuietPlanner.kt` and
  `…/appcontrol/AppControlRunner.kt` so T032 and T033 pass.
- [X] T035 [US2] Make retries work. While the record isn't empty after a run, `AppControl`
  reschedules the Wi-Fi-gated job. Check that the T030 collector covers `BastionAdminReceiver.onDisabled`,
  since it calls `setActive(false)`; add a comment there.
- [X] T036 [US2] Update `removeDeviceOwner()` in `…/policy/KioskController.kt`:
  1. After `stop()`, wait up to 60 s for the restore run, exposing "Restoring apps…" through
     `AppControl`'s phase.
  2. Put back data-model.md `RestrictionRecord.previousConnectionTime` through `SecureSettings`.
  3. Delete the stored key.
  4. Then clear device owner.
  5. Return the apps still owed so the admin page lists them (US2 scenario 4; contracts/admin-ui.md).

**Checkpoint**: quickstart.md §3 passes for every way out, including with Wi-Fi off.

---

## Phase 6: User Story 4: See what it did (Priority: P2)

**Goal**: The admin home shows a live, plain-words status of app control.

**Independent Test**: quickstart.md §3 step 3, and §6.

- [X] T037 [P] [US4] Write `test/…/appcontrol/AppControlTextTest.kt`. Every data-model.md
  `RunStatus.failure` value and every `RunStatus.phase` step maps to the exact text in
  contracts/admin-ui.md. The Samsung Auto Blocker hint appears only when the device is Samsung.
- [X] T038 [US4] Implement `…/appcontrol/AppControlText.kt` so T037 passes.
- [X] T039 [US4] Add the app control status card to `…/ui/admin/AdminHome.kt`, under the kiosk
  card.
  - It is shown when either setting is on or restrictions are owed.
  - Running: `CircularProgressIndicator` plus liveRegion text.
  - Other states: `WarningRow`/`InfoRow`. A failure that needs setup shows **Set up app control**.
- [X] T040 [US4] Wire the status into the UI:
  - Add `AppControlUi` to `AdminUi` in `…/ui/admin/AdminModel.kt`, built in
    `…/ui/AdminActivity.kt` from `AppControl`'s phase flow and the stored status.
  - Previews go in `…/ui/admin/PreviewAdmin.kt`: running, ok, owed, failure.
- [X] T041 [US4] On Samsung devices (`Build.MANUFACTURER`), add the Auto Blocker hint to
  `DEBUGGING_DID_NOT_START` (research R1). It is required if T001 found Auto Blocker blocks the
  write.

**Checkpoint**: stopping kiosk on the admin screen shows "Restoring apps…" then the result, with
no refresh.

---

## Phase 7: User Story 5: Turn off animations during kiosk (Priority: P3)

**Goal**: Animations are off during kiosk, and the earlier values come back afterwards.

**Independent Test**: quickstart.md §5.

- [X] T042 [P] [US5] Write `test/…/appcontrol/AnimationsTest.kt` with `FakeSecureSettings` and
  `FakeRestrictionStore`:
  - Turning off saves data-model.md `RestrictionRecord.animationScales`, including unset ones as
    null, before writing `0`.
  - Restore writes back the exact earlier values, and clears unset ones.
  - Turning off twice doesn't overwrite the saved values.
- [X] T043 [US5] Implement `…/appcontrol/Animations.kt` so T042 passes. Call it from
  `applyPlan` in `…/policy/KioskController.kt`: off when kiosk is active and
  `Hardening.noAnimations` is on, restore otherwise. No adb is involved (research R7).

**Checkpoint**: quickstart.md §5 passes.

---

## Phase 8: Polish and cross-cutting

- [X] T044 [P] Update the README hardening section and `specs/003-self-provisioning/research.md`
  R6 with a note that 006 R3 supersedes it.
- [X] T045 [P] Re-read `…/provision/LibAdbShell.kt`'s `sessionKeys` reflection. Keep it only for
  key replacement after setup is redone (research R3), and update its comment.
- [X] T046 Run `./gradlew assembleDebug testDebugUnitTest lint` and check the exit codes
  (constitution V).
- [ ] T047 Cut a release, then the owner runs quickstart.md §1–§7 on the tablet.

---

## Dependencies

- Phase 1, then Phase 2, then US3, then US1, then US2, then US4. US5 needs only Phase 2 plus T020
  (setup detection), so it can run after US3 alongside US1.
- T001 blocks everything if Q0.3 fails.
- In Phase 2: T007 needs T004 and T005; T008 needs T006; T009 needs T007; T010 needs T009 and
  T011; T013 needs T012.
- US1: T027 needs T024, T025, T010, T012 and T013. T028, then T029, then T030 follow in order.
- US2: T034 needs T027. T036 needs T034 and T018 (timeout record).
- US4: T039 and T040 need T028 and T038.

## Parallel examples

- Phase 2: T004, T005, T006, T011, T012 and T014 together, then T007, T008 and T013.
- US3: T015 and T016 together.
- US1: T022, T023 and T026 together.
- US2: T032 and T033 together.
- Across stories after US3: US5 (T042–T043) alongside US1.

## Implementation strategy

- **MVP**: Phase 1, Phase 2, US3, US1 and US2 together. Quieting without restoring breaks
  principle II, so US1 never ships without US2.
- Then US4 (status) and US5 (animations).
- Each phase ends at its checkpoint. Releases go to the tablet only as cut releases.
