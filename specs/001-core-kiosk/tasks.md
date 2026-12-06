# Tasks: Core Kiosk Mode

**Input**: Design documents from `/specs/001-core-kiosk/`
**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/kiosk-policy.md, quickstart.md

**Tests**: Required for pure policy logic (constitution V). Paths are relative to the repo root;
Kotlin sources live under `app/src/main/java/com/bastion/kiosk/` (abbreviated `…/`) and tests
under `app/src/test/java/com/bastion/kiosk/` (abbreviated `test/…/`).

## Phase 1: Setup

- [X] T001 Create Gradle project: `settings.gradle.kts`, root `build.gradle.kts`, `gradle/libs.versions.toml` with research R1 versions, `gradle.properties`, Gradle 9.8.1 wrapper, `.gitignore` (incl. `app/libs/*.jar`, `local.properties`)
- [X] T002 Create `app/build.gradle.kts` (namespace/applicationId `com.bastion.kiosk`, min 28, target 36, compile 37.2, Compose, JDK 21 toolchain, unit test deps) with conditional `src/knox/java` + `compileOnly(files("libs/knoxsdk.jar"))` when the jar exists, and `BuildConfig.KNOX_SDK` flag
- [X] T003 [P] Create `app/src/main/AndroidManifest.xml` skeleton (application, launcher queries) and `app/src/debug/AndroidManifest.xml` with `android:testOnly="true"`
- [X] T004 [P] Create Compose theme in `…/ui/theme/Theme.kt` and app icon resources in `app/src/main/res/`
- [X] T005 Verify `./gradlew assembleDebug` succeeds on the empty app

## Phase 2: Foundational

- [X] T006 [P] Define config types per data-model.md `KioskConfig.mode`, `KioskConfig.allowedPackages`, `KioskConfig.fullScreen`, `KioskConfig.statusBar`, `KioskConfig.bootBehavior`, `KioskConfig.hardening` (all `Hardening.*` defaults) and `KioskState.*` in `…/config/KioskConfig.kt`
- [X] T007 Implement DataStore-backed `KioskConfigStore` (read as Flow, synchronous-await writes for `KioskState.active` per data-model.md) in `…/config/KioskConfigStore.kt`
- [X] T008 [P] Define `KioskPolicy` and `KnoxPolicy` interfaces per contracts/kiosk-policy.md in `…/policy/KioskPolicy.kt` and `…/knox/KnoxPolicy.kt`
- [X] T009 [P] Implement `FakeKioskPolicy` recording calls in `test/…/policy/FakeKioskPolicy.kt`; `PlanApplier` + `PlanApplierTest` (order, start/stop symmetry, idempotence)
- [X] T010 Implement `DpmKioskPolicy` (DPM calls, R2/R3/R7) in `…/policy/DpmKioskPolicy.kt`
- [X] T011 [P] Implement `NoKnoxPolicy` in `…/knox/KnoxPolicy.kt` and `KnoxPolicyFactory` in `app/src/noknox/java/…` and `app/src/knox/java/…` (Gradle picks one by jar presence)
- [X] T012 [P] Implement `BastionAdminReceiver` and `app/src/main/res/xml/device_admin.xml`; register in manifest
- [X] T013 Implement `BastionApp` wiring store, policy, Knox policy and controller in `…/BastionApp.kt`
- [X] T014 [P] Write `PinHasher` tests (round trip, salt uniqueness) in `test/…/auth/PinTest.kt`
- [X] T015 [P] Write `PinGate` tests (4–8 digits, 5 fails → 30 s, doubling, 15 min cap, survives restart) per data-model.md `AdminCredential.failedAttempts`, `AdminCredential.lockoutUntilWall` in `test/…/auth/PinTest.kt`
- [X] T016 Implement `PinHasher` (data-model.md `AdminCredential.pinHash`, `AdminCredential.pinSalt`) and `PinGate` in `…/auth/`
- [X] T017 Implement `PinActivity` (PIN entry, lockout countdown) in `…/ui/PinActivity.kt`

**Checkpoint**: foundation builds; PIN tests pass.

## Phase 3: User Story 1 - Lock the device to one app (P1) 🎯 MVP

**Goal**: single-app kiosk with PIN + combo exit and relaunch.
**Independent Test**: quickstart steps 1–5.

- [X] T018 [P] [US1] Write `KioskPlanner` tests for single-app plans (packages, features, restrictions on/off symmetry) in `test/…/policy/KioskPlannerTest.kt`
- [X] T019 [P] [US1] Write `ComboDetector` tests (both volume keys ≥ 3000 ms fires once; release early, single key, key repeat do not) in `test/…/exit/ComboDetectorTest.kt`
- [X] T020 [P] [US1] Write `RelaunchTracker` tests (3 failures / 60 s → fallback) in `test/…/policy/RelaunchTrackerTest.kt`
- [X] T021 [US1] Implement `PolicyPlan` and `KioskPlanner` in `…/policy/`
- [X] T022 [US1] Implement `KioskController` (start/stop, record `KioskState.active` first, apply plan idempotently, Bastion HOME rule R4) in `…/policy/KioskController.kt`
- [X] T023 [US1] Implement `ComboDetector` and `ComboKeyService` + `app/src/main/res/xml/combo_key_service.xml` (key filter only, never consumes) in `…/exit/`
- [X] T024 [US1] Implement `RelaunchTracker` in `…/policy/RelaunchTracker.kt`
- [X] T025 [US1] Implement `KioskHomeActivity` (lock task root, launches pinned app, relaunch on resume, fallback screen, corner 5-tap gesture, HOME forwarding when kiosk off) in `…/ui/KioskHomeActivity.kt` and `…/ui/FallbackScreen.kt`
- [X] T026 [US1] Implement setup screens: not-device-owner instructions (FR-002), PIN creation, key-combo service prompt (FR-008a) in `…/ui/setup/SetupSection.kt`
- [X] T027 [US1] Implement app picker (launchable apps with name + icon) in `…/ui/apps/AppPicker.kt`
- [X] T028 [US1] Implement `AdminActivity` (status, mode, start kiosk; reachable only via PIN while kiosk runs, FR-017) in `…/ui/AdminActivity.kt`
- [X] T029 [US1] Implement `RecoveryReceiver` guarded by `android.permission.DUMP` (R8) in `…/recovery/RecoveryReceiver.kt`
- [X] T030 [US1] Register activities, services, receivers, HOME intent filter and `<queries>` in `app/src/main/AndroidManifest.xml`

**Checkpoint**: US1 works on a provisioned device.

## Phase 4: User Story 2 - Boot behavior (P1)

**Goal**: always / restore / off at boot with no gap.
**Independent Test**: quickstart step 6.

- [X] T031 [P] [US2] Write `BootDecider` tests for every data-model.md `KioskConfig.bootBehavior` × `KioskState.active` × device-owner × startable combination in `test/…/boot/BootDeciderTest.kt`
- [X] T032 [US2] Implement `BootDecider` in `…/boot/BootDecider.kt`
- [X] T033 [US2] Implement `BootReceiver` (BOOT_COMPLETED) and run the decision from `KioskHomeActivity.onCreate` in `…/boot/BootReceiver.kt`
- [X] T034 [US2] Add boot behavior setting to the settings screen in `…/ui/settings/SettingsScreen.kt`

## Phase 5: User Story 3 - Full screen and status bar (P2)

**Goal**: display toggles applied live.
**Independent Test**: quickstart step 7.

- [X] T035 [P] [US3] Extend `KioskPlannerTest` for data-model.md `KioskConfig.fullScreen` / `KioskConfig.statusBar` feature flags in `test/…/policy/KioskPlannerTest.kt`
- [X] T036 [US3] Implement display flags in `KioskPlanner` and immersive mode in Bastion activities (`…/ui/Immersive.kt`)
- [X] T037 [US3] Add display toggles to settings; controller re-applies plan on config change while active (≤ 2 s, FR-015) in `…/ui/settings/SettingsScreen.kt` and `…/policy/KioskController.kt`

## Phase 6: User Story 4 - Multiple apps (P2)

**Goal**: kiosk home with allowed apps only.
**Independent Test**: quickstart step 8.

- [X] T038 [P] [US4] Extend `KioskPlannerTest` for multi-app plans in `test/…/policy/KioskPlannerTest.kt`
- [X] T039 [US4] Multi-select in app picker and kiosk home grid in `…/ui/apps/AppPicker.kt` and `…/ui/KioskHomeActivity.kt`

## Phase 7: Hardening toggles (FR-016b, supports US1)

- [X] T040 [P] Extend `KioskPlannerTest` for every data-model.md `Hardening.*` field and the safe-boot "always" rule in `test/…/policy/KioskPlannerTest.kt`
- [X] T041 Implement hardening restrictions in `KioskPlanner` and toggles in `…/ui/settings/HardeningSection.kt`

## Phase 8: User Story 5 - Samsung Knox extras (P3)

**Goal**: Knox license activation and Knox-only controls on Samsung devices.
**Independent Test**: quickstart step 9 (Samsung + license); non-Samsung shows "unavailable".

- [X] T042 [P] [US5] Extend `KioskPlannerTest` for data-model.md `KnoxOptions.*` (only when Knox ready, bars only in full screen, cleared on stop) in `test/…/policy/KioskPlannerTest.kt`
- [X] T043 [US5] Define `KnoxPolicy` operations and `KnoxStatus` (data-model.md `KnoxLicense.status`) in `…/knox/KnoxPolicy.kt`; persist data-model.md `KnoxLicense.licenseKey` in `…/config/KioskConfigStore.kt`
- [X] T044 [US5] Implement `SamsungKnoxPolicy` (detection, license activation, `KioskMode`/`RestrictionPolicy` calls, hard-key report registration per research R9) in `app/src/knox/java/com/bastion/kiosk/knox/SamsungKnoxPolicy.kt`
- [X] T045 [US5] Implement `KnoxKeyReceiver` feeding the combo (FR-022) in `app/src/knox/java/com/bastion/kiosk/knox/KnoxKeyReceiver.kt` (registered at runtime) with pure `…/exit/LongPressPair.kt` + test; Knox permissions in `app/src/main/AndroidManifest.xml`
- [X] T046 [US5] Knox section in settings (status, key entry, toggles) in `…/ui/settings/KnoxSection.kt`

## Phase N: Polish

- [X] T047 [P] Write `README.md` (what Bastion is, build, provisioning, recovery)
- [X] T048 Run `./gradlew assembleDebug testDebugUnitTest lint` and fix failures

## Dependencies

Setup → Foundational → US1 → (US2, US3, US4, Hardening, US5 in any order) → Polish. US2–US4 touch
`KioskPlanner`/settings, so run them one after another, not in parallel.

## Parallel Examples

- Foundational: T006, T008, T009, T011, T012, T014, T015 together.
- US1: T018, T019, T020 together, before T021–T024.

## Implementation Strategy

MVP = Phases 1–3 (single-app kiosk with exit and recovery). Then US2 (boot), then US3/US4,
hardening, Knox, polish. Validate each phase with its quickstart step.
