# Tasks: Self-Provisioning

**Input**: Design documents from `/specs/003-self-provisioning/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/adb-commands.md,
contracts/setup-flow-ui.md, quickstart.md

**Tests**: Required for pure logic and for the orchestrator against a fake shell
(constitution V). Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`
(abbreviated `…/`), tests under `app/src/test/java/com/bastion/kiosk/` (abbreviated `test/…/`).

## Phase 1: Setup

- [X] T001 Add JitPack to `dependencyResolutionManagement.repositories` in `settings.gradle.kts`, wrapped in `exclusiveContent { forRepository { maven("https://jitpack.io") }; filter { includeGroupByRegex("com\\.github\\.MuntashirAkon.*") } }` so nothing else resolves from it (research R1)
- [X] T002 Add `com.github.MuntashirAkon:libadb-android:3.1.1`, `org.conscrypt:conscrypt-android:2.5.3` and `com.github.MuntashirAkon:sun-security-android:1.1` to `app/build.gradle.kts`. Done without sun-security-android: its POM declares GPL-2.0, so the certificate is built with libadb's bcprov instead (research R3) (via `gradle/libs.versions.toml` if the project uses a catalog). Confirm each artifact's license file matches research R1–R3. Pin them with Gradle dependency verification: generate `gradle/verification-metadata.xml` (`./gradlew --write-verification-metadata sha256 help`) and commit it so a re-built JitPack artifact fails the build
- [X] T003 Add `android.permission.INTERNET` and `android.permission.POST_NOTIFICATIONS` to `app/src/main/AndroidManifest.xml`, with a comment citing constitution III v1.3.0 (loopback only)
- [X] T004 Build `assembleDebug` and measure per-ABI native size per quickstart "Size check". If arm64 grows by more than 6 MB, add `ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }` in `app/build.gradle.kts` (research R2, SC-006). Record the numbers in research.md R2

**Checkpoint**: the project builds with the new libraries.

## Phase 2: Foundational

- [X] T005 [P] Create `AllowedCommand` enum with the four shell strings from contracts/adb-commands.md in `…/provision/AllowedCommand.kt`
- [X] T006 [P] Create the `AdbShell` interface (data-model.md `AdbShell`: `pair(port, code)`, `connect(port)`, `run(command: AllowedCommand)`, `close()`, no host parameter) and typed exceptions `PairingRejected`, `ConnectionLost` in `…/provision/AdbShell.kt`
- [X] T007 Define `SetupStep`, `SetupFailure` (every variant and its data per data-model.md `SetupFailure`), `SetupState` (data-model.md `SetupState.step`, `SetupState.failure`, `SetupState.failedFrom`) and events in `…/provision/SelfProvisionFlow.kt`
- [X] T008 Write reducer tests in `test/…/provision/SelfProvisionFlowTest.kt`: each forward transition in the data-model.md `SetupStep` table, each failure variant's "Retry from" step, Cancel from every non-terminal step, and no transition out of Done
- [X] T009 Implement `SelfProvisionFlow.reduce(state, event)` in `…/provision/SelfProvisionFlow.kt` until T008 passes
- [X] T010 [P] Create `FakeAdbShell` in `test/…/provision/FakeAdbShell.kt`: scripted output per `AllowedCommand`, scripted pair/connect failures, records calls and a `closed` flag

**Checkpoint**: shared types, reducer and fake exist; US1 can start.

## Phase 3: User Story 1 - Become device owner with no computer (Priority: P1) 🎯 MVP

**Goal**: on a ready device, the admin enters the pairing code in a notification and Bastion
becomes device owner.

**Independent test**: quickstart checks 1, 2 and 6.

### Tests for User Story 1

- [X] T011 [P] [US1] In `test/…/provision/DeviceChecksTest.kt`, test that `parseSetOwner` maps the `Success: Device owner set` output to Provisioned (fixture `app/src/test/resources/provision/dpm-set-owner-success.txt`)
- [X] T012 [P] [US1] In `test/…/provision/SelfProvisionerTest.kt` with `FakeAdbShell`, test:
  - happy path: pair → connect → SET_OWNER → Provisioned;
  - `PairingRejected` → `SetupFailure.WrongCode`, and a second pair with a new code then succeeds without re-running earlier steps;
  - a code that is not 6 digits is rejected before `pair` is called (data-model.md Validation rules, pairing code).

### Implementation for User Story 1

- [X] T013 [US1] Implement `DeviceChecks.parseSetOwner(output)` (success case only for now) in `…/provision/DeviceChecks.kt`
- [X] T014 [US1] Implement `SelfProvisioner` in `…/provision/SelfProvisioner.kt` over `AdbShell`:
  - `submitCode(port, code)` validates the code (data-model.md Validation rules) and pairs;
  - `finish(connectPort)` connects, runs SET_OWNER and emits flow events.
- [X] T015 [US1] Implement `LibAdbShell` in `…/provision/LibAdbShell.kt`:
  - an `AbsAdbConnectionManager` subclass with host fixed to the private constant `"127.0.0.1"`;
  - Conscrypt installed as the TLS provider for its sockets;
  - RSA-2048 key and self-signed certificate (data-model.md `SelfProvisionSession.keyPair`, `SelfProvisionSession.certificate`) passed in from the session;
  - `run` opens `shell:<AllowedCommand.shell>` and reads the output to EOF;
  - libadb errors mapped to `PairingRejected` and `ConnectionLost` (research R1, R2, R4).
- [X] T016 [US1] Implement `AdbPortFinder` in `…/provision/AdbPortFinder.kt` (research R4):
  - `NsdManager` discovery of `_adb-tls-pairing._tcp` and `_adb-tls-connect._tcp`;
  - accept a service only if its resolved address is one of this device's `NetworkInterface` addresses;
  - return the port only;
  - `suspend` with a timeout of 3 s for pairing and 5 s for connect.
- [X] T017 [US1] Implement `SelfProvisionSession` in `…/provision/SelfProvisionSession.kt`:
  - a process-scoped object;
  - `open()` generates a fresh key pair and certificate in memory (research R6) and creates the `LibAdbShell` and `SelfProvisioner`;
  - exposes `state: StateFlow<SetupState>` (data-model.md `SelfProvisionSession.state`).
- [X] T018 [US1] Implement `PairingNotification` and `PairingCodeReceiver` in `…/provision/PairingNotification.kt` (research R5, contracts/setup-flow-ui.md "Notification"):
  - channel "Setup";
  - a `RemoteInput` reply on an explicit, `FLAG_MUTABLE` `PendingIntent` to the non-exported receiver;
  - if no `SelfProvisionSession` is open (process died after "I'm ready"), the receiver opens one first;
  - the receiver uses `goAsync()` to find the pairing port and call `submitCode`, then updates the notification to "Paired, return to Bastion" (tap opens the activity) or "Code not accepted, reply to try again".
- [X] T019 [US1] Create `SelfProvisionActivity` in `…/ui/setup/SelfProvisionActivity.kt`, following contracts/setup-flow-ui.md:
  - screens for Prepare (static checklist for now and "I'm ready", which asks for `POST_NOTIFICATIONS` on 13+ and posts the notification), Pair, progress, Done and Failed (WrongCode);
  - on resume after pairing it calls `finish(connectPort)`;
  - Done's "Continue" opens `AdminActivity`.
- [X] T020 [US1] Register `SelfProvisionActivity` and `PairingCodeReceiver` (`android:exported="false"`) in `app/src/main/AndroidManifest.xml`
- [X] T021 [US1] Add a "Set up without a computer" button to `NotDeviceOwnerCard` in `…/ui/setup/SetupSection.kt`. Show it only when `Build.VERSION.SDK_INT >= 30` and Bastion is not device owner (use the existing device-owner check the card already gets; no direct `DevicePolicyManager` call) (FR-001, research R8), keep `PROVISION_COMMAND` visible, and have the button open `SelfProvisionActivity`

**Checkpoint**: US1 works on a ready device (quickstart 1, 2, 6).

## Phase 4: User Story 2 - Clear guidance when the device is not ready (Priority: P2)

**Goal**: every blocker gets its own plain message and a settings shortcut. A failed attempt
changes nothing.

**Independent test**: quickstart checks 3, 4, 5, 9 and 10; US2-4 and US2-5 are covered by T024.

### Tests for User Story 2

- [X] T022 [P] [US2] Add synthetic fixtures in real device formats to `app/src/test/resources/provision/` (dumpsys account with 0, 1 and several accounts including made-up names; pm list users with 1 and 2 users; dpm list-owners with none, Bastion, and another package; dpm set-device-owner failure outputs for accounts, users and already-set). Never commit real account names
- [X] T023 [P] [US2] Extend `test/…/provision/DeviceChecksTest.kt` to cover every row of the contracts/adb-commands.md parsing table:
  - account types are deduplicated, and no fixture name appears in any result (data-model.md `SetupFailure.AccountsPresent.types`);
  - `Unknown` messages have `name=…` redacted (data-model.md `SetupFailure.Unknown.systemMessage`).
- [X] T024 [P] [US2] Extend `test/…/provision/SelfProvisionerTest.kt`:
  - checks run in the order ACCOUNTS → USERS → OWNERS and stop at the first failure;
  - SET_OWNER is never run when a check fails (FR-009);
  - an owner equal to `com.bastion.kiosk` → Done;
  - a SET_OWNER failure output maps to its variant;
  - Retry from Check re-runs only the checks.

### Implementation for User Story 2

- [X] T025 [US2] Implement `parseAccountTypes`, `parseUserCount`, `parseDeviceOwner`, the full `parseSetOwner` mapping and `redactNames` in `…/provision/DeviceChecks.kt`, per contracts/adb-commands.md (data-model.md `SetupFailure.AccountsPresent.types`, `SetupFailure.MultipleUsers.count`, `SetupFailure.OtherDeviceOwner.pkg`, `SetupFailure.Unknown.systemMessage`)
- [X] T026 [US2] Run the checks in `SelfProvisioner.finish` before SET_OWNER, in contract order, in `…/provision/SelfProvisioner.kt`
- [X] T027 [US2] Map failures in `…/provision/SelfProvisioner.kt` and `…/provision/PairingNotification.kt`:
  - port-finder timeouts → `PairingServiceNotFound` (pairing) and `WirelessDebuggingOff` (connect);
  - `ConnectionLost` during or after connect, including a key rejected at connect because the process died after pairing → `ConnectionLost` (retries from Pair);
  - notification permission refused → `NotificationsDenied`.
- [X] T028 [US2] Make Prepare live in `…/ui/setup/SelfProvisionActivity.kt`, re-checked on resume:
  - Wi-Fi connected, from `ConnectivityManager` `TRANSPORT_WIFI`;
  - Developer options, from `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED`;
  - Wireless debugging on, when `AdbPortFinder` finds this device's connect service;
  - "No accounts" shown as a reminder per contracts/setup-flow-ui.md;
  - "I'm ready" is disabled while Wi-Fi is off, and losing Wi-Fi in Prepare or Pair emits `SetupFailure.NoWifi` (data-model.md `SetupFailure`, FR-008);
  - shortcuts: `Settings.ACTION_SYNC_SETTINGS`, `ACTION_WIFI_SETTINGS`, `ACTION_APPLICATION_DEVELOPMENT_SETTINGS`, `ACTION_APP_NOTIFICATION_SETTINGS`.
- [X] T029 [US2] Add a plain-language message and shortcut for every `SetupFailure` variant (data-model.md `SetupFailure`) to the Failed screen in `…/ui/setup/SelfProvisionActivity.kt`, with string resources in `app/src/main/res/values/strings.xml`. AccountsPresent lists types only and says accounts can be re-added afterwards. Unknown shows the redacted system message. "Try again" sends `Retry`

**Checkpoint**: US1 and US2 both work (quickstart 1–6, 9, 10).

## Phase 5: User Story 3 - Leave nothing open behind (Priority: P3)

**Goal**: when the flow ends, the connection is closed and the key forgotten.

**Independent test**: quickstart checks 7 and 8.

### Tests for User Story 3

- [X] T030 [P] [US3] Extend `test/…/provision/SelfProvisionerTest.kt`:
  - `FakeAdbShell.closed` is true after Done, after Cancel, and after leaving from Failed;
  - no `AdbShell` call succeeds after close.

### Implementation for User Story 3

- [X] T031 [US3] Implement `SelfProvisionSession.close()` in `…/provision/SelfProvisionSession.kt` (data-model.md `SelfProvisionSession`): close the shell, null out the key pair, certificate and shell, reset state, and cancel the notification. Calling `open()` again generates a new key, so a fresh pairing code is required (SC-005)
- [X] T032 [US3] Call `SelfProvisionSession.close()` from `…/ui/setup/SelfProvisionActivity.kt` on Done (after the Done screen shows), on Cancel, and in `onDestroy` when `isFinishing` (FR-011)

**Checkpoint**: all stories work (quickstart 1–10).

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T033 [P] Add a "Set up without a computer" section to `README.md`: Android 11+, Wi-Fi, no accounts, notification reply, and turning Wireless debugging off afterwards
- [X] T034 Add a test or lint check that no code outside `…/provision/LibAdbShell.kt` opens a `Socket` or `URL` connection. The simplest form is a grep-based JVM test in `test/…/provision/LoopbackOnlyTest.kt` over `app/src/main/java` (FR-006, constitution III)
- [X] T035 Run `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew assembleDebug testDebugUnitTest lint`, check the exit code, and fix any failures
- [ ] T036 Run the quickstart on-device checks 1–10 (a person runs them; constitution Development Workflow) and set spec.md **Status** to Implemented once they pass

## Dependencies & Execution Order

### Phase Dependencies

- Setup (T001–T004) → Foundational (T005–T010) → US1 → US2 → US3 → Polish.
- US2 extends US1's `DeviceChecks`, `SelfProvisioner` and activity, so it follows US1. US3
  extends US1's session and activity, so it also follows US1, but it is independent of US2.

### Within Each User Story

- Tests are written before implementation and fail first.
- In US1: T013 and T014 (pure parts) come before T015–T017 (Android parts). T018 and T019
  need T017. T020 and T021 come last.

### Parallel Opportunities

- T005, T006 and T010 (different files).
- T011 and T012; T022, T023 and T024; T030.
- US2 and US3 can run in parallel after US1 if they touch different files. Both edit
  `SelfProvisionActivity.kt`, so put them in sequence there.
- T033 alongside anything else in Polish.

## Parallel Example: User Story 1

```text
T011 DeviceChecksTest (success parse)   |   T012 SelfProvisionerTest (happy path, wrong code)
then T013 DeviceChecks → T014 SelfProvisioner
then T015 LibAdbShell | T016 AdbPortFinder → T017 Session → T018 Notification | T019 Activity
```

## Implementation Strategy

### MVP First (User Story 1 Only)

Phases 1–3 give a working path on a ready device (no accounts, on Wi-Fi). Validate it with
quickstart 1, 2 and 6 on the SM-X133 once its accounts are removed.

### Incremental Delivery

1. US1: becomes device owner on a ready device.
2. US2: specific guidance for every blocker. This is what makes it usable by first-time admins.
3. US3: closes the connection and forgets the key.
4. Polish: README, the loopback-only guard, the full build, and the on-device run.

## Notes

- Never log or display account names. Fixtures are synthetic.
- No `DevicePolicyManager` calls are added. The existing setup screen detects device owner on
  resume.
- Commit after each phase only when asked.
