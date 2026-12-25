# Research: Core Kiosk Mode

## R1. Toolchain versions

- **Decision**: Gradle 9.8.1 wrapper, AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21 with the
  Compose compiler plugin of the same version, Compose BOM 2026.12.00, activity-compose 1.13.0,
  core-ktx 1.19.1, lifecycle 2.11.1, datastore-preferences 1.3.0, JUnit 4.13.2,
  kotlinx-coroutines-test 1.11.0. JDK 21. compileSdk 37.2 (Compose 1.12+ requires ≥ 37.1), targetSdk 36, minSdk 28.
- **Rationale**: latest stable releases on Google Maven / Maven Central on 2026-12-06; Gradle
  9.8.1 is already cached locally; minSdk 28 is the floor for `setLockTaskFeatures`.
- **Alternatives**: Kotlin 2.5.0 (released, but not yet paired with an AGP stable here; revisit).

## R2. Entering and holding kiosk mode

- **Decision**: Bastion is device owner. On kiosk start it calls `setLockTaskPackages(self +
  allowed)`, `setLockTaskFeatures(...)`, adds a persistent preferred HOME activity pointing at
  `KioskHomeActivity`, then `startLockTask()` from that activity. Single-app mode launches the
  pinned app from Bastion's root activity inside the same lock task.
- **Rationale**: lock task mode is the platform-supported kiosk primitive; with Bastion as the
  task root, the pinned app closing returns control to Bastion, which gives the relaunch watchdog
  without polling.
- **Alternatives**: launching the pinned app as its own task root (loses the relaunch hook);
  `screen pinning` (user-escapable).

## R3. Status bar and full screen on non-Samsung devices

- **Decision**: "Status bar on" = `LOCK_TASK_FEATURE_SYSTEM_INFO` + `setStatusBarDisabled(true)`
  (info only, no shade). "Status bar off" = no `SYSTEM_INFO` (status bar blank) +
  `setStatusBarDisabled(true)`. "Full screen" = lock task features without HOME/OVERVIEW plus
  immersive `WindowInsetsController` on Bastion's own activities.
- **Rationale**: AOSP has no public device-owner API to hide system bars for another app; the
  old `policy_control` immersive setting was removed in Android 11. Knox fills this gap on
  Samsung (see R9).
- **Alternatives**: overlay covering the bars (banned by constitution principle I).

## R4. Boot behavior without a gap

- **Decision**: Bastion stays the persistent preferred HOME whenever kiosk is on **or** boot
  behavior is "Always kiosk". When kiosk is off and Bastion is HOME, `KioskHomeActivity`
  forwards to the launcher recorded at provisioning. A `BOOT_COMPLETED` receiver also runs the
  boot decision (device owner apps are exempt from background-activity-start limits).
- **Rationale**: HOME is the first activity Android shows after boot, so the decision runs
  before any other app is reachable (FR-012) even if the broadcast is late.
- **Alternatives**: `BOOT_COMPLETED` only (leaves a window where the normal launcher is usable).
- **Amended 2026-12-07 (owner's choice)**: Bastion is the persistent HOME only while kiosk is on.
  While kiosk was off, every app close went through `KioskHomeActivity` and its forward, which
  drops the system's close-to-home animation. With "Always kiosk", the normal launcher now shows
  for a few seconds after a reboot, until the `BOOT_COMPLETED` receiver starts kiosk.
- **Amended 2026-12-07 (v0.10.2)**: removing Bastion's rule isn't enough. Adding a persistent
  HOME also makes Android hand the HOME role (the default Home app) to that package
  (`PreferredActivityHelper.updateDefaultHomeNotLocked`). Clearing the rule leaves the role where
  it is, so Bastion stayed the default Home after every stop. Now:
  - Kiosk start records the device's default launcher, unless it's Bastion or a chooser.
  - The off plan points the persistent HOME at that launcher, which takes the role back.
    Device owners may target any installed package
    (`DevicePolicyManagerService.addPersistentPreferredActivity`).
  - Removing device owner clears the rule, and the launcher keeps the role.
  - While Bastion is device owner and kiosk is off, the Home app can't be changed in Settings.
  - Bastion re-applies its plan after every update (`resumeAfterUpdate`), so a fix like this
    takes effect without a kiosk start and stop.

## R5. Admin exit key combo

- **Decision**: An `AccessibilityService` with `flagRequestFilterKeyEvents` and no
  `canRetrieveWindowContent`; `onKeyEvent` feeds a pure `ComboDetector` and always returns
  `false` (never consumes keys). Both volume keys held ≥ 3000 ms opens `PinActivity`, which is
  allowed in lock task because Bastion is on the allowlist.
- **Rationale**: only the foreground app or an accessibility key filter sees hardware keys;
  constitution 1.1.0 permits exactly this use. Key filtering runs before
  `DISALLOW_ADJUST_VOLUME` drops the volume change, so the combo works with volume locked.
- **Alternatives**: volume-change observer (cannot see a hold; fails when volume is locked);
  overlay hotspot (rejected by the admin in clarify).

## R6. PIN storage and lockout

- **Decision**: PBKDF2WithHmacSHA256, 120 000 iterations, 16-byte random salt, stored in
  DataStore. Lockout: after 5 wrong in a row, wait 30 s, doubling per further failed round,
  capped at 15 min. The end is stored as wall-clock time, so reboots do not reset it. A remaining
  time longer than that round could have set means the clock went back: it is ignored, so the PIN
  can't be locked out for months. The failed count stays, so the next round still doubles.
- **Rationale**: available in the platform JCA with no extra library.

## R7. Hardening controls (AOSP)

| Toggle | Mechanism |
|--------|-----------|
| Block safe boot | `DISALLOW_SAFE_BOOT` |
| Block factory reset | `DISALLOW_FACTORY_RESET` |
| Keep screen on | `setGlobalSetting(STAY_ON_WHILE_PLUGGED_IN, AC|USB|WIRELESS)` + `FLAG_KEEP_SCREEN_ON` |
| Lock volume | `DISALLOW_ADJUST_VOLUME` |
| Block USB transfer | `DISALLOW_USB_FILE_TRANSFER` |
| Block installs | `DISALLOW_INSTALL_APPS`, `DISALLOW_UNINSTALL_APPS`, `DISALLOW_INSTALL_UNKNOWN_SOURCES` |
| Disable camera | `setCameraDisabled(admin, true)` |
| Block Wi-Fi/Bluetooth changes | `DISALLOW_CONFIG_WIFI`, `DISALLOW_CONFIG_BLUETOOTH` |

Always during kiosk: `DISALLOW_CREATE_WINDOWS` is **not** used (it would break the PIN prompt);
`DISALLOW_ADD_USER` and `DISALLOW_MOUNT_PHYSICAL_MEDIA` are left to a later spec.

## R8. Recovery without the PIN

- **Decision**: `RecoveryReceiver` protected by `android.permission.DUMP` (held by the adb shell,
  not by normal apps). `adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n
  com.bastion.kiosk/.recovery.RecoveryReceiver` stops kiosk, lifts restrictions and clears the
  PIN. If a start or stop is running, it waits for that one for a few seconds at most and then
  stops. The PIN is cleared even if kiosk couldn't be stopped, and the log (`Bastion.Recovery`)
  says what happened. Debug builds are `testOnly` so `dpm remove-active-admin` works during development.
- **Rationale**: always reachable over USB debugging, unreachable by other apps on the device.

## R9. Samsung Knox

Sources: docs.samsungknox.com developer reference (Knox API 41, July 2026).

- **Distribution**: `knoxsdk.jar` is a manual download from the Knox Developer portal behind an
  SDK agreement; no Maven coordinates. Redistribution is not allowed by assumption, so it is
  gitignored at `app/libs/knoxsdk.jar` and linked `compileOnly` (classes live on the device).
  Without the jar the `src/knox` source set is skipped and `NoKnoxPolicy` is used.
- **License**: KPE Premium key (free, from the Knox Admin Portal, valid 2 years after
  activation). Activation: `KnoxEnterpriseLicenseManager.getInstance(ctx)
  .activateLicense(key, LicenseResultCallback)` (API 35+), fallback broadcast
  `com.samsung.android.knox.intent.action.KNOX_LICENSE_STATUS`. The on-device Knox agent talks
  to Samsung's server; Bastion itself needs no INTERNET permission. Requires a network once and
  for periodic revalidation (constitution III exception, 1.2.0).
- **Detection**: `Build.MANUFACTURER == "samsung"`, then `EnterpriseDeviceManager.getAPILevel()`
  inside `try/catch (Throwable)` for `NoClassDefFoundError`/`SecurityException`.
- **Permissions**: `com.samsung.android.knox.permission.KNOX_KIOSK_MODE`, `KNOX_HW_CONTROL`,
  `KNOX_RESTRICTION_MGMT` (Standard) and `KNOX_CUSTOM_SYSTEM` (Premium).
- **Kiosk APIs used** (`KioskMode`, not deprecated): `hideStatusBar`, `hideNavigationBar`,
  `allowMultiWindowMode`, `allowEdgeScreen(EDGE_FUNCTION_ALL, …)`, `allowTaskManager`.
  `enableKioskMode` is removed; AOSP lock task stays the enforcement (constitution I).
- **Power**: `RestrictionPolicy.allowPowerOff(false)` blocks power-off from the power key,
  quick panel and power menu (restart not documented). Safe mode uses AOSP `DISALLOW_SAFE_BOOT`
  (Knox `allowSafeMode` is deprecated).
- **Keys**: `SystemManager.setHardKeyIntentBroadcast(true, KEYCODE_VOLUME_UP/DOWN,
  KEY_ACTION_LONG, null, packageName, true)` (Knox 3.9+, DO only) delivers
  `ACTION_HARD_KEY_REPORT` even when another app is in front. Simultaneous presses are not
  documented, so Bastion treats long-press reports of both keys within 1 s as the combo; the
  accessibility service (R5) stays the required path.
- **Dropped**: boot animation (`setBootingAnimation` removed in Knox 3.11), ProKiosk
  (deprecated), scheduled reboot (no SDK API; AOSP `DevicePolicyManager.reboot` if specced
  later).
- **Not verified**: compile against the real jar and on-device behavior; both need the
  admin's Samsung download and license (quickstart step 9).

## R10. Damaged data and failed writes

- **Decision**: a damaged DataStore file is replaced by an empty one
  (`ReplaceFileCorruptionHandler`), so Bastion then reads as a new install with kiosk off. Without
  it every read throws, and neither the PIN nor recovery works (constitution II).
- With no handled boot stored, the next start of Bastion's process applies the plan for the stored
  state (`AppStart`). After a reset that is the off plan, which lifts what kiosk had set.
- **Lost with the file**: all settings, the PIN, the previous launcher and the record of granted
  apps. Permissions granted to kiosk apps stay granted and locked until each app is allowed again
  and kiosk stops.
- **Failed writes** (full storage): a write of the on/off state is tried twice. An off that can't be
  saved still lifts every policy and stays off in memory; if Bastion's process then dies before a
  later write works, the file still says on. A manual switch's kiosk hours hold is kept in memory the
  same way, so the schedule doesn't undo the switch. An on that can't be saved is refused, unless the file
  already says on.
