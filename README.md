# Bastion

Bastion turns an Android phone or tablet (Android 9+) into a kiosk. As device owner it locks the
device to one app or to a set of apps, controls the status bar and full screen, applies optional
hardening (block safe boot, factory reset, installs, camera, volume, USB transfer, Wi-Fi and
Bluetooth changes, keep screen on), and decides at every boot whether to come back as a kiosk.
On Samsung devices with a Knox license it also hides the system bars for any app and blocks
power-off, split screen and edge panels.

Bastion is fully offline: no INTERNET permission, no account, no cloud.

## Build

Requirements: JDK 21, Android SDK with platform 37.2.

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

### Samsung Knox (optional)

The Knox SDK cannot be downloaded from Maven. Get `knoxsdk.jar` from the Samsung Knox developer
portal and place it at `app/libs/knoxsdk.jar` (gitignored). Gradle then compiles
`app/src/knox/java`; without the jar it compiles `app/src/noknox/java` and Knox features show as
unavailable. You also need a free KPE Premium license key from the Knox Admin Portal.

## Provision

Device owner can only be set on a device with no accounts (factory-fresh, or all accounts
removed). With USB debugging on:

```bash
adb install -t app/build/outputs/apk/debug/app-debug.apk
adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver
```

Then open Bastion, set an admin PIN, turn on "Bastion exit key combo" in Accessibility settings
(required for single-app mode), choose the app(s) and tap "Start kiosk".

## Leaving kiosk mode

- Hold Volume Up and Volume Down together for 3 seconds, or tap the top-left corner of a Bastion
  screen 5 times, then enter the PIN. The admin screen opens; "Stop kiosk" ends kiosk mode.
- After 5 wrong PINs, entry is blocked for 30 s, doubling each round up to 15 minutes.

## Recovery

Lost PIN (stops kiosk, lifts restrictions, clears the PIN; works only from adb):

```bash
adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n com.bastion.kiosk/.recovery.RecoveryReceiver
```

Remove Bastion as device owner (debug builds only):

```bash
adb shell dpm remove-active-admin com.bastion.kiosk/.admin.BastionAdminReceiver
```

## Project

Built with Spec Kit. The constitution is in `.specify/memory/constitution.md`; feature specs,
plans and tasks are in `specs/`.
