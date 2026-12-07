# Implementation Plan: Smooth Kiosk Start and Stop

**Branch**: `007-smooth-kiosk-transitions` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/007-smooth-kiosk-transitions/spec.md`

## Summary

Start and Stop freeze, and Stop makes the admin screen vanish while the normal launcher flashes.

- **Freeze (R1)**: every policy call runs on the UI thread. The worst is granting or releasing
  each kiosk app's runtime permissions one binder call at a time.
- **Vanish (R2)**: `stop()` empties the lock task allowlist. Android then finishes every locked
  task, the admin task included, and Bastion reopens it.
- **Flash (R4)**: Bastion's HOME resumes in the gap and forwards to the previous launcher unless a
  3-second "just reopened" window is open.

The approach has three parts:

- **Off-main switch**: run every switch off the main thread, with a `switching` state the admin
  screen uses for progress and to drop duplicate taps (R5).
- **Stop order**: cut only the kiosk apps from the allowlist, then leave lock task from the
  admin's own task, then apply the rest of the kiosk-off plan (contracts/kiosk-switch.md).
  Android keeps a task that leaves lock task while it is the root locked task.
- **One Bastion task**: while kiosk is on, session versions of the PIN and admin screens open
  inside the kiosk home's task, so that task is the only locked Bastion task in every mode (R3).
  Back to kiosk brings the pinned app forward directly. This also removes the
  reopen and the 3-second window.

Start keeps its order, minus the freeze (R6). Gate G1 in quickstart.md confirms the task layout
on the tablet before the UI work.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**: none new. kotlinx-coroutines (already used) for dispatchers and
`StateFlow`.

**Storage**: none new. `KioskSwitch` is in memory only (data-model.md).

**Testing**:
- JUnit 4 + kotlinx-coroutines-test on the JVM: `StopSequence`, `SwitchGate`, and the stop runner
  against `FakeKioskPolicy`, which records call order.
- On-device checks are in quickstart.md (G1, Q1–Q14).

**Target Platform**: Android 9+ (minSdk 28) unchanged. The lock task paths used have existed
since Android 9. G1 confirms them on the test tablet.

**Project Type**: mobile app (single `app` module)

**Performance Goals**: tap feedback ≤ 0.1 s. Stop shows kiosk off ≤ 1 s and start shows kiosk
content ≤ 2 s, both in 19/20 runs. No UI stall over 0.5 s (spec SC-002 to SC-005).

**Constraints**:
- No policy is dropped or weakened. The kiosk-on and kiosk-off plans are unchanged
  (`KioskPlanner` untouched).
- No overlays, accessibility tricks or hidden APIs (constitution I).
- A failed step never leaves kiosk half on (II).
- No direct installs or device-setting changes during verification (owner rule).

**Scale/Scope**:
- 2 new small policy files: `StopSequence.kt` and `SwitchGate.kt`, the latter holding
  `KioskSwitch`.
- 3 small UI files: 2 session subclasses and `KioskReturn`.
- Changes to `KioskController`, `KioskHomeActivity`, `AdminActivity`, `PinActivity`,
  `ComboKeyService`, `AdminHome`, `BastionApp` and the manifest.
- 3 new test files.

## Constitution Check

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS. Enforcement is the same DPM policies, applied in a different order and thread. Leaving lock task uses the public `Activity.stopLockTask()`. No overlay or accessibility use: the combo service only gains a different target to open. |
| II. No lockout | PASS. Every step's failure falls through to the full kiosk-off plan, whose empty allowlist ends lock task as today (contracts failure rule). The PIN, combo and corner-tap exits are unchanged. Removing the time-window HOME hack doesn't affect recovery. |
| III. Local / offline | PASS. No network. |
| IV. Kotlin/Compose, one seam | PASS. All DPM calls still go through `KioskPolicy`, called only by `KioskController`. `stopLockTask` is an `Activity` method, passed in as an action. |
| V. Policy logic tested | PASS. The stop order and switch state are pure and JVM-tested. Each acceptance scenario maps to quickstart Q1–Q14. |
| VI. Simplicity | PASS. Two thin session subclasses instead of a new admin UI. No stored state, no new settings. The timing hack is removed. |

Re-checked after Phase 1 design: no change. G1 must pass on the tablet before the admin-UI tasks.
If G1-F is needed and fails, FR-001 goes back to the owner (quickstart.md).

## Project Structure

### Documentation (this feature)

```text
specs/007-smooth-kiosk-transitions/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── kiosk-switch.md
│   └── admin-ui.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/
├── policy/
│   ├── StopSequence.kt        # new: pure steps() + run() over KioskPolicy
│   ├── SwitchGate.kt          # new, pure: KioskSwitch state + tryBegin/end
│   └── KioskController.kt     # switching flow; off-main apply; stop steps; Bastion.Switch logs
├── ui/
│   ├── KioskHomeActivity.kt   # opens PIN in its own task; handles "open PIN" extra; drops reopen check
│   ├── SessionActivities.kt   # new: SessionPinActivity, SessionAdminActivity (kiosk home task)
│   ├── KioskReturn.kt         # new: back to the pinned app / grid without resuming the home
│   ├── AdminActivity.kt       # leaveAction() hook; reopen + reopenedAfterStop removed; progress state
│   ├── PinActivity.kt         # opens the session admin when kiosk is on
│   └── admin/AdminHome.kt     # bottom bar from switching state (contracts/admin-ui.md)
├── exit/ComboKeyService.kt    # opens the kiosk home with "open PIN" instead of PinActivity directly
├── BastionApp.kt              # passes a background dispatcher to KioskController
app/src/main/AndroidManifest.xml  # SessionPinActivity, SessionAdminActivity (package affinity)

app/src/test/java/com/bastion/kiosk/policy/
├── StopSequenceTest.kt        # new
├── StopRunnerTest.kt          # new
├── SwitchGateTest.kt          # new
└── FakeKioskPolicy.kt         # records call order (unchanged)
```

**Structure Decision**: one `app` module (VI). The pure switch logic sits next to the other
policy code, so it is tested the same way.

## Coordination with 006 (quiet other apps)

Both features are planned. Neither is implemented (research R8).

- **Order**: build 007 first. It reshapes `KioskController.start/stop/applyPlan`, which 006
  extends. It is smaller and gated independently (G1 here, §0 there).
- **006 tasks to apply to the new structure**:
  - T031 (start adds no wait): still true.
  - 006's animation setting in `applyPlan`: now runs off the main thread, and is restored in
    `APPLY_OFF_PLAN` after the admin has settled.
  - T036 (`removeDeviceOwner` awaits restore): unaffected.
  - T039 (`AdminHome` status card): a different block of the same file.
- **Budget**: 006's SC-002 (kiosk start ≤ 0.5 s slower) is measured on top of 007's SC-004
  baseline.

## Complexity Tracking

No constitution violations to justify.
