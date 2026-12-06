# Feature Specification: Versioned Releases and In-App Update Checks

**Feature Branch**: `004-versioned-releases`

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "Now, we need a versioning. Tagging. Release. And make checks in the app itself."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Publish a tagged, signed release (Priority: P1)

The maintainer decides a version is ready, tags it (for example `v0.4.0`) and gets a published
release on the project's GitHub page: an installable Bastion package signed with the project's
release key, the version number, and notes listing what changed. Anyone can download it and
install it on a device without building from source.

**Why this priority**: Today the only way to get Bastion is to build a debug copy from source.
Every other part of this feature (showing a version, checking for updates) depends on real,
numbered releases existing.

**Independent Test**: Tag a commit, wait for the release to appear, download the package on a
device with no prior Bastion, install it and provision it as in the 001 quickstart.

**Acceptance Scenarios**:

1. **Given** a commit on the default branch, **When** the maintainer tags it `vX.Y.Z` and
   pushes the tag, **Then** within 15 minutes a release named `vX.Y.Z` is published with a
   signed package, its checksum and release notes.
2. **Given** a tag whose build or tests fail, **When** it is pushed, **Then** no release is
   published and the maintainer can see why.
3. **Given** a published release `vX.Y.Z`, **When** its package is installed, **Then** the
   version Bastion reports is exactly `X.Y.Z`.
4. **Given** a device running an older release, **When** a newer release package is installed
   over it, **Then** it installs as an update (settings, PIN and device owner kept) and kiosk
   mode returns if it was on (001 FR-012a).
5. **Given** a tag that is not a valid version, or a version not higher than the last release,
   **When** it is pushed, **Then** no release is published.

---

### User Story 2 - See which version is installed (Priority: P1)

An admin opens Bastion's admin screen and sees the installed version (and, for builds that are
not official releases, that it is a development build), so they can tell whether a device is
up to date and report problems precisely.

**Why this priority**: Cheap, and needed by anyone managing more than one device or reporting a
bug. It is also the base for update checks.

**Independent Test**: Install a release package, open the admin screen, compare the version with
the release name.

**Acceptance Scenarios**:

1. **Given** an official release is installed, **When** the admin opens the admin screen,
   **Then** it shows "Version X.Y.Z".
2. **Given** a locally built development copy, **When** the admin opens the admin screen,
   **Then** the version is marked as a development build.
3. **Given** a configuration file exported from Bastion, **When** it is opened, **Then** it
   names the Bastion version that wrote it (002 file format, informational only).

---

### User Story 3 - Bastion tells the admin a newer version exists (Priority: P2)

When the admin screen is open and kiosk mode is off, Bastion checks on its own whether a newer
release than the installed one has been published, and keeps reminding the admin with a notice
at the top of the admin screen until the update is installed. The admin can also check on demand.
While kiosk mode is on, Bastion never checks and never shows anything about updates, so the kiosk
app is never interrupted.

**Why this priority**: Devices in the field silently fall behind; the admin needs to know when
an update exists. It only works once US1 releases exist.

**Independent Test**: With release `vN` installed and `vN+1` published and kiosk off, open the
admin screen and confirm the notice for `vN+1` and its notes appears; start kiosk and confirm
no check is made and nothing about updates appears; with `vN+1` installed, confirm the admin
screen shows no notice and an on-demand check reports up to date.

**Acceptance Scenarios**:

1. **Given** kiosk is off and a newer release exists, **When** the admin opens the admin
   screen, **Then** Bastion checks by itself and shows a notice with the newer version number
   and its release notes, and the notice returns every time the admin screen is opened until
   that version (or a later one) is installed.
2. **Given** the installed version is the newest release, **When** the admin taps "Check for
   updates", **Then** Bastion says it is up to date and shows no notice.
3. **Given** kiosk mode is on (including when the admin opens the admin screen during a kiosk
   session), **When** any time passes, **Then** Bastion makes no update check, opens no network
   connection for updates and shows no update notice or notification.
4. **Given** the check cannot complete (no network, release site unreachable), **When** it
   runs, **Then** the admin screen says the check failed only if the admin asked for it;
   an automatic check fails silently and nothing else changes.
5. **Given** a package that is older than, or the same version as, the installed one, or not
   signed with the release key, **When** it is offered as an update, **Then** Bastion refuses
   it and says why.

---

### User Story 4 - Install an update from Bastion (Priority: P3)

When a newer, valid version is found, the admin installs it from Bastion's admin screen
(behind the admin PIN) without needing a computer, and the device returns to its previous
state afterwards. The admin taps "Install" on the update
notice; Bastion downloads the package, checks it and installs it with no further prompts (it is
the device owner). Bastion never installs an update without the admin tapping "Install".

**Why this priority**: Saves a trip with a laptop to every kiosk, but reporting (US3) already
delivers most of the value and installing carries the most risk.

**Independent Test**: With `vN` installed and kiosk off, tap "Install" on the `vN+1` notice;
confirm the new version is reported and settings and PIN are kept. Repeat with a configuration
set to return to kiosk at boot and confirm the previous state is kept.

**Acceptance Scenarios**:

1. **Given** a valid newer release, **When** the admin taps "Install", **Then** Bastion
   downloads, checks and installs it, keeps all settings, PIN and device owner, and reopens
   the admin screen on the new version.
2. **Given** "block app installs" is on, **When** the admin installs a Bastion update from the
   admin screen, **Then** the update still installs and the setting stays on afterwards.
3. **Given** the download or installation fails or the package fails its checks, **When**
   it does, **Then** the old version keeps running unchanged and Bastion says why.
4. **Given** kiosk mode is on, **When** anything happens, **Then** no update is downloaded or
   installed.

---

### Edge Cases

- The release signing key is lost or must change: Android refuses updates signed with a
  different key, so devices would need Bastion removed and set up again. The key must be kept
  safe and backed up outside the repository.
- A device runs a development build (debug-signed): official releases cannot be installed over
  it as an update; it must be removed first. Bastion's version display makes this visible.
- Two tags pushed for the same commit, or a tag deleted and re-pushed: only one release per
  version; an existing release is never silently replaced.
- A release built without the Samsung Knox SDK: official releases contain no Knox SDK (it
  cannot be redistributed), so Knox settings stay hidden on every device (001 FR-020 behaviour).
- An update is installed while kiosk is on and the pinned app is in front: kiosk returns as in
  001 FR-012a.
- The device clock is wrong: version comparison must not depend on dates.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Every release MUST have a version of the form MAJOR.MINOR.PATCH, and a tag
  `vMAJOR.MINOR.PATCH` on the commit it was built from.
- **FR-002**: Each new release's version MUST be higher than every earlier release's, and the
  package's internal update number MUST increase with it, so Android accepts it as an update.
- **FR-003**: Pushing a valid version tag MUST build, test and lint Bastion and, only if all
  pass, publish a release with the signed package, a SHA-256 checksum and release notes.
- **FR-004**: Release packages MUST be signed with one long-lived release key that is never
  stored in the repository.
- **FR-005**: Release notes MUST list the changes since the previous release; the maintainer
  MUST be able to edit them after publishing.
- **FR-006**: The version Bastion reports MUST match the release tag exactly; builds that are
  not from a release tag MUST identify themselves as development builds.
- **FR-007**: The admin screen MUST show the installed version.
- **FR-008**: Exported configuration files MUST record the Bastion version that wrote them;
  importing MUST NOT reject a file because of this value.
- **FR-009**: While kiosk mode is off and the admin screen is open, Bastion MUST check the
  project's published releases for a newer version automatically, at most once every 24 hours,
  and admins MUST be able to check on demand from the admin screen.
- **FR-009a**: While kiosk mode is on, Bastion MUST NOT check for updates, open any network
  connection for updates, download or install updates, or show any update notice or
  notification — including when the admin screen is opened during a kiosk session.
- **FR-009b**: When a newer version is known, the admin screen MUST show a notice with its
  version number and release notes every time it is opened, until that version or a later one
  is installed. Bastion MUST NOT notify outside the admin screen.
- **FR-009c**: Update checks MUST only read the public list of releases and download the release
  package; they MUST NOT send any device data, settings or identifiers beyond what a plain
  download requires (constitution principle III).
- **FR-009d**: Installing an update MUST require the admin to tap "Install"; Bastion MUST NOT
  install updates on its own.
- **FR-009e**: Before installing, Bastion MUST verify the downloaded package against the
  release's published checksum.
- **FR-010**: Bastion MUST refuse an update that is not newer than the installed version or not
  signed with the release key, and say which.
- **FR-011**: A failed check or failed update MUST leave Bastion, its settings and kiosk mode
  unchanged.
- **FR-012**: Installing an update MUST keep settings, admin PIN, device owner and
  restrictions, and MUST return to kiosk mode if it was on (001 FR-012a).
- **FR-013**: Release packages MUST NOT contain the Samsung Knox SDK.
- **FR-014**: The README MUST explain how to install a release and how to cut one.
- **FR-015**: Behind the admin PIN and with kiosk mode off, the admin MUST be able to remove
  Bastion as device owner from the admin screen after a confirmation, because release builds
  cannot be removed over USB the way development builds can (constitution II, no lockout).
- **FR-016**: Releases MUST include the licence notices of the bundled open-source libraries,
  viewable from the admin screen.

### Key Entities

- **Release**: a published version — version number, tag, signed package, checksum, notes,
  publication date.
- **Installed version**: the version of Bastion on a device and whether it is an official
  release or a development build.
- **Update check result**: up to date, newer version available (number and notes), or failed
  (reason); plus when the last automatic check ran.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A maintainer goes from "ready" to a published, installable release by pushing one
  tag, with no manual build step, in under 15 minutes.
- **SC-002**: 100% of published releases install over the previous release without losing
  settings, PIN or device owner.
- **SC-003**: An admin can tell a device's exact Bastion version within 10 seconds of opening
  the admin screen.
- **SC-004**: An admin learns whether a newer version exists in under 1 minute, without a
  computer.
- **SC-006**: During a kiosk session, Bastion makes zero update-related network connections and
  shows zero update notices.
- **SC-007**: An admin updates a device from the admin screen in under 3 minutes with no
  computer.
- **SC-005**: No release package is ever published from a commit whose tests or lint failed.

## Assumptions

- Constitution principle III must be amended before planning completes: a narrow exception
  letting Bastion reach the project's public release page over the internet only for update
  checks and downloads, only while kiosk mode is off and the admin screen is open.
- Releases are published on the project's existing public GitHub repository; the default branch
  is `master`.
- Versioning follows semantic versioning; the first release is `v0.4.0` (features 001–004),
  continuing from the current `0.1.0` placeholder.
- The maintainer creates the release signing key once and stores it as a secret of the
  repository's build service; the key and its passwords never enter the repository or chat.
- Release builds are the standard (non-debug) build with code shrinking on; they must be checked
  to keep self-provisioning working (003).
- Distribution is only through the GitHub releases page; app stores are out of scope.
- The adb recovery broadcast and "remove device owner" command documented for debug builds keep
  working for release builds where the 001 spec says so.
- Licence notices for bundled third-party libraries (for example the LGPL pairing library) are
  shipped with release packages.
