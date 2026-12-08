# Implementation Plan: Kiosk Dock

**Branch**: `011-kiosk-dock` | **Date**: 2026-12-08 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/011-kiosk-dock/spec.md`

## Summary

Move the kiosk state and start/stop off the admin home's header and status card into a dock in the
home's existing bottom bar. A pure decision (`DockModel.of`) turns the kiosk state, the start/stop
switch and the app-control run phase into one `DockModel`: whether "Back to kiosk" shows, the
main button's look and label, its fill (none, sweep, or step fraction), whether each button reacts
to taps, and the state lines. The model is covered by JVM tests. A Compose `KioskDock` draws it with one
persistent layout: "Back to kiosk" and the main button share the row by an animated fraction, the
main button is a new `ProgressButton` whose colour, label and fill animate in place, and the
state lines animate their height. All durations go through `motion()`, so they're 0 with
animations off.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21

**Primary Dependencies**: Compose BOM 2026.12.00 (`animateFloatAsState`, `animateColorAsState`,
`rememberInfiniteTransition`, `Crossfade`, `AnimatedVisibility`, `animateContentSize`, custom
`Layout`). No new libraries.

**Storage**: N/A

**Testing**: JUnit 4 JVM tests for `DockModel.of`; the existing `NoRawProgressTest` and
`HomeAppControlTest`; on-device checks in quickstart.md

**Target Platform**: Android 9 (API 28) to 17; owner's Samsung SM-X133

**Project Type**: mobile app (single `app` module)

**Performance Goals**: dock changes at display refresh rate with no dropped frames on the SM-X133;
start no slower than v0.11.0 (SC-002)

**Constraints**: no visual jumps (FR-013); instant with animator scale 0 (FR-014); first frame
after rotation or pane switch shows the current stage (FR-015); 48dp targets (FR-016)

**Scale/Scope**: 2 new UI files, 1 new pure file, `AdminHome.kt` restructured, 1 new test class

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status |
|-----------|--------|
| I. Device owner only enforcement | Not touched: start and stop call the same actions as today. |
| II. No lockout | Pass: Stop and Back to kiosk keep working; no new way in or out. |
| III. Local and offline-first | Pass: start never waits for an app-control run (FR-011), and stop never waits for one (FR-012). |
| IV. Kotlin and Compose | Pass: Compose animation APIs only. |
| V. Policy logic tested | Pass: the dock decision is pure Kotlin with JVM tests; visual scenarios are written quickstart checks. |
| VI. Simplicity | Pass: one model, one dock composable, one button; the bottom bar slot is reused. |

Post-design re-check: unchanged, all pass. The fill is drawn, not a Material progress indicator,
so `NoRawProgressTest` still holds; its animated growth supersedes 008's "Steps form is still" for
this one control only (research R4).

## Project Structure

### Documentation (this feature)

```text
specs/011-kiosk-dock/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── kiosk-dock.md
├── checklists/requirements.md
└── tasks.md
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/ui/admin/
├── DockModel.kt            # NEW: DockModel, DockFill, DockMain, DockModel.of (pure)
├── KioskDock.kt            # NEW: the dock composable (split row, state lines, hours lines)
└── AdminHome.kt            # header status removed, status card removed, bottomBar = KioskDock
app/src/main/java/com/bastion/kiosk/ui/components/
└── ProgressButton.kt       # NEW: pill button with animated colour, crossfaded label, fill/sweep
app/src/test/java/com/bastion/kiosk/ui/admin/DockModelTest.kt   # NEW
```

**Structure Decision**: the decision sits beside `HomeAppControl` in `ui/admin` and has no Compose
imports. `ProgressButton` is a design-system component, so it lives in `ui/components` with the
other buttons.

## Complexity Tracking

None.
