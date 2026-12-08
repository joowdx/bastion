# Tasks: Kiosk Dock

**Input**: Design documents from `/specs/011-kiosk-dock/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/kiosk-dock.md, quickstart.md

**Tests**: JVM tests for the pure dock decision (constitution V); visual scenarios are quickstart checks.

## Phase 1: Setup

None: no new dependencies or modules.

## Phase 2: Foundational

- [x] T001 Create `DockModel`, `DockMain`, `DockFill` (None, Sweep, Steps) and `DockModel.of(Input)` implementing the stage rules and every field of data-model.md `DockModel` (`DockModel.backShown`, `DockModel.backEnabled`, `DockModel.main`, `DockModel.label`, `DockModel.mainEnabled`, `DockModel.mainDisabledLook`, `DockModel.fill`, `DockModel.state`, `DockModel.runLine`, `DockModel.progressDescription`) in app/src/main/java/com/bastion/kiosk/ui/admin/DockModel.kt
- [x] T002 [P] Write `DockModelTest` covering each stage row in data-model.md (starting, stopping, active idle, active with a run, off running stepped, off running setup, off waiting, off idle, off with problems, a start tap allowed during a run) in app/src/test/java/com/bastion/kiosk/ui/admin/DockModelTest.kt

## Phase 3: User Story 1 - State and action in one dock (P1) 🎯 MVP

**Goal**: The state shows once, in a bottom dock beside its buttons.

**Independent test**: quickstart steps 1–4 and 6.

- [x] T003 [US1] Create `ProgressButton` (pill, 52dp, container colour from START/STOP, disabled look, label `Crossfade`, `enabled` that ignores taps without changing colour) in app/src/main/java/com/bastion/kiosk/ui/components/ProgressButton.kt
- [x] T004 [US1] Create `KioskDock` composable: state line, 009 hours lines (moved from AdminHome), run line, all in one merged polite live region (FR-016), and the split button row as a custom `Layout` driven by `backShare` (research R1) in app/src/main/java/com/bastion/kiosk/ui/admin/KioskDock.kt
- [x] T005 [US1] Restructure `AdminHome`: drop the header status, drop the status card, keep the no-apps and app-control warning rows in a group only when one applies, keep the setup checklist, and set the bottom bar to `KioskDock` for device owners in app/src/main/java/com/bastion/kiosk/ui/admin/AdminHome.kt
- [x] T006 [US1] Update the home previews for each stage (off, on, starting, stopping, restoring, waiting, hours) in app/src/main/java/com/bastion/kiosk/ui/admin/AdminHome.kt and app/src/main/java/com/bastion/kiosk/ui/admin/PreviewAdmin.kt

## Phase 4: User Story 2 - The button shows the progress (P1)

**Goal**: The tapped button carries the sweep or the stepped fill.

**Independent test**: quickstart steps 5, 7 and 8.

- [x] T007 [US2] Add the fill to `ProgressButton`: stepped fill to an animated fraction, a sweep band on an infinite transition, fill alpha in/out, and the still hourglass beside the label when animations are off (research R3, `DockModel.fill`) in app/src/main/java/com/bastion/kiosk/ui/components/ProgressButton.kt
- [x] T008 [US2] Wire `DockModel.fill`, `DockModel.mainEnabled` and `DockModel.progressDescription` into the dock's main button, with progress range semantics for a stepped fill, in app/src/main/java/com/bastion/kiosk/ui/admin/KioskDock.kt

## Phase 5: User Story 3 - Nothing jumps (P2)

**Goal**: Every dock change morphs in place; instant with animations off.

**Independent test**: quickstart steps 7, 9 and 10, with a frame-by-frame recording.

- [x] T009 [US3] Route every dock duration through `motion()` with the contract's timings, add `AnimatedVisibility` for the extra lines with `MutableTransitionState(initial = current)`, add `animateContentSize` on the dock column, and make Back non-hit-testable under 48dp in app/src/main/java/com/bastion/kiosk/ui/admin/KioskDock.kt
- [x] T010 [US3] Make sure the stepped fill never decreases within one run (it resets only when the fill leaves Steps) in app/src/main/java/com/bastion/kiosk/ui/components/ProgressButton.kt

## Phase 6: Polish

- [x] T011 Update the stale KDoc that mentions the status card in app/src/main/java/com/bastion/kiosk/ui/admin/HomeAppControl.kt
- [x] T012 Run `./gradlew assembleDebug testDebugUnitTest lint` and fix findings
- [ ] T013 Run the read-only quickstart checks on the SM-X133 that don't need install; record results in specs/011-kiosk-dock/quickstart.md

## Dependencies

T001 → T002, T004, T008. T003 → T004 → T005 → T006. T007 → T008. US3 tasks follow US1 and US2.
US1 and US2 share `ProgressButton` and `KioskDock`, so they run in order, not in parallel.

## Parallel example

T002 (test) runs alongside T003 (button) once T001 exists.

## Implementation strategy

MVP is US1 (dock structure with plain buttons). US2 adds the fill, and US3 polishes motion. All
three ship together as one release.
