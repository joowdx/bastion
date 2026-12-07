# Implementation Plan: Notification-Shade Exit and Kiosk Hours

**Branch**: `009-shade-exit-kiosk-hours` (spec folder; the work currently sits on
`006-quiet-background-apps`) | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/009-shade-exit-kiosk-hours/spec.md`

## Summary

Two button-free ways out of kiosk mode.

### Shade exit

- With the setting on, the kiosk on plan adds the lock task features `NOTIFICATIONS` and `HOME`.
  The platform needs both (R1).
- Bastion then posts an ongoing "Exit kiosk" notification that can't be dismissed, because Bastion
  is device owner (R4). It opens the existing `SessionPinActivity`.
- Under lock task, quick settings stay off and other apps' notifications can't open anything
  outside the allowlist (R1).
- A Home press returns to Bastion's kiosk home, which relaunches the pinned app.
- Single-app start accepts the shade exit in place of the key combo (R9).

### Kiosk hours

- One daily window on selected weekdays.
- A pure `ScheduleCalc`/`ScheduleDecider` picks the desired state.
- One `reconcile()` applies it. It runs on alarms, boot, clock and time zone changes, config edits
  and manual starts or stops (R7).
- Alarms are `setExactAndAllowWhileIdle` backed by `USE_EXACT_ALARM` (R5).
- A manual start or stop holds until the next scheduled change (R8).

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**: no new libraries.
- Platform `AlarmManager`, `NotificationManager` and `DevicePolicyManager`.
- `java.time` for the schedule.
- Material 3 `TimePicker` for the time rows.

**Storage**: existing DataStore.
- Config: `shadeExit`, `kioskHours`, exported.
- State: `ScheduleState` (hold, skipped start), not exported.

**Testing**: JUnit 4 + kotlinx-coroutines-test on the JVM.
- `ScheduleCalc`: overnight windows, DST gap and overlap, day sets.
- `ScheduleDecider` and holds.
- `BootDecider` with hours.
- `OnDeviceExits`.
- `KioskPlanner` features.
- `ConfigCodec` round trip and validation.
- On-device checks are in quickstart.md.

**Target Platform**: Android 9+ (minSdk 28, unchanged).
- `USE_EXACT_ALARM` exists from API 33. On API 31–32 the fallback is `SCHEDULE_EXACT_ALARM`, which
  is granted by default there. On API 28–30 no permission is needed.
- The test tablet runs Android 17, One UI 9.

**Project Type**: mobile app (single `app` module)

**Performance Goals**:
- Scheduled starts and stops happen within 1 min of the set time (FR-014, FR-015).
- The shade exit reaches the admin screen in under 15 s (SC-001).
- No added delay to manual start or stop: `reconcile()` runs after the switch, off the main
  thread.

**Constraints**:
- No overlays, no new accessibility use, no Knox work.
- The device's own clock only.
- Every way out stays independent of the schedule.

**Scale/Scope**: about 6 new Kotlin files in `schedule/` and `exit/`. Changes to:
- `KioskPlanner`, `KioskController` (source and reconcile hooks), `BootDecider`;
- `KioskHomeActivity` (Home intent; the lost-exit rule);
- `ComboKeyService.onUnbind`;
- `KioskConfig`/store/codec;
- `KioskPage`, `DisplayPage`, `StartupPage` and the admin home status card;
- the manifest: `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` with `maxSdkVersion=32`,
  `ScheduleReceiver` and `NotificationStateReceiver`.

## Constitution Check

*Constitution v1.6.0.*

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS. The shade exit uses only `setLockTaskFeatures` and `setPermissionGrantState` through `KioskPolicy`. No overlays, no hidden APIs, and no new accessibility use. Enforcement is unchanged when both settings are off. |
| II. No lockout | PASS. It adds an on-device exit and removes none. The PIN rules are unchanged (FR-004). A failed scheduled start stays off rather than opening a dead end (FR-019). The lost-exit fallback still fires when no on-device exit is left (FR-009). adb recovery is untouched. |
| III. Local and offline-first | PASS. No network. The schedule uses the device clock (FR-021). |
| IV. Kotlin/Compose, one seam | PASS. New DPM calls go through `KioskPolicy`. `AlarmManager` and `NotificationManager` sit behind small interfaces (`AlarmScheduler`, `ExitNotifier`) so they can be faked. No new libraries. |
| V. Policy logic tested | PASS. Schedule maths, deciders, exits, planner features and the codec are pure and JVM-tested. Every acceptance scenario is mapped in quickstart.md. |
| VI. Simplicity | PASS. One daily window, one reconcile entry point, no WorkManager, no foreground service. |
| Development Workflow (design check, v1.6.0) | PASS, planned. quickstart §6 lists every changed screen and its principles. |

Re-checked after Phase 1 design: no change.

- Gates G1–G5 (quickstart §0) run on a first release that contains only the shade exit. They must
  pass before the rest of US1 and US2 is built.
- The R2 fallback is chosen from G3.
- Kiosk hours (US3) don't depend on the gates.

## Project Structure

### Documentation (this feature)

```text
specs/009-shade-exit-kiosk-hours/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── admin-ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/
├── schedule/                        # new
│   ├── KioskHours.kt                # config value + validation
│   ├── ScheduleCalc.kt              # pure: inWindow, nextChange (DST-aware)
│   ├── ScheduleDecider.kt           # pure: desired state from hours + hold
│   ├── AlarmScheduler.kt            # interface + AlarmManager impl (R5)
│   ├── KioskSchedule.kt             # reconcile(): decide → start/stop → schedule alarms + warning
│   └── ScheduleReceiver.kt          # alarms, TIME_SET, TIMEZONE_CHANGED → reconcile (goAsync)
├── exit/
│   ├── OnDeviceExits.kt             # new, pure (R9)
│   ├── ExitNotifier.kt              # new: channels, ongoing "Exit kiosk", 1-min warning
│   └── NotificationStateReceiver.kt # new: app/channel block changes → lost-exit check
├── policy/
│   ├── KioskPlanner.kt              # features: + NOTIFICATIONS|HOME when shadeExit (R1)
│   ├── KioskController.kt           # start/stop(source); NO_DEVICE_EXIT; post/cancel notifier; reconcile hook
│   └── PolicyPlan.kt                # keepStatusBarVisible (only if G3 fails, R2)
├── boot/BootDecider.kt              # scheduled input (FR-018)
├── config/                          # KioskConfig fields, store state, ConfigCodec keys
├── ui/KioskHomeActivity.kt          # HOME onNewIntent not counted; lost-exit only when no exit
├── ui/admin/pages/KioskPage.kt      # Exit group: shade exit row
├── ui/admin/pages/DisplayPage.kt    # status bar summary text
├── ui/admin/pages/StartupPage.kt    # Kiosk hours group
└── ui/admin/AdminHome.kt            # next change / hold / skipped start line

app/src/test/java/com/bastion/kiosk/schedule/   # new tests + fakes
app/src/main/AndroidManifest.xml                 # USE_EXACT_ALARM, SCHEDULE_EXACT_ALARM (max 32), receivers
```

**Structure Decision**: the single `app` module (VI). The schedule logic gets its own `schedule`
package. Exit additions sit next to the existing combo code in `exit`.

## Risks

- **One UI SystemUI** may behave differently from AOSP for the shade under lock task (G1, G2) or
  under full screen (G3). The design depends on G1 and G2 passing on the test tablet.
- **The Home key** becomes active under lock task while the shade exit is on. It only reaches
  Bastion's own home (R1), but a Home press counted as a crash would trip the relaunch limit
  without exit records. `onNewIntent(CATEGORY_HOME)` handles that.
- **The 7-day timing check (SC-003)** needs the tablet left on a charger. Doze can't delay
  allow-while-idle alarms beyond the quota, which is far above 3 a day.

## Complexity Tracking

No constitution violations. Nothing to justify.
