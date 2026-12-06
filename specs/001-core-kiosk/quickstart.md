# Quickstart: Core Kiosk Mode

## Build and test (no device needed)

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

All three must exit 0. Unit tests cover `KioskPlanner`, `PlanApplier` (against `FakeKioskPolicy`),
`BootDecider`, `ComboDetector`, `LongPressPair`, `PinGate` and `RelaunchTracker`.

## On-device validation (a person runs this)

Prerequisites: an Android 9+ phone, tablet or emulator, factory-fresh or with **no accounts**
added, USB debugging on. The steps below change device state.

1. Install and provision:
   ```bash
   adb install -t app/build/outputs/apk/debug/app-debug.apk
   adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver
   adb shell pm grant com.bastion.kiosk android.permission.DUMP
   ```
   Expected: `Success: Device owner set`; the grant prints nothing. Opening Bastion shows the setup screen, not the
   "not device owner" screen.
2. In Bastion: set a PIN, enable the key-combo service when prompted, pick one app, start kiosk.
   Expected: US1 scenarios 1–2. Try home, back, recents, edge swipes, the shade and the power
   menu.
3. Hold Volume Up + Volume Down for 3 s, enter the PIN. Expected: the admin screen opens with kiosk
   still running; "Stop kiosk" ends it (US1-3). Five taps in the top-left corner of a Bastion
   screen also open the PIN.
4. Enter a wrong PIN 5 times. Expected: 30 s block (US1-4).
5. Force-stop the pinned app: `adb shell am force-stop <package>`. Expected: it reopens within
   3 s (US1-6). Repeat 3 times within a minute: fallback screen.
6. For each boot behavior × kiosk on/off: `adb reboot`. Expected: US2 table.
7. Toggle full screen and status bar while kiosk runs. Expected: US3 scenarios.
8. Switch to multi-app with three apps. Expected: US4 scenarios.
9. Samsung device with a Knox license only: put the Knox SDK jar at `app/libs/knoxsdk.jar`,
   rebuild, enter the KPE key in the Knox section (needs a network once). Expected: status
   "License active"; with full screen on, status and navigation bars disappear inside the pinned
   app; split screen, edge panels and task manager are blocked; with "Block power off" on, the
   power menu cannot turn the device off; long-pressing both volume keys within 1 s opens the PIN.

## Recovery

Lost PIN:
```bash
adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n com.bastion.kiosk/.recovery.RecoveryReceiver
```

Remove Bastion as device owner (debug build):
```bash
adb shell dpm remove-active-admin com.bastion.kiosk/.admin.BastionAdminReceiver
```
