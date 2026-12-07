# Quickstart: Smooth Kiosk Start and Stop

On-device checks for 007. Run them on the test tablet with a **release build delivered through
Bastion's in-app update** (004). Don't install the app directly, and don't change device
settings. Read-only `adb` commands (`logcat`, `dumpsys`) are fine.

Before you start:
- Bastion is device owner, a PIN is set, and the exit combo service is on.
- Turn on all hardening options and choose at least 3 kiosk apps for multi-app.
- Start the system screen recorder from quick settings before each run, while kiosk is off.
- Watch the logs:

  ```bash
  adb logcat -s Bastion.Switch
  ```

## G1. Gate: task layout and stop sequence (blocks the UI work)

Run this on the first test release that has the session entry (research R3) and the stop
sequence (contracts/kiosk-switch.md), before any admin-UI tasks.

1. **Single-app, started from the admin screen.**
   1. Start kiosk, then open PIN and admin with the exit combo.
   2. Run the command below. `KioskHomeActivity` and `SessionAdminActivity` should share one task
      id, and the pinned app should be in its own task:

      ```bash
      adb shell dumpsys activity activities | grep -E "Task id|ActivityRecord"
      ```

   3. Tap Stop kiosk.
   4. Expected: the admin screen stays, the pinned app's task is gone, and
      `dumpsys activity activities | grep mLockTaskModeState` shows `NONE`.
2. **Multi-app.** Same as step 1, opening the admin with the corner taps. The grid apps' tasks
   should be gone after Stop.
3. **Single-app after a reboot**, with boot behavior set to resume kiosk, so the kiosk home was
   started as HOME. Same checks as step 1. This is the open point in R3.
4. **Fallback screen.** In single-app, force-stop the pinned app 3 times in a row from the
   computer (`adb shell am force-stop <pkg>`) so the fallback screen shows. Open the admin from it and Stop.
   Same checks.

**G1-F, if any step fails**: if the session activities don't join the kiosk home's task when the
kiosk home was started as HOME (step 3), try this. Have the kiosk home start `SessionPinActivity`
itself, without `NEW_TASK`, through a "open PIN" extra on `KioskHomeActivity.open`, then repeat
step 3. If that
also fails, stop and take it to the owner. The remaining option is to amend spec FR-001 so the
admin may close and reopen behind Bastion's own home screen, which is drawn in the admin's
background colour. Don't build that without approval.

## Scenarios

| # | Check | Covers |
|---|-------|--------|
| Q1 | Single-app: Stop kiosk 10 times. In the recording, step frame by frame from the tap until the admin shows "Kiosk off": only the admin screen is visible in every frame. | US1-1, FR-001/002, SC-001 |
| Q2 | Multi-app: the same, 10 times. | US1-2, FR-014, SC-001 |
| Q3 | After Q1/Q2, press Home: the normal launcher opens. Repeat with boot behavior "always kiosk": Bastion's home shows instead and kiosk content does not open. | US1-3, FR-010 |
| Q4 | After a stop, check that each kiosk-off protection is off (status bar works, camera opens if it was blocked, volume works, permissions released) and that the pinned app or grid isn't running. | US1-4, FR-008, SC-006 |
| Q5 | Tap Start kiosk. In the recording, the button shows progress in the first frame after the tap. Logcat `Bastion.Switch` from tap to `open-home` is ≤ 2000 ms. Repeat 20 times. | US2-1, US3, FR-004/007, SC-002/004 |
| Q6 | Tap Stop kiosk. Progress shows in the first frame, and logcat from tap to `done` is ≤ 1000 ms. Repeat 20 times. | US2-3, SC-002/003 |
| Q7 | Double-tap Start, and tap Stop and then Back to kiosk quickly: logcat shows one switch each time. | US2-2, US2-4, FR-005 |
| Q8 | 50 start/stop cycles with all hardening on: no "app not responding" message. The admin screen's progress indicator keeps animating throughout (no visible stall over 0.5 s in the recording). | FR-006, SC-005 |
| Q9 | Remove the PIN, then tap Start: the admin screen stays and lists the problem. | US2-5 |
| Q10 | Rotate the device, and separately press Power, during a stop. During the rotation the admin screen stays in the recording (it redraws for the new orientation, but no other screen shows), and logcat shows `leave` with no error. When the screen is back on, the admin shows "Kiosk off". Do the rotation 5 times in each mode. | Edge cases, FR-001 |
| Q11 | Boot with "open admin" behavior after an unclean shutdown in kiosk: the admin opens with kiosk off, with no launcher flash. | FR-013 |
| Q12 | After the other scenarios, run `adb shell dumpsys device_policy` and confirm the kiosk-on and kiosk-off states match `KioskPlannerTest` expectations. | SC-006 |
| Q13 | Single-app: open the admin with the exit combo, then tap Back to kiosk. Separately, open the PIN and press Back. Each time the pinned app returns in its current state, with no starting screen, and is not counted as a failure. Do it 5 times in a row and the fallback screen must not appear. | No regression (R3) |
| Q14 | Slowest stop: all hardening options on and the largest kiosk app list the owner uses, so releasing permissions takes longest. Stop 5 times in each mode. Logcat `off-plan` is the longest of the runs, and Q1's frame check still passes every time. | FR-011 |

## Automated

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

The JVM tests cover:
- `StopSequenceTest`: step order and the failure rule.
- `SwitchGateTest`: the switch state machine, dropped duplicate calls, and `IDLE` after a throw.
- `StopRunnerTest`: steps run in order against `FakeKioskPolicy`, `active` is written first,
  a failing step still reaches `APPLY_OFF_PLAN`, and a slow leave action delays the off plan
  rather than racing it (FR-011).
- Existing `PlanApplierTest` and `KioskPlannerTest`, unchanged.

## Results

- **Baseline (T001)**, 2026-12-07, on branch `007-smooth-kiosk-transitions` before any change:
  `./gradlew assembleDebug testDebugUnitTest lint` passed.
- **After implementation (T029)**, 2026-12-07: the same command passed, with 21 new JVM tests
  (`SwitchGateTest` 7, `StopSequenceTest` 5, `StopRunnerTest` 9) and no lint errors.
- **Q5 / start path review (T026)**, 2026-12-07: pass, nothing to fix. `KioskController.start()`
  applies the on plan, then opens the kiosk home on the main thread, and returns only after that.
  `AdminActivity.actions.start()` finishes only on an empty result, and does nothing on `null`
  (busy). No admin screen reopens after start.
- **On-device (T016 G1, T017, T025, T027, T030)**: pending a test release cut by the owner.

