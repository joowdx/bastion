# Implementation Plan: Quiet Other Apps While Kiosk Is On

**Branch**: `006-quiet-background-apps` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/006-quiet-background-apps/spec.md`

## Summary

While kiosk mode is on, Bastion closes running apps outside the kiosk and sets their
`RUN_ANY_IN_BACKGROUND` app-op to `ignore`, through its own loopback adb connection. It puts
every app back when kiosk stops.

- **One-time setup**: setup grants Bastion `WRITE_SECURE_SETTINGS` and keeps a paired adb key.
  - The key is stored encrypted, which reverses 003 R6 (R3).
  - Setup also turns off the 7-day adb authorisation timeout, because Wi-Fi-paired keys
    otherwise expire a week after pairing (R2).
- **Each run**:
  1. Bastion turns Wireless debugging on with a direct settings write.
  2. It finds the port with the existing mDNS finder and connects to 127.0.0.1.
  3. It sends batched commands from a typed allowlist.
  4. It turns Wireless debugging off within 60 s, with a watchdog job as backup (R1, R4, R6, R9).
- **Scheduling**: runs are a persisted `JobScheduler` job that needs Wi-Fi. A collector on the
  store's kiosk state schedules it, so every way out triggers a restore and kiosk start/stop
  never waits (R7).
- **Undo**: a record of every change Bastion made is written before each change, so undo is
  exact and survives crashes (data-model RestrictionRecord).
- **Animations**: the animation setting writes Global settings directly. It needs no adb.
- **Progress**: setup and admin-screen runs show a spinner with the current step (FR-018, R10).

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**: no new libraries.
- Reuses libadb-android 3.1.1, Conscrypt and BouncyCastle from 003.
- Platform `JobScheduler` and AndroidKeyStore.

**Storage**:
- A new Preferences DataStore `bastion_app_control`, holding the restriction record and the last
  run status. It is kept out of export.
- An encrypted key file `noBackupFilesDir/adb_key.bin`.
- Two new `Hardening` fields in the existing store.

**Testing**: JUnit 4 + kotlinx-coroutines-test on the JVM.
- Planner, command rendering and validation, batch splitting, parsers, the run orchestrator
  against `FakeAdbShell`/`FakeDebuggingSwitch`/`FakeRestrictionStore`, and config codec.
- On-device checks are in quickstart.md.

**Target Platform**: Android 11+ (API 30) for this feature (Wireless debugging). The settings are
shown as unavailable on Android 9–10. minSdk stays 28.

**Project Type**: mobile app (single `app` module)

**Performance Goals**:
- Kiosk start ≤ 0.5 s slower (SC-002): only a job is scheduled.
- A run takes about 3–6 s for about 100 apps (R6). Quiet/restore completes ≤ 1 min after the
  trigger with Wi-Fi up (SC-001, SC-004).

**Constraints**:
- Sockets go to loopback only, and only during a run (constitution III v1.5.0).
- Wireless debugging is on ≤ 60 s per run (SC-005).
- Only the typed command list is used (contracts/adb-commands.md).
- Nothing is drawn over the kiosk app.
- The run never blocks any way out of kiosk mode.

**Scale/Scope**:
- About 12 new Kotlin files in a new `appcontrol/` package.
- Changes to provision (stored key, one new command), `KioskController`, `BastionApp`,
  `Hardening`/store/codec, the Hardening page, the admin home status and the setup activity.
- One new `JobService` and one manifest permission (`WRITE_SECURE_SETTINGS`).

## Constitution Check

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS. Kiosk enforcement is unchanged and doesn't depend on this feature. Quieting is a performance measure, not a block on the user. No hidden APIs: the shell commands are public adb shell tools, and the existing libadb reflection is unchanged. |
| II. No lockout | PASS. Every exit path stays independent of runs (`stop()` only schedules). Restricted apps still open normally. adb recovery is unchanged. Restores retry until the record is empty. Remove device owner restores first or lists what is still owed. |
| III. Local / offline (v1.5.0) | PASS. Loopback only, during setup or a run only; a typed command list; Wireless debugging on ≤ 60 s and left as found; kiosk start/stop never waits; no data leaves the device. See Complexity Tracking for the authorisation-timeout change. |
| IV. Kotlin/Compose, one seam | PASS. No `DevicePolicyManager` calls are added outside `KioskPolicy`. No new libraries. Settings writes go through a small `SecureSettings` interface so they can be faked. |
| V. Policy logic tested | PASS. `QuietPlanner`, `ProtectedApps` rules, command rendering and validation, parsers and `AppControlRunner` are pure or faked and JVM-tested. Each acceptance scenario is mapped in quickstart.md. |
| VI. Simplicity | PASS. No WorkManager and no foreground service. No standby buckets (R5). No BSSID tracking unless gate Q0.3 fails (R1). No separate "remove app control" button. |

Re-checked after Phase 1 design: no change. The design is gated on quickstart §0, which must
pass before `/speckit-tasks`.

## Project Structure

### Documentation (this feature)

```text
specs/006-quiet-background-apps/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── adb-commands.md
│   └── admin-ui.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/
├── appcontrol/                     # new
│   ├── AppCommand.kt               # PackageName, AppOpMode, AppCommand, AppBatch (render/split)
│   ├── Parsers.kt                  # app-op mode and ps output parsers
│   ├── ProtectedApps.kt            # pure rule + Android gatherer (R8)
│   ├── QuietPlanner.kt             # pure: inputs → QuietPlan
│   ├── RestrictionStore.kt         # DataStore bastion_app_control: record + last status
│   ├── SecureSettings.kt           # interface + impl: adb_wifi_enabled, timeout, animation scales
│   ├── AppControlRunner.kt         # orchestrates one run; RunPhase StateFlow
│   ├── AppControl.kt               # process singleton: runner, status flow, scheduling
│   └── AppControlJob.kt            # JobService (run + debugging-off watchdog)
├── provision/
│   ├── AdbShell.kt                 # run(ShellCommand)
│   ├── AllowedCommand.kt           # + GRANT_SECURE_SETTINGS, LIST_PROCESSES; implements ShellCommand
│   ├── StoredAdbKey.kt             # new: Keystore-wrapped persisted key (R3)
│   ├── AdbKeys.kt                  # fromPrivateKey(): fresh cert for a stored key
│   ├── LibAdbShell.kt              # batch-aware run; stored key
│   └── SelfProvisioner.kt          # + grant step; keeps the key
├── config/                         # Hardening.quietOtherApps/noAnimations, store keys, codec
├── policy/KioskController.kt       # animations in applyPlan; removeDeviceOwner awaits restore
├── BastionApp.kt                   # collector → AppControl.schedule; startup watchdog
├── ui/admin/pages/HardeningPage.kt # Performance group
├── ui/admin/AdminHome.kt           # app control status card
└── ui/setup/SelfProvisionActivity.kt # app-control mode (Prepare/Pair/Connect/Grant/Done)

app/src/test/java/com/bastion/kiosk/appcontrol/   # new tests + fakes
app/src/test/resources/appcontrol/                # appops / ps fixtures
app/src/main/AndroidManifest.xml                  # WRITE_SECURE_SETTINGS, AppControlJob service
```

**Structure Decision**: one `app` module (VI). The new code sits in its own `appcontrol`
package. The adb transport stays in `provision`, so `LoopbackOnlyTest`'s allowlist of
network-code files doesn't change.

## Owner decisions (approved 2026-12-07)

1. **Turn off the adb authorisation timeout (R2)**: approved; now in spec FR-011. Without it the pairing dies 7 days after
   setup and the admin must redo setup every week. Side effect: computers authorised over USB
   stop expiring too. The value is put back when Bastion gives up device owner.
2. **SC-001 wording (R5)**: approved; spec SC-001 updated. "None starts again in 30 minutes" can't be guaranteed. A broadcast
   or push message can still briefly start an app that wasn't running at the sweep. The proposal
   is "none runs background work during the session", plus re-sweeps at 10 minutes and on every
   Wi-Fi reconnect.

## Coordination with 007 (smooth start and stop)

007 is planned to land first. It moves `KioskController.start/stop/applyPlan` off the main
thread, adds a `switching` state, and changes stop into three steps: cut kiosk apps, leave lock
task, apply the off plan. See `specs/007-smooth-kiosk-transitions/plan.md` and its research R8.
When implementing 006:

- **Animations**: put the animation writes in the off-thread `applyPlan`. On stop they are
  restored in the off-plan step.
- **No waiting**: the scheduling collector still watches stored `active`, which both switches
  write first, so T031 and R7 (no wait) hold unchanged.
- **AdminHome**: the T039 status card goes in `AdminHome` next to 007's switch-aware bottom bar,
  in a separate block.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| Persisted adb key (reverses 003 R6) | Runs happen unattended on every kiosk start and stop | Re-pairing needs the admin to type a code each time |
| Device-wide adb authorisation timeout set to never | Wi-Fi-paired keys expire 7 days after pairing even when used (R2) | Weekly re-setup defeats the feature; refreshing the key needs USB |
