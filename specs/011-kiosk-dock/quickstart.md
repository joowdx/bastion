# Quickstart: Kiosk Dock

## Build and unit tests

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

`DockModelTest` covers every stage row in [data-model.md](data-model.md), and with it the
scenarios with no device step below: US1-6 (not device owner: no dock), US2-2 (a refused start
returns to "Start kiosk"), US2-5 (setup run sweeps), US2-7 (no restore: straight to "Start
kiosk"). `NoRawProgressTest` must still pass.

## Device checks

Install with the release flow (annotated tag on `master`), never by hand. On the owner's SM-X133,
with "Quiet other apps" on and Wi-Fi connected:

1. **Off, portrait** (US1-1): header shows the mark and "Bastion" only; no status card; the dock reads
   "Kiosk off · {mode · app}" above a full-width green "Start kiosk".
2. **Hours** (US1-3): turn kiosk hours on; the next change shows in the dock under the state line.
3. **Problem** (US1-4): with no allowed apps, Start shows disabled and the no-apps row sits above
   Settings.
4. **Landscape** (US1-5): the dock spans the 400dp left pane only.
5. **Start** (US2-1): tap Start; a sweep and "Starting…" show on the button, and kiosk opens
   about as fast as v0.11.0.
6. **Running** (US1-2): open admin from kiosk; "Kiosk running · …" above Back to kiosk | Stop
   kiosk.
7. **Stop** (US2-3/4/6, US3-1): tap Stop; Back shrinks and fades while Stop grows to full width,
   reading "Stopping…" with a sweep. It turns green as "Start kiosk" while a stepped fill tracks
   "Restoring apps · step n of 4", then the fill fades.
8. **Start during restore** (US2-8): repeat 7 and tap Start mid-restore; kiosk starts at once.
9. **Animations off** (US3-4): set animator scale 0 on the device yourself (Settings →
   Developer options); repeat 5–7; every change is instant and busy shows the still hourglass.
10. **Rotate mid-restore** (US3-5): the dock comes back at the same step, with no width change
    replayed.
11. **Screen reader** (FR-016): TalkBack announces the stage and step changes once each.

Record a screen video of step 7 (`adb shell screenrecord`) and step through it frame by frame for
SC-003.

## Design check (constitution, 005 Design Principles)

Screen changed: admin home (header, status card removed, bottom dock). Check against 005: one
primary action per screen, state shown once, colour meaning (green start / red stop), 48dp
targets, motion short and purposeful and off with remove-animations.

## Results (2026-12-08, build only)

`./gradlew assembleDebug testDebugUnitTest lint` passes: 48 test suites with 0 failures, including
`DockModelTest` (11 tests). The device checks above need the next release installed on the SM-X133
and haven't been run yet.
