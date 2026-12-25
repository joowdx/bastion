# Feature Specification: Config Export and Import

**Feature Branch**: `002-config-export-import`

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "Config export/import: an admin can export the device's Bastion kiosk configuration (kiosk mode, allowed/pinned apps, system UI and lock-task feature settings, boot behavior, and other settings from 001) to a file using the system file picker, and import such a file on another device (or the same one) to apply the same configuration. Fully offline, no new network permissions, no cloud. Import must be validated (version, schema, apps missing on the target device) and must never leave the device without an exit (constitution II). Admin-only, behind the admin PIN."

## Clarifications

### Session 2026-12-06

- Q: Should an exported config file carry the admin PIN? → A: Yes, as its salted hash; importing a file that has one replaces the device's PIN.
- Q: If the file names apps that aren't installed on this device, should the import be allowed? → A: Allow with a warning listing the missing apps.
- Q: Can an import run while kiosk mode is on? → A: Yes; it applies to the running session like a manual settings change.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Export the kiosk configuration to a file (Priority: P1)

An admin who has set up one device the way they want opens Bastion's admin screen, chooses
"Export configuration", picks where to save the file (device storage, an SD card, a USB drive,
or any other location the system file picker offers), and gets one file holding every kiosk
setting from feature 001.

**Why this priority**: Without an exported file there is nothing to import. Export alone also
gives the admin a backup of a working setup.

**Independent Test**: Configure a device, export, and open the file: it lists the kiosk mode,
allowed apps, display settings, boot behavior, hardening controls and Knox options exactly as
set, plus the admin PIN as a salted hash (never the PIN itself), and no Knox license key.

**Acceptance Scenarios**:

1. **Given** the admin is on the admin screen, **When** they choose Export and pick a location,
   **Then** a configuration file is written there and Bastion confirms where it was saved.
2. **Given** an exported file, **When** it is read, **Then** it contains every setting listed in
   FR-003 with the values shown in the admin screen, plus a format version.
3. **Given** an exported file, **When** it is read, **Then** it contains the PIN only as its
   salted hash (if a PIN is set), and no plain PIN, Knox license key, kiosk on/off state, or
   attempt counters.
4. **Given** the admin exports, **When** the export succeeds, **Then** Bastion reminds them the
   file holds the PIN hash and should be kept private.
5. **Given** the admin cancels the file picker, **When** they return to Bastion, **Then** nothing
   is written and no error is shown.

---

### User Story 2 - Import a configuration file (Priority: P1)

An admin on a second device (or on the same device after a reset) opens the admin screen,
chooses "Import configuration", picks a file, reviews a summary of what will change, and
confirms. The device now has the same kiosk settings as the device the file came from.

**Why this priority**: Importing is the reason for the feature: setting up many kiosks the same
way without repeating every choice by hand, with no network.

**Independent Test**: Export from device A, import on device B, and compare the admin screens:
every setting in FR-003 matches, and A's PIN opens B's admin screen.

**Acceptance Scenarios**:

1. **Given** a valid file, **When** the admin picks it, **Then** Bastion shows a summary of the
   settings it will apply (mode, apps, display, boot behavior, kiosk hours, hardening, Knox
   options) before changing anything.
2. **Given** the summary is shown, **When** the admin confirms, **Then** every setting in FR-003
   is replaced with the file's values and the admin screen shows them.
3. **Given** the summary is shown, **When** the admin cancels, **Then** no setting changes.
4. **Given** a file that carries a PIN hash, **When** it is imported, **Then** the device's PIN is
   replaced by the file's PIN, wrong-entry counters reset, and the summary said so beforehand.
5. **Given** a file with no PIN hash, **When** it is imported, **Then** the device's PIN (or lack
   of one) is unchanged.
6. **Given** kiosk mode is running and the admin reached the admin screen through the PIN,
   **When** they import a file, **Then** the new settings take effect in the running kiosk
   session the same way a manual settings change would (001 FR-015).

---

### User Story 3 - Reject or warn about files that do not fit this device (Priority: P2)

An admin picks a file that is damaged, not a Bastion file, from a newer Bastion version, or
names apps that are not installed on this device. Bastion tells them what is wrong and never
leaves the device in a state without a way out.

**Why this priority**: A bad import is the main way this feature could break a kiosk or lock the
admin out; the constitution's no-lockout rule makes this mandatory, but it builds on Story 2.

**Independent Test**: Import a corrupted file, a file with an unknown newer version, and a file
naming an app that is not installed; check the message in each case and that settings are
unchanged for the first two.

**Acceptance Scenarios**:

1. **Given** a file that is not a Bastion configuration or cannot be read, **When** the admin
   picks it, **Then** Bastion says the file is not a valid configuration and changes nothing.
2. **Given** a file from a newer, unsupported format version, **When** the admin picks it,
   **Then** Bastion says the file needs a newer Bastion and changes nothing.
3. **Given** a file with a value Bastion does not recognise (for example an unknown kiosk mode),
   **When** the admin picks it, **Then** Bastion names the bad setting and changes nothing.
4. **Given** a file naming apps not installed on this device, **When** the admin picks it,
   **Then** the summary lists the missing apps and warns that kiosk shows only Bastion's locked
   screen until the app is installed (single-app mode), or that they won't show in kiosk until they are installed
   (multi-app mode); the admin can still confirm.
5. **Given** an imported configuration whose apps are missing, **When** kiosk mode starts or the
   device boots into kiosk mode, **Then** Bastion behaves as in 001 when the configured app is
   unavailable: its locked fallback screen with the admin exit, or its admin screen at boot.

---

### Edge Cases

- The device has no admin PIN and the file has none either: the settings are imported, and kiosk
  mode still cannot start until a PIN is set (001 FR-005).
- The file's PIN hash is malformed (not a valid hash and salt): the whole import is rejected.
- The admin imports a file whose PIN they do not know (replacing a PIN takes the current one, not
  the file's): the admin screen then needs that PIN; the
  recovery over USB debugging (001 FR-018) still clears it, so the device is never locked out.
- The file lists Bastion itself among the allowed apps: Bastion drops it, as it does for manual
  choices.
- The file lists the same app twice: duplicates are dropped, order kept.
- A single-app file lists more than one app, or none: the import is accepted, and kiosk mode
  will not start until the admin fixes the app choice (same rule as 001 for manual settings).
- The file has Knox options but this device has no Knox license: the options are stored and
  apply only once Knox is active, as in 001.
- The file is very large (for example a wrong file was picked): Bastion refuses files over
  64 KB without reading them fully.
- The file is missing some settings (written by an older Bastion with fewer settings): missing
  settings take their 001 defaults, and the summary shows the values that will apply.
- The file has extra settings Bastion does not know (hand-edited): they are ignored.
- The chosen storage location becomes unavailable during export (USB drive removed): Bastion
  says the export failed; the configuration on the device is unchanged.
- Kiosk mode is running and the admin screen is closed by the kiosk relaunch before the import is
  confirmed: nothing changes until the admin confirms.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Export and import MUST be reachable only from Bastion's admin screen, which is
  itself protected by the admin PIN whenever a PIN is set (001 FR-017).
- **FR-002**: Admins MUST be able to export the current configuration to a location they choose
  with the system file picker, and import a file they choose the same way. When a PIN is set,
  export MUST ask for it first, because the file holds its hash.
- **FR-003**: The exported file MUST contain: kiosk mode, allowed apps in order, full screen,
  status bar, boot behavior, every hardening control (001 FR-016b), every Knox option
  (001 FR-021), and, when a PIN is set, the admin PIN's salted hash and salt.
- **FR-004**: The exported file MUST NOT contain the plain admin PIN, the Knox license key or
  status, whether kiosk mode is on, the previous launcher, boot counters, or PIN attempt
  counters.
- **FR-004a**: After a successful export, Bastion MUST tell the admin the file holds the PIN hash
  and should be kept private.
- **FR-005**: The file MUST carry a format version. Bastion MUST reject files with a version
  newer than it supports and MUST accept every earlier version it has shipped.
- **FR-006**: The file MUST be plain text that a person can read and edit.
- **FR-007**: Before changing anything, an import MUST check the whole file and either accept
  it whole or reject it whole; a rejected import MUST change no setting.
- **FR-008**: Bastion MUST reject a file that is not readable as a Bastion configuration, is
  larger than 64 KB, has an unsupported version, or has a setting with a value of the wrong
  type or outside its allowed values, and MUST say why in plain language.
- **FR-009**: Before applying an accepted file, Bastion MUST show a summary of the settings it
  will apply, naming every hardening and Knox switch that is on, say whether the admin PIN will
  be replaced, list any allowed apps that are not installed on this device (the import stays
  allowed), and require the admin to confirm. When the file replaces a PIN that is set, the
  current PIN MUST be entered too.
- **FR-010**: On confirmation, Bastion MUST replace every kiosk setting in FR-003 with the
  file's values (settings missing from the file take their 001 defaults). If the file has a PIN
  hash, Bastion MUST replace the device's PIN with it and reset the wrong-entry counters; if
  not, the device's PIN stays as it is. The Knox license and kiosk on/off state MUST stay
  unchanged; a file that turns kiosk hours on takes effect at their next change.
- **FR-011**: Applying an import while kiosk mode runs MUST update the running session within
  2 seconds, exactly as a manual settings change does (001 FR-015).
- **FR-012**: An imported configuration MUST obey every 001 safety rule: Bastion is never in
  the allowed list, a configuration without its required apps never starts kiosk mode, and an
  unavailable app leads to Bastion's fallback or admin screen, never a dead end
  (constitution II).
- **FR-013**: Export and import MUST work with no network connection and MUST NOT add any
  permission to Bastion.
- **FR-014**: Bastion MUST report success or failure of every export and import on screen.

### Key Entities

- **Configuration file**: A versioned, plain-text snapshot of the kiosk settings in FR-003 and,
  optionally, the admin PIN's salted hash. It has no plain secrets and no device state. One file
  describes one configuration.
- **Import preview**: What Bastion shows before applying a file: the settings that will apply,
  whether the PIN will be replaced, and the allowed apps not installed on this device.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An admin can export a configuration in under 30 seconds from the admin screen.
- **SC-002**: An admin can set up a second device from a file in under 1 minute after opening the
  admin screen, against several minutes of setting each option by hand.
- **SC-003**: After export on one device and import on another, 100% of the settings in FR-003
  match.
- **SC-004**: 100% of invalid files (unreadable, wrong version, bad values, too large) leave
  every setting unchanged.
- **SC-005**: No import, valid or not, leaves a device without a reachable admin exit.

## Assumptions

- The admin PIN travels as its salted hash so a fleet can share one PIN (owner's decision). A
  4-8 digit PIN hash can be brute-forced offline, so the file must be treated as private; this
  trade-off is accepted.
- The Knox license key is not exported; each Samsung device activates its own license.
- Moving the file between devices (USB drive, SD card, file transfer) is up to the admin; Bastion
  only reads and writes through the system file picker.
- QR-code transfer is out of scope for this feature; a later feature may add it.
- Only one configuration is held on the device at a time; there are no named profiles.
- Import replaces settings; it does not merge them with the device's current settings.
- Importing never starts or stops kiosk mode by itself.
