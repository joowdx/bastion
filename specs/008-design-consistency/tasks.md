# Tasks: Design Consistency

**Input**: Design documents from `/specs/008-design-consistency/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: included. Constitution principle V requires JVM tests for decision logic. Test tasks are
written first and must fail before their implementation lands.

**Organization**: tasks are grouped by user story, so each story can be built and checked on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: US1–US4 from spec.md
- `…/` means `app/src/main/java/com/bastion/kiosk/`, and `test/…/` means
  `app/src/test/java/com/bastion/kiosk/`

## Path Conventions

Single Android module `app`, as in plan.md "Project Structure".

---

## Phase 1: Setup

- [X] T001 Create branch `008-design-consistency` from the current `006-quiet-background-apps` tip
  (same commit as `master`; the uncommitted 008 spec docs carry over) and do all later tasks on it. Run
  `./gradlew assembleDebug testDebugUnitTest lint` and record that it passes as a baseline note at
  the end of `specs/008-design-consistency/quickstart.md`.
- [X] T002 [P] Add `app/src/main/res/drawable/ic_hourglass.xml`: Material Symbols "hourglass_top",
  960 viewport, white fill like `ic_warning.xml`, tinted at use (research R2).

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the live motion preference, run position and shared progress components that US1 and
US2 both use.

- [X] T003 [P] Write `test/…/ui/theme/MotionPreferenceTest.kt` (fails first). It covers
  `MotionPreference.from(scale: String?)` per `data-model.md` `MotionPreference.animationsOn`:
  "0" and "0.0" are off; "1", "0.5" and "10" are on; null, "" and "abc" are on.
- [X] T004 [P] Write `test/…/appcontrol/RunProgressTest.kt` (fails first). It covers
  `RunProgress.of(kind, step)` per `data-model.md` `RunProgress.position`, `RunProgress.total` and
  `RunProgress.fraction`:
  - The QUIET and RESTORE lists, and their totals of 7 and 4.
  - Every step's position.
  - PAIRING and CHECKING_ACCESS give a null position and a null fraction.
  - For each kind, positions along its list strictly increase (never backwards).
- [X] T005 Implement `…/ui/theme/Motion.kt` with:
  - `object MotionPreference { fun from(scale: String?): Boolean }` per `data-model.md`
    `MotionPreference.animationsOn`, so T003 passes.
  - `@Composable fun rememberAnimationsEnabled(): Boolean`. It holds state seeded from
    `Settings.Global.getString(cr, ANIMATOR_DURATION_SCALE)` and kept current by a `ContentObserver`
    on `Settings.Global.getUriFor(ANIMATOR_DURATION_SCALE)`, registered in a `DisposableEffect` with
    a main-looper `Handler` (research R1).

  Then remove the one-shot `rememberAnimationsEnabled()` from `…/ui/theme/Shapes.kt` and make
  `motion(ms)` use the new one. Callers `…/ui/PinActivity.kt` and `…/ui/components/ExtendedTopBar.kt`
  keep compiling, updating imports only.
- [X] T006 [P] Implement `…/appcontrol/RunProgress.kt`: `data class RunProgress(kind, step, position:
  Int?, total: Int)` with `fraction`, and `companion fun of(kind: RunKind, step: RunStep)`, per
  `data-model.md` `RunProgress.kind`, `RunProgress.step`, `RunProgress.position`, `RunProgress.total`
  and `RunProgress.fraction`, using its fixed step lists. Pure Kotlin. T004 passes.
- [X] T007 Implement `…/ui/components/Busy.kt` per `data-model.md` `ProgressForm` and
  contracts/progress-indicators.md:
  - `BusyIndicator(label: String, modifier, size: Dp = 20.dp, showLabel: Boolean = true)`. With
    animations on, it is a `CircularProgressIndicator` (stroke 2.dp at 20.dp). With them off, it is
    `ic_hourglass` tinted `MaterialTheme.colorScheme.primary` at the same size. The label text is
    beside it when `showLabel`. `contentDescription` and semantics are `label` either way.
  - `StepProgress(fraction: Float, modifier)`: a determinate `LinearProgressIndicator(progress = {
    fraction })` with no animated progress, so it is the same in both modes.
  - `@Preview`s for both motion states, using a `CompositionLocal` override or a preview parameter
    rather than the real setting.

**Checkpoint**: tests T003 and T004 pass, and `Busy.kt` previews render. User stories can start.

---

## Phase 3: User Story 1 - Admin home keeps the 005 layout (Priority: P1) 🎯 MVP

**Goal**: app control appears only inside the status card. Results and per-app failures move to
Hardening.

**Independent Test**: quickstart.md checks 1, 4, 5, 6, 9 and 11. The home shows exactly the four
005 areas in every app control state.

### Tests for User Story 1

- [X] T008 [P] [US1] Write `test/…/ui/admin/HomeAppControlTest.kt` (fails first). It covers
  `HomeAppControl.of(...)` per `data-model.md` `HomeAppControl` variants and priority:
  - Running beats everything.
  - Waiting beats Warning.
  - A failure beats owed.
  - Owed shows only when kiosk is off (`active == false`).
  - Setup-needed shows only with "Quiet other apps" on and setup supported but not ready.
  - A failure for which `AppControlText.needsSetup` is true yields the setup text.
  - Idle with nothing to report is `None`, including when neither setting is on (US1 scenario 5).
  - Every Warning opens `AdminCategory.HARDENING`.
- [X] T009 [P] [US1] Extend `test/…/appcontrol/AppControlTextTest.kt` (fails first) for the new texts
  in contracts/admin-home-app-control.md:
  - `progressTitle(RunProgress)` gives "Quieting apps · step 3 of 7" and "Restoring apps · step 2 of
    4", and "Quieting apps" alone when the position is null.
  - `setupAgain()` gives "App control needs setup again."
  - `quietSummary(status, phase, on)` gives the last-run text, "Running…", "While kiosk runs", or null.

### Implementation for User Story 1

- [X] T010 [US1] Add `progressTitle`, `setupAgain` and `quietSummary` to
  `…/appcontrol/AppControlText.kt`. Keep `phase()` only if it is still used after T013; otherwise
  delete it and its test cases. T009 passes.
- [X] T011 [US1] Implement `…/ui/admin/HomeAppControl.kt`: a `sealed interface HomeAppControl {
  None; Running(progress: RunProgress); Waiting(kind); Warning(text: String) }`, where every Warning
  opens HARDENING, and `fun of(phase, status, active, setup, hardening)`, per `data-model.md`
  `HomeAppControl` variants and priority. Pure Kotlin. T008 passes.
- [X] T012 [US1] Render `HomeAppControl` in the kiosk status card in `…/ui/admin/AdminHome.kt`
  (`:106-126`) per contracts/admin-home-app-control.md "Admin home: status card":
  - Running: `progressTitle` as `bodyLarge`, the step text as `bodyMedium`, then `StepProgress`. If
    the position is null, a `BusyIndicator` with the title is used instead.
  - Waiting: a `bodyMedium` line.
  - Warning: a `WarningRow(text, onClick = { onOpen(AdminCategory.HARDENING) })`, after the existing
    NO_APPS row.
  - All of it stays inside the card's polite live region.
- [X] T013 [US1] Delete `…/ui/admin/AppControlStatus.kt`, including `AdminUi.showAppControl()`, and
  its call at `AdminHome.kt:127`. Update the `AdminHome.kt` previews to cover Running, Waiting and
  Warning in the status card.
- [X] T014 [US1] In `…/ui/admin/pages/HardeningPage.kt` `PerformanceGroup` (`:57-87`), add per
  contracts/admin-home-app-control.md "Hardening page":
  - A `WarningRow` at the top of the group when `HomeAppControl` is a Warning, with the same text.
  - `quietSummary(...)` as the "Quiet other apps" summary.
  - `InfoRow("Couldn't handle", labels)` when `appControl.failedLabels` is non-empty.

  This makes every former App control element reachable in two taps or fewer (FR-005, FR-006,
  FR-015).

**Checkpoint**: US1 works on its own. The home has no App control group, and quickstart checks 1, 4,
5, 6, 9 and 11 pass.

---

## Phase 4: User Story 2 - Progress that reads clearly with motion off (Priority: P1)

**Goal**: no indicator ever freezes. Step work shows its position, and other work shows a still
hourglass with a label when animations are off.

**Independent Test**: quickstart.md checks 2, 3, 7 and 10, with every row of
contracts/progress-indicators.md checked with animations off.

### Tests for User Story 2

- [X] T015 [P] [US2] Write `test/…/ui/components/NoRawProgressTest.kt` in the style of
  `test/…/provision/LoopbackOnlyTest.kt`. It walks `src/main/java` and fails if
  `CircularProgressIndicator(` or `LinearProgressIndicator(` appears in any file other than
  `ui/components/Busy.kt`. This enforces FR-009 and FR-010 for later code. It fails until
  T016–T021 are done.

### Implementation for User Story 2

- [X] T016 [US2] In `…/ui/components/Buttons.kt`, change private `Label` (`:113-118`) per
  contracts/progress-indicators.md "Busy button rules":
  - Animations on: as now, through `BusyIndicator(busyLabel, showLabel = false)`.
  - Animations off: a `Row` with `ic_hourglass` and the `busyLabel` text.
  - The button size is unchanged and the spoken text is `busyLabel`.

  Make sure the "Start kiosk" and "Stop kiosk" callers in `…/ui/admin/AdminHome.kt` pass
  "Starting…" and "Stopping…" (rows 2 and 3).
- [X] T017 [P] [US2] In `…/ui/admin/pages/AboutPage.kt`, change `RestoringApps` (`:93`) to
  `BusyIndicator("Restoring apps…")` (row 5).
- [X] T018 [P] [US2] In `…/ui/admin/pages/UpdatesPage.kt`:
  - The check at `:75` becomes `BusyIndicator("Checking…")` (row 6).
  - The download at `:113` becomes `StepProgress(percent / 100f)` plus the existing percent text
    (row 7).
  - Verify/install at `:115` becomes `BusyIndicator(update.progress)` (row 8).
- [X] T019 [P] [US2] In `…/ui/apps/AppPicker.kt` (`:62`), switch to `BusyIndicator("Loading
  apps…")` (row 9).
- [X] T020 [P] [US2] In `…/ui/KioskHomeActivity.kt`, the starting screen at `:263` becomes
  `BusyIndicator("Starting…")` under the rook (row 10), and the grid at `:287` becomes
  `BusyIndicator("Loading apps…", size = 32.dp)` (row 11).
- [X] T021 [P] [US2] In `…/ui/setup/SelfProvisionActivity.kt`, private `Progress(label, note)`
  (`:395-400`) uses `BusyIndicator(label)` instead of the indeterminate bar. "Step N of M" stays in
  the viewing area as the setup flow's position text (spec FR-007, row 12). T015 now passes.

**Checkpoint**: US2 works. With animations off, nothing moves or freezes, and a live switch changes
forms within one second.

---

## Phase 5: User Story 3 - Later additions follow the row and page patterns (Priority: P2)

**Goal**: the 006 and 007 rows, screens and dialogs meet 005 FR-008, FR-009, FR-016 and FR-017.

**Independent Test**: the quickstart.md "Design check" rows for Hardening › Performance, busy
buttons and the setup flow.

- [X] T022 [US3] In `…/ui/admin/pages/HardeningPage.kt` `PerformanceGroup`, apply contracts/
  admin-home-app-control.md "Hardening page" (research R6):
  - The titles become "Quiet other apps" and "Turn off animations".
  - "Turn off animations" has the summary "While kiosk runs" when on.
  - The old explanation summaries are removed, and the group footer becomes the contract text.
  - "Set up app control" stays directly under the disabled row.
  - The disabled reasons are unchanged.
- [X] T023 [US3] Update any tests or strings that referenced the old titles, such as
  `test/…/ui/admin/AdminCategoriesTest.kt` and the hardening summary. Confirm the Hardening category
  summary still counts 11 settings ("n of 11 on" in `AdminCategoriesTest`).
- [X] T024 [US3] Review the app-control setup flow (`…/ui/setup/SelfProvisionActivity.kt` in
  app-control mode) and the Remove device owner flow (`…/ui/admin/pages/AboutPage.kt`) against 005
  FR-016 (dialog placement) and FR-017 (one filled action). Fix any deviation, then record the result
  in the quickstart.md "Design check" table.

**Checkpoint**: US3 works. Every 006 and 007 element passes the 005 checks (SC-005).

---

## Phase 6: User Story 4 - Consistency stays checked in later features (Priority: P3)

**Goal**: a design check becomes part of every later feature.

**Independent Test**: the constitution's Development Workflow contains the rule, and this feature's
quickstart has a filled design check.

- [X] T025 [US4] Run `/speckit-constitution` to add a Development Workflow bullet, bumping the version
  from 1.5.0 to 1.6.0 (MINOR) with a Sync Impact Report entry (research R7). The bullet reads: "A
  feature that adds or changes a screen records in its `quickstart.md` a design check naming each
  screen and the 005 Design Principles checked; a feature that changes no screen says so in one
  line." The file is `.specify/memory/constitution.md`.
- [X] T026 [P] [US4] In `specs/006-quiet-background-apps/contracts/admin-ui.md`, replace the body of
  "App control status" with a pointer to `specs/008-design-consistency/contracts/admin-home-app-control.md`
  (FR-018). Also update its Hardening rows to the new titles.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T027 Run `./gradlew assembleDebug testDebugUnitTest lint`. It must exit 0, and the new tests
  T003, T004, T008, T009 and T015 must pass.
- [X] T028 Fill the quickstart.md "Design check" table from the build and previews. Leave the
  on-device checks 1–11 for the person running them on a release build, since they change device
  settings.
- [X] T029 Set `specs/008-design-consistency/spec.md` Status to "Implemented" once T027 passes.

---

## Dependencies & Execution Order

### Phase Dependencies

- Setup (T001–T002) has no dependencies.
- Foundational (T003–T007) depends on T001. T007 also needs T002 and T005.
- US1 (T008–T014) depends on T006 and T007.
- US2 (T015–T021) depends on T005 and T007.
- US3 (T022–T024) depends on T014, because both change `PerformanceGroup`.
- US4 (T025–T026) can start any time after T001.
- Polish depends on all of the above.

### User Story Dependencies

- **US1** needs only the foundational work.
- **US2** needs only the foundational work. It is independent of US1, except that T016 and T012 both
  edit `AdminHome.kt`, so run them one after the other.
- **US3** comes after US1 (same file, `HardeningPage.kt`).
- **US4** is independent.

### Within Each User Story

Tests fail first, then pure logic, then UI.

### Parallel Opportunities

- T002, T003 and T004 can run together. T006 can run alongside T005.
- T008 and T009 can run together.
- T017–T021 touch different files and can run together after T016.
- T025 and T026 can run in parallel with any story.

## Parallel Example: User Story 2

```text
After T016:  T017 AboutPage | T018 UpdatesPage | T019 AppPicker | T020 KioskHomeActivity | T021 SelfProvisionActivity
```

## Implementation Strategy

### MVP First

Do Setup, Foundational, then US1 and US2 together, since both are P1 and the user saw both
problems. Then validate quickstart checks 1–7, 10 and 11.

### Incremental Delivery

US1 and US2 make a release (v0.9.0). US3 and US4 follow in the same branch before the merge, if
they are ready.

## Notes

- Commit only when asked. A release is cut from a `v*` tag on `master`. Never install directly on
  the tablet.
- Never change device settings from automation. The quickstart's on-device steps are for a person.
