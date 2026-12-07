# Implementation Plan: Design Consistency

**Branch**: `008-design-consistency` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/008-design-consistency/spec.md`

## Summary

This plan brings the 006 and 007 additions back in line with the 005 Design Principles, in three
parts:

- **App control moves into the status card.** The admin home's separate App control section goes
  away. While a run is going, the status card shows a "step n of m" line and a bar that doesn't move.
  Problems show as one warning row that opens Hardening. Results and per-app failures move to
  Hardening › Performance, whose rows get 005-style titles and summaries.
- **Every progress indicator gets a still form.** Each one follows a live reading of the system's
  animator scale. With animations off, work with known steps shows its position and work of unknown
  length shows a still hourglass with a label, so no spinner ever freezes.
- **A design check for every later feature.** A constitution amendment makes it part of every later
  feature's quickstart.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**: none new. Jetpack Compose (BOM 2026.12.00) with Material 3, already used.
`android.database.ContentObserver` and `Settings.Global` (platform).

**Storage**: none. All new state is in memory (data-model.md). The config file is unchanged.

**Testing**: JUnit JVM tests for `MotionPreference`, `RunProgress`, `HomeAppControl` and the
Hardening summary text, plus on-device checks in quickstart.md. There is no Compose UI-test
dependency, and none is added (research R8).

**Target Platform**: Android 9+ (minSdk 28), target SDK 36. The test tablet is a Samsung on Android
16.

**Project Type**: mobile app (single `app` module)

**Performance Goals**: indicators switch form within 1 s of the setting changing (SC-004). The
observer adds no work to frames.

**Constraints**: no new libraries (principle IV). No new settings (principle VI). Nothing is drawn
over the kiosk app (006 FR-018). Every 006 control stays reachable in two taps or fewer (FR-015).

**Scale/Scope**: 12 in-progress places (contracts/progress-indicators.md), one home card, one
Hardening group, and one constitution bullet.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Result |
|-----------|-------|--------|
| I. Device Owner Is the Only Enforcement Path | No policy changes. The UI only reads a global setting. | Pass |
| II. No Lockout | The exit combo, PIN, Stop kiosk and Back to kiosk keep working. Busy buttons are disabled only while their own switch runs, as in 007. | Pass |
| III. Local and Offline-First | No network. A local `ContentObserver` only. | Pass |
| IV. Native Kotlin and Compose | Compose only. No new third-party library. The hourglass is a vector drawable shipped in the app. | Pass |
| V. Policy Logic Is Tested | The decisions (motion preference, run position, what the home shows, summary text) are pure functions with JVM tests. Every acceptance scenario maps to a test or a quickstart step (quickstart.md). The build, test and lint gate is unchanged. | Pass |
| VI. Simplicity | No new setting or category. Removes a home section and a composable. One shared `BusyIndicator` replaces twelve ad-hoc spinners. | Pass |
| Development Workflow | Amended (MINOR, 1.5.0 to 1.6.0) through `/speckit-constitution` to require a design check in quickstart.md (research R7). This is a governance change made as one of this feature's tasks. | Pass |

Re-check after Phase 1: still passes. The contracts add no dependency or setting, and the removed
`AppControlStatus` has every element mapped (contracts/admin-home-app-control.md).

## Project Structure

### Documentation (this feature)

```text
specs/008-design-consistency/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── admin-home-app-control.md
│   └── progress-indicators.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/
├── appcontrol/
│   ├── RunProgress.kt              # new: fixed step lists, position/total (R3)
│   └── AppControlText.kt           # + progress line and Hardening summary text
├── ui/
│   ├── theme/
│   │   ├── Motion.kt               # new: MotionPreference + live rememberAnimationsEnabled (R1)
│   │   └── Shapes.kt               # motion(ms) uses the live preference; old one-shot removed
│   ├── components/
│   │   ├── Busy.kt                 # new: BusyIndicator, StepProgress (R2)
│   │   └── Buttons.kt              # busy Label uses the still form when animations are off
│   ├── admin/
│   │   ├── HomeAppControl.kt       # new: pure status-card decision (data-model)
│   │   ├── AdminHome.kt            # status card renders HomeAppControl
│   │   ├── AppControlStatus.kt     # deleted
│   │   └── pages/
│   │       ├── HardeningPage.kt    # Performance group per contract
│   │       ├── AboutPage.kt        # RestoringApps uses BusyIndicator
│   │       └── UpdatesPage.kt      # check/verify use BusyIndicator
│   ├── apps/AppPicker.kt           # BusyIndicator
│   ├── KioskHomeActivity.kt        # starting screen + grid use BusyIndicator
│   └── setup/SelfProvisionActivity.kt  # Progress uses BusyIndicator
└── res/drawable/ic_hourglass.xml   # new

app/src/test/java/com/bastion/kiosk/
├── appcontrol/RunProgressTest.kt
├── appcontrol/AppControlTextTest.kt   # + new texts
├── ui/theme/MotionPreferenceTest.kt
└── ui/admin/HomeAppControlTest.kt

specs/006-quiet-background-apps/contracts/admin-ui.md   # "App control status" points to 008
.specify/memory/constitution.md                         # 1.6.0 design-check bullet
```

**Structure Decision**: this stays the existing single `app` module. New pure logic goes next to
what it decides about (`appcontrol/`, `ui/admin/`). Shared visual pieces go in `ui/components/` and
`ui/theme/`.

## Complexity Tracking

No violations.
