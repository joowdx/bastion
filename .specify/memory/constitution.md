<!--
Sync Impact Report
- Version change: 1.5.0 → 1.6.0 (MINOR: Development Workflow gains a design-check bullet; a
  feature that adds or changes a screen records the check in its quickstart.md;
  008-design-consistency)
- Modified principles: none
- Modified sections: Development Workflow
- Templates: plan/spec/tasks templates need no change (the check lives in quickstart.md)
- Earlier: 1.4.0 → 1.5.0 (principle III loopback exception widened to the one-time "Set up app
  control" step and automated quiet/restore runs); 1.3.0 → 1.4.0 (principle III exception for admin-only update checks);
  1.2.0 → 1.3.0 (principle III loopback exception for self-provisioning);
  1.0.0 → 1.2.0 (principle I accessibility exception; principle III Knox license
  exception; compile SDK 37.2); template → 1.0.0 (initial ratification)
- Principles added: I. Device Owner Is the Only Enforcement Path; II. No Lockout (NON-NEGOTIABLE);
  III. Local and Offline-First; IV. Native Kotlin and Compose; V. Policy Logic Is Tested;
  VI. Simplicity
- Added sections: Platform Constraints; Development Workflow; Governance
- Removed sections: none
- Deferred TODOs: none
-->
# Bastion Constitution

Bastion turns an Android phone or tablet into a kiosk: it locks the device to one app or to a
chosen set of apps, controls full-screen and system UI (status bar, navigation, notifications),
and decides on every boot whether the device returns to kiosk mode.

## Core Principles

### I. Device Owner Is the Only Enforcement Path

- Kiosk enforcement MUST use Android's Device Policy Manager while Bastion is the device owner:
  lock task mode, lock task features, status bar control and persistent preferred activities.
- Bastion MUST NOT rely on accessibility services, screen overlays, root, hidden APIs or
  reflection to block the user.
- One exception: Bastion MAY run an accessibility service whose only job is to read hardware
  key events so the admin exit combo works over any app. It MUST NOT block, change or consume
  keys other than completing that combo, MUST NOT read screen content, and kiosk enforcement
  MUST NOT depend on it.
- When Bastion is not device owner, the app MUST say so and guide provisioning; it MUST NOT
  pretend the device is locked.

Rationale: only device-owner policies survive reboots, cannot be bypassed from the UI, and are
supported by the platform across OEMs.

### II. No Lockout (NON-NEGOTIABLE)

- Every way into kiosk mode MUST have a documented way out: an admin PIN on the device and a
  recovery path over adb that works even if the PIN is lost.
- A configuration that would leave no reachable exit (for example, the pinned app is missing or
  crashes on launch) MUST fall back to Bastion's own admin screen, never to a dead end.
- The admin PIN MUST be stored only as a salted hash and MUST be rate-limited on wrong entries.

Rationale: a kiosk that bricks the device it runs on costs the owner a factory reset and all
data on it.

### III. Local and Offline-First

- All configuration MUST live on the device and Bastion MUST work with no network connection.
- Version 1 MUST NOT depend on any cloud service, account or remote server.
- Bastion MUST NOT collect analytics or send device data anywhere.
- One exception: activating an optional Samsung Knox license goes through the device's own Knox
  agent to Samsung's license server. Bastion MUST NOT request the INTERNET permission for it,
  and every non-Knox feature MUST keep working with no network.
- One exception: Bastion MAY hold the INTERNET permission solely to talk to the device's own
  Wireless debugging service over the loopback address, and only (a) during one-time
  self-provisioning, (b) during the admin's one-time "Set up app control" step, and (c) during
  short automated runs that quiet or restore other apps around kiosk start and stop.
  - Sockets MUST connect only to the loopback address and MUST be open only for the duration
    of one of those runs.
  - Only a fixed, reviewed list of commands MAY be sent; any other command MUST be refused
    before it reaches the socket.
  - Bastion MAY turn Wireless debugging on only for the run and MUST turn it back off within
    60 seconds; if it was already on when the run started, Bastion MUST leave it on.
  - Starting kiosk, stopping kiosk and every way out of kiosk MUST NOT wait for or depend on
    these runs.
  - No device data MAY leave the device through this connection.
- One exception: Bastion MAY reach the project's public release page over the internet solely
  to check for a newer Bastion release and download its package. This MUST happen only while
  kiosk mode is off and the admin screen is open (automatically at most once per 24 hours, or
  when the admin asks); never in the background and never during a kiosk session. Requests
  MUST NOT carry device data, settings or identifiers, and an update MUST be installed only
  after the admin taps Install.
- No other code MAY open a network connection.

Rationale: kiosks often run on locked-down or offline networks; remote management is a later,
separately specified feature.

### IV. Native Kotlin and Compose

- The app MUST be written in Kotlin with Jetpack Compose for UI, in a single Gradle project.
- Device-policy calls MUST go through one Bastion-owned interface (`KioskPolicy`) so UI and
  boot logic never call `DevicePolicyManager` directly.
- New third-party libraries MUST be justified in the feature plan; AndroidX and Kotlin
  standard libraries are allowed by default.

Rationale: direct access to platform policy APIs with no bridging layer, and one seam to fake
in tests.

### V. Policy Logic Is Tested

- Decisions about what the device should do (which apps are allowed, which system features are
  on, what happens at boot) MUST be pure Kotlin and covered by JVM unit tests.
- Each acceptance scenario in a spec MUST map to at least one automated test or to a written
  on-device check in the feature's quickstart.
- `./gradlew assembleDebug testDebugUnitTest lint` MUST pass before a feature is called done.

Rationale: getting kiosk policy wrong either locks the owner out or leaves the device open,
and both are expensive to find on real hardware.

### VI. Simplicity

- Build only what the current spec asks for; no speculative settings or extension points.
- One module (`app`) until a spec justifies splitting it.

Rationale: the feature set is still being discovered; small surfaces are easier to change.

## Platform Constraints

- Minimum SDK 28 (Android 9), required for lock task features; target SDK 36; compile SDK
  37.2 (required by current Jetpack Compose).
- Build on JDK 21 with the Gradle wrapper checked into the repo.
- Package id `com.bastion.kiosk`; device admin receiver `.admin.BastionAdminReceiver`.
- Provisioning is through `adb shell dpm set-device-owner` from a computer, or from inside
  Bastion over the device's own Wireless debugging (Android 11+); QR/NFC provisioning is a
  later feature.
- Releases are signed packages published on the project's GitHub releases page from a version
  tag; the release signing key never enters the repository.

## Development Workflow

- Every feature follows Spec Kit: specify → clarify → plan → tasks → analyze → implement, on a
  branch named after the feature (`NNN-short-name`).
- Specs describe behavior; plans hold technology choices.
- On-device checks that change device state (device owner, reboot) are run by a person
  following the feature's `quickstart.md`.
- A feature that adds or changes a screen records in its `quickstart.md` a design check naming
  each screen and the 005 Design Principles checked; a feature that changes no screen says so in
  one line.

## Governance

- This constitution overrides other practices in this repository. Plans MUST include a
  Constitution Check and justify any exception in their Complexity Tracking table.
- Amendments are made with `/speckit-constitution`, recorded with a version bump:
  MAJOR for removed or redefined principles, MINOR for new principles or sections, PATCH for
  wording.
- Reviews of each feature MUST confirm compliance with principles I, II and V.

**Version**: 1.6.0 | **Ratified**: 2026-12-06 | **Last Amended**: 2026-12-07
