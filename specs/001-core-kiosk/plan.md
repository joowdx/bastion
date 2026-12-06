# Implementation Plan: Core Kiosk Mode

**Branch**: `001-core-kiosk` | **Date**: 2026-12-06 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `/specs/001-core-kiosk/spec.md`

## Summary

A native Android app that, as device owner, locks the device to one app or a set of apps using
lock task mode, controls status bar and system UI, applies optional hardening restrictions, and
decides at every boot whether to return to kiosk mode. An accessibility key filter provides the
Vol+ / Vol- 3-second exit combo. On Samsung devices with a Knox license, Knox APIs add true
full screen for any app and hardware-key control. All policy decisions are pure Kotlin
(`KioskPlanner`, `BootDecider`, `ComboDetector`, `PinGate`) behind one `KioskPolicy` seam.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain
**Primary Dependencies**: AGP 9.5.3, Jetpack Compose (BOM 2026.12.00) + Material 3,
activity-compose, lifecycle, DataStore Preferences; Samsung Knox SDK (compile-only, optional;
see research R9)
**Storage**: Preferences DataStore (single file)
**Testing**: JUnit 4 + kotlinx-coroutines-test on the JVM; on-device checks in quickstart.md
**Target Platform**: Android 9+ (minSdk 28), target SDK 36, compile SDK 37.2; phones and tablets
**Project Type**: mobile app (single `app` module)
**Performance Goals**: kiosk in place ≤ 10 s after first boot screen (SC-004); setting changes
applied ≤ 2 s (FR-015); pinned-app relaunch ≤ 3 s (FR-016a)
**Constraints**: offline, no network permission; no overlays, root, hidden APIs or reflection
**Scale/Scope**: one device, one kiosk profile; ~8 screens

## Constitution Check

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS: lock task + DPM; accessibility used only to read the exit combo (1.1.0 exception); Knox is an official enterprise API, not a hack |
| II. No lockout | PASS: PIN + combo, corner gesture on Bastion screens, fallback screen, adb `RECOVER` (R8), single-app start blocked until combo service on |
| III. Local / offline | PASS: no INTERNET permission; optional Knox license activation runs through Samsung's on-device agent (constitution 1.2.0 exception, R9) |
| IV. Native Kotlin/Compose, one seam | PASS: `KioskPolicy` + `KnoxPolicy`; Knox SDK is the one non-AndroidX dependency, justified below |
| V. Policy logic tested | PASS: planner, boot decider, combo detector, PIN gate, relaunch tracker are pure and unit-tested |
| VI. Simplicity | PASS: one module, no DI framework, no navigation library |

Re-checked after Phase 1 design: no change.

## Project Structure

### Documentation (this feature)

```text
specs/001-core-kiosk/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/kiosk-policy.md
└── tasks.md
```

### Source Code (repository root)

```text
settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml, gradlew
app/
├── build.gradle.kts
├── libs/                      # knoxsdk.jar goes here (gitignored, optional)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── res/xml/{device_admin.xml, combo_key_service.xml}
    │   └── java/com/bastion/kiosk/
    │       ├── BastionApp.kt                 # wires store, policy, controller
    │       ├── admin/BastionAdminReceiver.kt
    │       ├── config/{KioskConfig.kt, KioskConfigStore.kt}
    │       ├── policy/{KioskPolicy.kt, DpmKioskPolicy.kt, KioskPlanner.kt, PolicyPlan.kt, PlanApplier.kt, KioskController.kt, RelaunchTracker.kt}
    │       ├── boot/{BootDecider.kt, BootReceiver.kt}
    │       ├── auth/{PinHasher.kt, PinGate.kt, AdminSession.kt}
    │       ├── exit/{ComboDetector.kt, ComboKeyService.kt, LongPressPair.kt}
    │       ├── recovery/RecoveryReceiver.kt
    │       ├── knox/KnoxPolicy.kt              # interface, KnoxStatus, NoKnoxPolicy
    │       └── ui/{AdminActivity.kt, KioskHomeActivity.kt, PinActivity.kt, FallbackScreen.kt, setup/, settings/, apps/, theme/}
    ├── knox/java/com/bastion/kiosk/knox/{KnoxPolicyFactory, SamsungKnoxPolicy, KnoxKeyReceiver}.kt  # only with app/libs/knoxsdk.jar
    ├── noknox/java/com/bastion/kiosk/knox/KnoxPolicyFactory.kt  # otherwise
    ├── debug/AndroidManifest.xml              # android:testOnly="true"
    └── test/java/com/bastion/kiosk/...        # JVM unit tests
```

**Structure Decision**: single Android app module. Knox code lives in an extra source directory
that Gradle adds only when `app/libs/knoxsdk.jar` is present; otherwise `NoKnoxPolicy` is used,
so the project builds and runs anywhere without the Samsung download.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| Non-AndroidX dependency (Knox SDK) | Admin asked for Knox in 001; true full screen for third-party apps is impossible on AOSP (R3) | Leaving Knox out was offered and declined |
| Conditional source set | Knox SDK cannot be committed or fetched from Maven (R9) | Always requiring the jar would break every non-Samsung build |
