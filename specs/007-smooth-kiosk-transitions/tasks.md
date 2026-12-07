---
description: "Tasks for 007 smooth kiosk start and stop"
---

# Tasks: Smooth Kiosk Start and Stop

**Input**: Design documents from `/specs/007-smooth-kiosk-transitions/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/kiosk-switch.md,
contracts/admin-ui.md, quickstart.md

**Tests**: Constitution V requires JVM tests for decision code: the stop order, the stop runner,
and the switch state. Write each test first and watch it fail. On-device scenarios are checked
with quickstart.md. Existing tests MUST keep passing.

**Paths**:
- Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`, abbreviated `…/`.
- Tests live under `app/src/test/java/com/bastion/kiosk/`, abbreviated `test/…/`.

**Device rule**: never install directly on the tablet and never change device settings. On-device
checks run on a test release that the owner cuts, delivered through Bastion's in-app update.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story this task belongs to (US1–US3 in spec.md)

---

## Phase 1: Setup

- [X] T001 Create branch `007-smooth-kiosk-transitions` from `master` (constitution workflow: one branch per feature) and do all later tasks on it. Run `./gradlew assembleDebug testDebugUnitTest lint` there and record that it passes as a baseline note at the end of `specs/007-smooth-kiosk-transitions/quickstart.md`.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the pure switch logic and the `switching` state that every story uses.

- [X] T002 [P] Write `test/…/policy/SwitchGateTest.kt` (fails first). It covers:
  - The values and transitions of `data-model.md` `KioskSwitch` (IDLE, STARTING, STOPPING).
  - `tryBegin(STARTING)` and `tryBegin(STOPPING)` return false while another switch runs, and
    leave the state unchanged.
  - `end()` always returns the state to IDLE.
- [X] T003 [P] Write `test/…/policy/StopSequenceTest.kt` (fails first). It covers `StopSequence.steps(lockTaskActive, hasLeaveAction)` for all 4 input combinations, per the inclusion rules of `data-model.md` `StopStep` (`CUT_KIOSK_APPS`, `LEAVE_LOCK_TASK`, `APPLY_OFF_PLAN`). The list always ends with `APPLY_OFF_PLAN`.
- [X] T004 [P] Write `test/…/policy/StopRunnerTest.kt` (fails first). It runs `StopSequence.run(...)` against `test/…/policy/FakeKioskPolicy.kt` with a recording leave action and a recording off-plan action. Assert:
  - The first policy call is `setLockTaskPackages(listOf(self))`.
  - The leave action runs after it and before the off plan.
  - When `CUT_KIOSK_APPS` throws, the leave action is skipped and the off plan still runs.
  - When the leave action throws, the off plan still runs (contracts/kiosk-switch.md failure rule).
  - With a leave action that suspends for 10 s of virtual time, the off plan starts only after it returns. No step waits on a fixed time (FR-011).
  - Each step is reported through the log callback with names from the contract's Logging section.
- [X] T005 [P] Implement `…/policy/SwitchGate.kt`. It holds `enum class KioskSwitch` per `data-model.md` `KioskSwitch`, plus `class SwitchGate` with `state: StateFlow<KioskSwitch>`, `tryBegin(kind): Boolean` (atomic compare-and-set from IDLE) and `end()`. Pure Kotlin, no Android imports. T002 passes.
- [X] T006 [P] Implement `…/policy/StopSequence.kt`. Pure Kotlin, no Android imports. It has:
  - `enum class StopStep` and `fun steps(lockTaskActive, hasLeaveAction): List<StopStep>`, per `data-model.md` `StopStep`.
  - `suspend fun run(steps, policy: KioskPolicy, self: String, leave: (suspend () -> Unit)?, applyOffPlan: suspend () -> Unit, log: (String) -> Unit)`, which runs the steps in order with the failure rule from contracts/kiosk-switch.md.

  T003 and T004 pass.
- [X] T007 Wire `SwitchGate` into `…/policy/KioskController.kt`:
  - Expose `val switching: StateFlow<KioskSwitch>`.
  - `start()` calls `tryBegin(STARTING)` before checking `startProblems`. Its return type becomes `List<StartProblem>?`, and a busy call returns `null` and logs `Bastion.Switch: busy` (contracts/kiosk-switch.md). Update every `start()` caller to treat `null` as "do nothing": `handleBootIfNeeded` in this file, `…/ui/AdminActivity.kt`, and any other caller `grep -rn 'controller.start()'` finds.
  - `stop()` calls `tryBegin(STOPPING)`; a busy call returns at once.
  - Both call `end()` in `finally`.
  - The existing mutex stays for `reapply`, `allowFilePicker` and the boot decision (`data-model.md` `KioskSwitch` rules).

**Checkpoint**: `./gradlew testDebugUnitTest` passes; behavior on the device is unchanged.

---

## Phase 3: User Story 1 - Stop kiosk without the admin screen vanishing (Priority: P1) 🎯 MVP

**Goal**: Stop keeps the same admin screen on screen, closes the kiosk apps underneath, and never
shows the launcher (FR-001, FR-002, FR-003, FR-008, FR-010, FR-011, FR-013, FR-014).

**Independent Test**: quickstart G1, then Q1–Q4, Q10, Q11, Q13 and Q14.

- [X] T008 [US1] Change `stop()` in `…/policy/KioskController.kt` to `stop(leaveLockTask: (suspend () -> Unit)? = null)`, per contracts/kiosk-switch.md:
  - Write `store.setActive(false)` first.
  - Read `lockTaskActive` from `ActivityManager.lockTaskModeState != LOCK_TASK_MODE_NONE`.
  - Run `StopSequence.run`, where `applyOffPlan` is today's `applyPlan(config, active = false)` and `leave` runs on `Dispatchers.Main`.
  - Log each step with elapsed ms under tag `Bastion.Switch`.

  `handleBootIfNeeded`, `removeDeviceOwner` and `…/recovery/RecoveryReceiver.kt` keep calling `stop()` with no leave action (research R7).
- [X] T009 [US1] Make `PinActivity` and `AdminActivity` open for subclassing:
  - `open class` in `…/ui/PinActivity.kt` and `…/ui/AdminActivity.kt`.
  - In `PinActivity`, a `protected open fun openAdmin()` that `unlocked()` calls, defaulting to `AdminActivity.open(this, unlocked = true)`.
  - In `AdminActivity`, a `protected open fun openPin()` that `onResume`'s re-lock path calls, defaulting to `PinActivity.open(this)`.
  - In `AdminActivity`, a `protected open fun leaveAction(): (suspend () -> Unit)? = null`. Only `SessionAdminActivity` overrides it (T011), so the launcher admin entry never passes a leave action.
- [X] T010 [P] [US1] Create `…/ui/KioskReturn.kt` with `object KioskReturn { fun toKiosk(activity: Activity) }`, per research R3 "Returning to kiosk":
  - In single-app mode with no fallback showing, start the pinned package's launch intent with `FLAG_ACTIVITY_NEW_TASK` and no lock task change, then `finish()`.
  - Otherwise just `finish()`.

  Add a `@Volatile` companion flag `fallbackShowing` to `…/ui/KioskHomeActivity.kt`, set whenever `fallback` changes, which `KioskReturn` reads. Read the config through `BastionApp.from(activity).store` off the main thread, then finish on the main thread.
- [X] T011 [US1] Create `…/ui/SessionActivities.kt` with two subclasses (research R3). Needs T009 and T010.
  - `class SessionPinActivity : PinActivity()`:
    - `openAdmin()` unlocks the session and starts `SessionAdminActivity` without `NEW_TASK`, then finishes.
    - Back calls `KioskReturn.toKiosk(this)` (T010), through an `OnBackPressedDispatcher` callback.
  - `class SessionAdminActivity : AdminActivity()`:
    - `openPin()` starts `SessionPinActivity` without `NEW_TASK`.
    - Tracks the instance on screen: a companion `WeakReference<SessionAdminActivity>`, set in `onCreate` and cleared in `onDestroy` only if it still points at this instance, read through `SessionAdminActivity.onScreen()`. A rotation replaces the old instance with the new one on the main thread, so a main-thread read always gets the live one.
    - Overrides `leaveAction()` (T009) to return `{ (onScreen() ?: error("no session admin on screen")).stopLockTask() }`. It resolves the activity when the step runs and never captures `this` (contracts/kiosk-switch.md Callers).
  - Companion `SessionPinActivity.open(context)` starts it with `FLAG_ACTIVITY_NEW_TASK`. With the package's default affinity it joins the kiosk home's task.
- [X] T012 [US1] Declare both session activities in `app/src/main/AndroidManifest.xml`: `exported="false"`, `excludeFromRecents="true"`, no `taskAffinity` attribute (package default, the same as `KioskHomeActivity`), and no `launchMode` (standard).
- [X] T013 [US1] Route every in-session PIN entry to `SessionPinActivity.open(...)`: the corner taps in `StartingScreen` and `AppGridContent`, and the fallback screen's `onAdmin`, all in `…/ui/KioskHomeActivity.kt`, plus `openPin()` in `…/exit/ComboKeyService.kt`. Leave the combo-lost path (`KioskHomeActivity.open(comboLost = true)`) and every off-kiosk `AdminActivity.open` caller unchanged.
- [X] T014 [US1] In `…/ui/AdminActivity.kt`:
  - In `actions.stop()`, call `app.controller.stop(leaveAction())` (hook from T009), then `AdminSession.lock()`.
  - Remove the reopen: `reopenedAt`, `reopenedAfterStop()`, `REOPEN_WINDOW_MS`, and the `open(applicationContext, unlocked = false)` call after stop. The screen stays on the admin home page (FR-003).
  - Make `actions.backToKiosk()` call `AdminSession.lock()` then `KioskReturn.toKiosk(this)`.
- [X] T015 [US1] In `…/ui/KioskHomeActivity.kt` `forwardHome()`, remove the `AdminActivity.reopenedAfterStop()` check (research R4), and update the class KDoc to say PIN and admin open in this task during a session.
- [ ] T016 [US1] Run `./gradlew assembleDebug testDebugUnitTest lint`. Then the owner cuts a test release and runs **quickstart G1** on the tablet. **Stop here if G1 fails**: apply G1-F, and if that also fails take FR-001 back to the owner before any further task.
- [ ] T017 [US1] On the tablet with the G1 build, run quickstart Q1, Q2, Q3, Q4, Q10 (rotation part), Q11, Q13 and Q14, and record pass or fail per row in `specs/007-smooth-kiosk-transitions/quickstart.md` (a results note under the table).

**Checkpoint**: Stop no longer closes the admin screen or flashes the launcher in either mode.

---

## Phase 4: User Story 2 - Start and Stop respond at once (Priority: P1)

**Goal**: no freeze, progress at once, one switch at a time (FR-004, FR-005, FR-006, FR-012).

**Independent Test**: quickstart Q5–Q10.

- [X] T018 [US2] Move every policy and Knox call off the main thread in `…/policy/KioskController.kt`:
  - Add a constructor parameter `io: CoroutineDispatcher`.
  - Wrap `applyPlan`, the `CUT_KIOSK_APPS` call and Knox calls in `withContext(io)`.
  - Run each switch body under `withContext(NonCancellable)`, so finishing the admin screen never cancels a half-applied switch.
  - Keep `LEAVE_LOCK_TASK` and `KioskHomeActivity.open` on `Dispatchers.Main`.

  Pass `Dispatchers.IO` from `…/BastionApp.kt` (contracts/kiosk-switch.md Threading).
- [X] T019 [US2] In `start()` in `…/policy/KioskController.kt`, log `on-plan`, `open-home` and `done` with elapsed ms under `Bastion.Switch`. Keep today's order: allowlist first, plan, Knox, then open the home (research R6).
- [X] T020 [P] [US2] Add a `busy: Boolean = false` parameter to `PrimaryButton`, `DestructiveButton` and `TonalButton` in `…/ui/components/Buttons.kt`. When busy, show a small `CircularProgressIndicator` in place of the label, disable the button, and keep the label as the content description ("Starting kiosk" / "Stopping kiosk" passed by the caller).
- [X] T021 [US2] Add `switching: KioskSwitch = KioskSwitch.IDLE` (`data-model.md` `KioskSwitch`) to `AdminUi` in `…/ui/admin/AdminModel.kt`. Fill it in `…/ui/AdminActivity.kt` from `app.controller.switching.collectAsState()`.
- [X] T022 [US2] Choose the bottom bar in `…/ui/admin/AdminHome.kt` from `ui.switching` first, then `state.active`, per the table in contracts/admin-ui.md:
  - STARTING: Start kiosk busy.
  - STOPPING: Back to kiosk disabled, Stop kiosk busy.
  - The status line changes only when the switch returns to IDLE.
- [X] T023 [US2] In `…/ui/AdminActivity.kt`, `actions.start()`, `actions.stop()` and `actions.backToKiosk()` do nothing while `app.controller.switching.value != IDLE` (FR-005). `start()` finishes the screen only when `controller.start()` returns an empty list. On `null` (busy) it does nothing; on problems it refreshes as today.
- [X] T024 [P] [US2] Update `…/ui/admin/PreviewAdmin.kt` for the new `AdminUi.switching` field, and add light and dark previews of the STARTING and STOPPING bottom bars.
- [ ] T025 [US2] On the tablet with a new test release, run quickstart Q5–Q10 and record results in `specs/007-smooth-kiosk-transitions/quickstart.md`.

**Checkpoint**: no freeze; progress shows on the tap frame; duplicate taps are dropped.

---

## Phase 5: User Story 3 - Clean handoff from admin to kiosk content (Priority: P2)

**Goal**: start goes from the admin screen to the kiosk content with no return of the admin
screen and no launcher (FR-007).

**Independent Test**: quickstart Q5 recordings in both modes.

- [X] T026 [US3] Review `…/ui/AdminActivity.kt` `actions.start()` and `…/policy/KioskController.kt` `start()` against contracts/kiosk-switch.md "start()". The admin `finish()` runs only after `KioskHomeActivity.open` has been called. Neither `SessionAdminActivity` nor the launcher admin reopens after start. Fix any deviation, and record the result (pass, or what was fixed) in `specs/007-smooth-kiosk-transitions/quickstart.md` under the Q5 results.
- [ ] T027 [US3] On the tablet, screen-record 10 starts in each mode, and confirm the sequence is admin, then optionally the starting screen, then kiosk content, with no launcher and no admin return. Record results in `specs/007-smooth-kiosk-transitions/quickstart.md`.

---

## Phase 6: Polish & cross-cutting

- [X] T028 [P] Remove stale comments and KDoc that mention reopening the admin after stop, in `…/ui/AdminActivity.kt` and `…/ui/KioskHomeActivity.kt`. Update the "Stop kiosk" line in `README.md` only if its wording no longer matches.
- [X] T029 Run `./gradlew assembleDebug testDebugUnitTest lint` and confirm it passes (constitution V).
- [ ] T030 Run quickstart Q12 (`dumpsys device_policy`) after the full run and confirm the kiosk-on and kiosk-off states match `KioskPlannerTest`. Then review the change against constitution I, II and V and note the result in the PR description.

---

## Dependencies & Execution Order

- **Setup (T001)** → **Foundational (T002–T007)** → US1 → US2 → US3 → Polish.
- **US1** needs T005–T008. **G1 (T016) gates everything after it.** If G1 fails, US2's UI work
  waits for the owner's decision on FR-001.
- **US2** builds on US1's `stop(leaveLockTask)`. Its dispatcher change (T018) is independent of
  the UI tasks (T020–T024).
- **US3** is a review and verification pass over the start path, after T018/T019.
- **006**: build 007 first (plan "Coordination with 006"). 006 tasks that touch
  `KioskController` (T031, T036 and its animation task) apply to the structure produced by
  T007, T008 and T018.

## Parallel Opportunities

- **T002, T003, T004**: three new test files.
- **T005 and T006**: two new source files, once their tests exist.
- **T020 and T024**: `Buttons.kt` and `PreviewAdmin.kt` don't touch the other US2 files.
- **US1**: T010 (`KioskReturn.kt`, plus a flag in `KioskHomeActivity.kt`) can run alongside T009. T011 needs both; T012 follows T011.

```text
# Foundational, together:
T002 SwitchGateTest   T003 StopSequenceTest   T004 StopRunnerTest
# then:
T005 SwitchGate.kt    T006 StopSequence.kt
```

## Implementation Strategy

1. **MVP = US1**: T001–T017. This fixes the most visible problem (vanish and flash) and runs the
   G1 gate early, before any UI polish depends on the task layout.
2. **US2**: removes the freeze and adds progress. Release and check Q5–Q10.
3. **US3 + Polish**: verify the start handoff, clean up, and run the full quickstart.

Release a test build after each story, through the owner. Do not install directly.
