# Bastion

Bastion turns an Android phone or tablet (Android 9+) into a kiosk. As device owner it locks the
device to one app or to a set of apps, controls the status bar and full screen, applies optional
hardening (block safe boot, factory reset, installs, camera, volume, USB transfer, Wi-Fi and
Bluetooth changes, keep screen on, quiet other apps, turn off animations), and decides at every
boot whether to come back as a kiosk.
On Samsung devices, in a build with the Knox SDK and with a Knox license, it also hides the
system bars for any app and blocks power-off, split screen and edge panels. Settings can be
exported to a file and imported on another device.

Bastion needs no account and no cloud. Its only network use is the device's own Wireless
debugging over 127.0.0.1 (setup without a computer, and "Quiet other apps" runs when kiosk starts
and stops) and, with kiosk off and the admin screen open, reading this repository's public
release list to offer updates. Nothing is sent about the device.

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

## Install a release

Download `bastion-X.Y.Z.apk` and `bastion-X.Y.Z.apk.sha256` from the
[releases page](https://github.com/joowdx/bastion/releases), check the file, and install it:

```bash
shasum -a 256 -c bastion-X.Y.Z.apk.sha256
adb install bastion-X.Y.Z.apk
```

Releases are signed with the Bastion release key, so they cannot replace a debug build: remove
device owner and uninstall the debug build first, then provision the release as below.
After that, the admin screen shows the installed version, tells you when a newer release
exists (checked at most once a day, only with kiosk off) and installs it after you confirm
with the PIN. Settings and the PIN are kept.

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
5. Bastion puts Wireless debugging back to how it was before step 1. It keeps one pairing key,
   wrapped by the Android Keystore, so "Quiet other apps" works without pairing again; removing
   Bastion as device owner deletes it. Bastion only ever connects to 127.0.0.1.

Then open Bastion, set an admin PIN, choose the app(s) and tap "Start kiosk". Single-app mode
also needs an exit on the device: turn on "Bastion exit key combo" in Accessibility settings, or
Admin screen → Kiosk → "Exit from the notification shade".

## Quiet other apps and turn off animations (Android 11+)

Admin screen → Hardening → Performance has two switches, both applied only while kiosk runs:

- **Quiet other apps during kiosk** closes apps other than the kiosk apps and stops their
  background work, then puts them back when kiosk stops. Phone, messages, keyboards, WebView,
  Settings, the home app and core system apps are never touched.
- **Turn off animations during kiosk** sets the three animation scales to off and restores the
  earlier values afterwards.

Both need a one-time "Set up app control" (the same pairing as "Set up without a computer"; a
device set up that way since this release already has it). Bastion then grants itself
`WRITE_SECURE_SETTINGS` and turns off the 7-day debugging authorisation timeout. Each quiet or
restore run needs Wi-Fi: Bastion turns on Wireless debugging, runs a fixed list of commands over
127.0.0.1 and turns it off again within 60 s. Kiosk start and stop never wait for a run; the admin
home shows its progress and result. On Samsung devices, Auto Blocker must be off.

## Copy settings to another device

Admin screen → "Export configuration" saves a plain-text file (`bastion-config.txt`) with every
setting and the hashed admin PIN; the Knox license key is never written. On the other device,
"Import configuration" shows a summary first (including apps that are not installed there) and
changes nothing until you confirm. An import never starts or stops kiosk by itself; imported
kiosk hours take over at their next change. Exporting, and importing a file that replaces the PIN,
ask for the current PIN when one is set. Keep the file private: it carries the PIN hash.

## Leaving kiosk mode

- Hold Volume Up and Volume Down together for 3 seconds, or tap the top-left corner of a Bastion
  screen 5 times, then enter the PIN. The admin screen opens; "Stop kiosk" ends kiosk mode.
- With "Exit from the notification shade" on (Admin screen → Kiosk), swipe down from the top
  edge and tap "Kiosk is on" to get the same PIN prompt, with no key pressed. Other apps'
  notifications also show in the shade during kiosk; lock task mode stops them from opening
  anything outside the kiosk, and quick settings stay off.
- After 5 wrong PINs, entry is blocked for 30 s, doubling each round up to 15 minutes.
- Once a PIN is set, opening Bastion always asks for it, with kiosk on or off. It asks again when
  you come back after leaving Bastion, and after 5 minutes without a touch.
- Changing the admin PIN asks for the current one. If it is lost, use the recovery below.

## Kiosk hours

Admin screen → Startup → Kiosk hours starts and stops kiosk mode by itself at set times on
chosen days (one window a day; an end earlier than the start ends the next day). A notification
warns 1 minute before a start. A manual Start or Stop holds until the next scheduled change.
While kiosk hours are on they decide the state after a reboot, and they follow the device's
clock and time zone. A scheduled start that can't happen (no PIN, no apps, no exit) is skipped,
and the admin home says why.

## Recovery

Lost PIN (stops kiosk, lifts restrictions, clears the PIN; works only from adb):

```bash
adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n com.bastion.kiosk/.recovery.RecoveryReceiver
```

Remove Bastion as device owner: with kiosk off, admin screen → "Remove Bastion as device owner"
and confirm with the PIN. Debug builds can also use adb:

```bash
adb shell dpm remove-active-admin com.bastion.kiosk/.admin.BastionAdminReceiver
```

## Cut a release

One time: create the release key and add it to the repository's Actions secrets.

```bash
keytool -genkeypair -v -keystore ~/bastion-release.jks -alias bastion -keyalg RSA -keysize 4096 -validity 10950
```

```bash
base64 -i ~/bastion-release.jks | gh secret set BASTION_KEYSTORE_B64
```

Also set `BASTION_KEYSTORE_PASSWORD`, `BASTION_KEY_ALIAS` and `BASTION_KEY_PASSWORD`
(`gh secret set NAME` prompts for the value). Keep an offline backup of the `.jks` and its
passwords: without them no device can ever take another update.

Each release: tag a commit on `master` with a version higher than the last one
(`vMAJOR.MINOR.PATCH`; MINOR and PATCH 0–99) and push the tag.

```bash
git tag -a v0.4.0 -m "v0.4.0"
```

```bash
git push origin v0.4.0
```

The Release workflow builds, tests, lints and signs the APK, checks it, and publishes a GitHub
release with the APK, its `.sha256` and notes from the commit log. A failed step publishes
nothing. To build a signed APK locally, export `BASTION_KEYSTORE_FILE`,
`BASTION_KEYSTORE_PASSWORD`, `BASTION_KEY_ALIAS` and `BASTION_KEY_PASSWORD` and run
`./gradlew assembleRelease -PbastionVersion=X.Y.Z`; without `-PbastionVersion` the build is a
development build.

## Project

Built with Spec Kit. The constitution is in `.specify/memory/constitution.md`; feature specs,
plans and tasks are in `specs/`.
