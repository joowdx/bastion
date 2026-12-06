# Implementation Plan: Config Export and Import

**Branch**: `002-config-export-import` | **Date**: 2026-12-06 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/002-config-export-import/spec.md`

## Summary

Admins export Bastion's kiosk settings (and the admin PIN's salted hash) to a plain-text
`key=value` file through the system file picker, and import such a file on any device. A pure
Kotlin `ConfigCodec` encodes and strictly decodes the file (version, types, allowed values,
size, PIN hash shape); a pure `ImportPreview` lists what will change and which apps are missing.
On confirmation `KioskConfigStore.importConfig` writes config and PIN in one DataStore edit, and
`KioskController.reapply()` updates a running kiosk exactly as a manual settings change does.
While kiosk runs, the system file picker is let into the lock-task allowlist only while it is
open (R8).
No new permissions or libraries.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged from 001)

**Primary Dependencies**: no new ones; Activity Result API (`CreateDocument`, `OpenDocument`)
from activity-compose already in the project

**Storage**: existing Preferences DataStore; the exported file lives wherever the admin saves it

**Testing**: JUnit 4 on the JVM for `ConfigCodec` and `ImportPreview`; on-device checks in
quickstart.md

**Target Platform**: Android 9+ (minSdk 28), target SDK 36, compile SDK 37.2

**Project Type**: mobile app (single `app` module)

**Performance Goals**: import applied to a running kiosk ≤ 2 s (FR-011); files ≤ 64 KB

**Constraints**: offline; no new manifest permissions; file I/O only through the Storage Access
Framework

**Scale/Scope**: one config per file; ~22 keys; one new admin-screen section and one dialog

## Constitution Check

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS: import feeds the existing planner; the picker window (R8) is a lock-task allowlist change through `KioskPolicy` |
| II. No lockout | PASS: imports go through the same `KioskConfig` rules (Bastion dropped, required apps checked, fallback screen); imported PIN is still a salted hash; adb recovery still clears it (R5) |
| III. Local / offline | PASS: file picker only, no INTERNET or storage permission |
| IV. Native Kotlin/Compose, one seam | PASS: no `DevicePolicyManager` calls added; no new libraries (R1) |
| V. Policy logic tested | PASS: codec and preview are pure Kotlin with JVM tests; every acceptance scenario mapped in tasks/quickstart |
| VI. Simplicity | PASS: hand-written line format instead of a serialization library; no profiles, no merge |

Re-checked after Phase 1 design: no change.

## Project Structure

### Documentation (this feature)

```text
specs/002-config-export-import/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/config-file.md
├── checklists/requirements.md
└── tasks.md
```

### Source Code (repository root)

```text
app/src/
├── main/java/com/bastion/kiosk/
│   ├── policy/{KioskPlanner.kt, KioskController.kt}  # + extraPackages / allowFilePicker (R8)
│   ├── config/
│   │   ├── ConfigCodec.kt          # NEW: encode/decode the file (pure)
│   │   ├── ImportPreview.kt        # NEW: missing apps, PIN change, summary (pure)
│   │   └── KioskConfigStore.kt     # + exportBundle(), importConfig()
│   └── ui/
│       ├── AdminActivity.kt        # + SAF launchers, wires the section
│       └── settings/TransferSection.kt  # NEW: Export / Import buttons, preview dialog
└── test/java/com/bastion/kiosk/config/
    ├── ConfigCodecTest.kt          # NEW
    └── ImportPreviewTest.kt        # NEW
```

**Structure Decision**: stays in the single `app` module; new pure logic sits next to
`KioskConfig` in `config/`, UI next to the other settings sections.

## Complexity Tracking

No violations.
