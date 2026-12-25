# Data Model: Core Kiosk Mode

All data lives in one Preferences DataStore file (`bastion.preferences_pb`) in credential-
encrypted app storage. No database.

## KioskConfig

| Field | Type | Default | Rules |
|-------|------|---------|-------|
| mode | `SINGLE_APP` \| `MULTI_APP` | `SINGLE_APP` | |
| allowedPackages | ordered set of package names | empty | `SINGLE_APP`: exactly 1 to start; `MULTI_APP`: 1..∞; never contains Bastion itself |
| fullScreen | Boolean | true | |
| statusBar | Boolean | false | ignored when `fullScreen` is true |
| bootBehavior | `ALWAYS_KIOSK` \| `RESTORE_PREVIOUS` \| `OFF` | `RESTORE_PREVIOUS` | |
| hardening | `Hardening` | see below | |
| knox | `KnoxOptions` | see research R9 | only applied when Knox is available and licensed |

### Hardening

| Field | Default |
|-------|---------|
| blockSafeBoot | true |
| blockFactoryReset | true |
| keepScreenOn | true |
| lockVolume | false |
| blockUsbTransfer | false |
| blockAppInstalls | false |
| disableCamera | false |
| blockWifiBluetoothChanges | false |
| grantAppPermissions | false |

### KnoxOptions

| Field | Default |
|-------|---------|
| hideSystemBars | true (applies only when `KioskConfig.fullScreen`) |
| blockMultiWindow | true |
| blockEdgeAndTaskManager | true |
| blockPowerOff | false |

## KnoxLicense

| Field | Type | Rules |
|-------|------|-------|
| licenseKey | String, nullable | entered by the admin; never logged or shown again in full |
| status | `UNAVAILABLE` \| `NOT_ACTIVATED` \| `ACTIVATING` \| `ACTIVE` \| `FAILED` | `UNAVAILABLE` when not Samsung or no SDK built in |
| lastError | String, nullable | shown to the admin on `FAILED` |

## KioskState

| Field | Type | Rules |
|-------|------|-------|
| active | Boolean | written synchronously (`edit` awaited) on every start/stop, before the policy change; if the write fails, off is kept in memory and on is refused (research R10) |
| changedAt | epoch millis | informational |
| previousLauncher | component name, nullable | recorded once at provisioning; target for HOME forwarding |
| grantedApps | Set of package names | apps whose permissions a kiosk plan granted and hasn't released; written before granting, shrunk after releasing; empty on installs from before it existed |

State transitions: `OFF → ACTIVE` (admin start, boot decision) and `ACTIVE → OFF` (PIN exit,
recovery broadcast, device owner lost).

## AdminCredential

| Field | Type | Rules |
|-------|------|-------|
| pinHash | Base64 | PBKDF2WithHmacSHA256, 120 000 iterations, 256-bit |
| pinSalt | Base64 | 16 random bytes, new on every PIN change |
| failedAttempts | Int | reset to 0 on success |
| lockoutUntilWall | epoch millis | 0 = none; 30 s × 2^(round−1), max 15 min; ignored when further away than its round could set (research R6) |

PIN: 4–8 digits. Kiosk cannot start while `pinHash` is empty.

## RelaunchTracker (in memory only)

Timestamps of failures of the pinned app in a 60 s window; 3 failures → fallback screen. A failure is
a crash in Android's exit records when readable (`AppExits`, needs the DUMP grant), else an exit
less than 5 s after launch.

## Derived: PolicyPlan (pure, never stored)

Output of `KioskPlanner.plan(config, active, knoxAvailable, …)`: lock task packages, lock task
feature flags, status bar disabled, user restrictions to set, user restrictions to clear,
camera disabled, keep-screen-on global setting, Bastion-as-HOME, and the Knox operations to
apply. Applying the plan for `active = false` must clear everything the `true` plan set.
Every plan also releases the permissions of `grantedApps` that it doesn't grant itself, so an app
taken off the list loses them.

## Derived: BootAction (pure)

`BootDecider.decide(bootBehavior, lastActive, isDeviceOwner, config) →
START_KIOSK | STAY_OFF | OPEN_ADMIN`. `OPEN_ADMIN` when kiosk would start but the config is not
startable (no apps, no PIN, single-app without the key-combo service).
