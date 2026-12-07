# Data Model: Quiet Other Apps While Kiosk Is On

All state is on the device. Only the two settings are exported (FR-016).

## Hardening (existing, `config/KioskConfig.kt`): two new fields

| Field | Type | Default | Rules |
|-------|------|---------|-------|
| `quietOtherApps` | Boolean | `false` | FR-001. Export key `hardening.quiet_other_apps`. Shown disabled with the setup action while `AppControlSetup.ready` is false (FR-012); the stored value is kept either way. |
| `noAnimations` | Boolean | `false` | FR-015. Export key `hardening.no_animations`. Needs only `AppControlSetup.canWriteSecureSettings`. |

Import of a file with either set to `true` on a device without setup keeps the value; the
setting simply does nothing until setup is done (it is shown as unavailable).

## AppControlSetup (derived, not stored as one record)

| Field | Source | Meaning |
|-------|--------|---------|
| `canWriteSecureSettings` | `checkSelfPermission(WRITE_SECURE_SETTINGS)` | Granted by the one-time setup (`pm grant`). Needed to toggle Wireless debugging and animations. |
| `hasKey` | `StoredAdbKey.exists()` | A persisted adb key that has been paired. |
| `ready` | `canWriteSecureSettings && hasKey && !needsRepair` | The quiet setting can run. |
| `needsRepair` | `RunStatus.failure == UNAUTHORISED` | adbd no longer accepts the key (authorisations revoked or expired); setup must be run again. |

## StoredAdbKey (`noBackupFilesDir/adb_key.bin`)

- RSA-2048 private key, PKCS#8, encrypted with AES-256-GCM under an AndroidKeyStore key
  (alias `bastion_adb_wrap`, non-exportable). File holds `iv || ciphertext`.
- The certificate is not stored: a fresh self-signed certificate is made from the key for each
  connection (research R3).
- Created by self-provisioning (003, now persisting its key) or by "Set up app control".
- Deleted when setup is redone with a new pairing, or when the app's data is cleared.
- Never exported, never backed up (`noBackupFilesDir`, and app backup is already disabled).

## RestrictionRecord (DataStore `bastion_app_control`)

What Bastion changed and must undo (FR-006). Written before each change is sent, cleared per
item after it is undone, so a crash mid-run never loses an entry.

| Field | Type | Rules |
|-------|------|-------|
| `restricted` | Map<package, PreviousMode> | Only apps whose `RUN_ANY_IN_BACKGROUND` mode was not already `ignore` when Bastion restricted them. `PreviousMode` ∈ {`allow`, `default`}. Restore sets exactly that mode. |
| `animationScales` | AnimationScales? | Previous `window_animation_scale`, `transition_animation_scale`, `animator_duration_scale`, each a String or null (= unset). Present only while Bastion has animations off. |
| `previousConnectionTime` | String? | Value of `adb_allowed_connection_time` before setup set it to `0` (research R2); `null` = unset. Put back, and the key deleted, when Bastion gives up device owner. |
| `debuggingOnSince` | Long? | Wall-clock time Bastion turned Wireless debugging on. Non-null means Bastion owes a turn-off; checked at every app start and after every run (SC-005). Null when it was already on or is off again. |

States per app: `not recorded` → (restrict sent) → `recorded` → (restore sent and confirmed) →
`not recorded`. An app that is recorded but uninstalled is dropped from the record.

## QuietInputs → QuietPlan (pure, `appcontrol/QuietPlanner.kt`)

Inputs: kiosk `active`, `quietOtherApps`, `noAnimations`, setup `ready`, installed packages,
running packages, kiosk packages, protected packages, Bastion's package, `RestrictionRecord`,
packages already at `ignore` (with their mode).

Output:

| Field | Meaning |
|-------|---------|
| `stop` | Running packages in the quiet set (FR-004). Empty when not active or setting off. |
| `restrict` | Quiet-set packages not yet `ignore` and not recorded. |
| `release` | Recorded packages no longer in the quiet set (kiosk off, setting off, now a kiosk or protected app, FR-013). |
| `drop` | Recorded packages no longer installed. |
| `animations` | `OFF` (save + set 0), `RESTORE`, or `NONE`. |
| `needsAdb` | `stop`, `restrict` or `release` non-empty. Animations never need adb. |

Quiet set = installed − Bastion − kiosk packages − protected packages (FR-002).

## ProtectedApps (`appcontrol/ProtectedApps.kt`)

Computed on the device at each run (FR-003, research R8):

- Bastion; the kiosk packages; the file picker package while it is let in.
- System UI and settings: `com.android.systemui`, `com.android.settings`, the package that
  handles `Settings.ACTION_SETTINGS`.
- Input methods: every package in `InputMethodManager.inputMethodList`.
- Web content: `WebView.getCurrentWebViewPackage()`.
- Google Play services and framework: `com.google.android.gms`, `com.google.android.gsf`.
- Phone and emergency: the default dialer and SMS role holders, `com.android.phone`, the
  packages handling `ACTION_DIAL` and the emergency dialer, cell broadcast receivers.
- The normal home screen app (`KioskState.previousLauncher`, else the resolved HOME).
- Required by Android: apps with `ApplicationInfo.FLAG_PERSISTENT`, active device admins,
  and the package installer / permission controller.
- Every package whose uid is below 10000 (core system).

## RunStatus (DataStore `bastion_app_control`, plus an in-memory live phase)

| Field | Type | Rules |
|-------|------|-------|
| `phase` | Idle / Running(kind, step) | In memory (`StateFlow`), drives the progress indicator (FR-018). `kind` ∈ {Setup, Quiet, Restore}; `step` ∈ {TurningOnDebugging, Connecting, Pairing, CheckingAccess, ReadingApps, Closing, Restricting, Releasing, TurningOffDebugging}. |
| `lastKind` | Quiet / Restore | Stored. |
| `lastFinishedAt` | Long | Stored. |
| `closed`, `restricted`, `released` | Int | Counts of the last run. |
| `owed` | Int | `RestrictionRecord.restricted.size` after the run. |
| `failedApps` | List<package> | Apps whose command failed (FR-017), shown by label. |
| `failure` | RunFailure? | Whole-run failure: `NO_WIFI`, `SETUP_NEEDED`, `UNAUTHORISED`, `DEBUGGING_DID_NOT_START`, `NETWORK_NOT_TRUSTED`, `TIMEOUT`, `CONNECTION_LOST`. Each maps to plain words and the retry trigger (US4 scenario 2). |
