# Bastion

Bastion turns an Android phone or tablet (Android 9+) into a kiosk. As device owner it locks the
device to one app or to a set of apps, controls the status bar and full screen, applies optional
hardening (block safe boot, factory reset, installs, camera, volume, USB transfer, Wi-Fi and
Bluetooth changes, keep screen on), and decides at every boot whether to come back as a kiosk.
On Samsung devices, in a build with the Knox SDK and with a Knox license, it also hides the
system bars for any app and blocks power-off, split screen and edge panels. Settings can be
exported to a file and imported on another device.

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
`app/src/knox/java`; without the jar it compiles `app/src/noknox/java`. Knox settings are hidden
in builds without the jar and on non-Samsung devices. You also need a free KPE Premium license key from the Knox Admin Portal.

## Provision

Device owner can only be set on a device with no accounts (factory-fresh, or all accounts
removed). With USB debugging on:

```bash
adb install -t app/build/outputs/apk/debug/app-debug.apk
adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver
adb shell pm grant com.bastion.kiosk android.permission.DUMP
```

The last command lets Bastion read the kiosk app's exit records (Android 11+), so closing it
with Back is not mistaken for a crash. "Set up without a computer" runs it for you.

### Set up without a computer (Android 11+)

Bastion can make itself device owner through the device's own Wireless debugging; no computer
or helper app is needed. Requirements: Android 11 or later, Wi-Fi (Wireless debugging needs it),
and no accounts on the device (remove them first; add them back afterwards).

1. Tap "Set up without a computer" on Bastion's setup screen and follow the checklist: Wi-Fi,
   Developer options (Settings → About → tap Build number 7 times), Wireless debugging.
2. Tap "I'm ready" and allow notifications.
3. Open Developer options → Wireless debugging → Pair device with pairing code. Keep that dialog
   open, pull down the "Enter pairing code" notification and type the code into its reply.
4. When the notification says "Paired, return to Bastion", go back to Bastion. It connects,
   checks the device and becomes device owner.
5. Turn Wireless debugging off again. Bastion keeps no pairing key; a new attempt needs a new
   code. Bastion only ever connects to 127.0.0.1.

Then open Bastion, set an admin PIN, turn on "Bastion exit key combo" in Accessibility settings
(required for single-app mode), choose the app(s) and tap "Start kiosk".

## Copy settings to another device

Admin screen → "Export configuration" saves a plain-text file (`bastion-config.txt`) with every
setting and the hashed admin PIN; the Knox license key is never written. On the other device,
"Import configuration" shows a summary first (including apps that are not installed there) and
changes nothing until you confirm. Keep the file private: it carries the PIN hash.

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
