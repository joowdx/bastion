# Implementation Plan: Self-Provisioning

**Branch**: `003-self-provisioning` | **Date**: 2026-12-06 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/003-self-provisioning/spec.md`

## Summary

Bastion becomes device owner with no computer: it pairs with the device's own Wireless
debugging service and runs `dpm set-device-owner` as shell.
- **Client**: libadb-android (Apache-2.0 option) with Conscrypt for the TLS keying-material
  export that pairing needs (R1–R3).
- **Ports**: found with `NsdManager`. Only services resolving to this device's own address are
  accepted, and Bastion always connects to `127.0.0.1` (R4).
- **Code entry**: the admin types the code into a notification reply, so the pairing dialog
  stays open. A receiver pairs within its `goAsync` budget (R5). Connect, read-only checks and
  `dpm` run when the admin is back in Bastion.
- **Commands**: an `AllowedCommand` enum is the whole command set (R7). Pure parsers turn the
  output into specific failures.
- **Keys**: live in memory for one attempt only (R6).
- **Constitution**: amended to v1.3.0 so principle III allows loopback-only INTERNET use for
  this flow.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**: new: `com.github.MuntashirAkon:libadb-android:3.1.1` (JitPack, filtered
to that group and checksum-pinned; brings `bcprov-jdk15to18` and `spake2-android`) and
`org.conscrypt:conscrypt-android:2.5.3`; libadb's `bcprov-jdk15to18` 1.81 is also declared directly so the certificate builder compiles against it (no extra size, R3). Release builds are now shrunk with R8 (research R2)

**Storage**: none (session state in memory only)

**Testing**: JUnit 4 on the JVM for parsers, the flow reducer and the orchestrator against
`FakeAdbShell`; on-device checks in quickstart.md

**Target Platform**: Android 9+ app (minSdk 28); this flow only on Android 11+ (API 30)

**Project Type**: mobile app (single `app` module)

**Performance Goals**: code entered → Done or a specific failure ≤ 30 s (SC-002); pairing ≤ 10 s
(receiver budget)

**Constraints**: sockets to 127.0.0.1 only; no persisted keys; per-ABI install growth ≤ 6 MB;
new permissions INTERNET, POST_NOTIFICATIONS and ACCESS_NETWORK_STATE (Wi-Fi tick on Prepare) only

**Scale/Scope**: one new activity, one receiver, one notification, about 8 new Kotlin files

## Constitution Check

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS: the feature only obtains device owner through the platform's own `dpm`; no hidden APIs (hiddenapibypass rejected, R2) |
| II. No lockout | PASS: the PIN and adb recovery are unchanged; a failure leaves the device unchanged (FR-009); Wireless debugging off after reboot does not affect the exit paths |
| III. Local / offline | PASS under v1.3.0: INTERNET used only for loopback sockets during the flow (R4); no cloud, analytics or remote host |
| IV. Native Kotlin/Compose, one seam | PASS: no `DevicePolicyManager` calls added; three new libraries justified in R1–R3 |
| V. Policy logic tested | PASS: `DeviceChecks`, `SelfProvisionFlow` and `SelfProvisioner` are pure or faked and JVM-tested; each acceptance scenario is mapped in quickstart |
| VI. Simplicity | PASS: no foreground service, no persisted state, no split-screen mode, no remote adb |

Re-checked after Phase 1 design: no change.

## Project Structure

### Documentation (this feature)

```text
specs/003-self-provisioning/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/{adb-commands.md, setup-flow-ui.md}
├── checklists/requirements.md
└── tasks.md            # /speckit-tasks
```

### Source Code (repository root)

```text
settings.gradle.kts                      # + JitPack, content-filtered to com.github.MuntashirAkon
app/build.gradle.kts                     # + 3 dependencies
app/src/main/AndroidManifest.xml         # + INTERNET, POST_NOTIFICATIONS, SelfProvisionActivity, PairingCodeReceiver
app/src/main/java/com/bastion/kiosk/
├── provision/
│   ├── AllowedCommand.kt        # NEW: the four commands (contract)
│   ├── DeviceChecks.kt          # NEW: pure output parsers
│   ├── SelfProvisionFlow.kt     # NEW: SetupStep/SetupFailure/SetupState + pure reducer
│   ├── AdbShell.kt              # NEW: interface (seam)
│   ├── LibAdbShell.kt           # NEW: libadb + Conscrypt, host fixed to 127.0.0.1
│   ├── AdbPortFinder.kt         # NEW: NsdManager discovery, own-address filter
│   ├── SelfProvisioner.kt       # NEW: connect → checks → SET_OWNER over AdbShell
│   ├── SelfProvisionSession.kt  # NEW: process-scoped key pair, shell, state; close()
│   └── PairingNotification.kt   # NEW: channel, RemoteInput notification, PairingCodeReceiver
└── ui/setup/
    ├── SetupSection.kt          # + "Set up without a computer" button (API 30+)
    └── SelfProvisionActivity.kt # NEW: Compose screens per contracts/setup-flow-ui.md
app/src/test/java/com/bastion/kiosk/provision/
├── DeviceChecksTest.kt          # NEW
├── SelfProvisionFlowTest.kt     # NEW
├── SelfProvisionerTest.kt       # NEW
└── FakeAdbShell.kt              # NEW
app/src/test/resources/provision/ # NEW: captured dumpsys/pm/dpm outputs
```

**Structure Decision**: stays in the single `app` module. Everything for this feature lives in
a new `provision/` package, and the UI sits next to the existing setup section.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| INTERNET permission (principle III exception, v1.3.0) | Any socket, including loopback, needs it | No socket-free way to reach adbd; Shizuku needs a second app (FR-012) |
| Two direct third-party libraries (plus libadb's BouncyCastle and SPAKE2) | Wireless debugging pairing needs SPAKE2 plus TLS keying-material export | Writing the protocol ourselves is large and risky; hidden-API platform Conscrypt conflicts with principle I |
