# Tasks: Admin Page Transitions

**Input**: Design documents from `/specs/010-admin-page-transitions/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/page-motion.md

**Tests**: JVM tests for the pure motion decision (constitution V); visual scenarios are checked
with quickstart.md on a device.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

- [X] T001 Add `Motion.PAGE = 300` and `Motion.EMPHASIZED` easing values to the motion tokens in app/src/main/java/com/bastion/kiosk/ui/theme/Shapes.kt (research.md R3)

## Phase 2: Foundational (blocks all stories)

- [X] T002 [P] Write `PageMotionsTest` covering every rule of data-model.md `PageMotions.admin` and `PageMotions.setup` (including first-match order) in app/src/test/java/com/bastion/kiosk/ui/theme/PageMotionsTest.kt
- [X] T003 Create `PageMotion` enum and pure `PageMotions.admin` / `PageMotions.setup` per data-model.md in app/src/main/java/com/bastion/kiosk/ui/theme/PageMotion.kt; make T002 pass
- [X] T004 Add `pageTransform(motion, layoutDirection)` returning the `ContentTransform` for FORWARD, BACK, FADE and NONE per contracts/page-motion.md and research.md R3 (trailing edge by layout direction, z-order, `SizeTransform(clip = false)`) in app/src/main/java/com/bastion/kiosk/ui/theme/PageMotion.kt
- [X] T005 Add `Modifier.blockWhileLeaving()` for `AnimatedVisibilityScope` content (consume pointer events in the Initial pass while the content's target is `PostExit`, research.md R6) in app/src/main/java/com/bastion/kiosk/ui/theme/PageMotion.kt

**Checkpoint**: `./gradlew testDebugUnitTest` passes with the decision in place.

## Phase 3: User Story 1 - Pages slide in and out (P1) 🎯 MVP

**Goal**: Opening and leaving a category page in one pane slides; instant with animations off.

**Independent Test**: quickstart.md checks 1, 2, 3 and 8.

- [X] T006 [US1] Replace the `Row`/`key(shown)` layout in `AdminNav` with a `Box` host: fixed home pane (two panes) plus one `rememberTransition(SeekableTransitionState).AnimatedContent` call at a single call site whose content draws the home (one pane, `null`) or the page; wrap the home in `rememberSaveableStateHolder().SaveableStateProvider("home")` in both places (research.md R1, R5) in app/src/main/java/com/bastion/kiosk/ui/admin/AdminNav.kt
- [X] T007 [US1] Drive the transition from `shown`: `LaunchedEffect` calls `snapTo` when `PageMotions.admin` is NONE or the pane mode changed, otherwise `animateTo`; `transitionSpec` uses `pageTransform(PageMotions.admin(initialState, targetState, twoPane, animationsOn))` in app/src/main/java/com/bastion/kiosk/ui/admin/AdminNav.kt
- [X] T008 [US1] Apply `blockWhileLeaving()` to each content and `semantics { paneTitle = category.title }` to page content (FR-005, FR-013) in app/src/main/java/com/bastion/kiosk/ui/admin/AdminNav.kt

**Checkpoint**: one-pane open/back animates; build passes.

## Phase 4: User Story 2 - Back swipe shows where it goes (P2)

**Goal**: Back gesture previews the slide-out on Android 14+.

**Independent Test**: quickstart.md check 4.

- [X] T009 [US2] Replace `BackHandler` with `PredictiveBackHandler(enabled = !twoPane && selected != null)`: seek toward `null` on progress, `nav.reset()` on completion, settle back via a `rememberCoroutineScope` launch and rethrow on cancellation; ignore progress when animations are off (research.md R2) in app/src/main/java/com/bastion/kiosk/ui/admin/AdminNav.kt
- [X] T010 [P] [US2] Add `android:enableOnBackInvokedCallback="true"` to the `.ui.AdminActivity` entry in app/src/main/AndroidManifest.xml

## Phase 5: User Story 3 - Steps and wide-screen switches move smoothly (P3)

**Goal**: Two-pane switches fade; setup steps slide or fade.

**Independent Test**: quickstart.md checks 5, 6 and 7. The two-pane FADE and the pane-switch snap come from T006–T007.

- [X] T011 [US3] Wrap the `when (step)` body of `SetupScreen` in `AnimatedContent(targetState = step, transitionSpec = { pageTransform(PageMotions.setup(initialState, targetState, animationsOn), dir) })`, with `blockWhileLeaving()` (research.md R8) in app/src/main/java/com/bastion/kiosk/ui/setup/SelfProvisionActivity.kt

## Phase 6: Polish

- [X] T012 Run `./gradlew assembleDebug testDebugUnitTest lint`; fix any warnings introduced (exit code 0)
- [X] T013 Device check on the owner's tablet per quickstart.md, read-only adb (record results in quickstart.md)

## Dependencies

- T001 → T003, T004
- T002 → T003 (test first)
- T003, T004, T005 → T006 → T007 → T008 → T009
- T004, T005 → T011
- T010 is independent
- All → T012 → T013

## Parallel Example

- T002 and T001 together; T010 alongside any US1 task; T011 alongside T009 (different files).

## Implementation Strategy

MVP is US1 (T001–T008). US2 and US3 each add on without changing US1's behaviour.
