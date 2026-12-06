# Implementation Plan: Versioned Releases and In-App Update Checks

**Branch**: `004-versioned-releases` | **Date**: 2026-12-06 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/004-versioned-releases/spec.md`

## Summary

A pushed `vX.Y.Z` tag triggers a GitHub Actions workflow that checks the tag, then builds, tests
and lints a signed release. If every step passes, it publishes the APK and its SHA-256 on the
repository's releases page.

The version comes from the tag. Local builds show "development build".

Bastion shows its version on the admin screen and writes it into exported configuration.

While kiosk is off and the admin screen is open, Bastion reads the public "latest release" entry
at most once per 24 h, or when the admin taps "Check for updates". If a newer version exists, it
shows a notice. When the admin taps Install, Bastion downloads the package, checks it and
installs it silently as device owner. Nothing runs in the background or during kiosk.

The plan also adds an in-app "Remove Bastion as device owner" option, because release builds
can't be removed with adb (research R10).

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged); GitHub Actions YAML and bash
for the release workflow

**Primary Dependencies**:
- no new libraries;
- network: `HttpsURLConnection`;
- parsing: `org.json` (platform);
- installing: `PackageInstaller` (platform);
- workflow tools: `actions/checkout`, `actions/setup-java` and `gradle/actions/setup-gradle`,
  pinned by SHA; `gh` comes preinstalled on the runner.

**Storage**: four new keys in the existing Preferences DataStore (data-model.md): last
automatic check, latest known release, pending update target, and last update error.

**Testing**:
- JUnit 4 on the JVM for `AppVersion`, `ReleaseFeed` parsing (JSON fixtures), `UpdatePolicy`,
  `UpdateVerifier` checks and the `ConfigCodec` version key;
- `LoopbackOnlyTest` is extended;
- the workflow is checked by a dry-run tag on a fork or branch (quickstart);
- on-device checks are in quickstart.md.

**Target Platform**: Android 9+ app (minSdk 28); GitHub-hosted `ubuntu-latest` runner

**Project Type**: mobile app (single `app` module) plus one CI workflow

**Performance Goals**:
- update check result shown in ≤ 15 s, or a timeout message (SC-004);
- tag push to published release in ≤ 15 min of CI time (SC-001).

**Constraints**:
- Network:
  - HTTPS only;
  - only to `api.github.com` and the redirect targets of its release assets;
  - only while kiosk is off and AdminActivity is resumed;
  - no device data sent.
- Permissions: one new permission, `REQUEST_INSTALL_PACKAGES`. INTERNET is already declared.
- Release APKs exclude the Knox SDK.

**Scale/Scope**:
- about 7 new Kotlin files and one settings section;
- one workflow;
- Gradle and manifest edits;
- one raw licences file.

## Constitution Check

Checked against constitution v1.4.0.

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS: silent install and owner removal use device owner rights through platform APIs; no hidden APIs |
| II. No lockout | PASS: the PIN and recovery are unchanged. A failed update leaves the old version running (FR-011). Updating keeps the PIN and returns to kiosk (FR-012). New "Remove as device owner" option gives release builds a way out (R10) |
| III. Local / offline | PASS under v1.4.0: network use is limited to the release check and download, only with kiosk off and the admin screen open (R6). No device data is sent (R4). Install needs a tap (FR-009d). `LoopbackOnlyTest` pins the only network file (R5) |
| IV. Native Kotlin/Compose, one seam | PASS: owner removal and the install-restriction toggle go through `KioskPolicy` (R8, R10); no new libraries |
| V. Policy logic tested | PASS: `UpdatePolicy` (when checks may run), `AppVersion`, `ReleaseFeed` and `UpdateVerifier` are pure and JVM-tested |
| VI. Simplicity | PASS: no background work, no update server, no release tooling beyond `gh`; one workflow file |

Re-checked after Phase 1 design: no change.

## Project Structure

### Documentation (this feature)

```text
specs/004-versioned-releases/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── release-workflow.md   # tag rules, secrets, assets, notes
│   ├── release-feed.md       # GitHub release JSON subset Bastion reads
│   └── update-ui.md          # admin screen states and flows
└── tasks.md                  # /speckit-tasks
```

### Source Code (repository root)

```text
.github/workflows/release.yml          # new: tag → checks → build/test/lint → gh release create

app/build.gradle.kts                   # version from -PbastionVersion; release signingConfig from env;
                                       # BuildConfig.OFFICIAL_RELEASE, UPDATE_REPO
app/src/main/AndroidManifest.xml       # REQUEST_INSTALL_PACKAGES; UpdateInstallReceiver
app/src/main/res/raw/licences.txt      # new: bundled library notices (R11)

app/src/main/java/com/bastion/kiosk/
├── update/                            # new
│   ├── AppVersion.kt                  # parse/compare X.Y.Z, versionCode formula, display text
│   ├── ReleaseFeed.kt                 # JSON → Release (pure)
│   ├── UpdateClient.kt                # the only network file: fetch latest JSON, download asset
│   ├── UpdatePolicy.kt                # may an auto/manual check run now? (pure)
│   ├── UpdateVerifier.kt              # sha256, package, certificates, version (pure core + PM adapter)
│   ├── UpdateInstaller.kt             # PackageInstaller session, pending flag
│   ├── UpdateInstallReceiver.kt       # session status → store error or wait for MY_PACKAGE_REPLACED
│   └── UpdateManager.kt               # glue used by AdminActivity: check, download, verify, install
├── config/ConfigCodec.kt              # write bastion_version
├── config/KioskConfigStore.kt         # update-state keys
├── policy/KioskPolicy.kt              # + clearDeviceOwner(), install-restriction query
├── policy/DpmKioskPolicy.kt           # implementations
├── boot/BootReceiver.kt               # MY_PACKAGE_REPLACED: kiosk off + pending → open AdminActivity
└── ui/
    ├── AdminActivity.kt               # onResume auto-check; wires UpdateSection
    └── settings/UpdateSection.kt      # new: version, notice, check, install, licences, remove owner

app/src/test/java/com/bastion/kiosk/
├── update/AppVersionTest.kt
├── update/ReleaseFeedTest.kt          # + resources/release/*.json fixtures
├── update/UpdatePolicyTest.kt
├── update/UpdateVerifierTest.kt
├── config/ConfigCodecTest.kt          # version key written and ignored on read
└── provision/LoopbackOnlyTest.kt      # allow UpdateClient.kt, pin its host

README.md                              # install a release; cut a release; signing key backup
```

**Structure Decision**: The single `app` module is kept. The update code goes in a new `update/`
package, beside `provision/`. CI lives in `.github/workflows/`.

## Complexity Tracking

No violations.
