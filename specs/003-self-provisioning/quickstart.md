# Quickstart: Self-Provisioning

## Build and unit tests

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew assembleDebug testDebugUnitTest lint
```

These must pass. JVM tests cover `DeviceChecks` (parsers against captured fixtures),
`SelfProvisionFlow` (every transition, retry and cancel), and `SelfProvisioner` against a
`FakeAdbShell` (check order; SET_OWNER never runs when a check fails).

## Size check (SC-006)

Compare `unzip -l app/build/outputs/apk/debug/app-debug.apk | grep 'lib/arm64-v8a'` before
and after the dependencies are added. The arm64 total must stay ≤ 6 MB, otherwise apply R2's
`abiFilters`.

## On-device checks (person runs; Android 11+ device, no USB needed)

Other-owner, multiple-user and work-profile failures (US2-4) and "device unchanged on failure" (US2-5) are covered by JVM tests (tasks T024).

Setup: Wi-Fi on; Bastion debug build installed; Bastion not device owner. To undo a
successful run (debug builds are testOnly):

```bash
adb shell dpm remove-active-admin com.bastion.kiosk/.admin.BastionAdminReceiver
```

| # | Scenario | Steps | Expected |
|---|----------|-------|----------|
| 1 | Happy path (US1-1..3, SC-001/002) | Remove all accounts. Bastion → Set up without a computer → Prepare → I'm ready → Wireless debugging → Pair with code → type the code in the notification → return to Bastion | Notification says paired within 10 s; Done screen within 30 s of returning to Bastion; whole run under 5 min (time it); Done text says Wireless debugging can be turned off and accounts re-added; setup checklist shows device owner; Start kiosk works |
| 2 | Wrong code (US1-4) | Reply with a wrong 6-digit code | "Code not accepted"; replying with the right code works without starting over |
| 3 | Accounts present (US2-1) | Keep one account signed in; run the flow | Stops at Check; lists account types, no names; Open Accounts works; device not owner |
| 4 | No Wi-Fi (US2-2) | Wi-Fi off; open the flow | Prepare shows Wi-Fi unticked with Open Wi-Fi |
| 5 | Dialog not open | Reply to the notification without the pairing dialog open | "Open the pairing dialog first" (PairingServiceNotFound) |
| 6 | Already owner (FR-001) | After #1, open the setup screen | "Set up without a computer" is not shown |
| 7 | Cleanup (US3, SC-005) | After #1 or #3: `adb shell "cat /proc/net/tcp /proc/net/tcp6"` filtered by Bastion's uid | No Bastion sockets left; a new attempt asks for a new code |
| 8 | Loopback only (SC-004) | During the Connect step, run the same `/proc/net` check | Every Bastion socket's remote address is 127.0.0.1 (`0100007F` / `::ffff:127.0.0.1`) |
| 9 | Android 9/10 (FR-001) | Open the setup screen on an API 28–29 emulator | Only the computer instructions are shown |
| 10 | Developer options / Wireless debugging off (US2-3) | Turn Developer options off, open Prepare; then turn them on with Wireless debugging off | Each item shows unticked with a shortcut that opens the right settings page; ticks update on return |

Find Bastion's uid with `adb shell dumpsys package com.bastion.kiosk | grep userId`.
