# Implementation Plan: Admin Page Transitions

**Branch**: `010-admin-page-transitions` | **Date**: 2026-12-08 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/010-admin-page-transitions/spec.md`

## Summary

Admin pages, the two-pane detail area and the setup flow's steps currently swap in one frame. Add
motion with what's already in the build: one seekable `Transition` per host drives a
`Transition.AnimatedContent`. The forward/back slide, the two-pane fade and the setup step slide or
fade come from one pure decision (`PageMotions`), covered by JVM tests. `PredictiveBackHandler`
seeks the same transition during the back gesture. Compose already scales every duration by the
system animator scale; the decision also returns `NONE` when that scale is 0, so changes snap.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21

**Primary Dependencies**: Compose BOM 2026.12.00 (animation 1.13.1: `SeekableTransitionState`,
`rememberTransition`, `Transition.AnimatedContent`), activity-compose 1.13.0
(`PredictiveBackHandler`). No new libraries.

**Storage**: N/A (navigation state stays in `rememberSaveable`, as today)

**Testing**: JUnit 4 JVM tests for `PageMotions`; on-device checks in quickstart.md

**Target Platform**: Android 9 (API 28) to 17; predictive back preview on API 34+

**Project Type**: mobile app (single `app` module)

**Performance Goals**: transitions at display refresh rate with no dropped frames on the owner's
SM-X133 tablet; tap-to-motion start under 100 ms (FR-003)

**Constraints**: 250–400 ms per change at 1× (FR-003); instant when the animator scale is 0
(FR-011); no change to navigation destinations or page content (FR-015)

**Scale/Scope**: 3 composables touched (`AdminNav`, `SetupScreen`, a new motion file), 1 manifest
attribute, 1 new test class

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status |
|-----------|--------|
| I. Device owner only enforcement | Not touched: UI motion only. |
| II. No lockout | Not touched: back destinations and every way out are unchanged (FR-015). |
| III. Local and offline-first | Not touched: no network, no data. |
| IV. Kotlin and Compose | Pass: Compose animation APIs only; no new third-party library. |
| V. Policy logic tested | Pass: the motion decision is pure Kotlin with JVM tests; visual scenarios map to written quickstart checks. |
| VI. Simplicity | Pass: no navigation library; one decision function and one host change per screen. |

Post-design re-check: unchanged, all pass.

## Project Structure

### Documentation (this feature)

```text
specs/010-admin-page-transitions/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── page-motion.md
├── checklists/requirements.md
└── tasks.md
```

### Source Code (repository root)

```text
app/src/main/AndroidManifest.xml                         # enableOnBackInvokedCallback on AdminActivity
app/src/main/java/com/bastion/kiosk/ui/theme/
├── PageMotion.kt                                        # NEW: PageMotion, PageMotions (pure), transforms
└── Shapes.kt                                            # Motion.PAGE duration token
app/src/main/java/com/bastion/kiosk/ui/admin/AdminNav.kt # seekable transition, predictive back
app/src/main/java/com/bastion/kiosk/ui/setup/SelfProvisionActivity.kt  # SetupScreen body motion
app/src/test/java/com/bastion/kiosk/ui/theme/PageMotionsTest.kt        # NEW
```

**Structure Decision**: the decision (`PageMotions`) has no Compose imports, so it's unit-testable,
and sits beside the other motion tokens in `ui/theme`. The Compose `ContentTransform` builders live
in the same file, below it.

## Complexity Tracking

None.
