# Tasks: Versioned Releases and In-App Update Checks

**Input**: Design documents from `/specs/004-versioned-releases/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/release-workflow.md,
contracts/release-feed.md, contracts/update-ui.md, quickstart.md

**Tests**: Pure logic needs JVM tests (constitution V): AppVersion, ReleaseFeed, UpdatePolicy,
UpdateVerifier, the ConfigCodec version key and the network guard. Write each test first and
watch it fail.

**Paths**: Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`, abbreviated `…/`.
Tests live under `app/src/test/java/com/bastion/kiosk/`, abbreviated `test/…/`.

## Phase 1: Setup

- [X] T001 Read the version from Gradle property `bastionVersion` in `app/build.gradle.kts`.
  - Validate it with the data-model.md `AppVersion.major`, `AppVersion.minor` and
    `AppVersion.patch` ranges. An invalid value fails the build with a clear message.
  - With the property set: `versionName = X.Y.Z`, `versionCode = X*10000 + Y*100 + Z`, and
    `buildConfigField("boolean", "OFFICIAL_RELEASE", "true")`.
  - Without it: `versionName = "dev"`, `versionCode = 1`, and `OFFICIAL_RELEASE = false`.
  - Add `buildConfigField("String", "UPDATE_REPO", …)`, defaulting to `"joowdx/bastion"` and
    overridable with `-PbastionUpdateRepo`.
  - Reference: contracts/release-workflow.md "Gradle contract".
- [X] T002 Add a `release` signingConfig in `app/build.gradle.kts`.
  - It reads `BASTION_KEYSTORE_FILE`, `BASTION_KEYSTORE_PASSWORD`, `BASTION_KEY_ALIAS` and
    `BASTION_KEY_PASSWORD` from the environment.
  - The release build type uses it only when all four are set. Otherwise the release stays
    unsigned (research R3).
  - Make sure `.gitignore` covers `*.jks` and `*.keystore`.
- [X] T003 Check that both build paths still configure:
  - `./gradlew assembleDebug` gives versionName `dev`;
  - `./gradlew assembleRelease -PbastionVersion=0.4.0` gives versionName 0.4.0 and versionCode
    400 (`aapt2 dump badging`).

---

## Phase 2: Foundational

- [X] T004 [P] Write `test/…/update/AppVersionTest.kt` covering data-model.md `AppVersion`:
  - parse with and without `v`;
  - rejects: leading zeros, suffixes like `-rc1`, two-part versions, `minor`/`patch` ≥ 100,
    empty input;
  - ordering across major, minor and patch;
  - `versionCode` formula: 0.4.0 → 400, 1.2.3 → 10203;
  - display text for official and development builds.
- [X] T005 Implement `AppVersion` (`parse`, `compareTo`, `versionCode`, `installed()` from
  `BuildConfig.VERSION_NAME` and `OFFICIAL_RELEASE`, and `displayText`) in
  `…/update/AppVersion.kt` until T004 passes.

**Checkpoint**: the version model is ready for US2–US4.

---

## Phase 3: User Story 1 - Publish a tagged, signed release (Priority: P1) 🎯 MVP

**Goal**: one tag push gives a signed, published release, or publishes nothing if any check
fails. Release builds carry their licence notices and can be removed from the device without
adb.

**Independent Test**: quickstart §1, §3 and §4. Push `v0.4.0` and the release page shows the APK,
its `.sha256` and the notes. Bad tags and failing tests publish nothing.

### Implementation for User Story 1

- [X] T006 [US1] Create `.github/workflows/release.yml` following contracts/release-workflow.md
  steps 1–9.
  - Trigger: tag `v*`. Permissions: `contents: write` only.
  - Steps:
    - validate the tag (regex, reachable from `origin/master`, no existing release, higher than
      the previous `v*` tag by `sort -V`);
    - set up JDK 21 and Gradle;
    - decode the keystore into `$RUNNER_TEMP`;
    - run `assembleRelease testDebugUnitTest lintRelease -PbastionVersion`;
    - check the APK with `apksigner` and `aapt2`;
    - write `bastion-X.Y.Z.apk` and the `.sha256` file;
    - build `notes.md` from `git log`;
    - `gh release create --verify-tag`;
    - delete the keystore in an `if: always()` step.
  - Pin every action by full commit SHA, with the version in a trailing comment.
  - If AGP fails to fetch it, add `sdkmanager "platforms;android-37.2"` (research R2).
- [X] T007 [US1] In `.github/workflows/release.yml`, fail the run if any `.jar` exists in
  `app/libs/`, or if the release build's `BuildConfig.KNOX_SDK` is true (FR-013).
  - Check the generated `BuildConfig.java` under `app/build/generated/`.
- [X] T008 [P] [US1] Add `clearDeviceOwner()` to the `KioskPolicy` interface in
  `…/policy/KioskPolicy.kt`.
  - Implement it in `…/policy/DpmKioskPolicy.kt` with
    `dpm.clearDeviceOwnerApp(context.packageName)`.
  - Implement it in `test/…/policy/FakeKioskPolicy.kt` by recording the call and setting
    `isDeviceOwner()` to false (research R10, constitution IV).
- [X] T009 [US1] Add the owner-removal check and wiring.
  - Add pure `UpdatePolicy.mayRemoveOwner(kioskActive)` in `…/update/UpdatePolicy.kt`
    (data-model.md "UpdatePolicy decisions").
  - Test it in `test/…/update/UpdatePolicyTest.kt`: false while kiosk is active, true when it
    is inactive.
  - Add `KioskController.removeDeviceOwner()` in `…/policy/KioskController.kt` as thin wiring:
    it returns false unless `mayRemoveOwner` allows it; otherwise it calls `stop()` and then
    `policy.clearDeviceOwner()`. `KioskController` needs a Context and the real store, so it
    gets no JVM test.
- [X] T010 [P] [US1] Create `app/src/main/res/raw/licences.txt` (research R11). For every
  bundled library from `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`,
  list its name, licence and source URL.
  - libadb-android: state the Apache-2.0 choice.
  - spake2-android: include the LGPL-3.0 notice and source link.
  - Also cover BouncyCastle, Conscrypt, AndroidX and Kotlin.
- [X] T011 [US1] Create `…/ui/settings/UpdateSection.kt` with the contracts/update-ui.md
  "Open-source licences" button.
  - It opens a scrollable dialog that reads `R.raw.licences`.
  - Add the "Remove Bastion as device owner" button: outlined, error-coloured, shown only with
    kiosk off.
  - The button opens a confirmation dialog worded as in the contract. The dialog asks for the
    PIN as described in contracts/update-ui.md "PIN confirmation", through `PinGate.attempt`
    with the stored attempt counter `PinActivity` uses. Only on `Ok` does it call
    `controller.removeDeviceOwner()` (FR-015, FR-016).
  - Put the PIN dialog in its own composable, `PinConfirmDialog`, in the same file so T039 can
    reuse it.
- [X] T012 [US1] Show `UpdateSection` in `…/ui/AdminActivity.kt` below `TransferSection`.
  - After a successful owner removal, the screen recomposes to `NotDeviceOwnerCard`.
- [ ] T013 [US1] Run quickstart §3 on a signed local release build:
  - self-provisioning, kiosk start and exit, export, then remove device owner;
  - add any missing R8 keep rules to `app/proguard-rules.pro` (research R12).

**Checkpoint**: a tag publishes a release; release builds have a way out and carry notices.

---

## Phase 4: User Story 2 - See which version is installed (Priority: P1)

**Goal**: the admin screen shows the exact installed version or "development build", and every
export records the version.

**Independent Test**: quickstart §5.1. Install a release, open the admin screen, and the version
matches the tag. Export, and the file has `bastion_version=`.

### Tests for User Story 2

- [X] T014 [P] [US2] Extend `test/…/config/ConfigCodecTest.kt`:
  - `encode` writes `bastion_version=<versionName>` on the line after `format=1`
    (data-model.md "Config export");
  - a file containing `bastion_version=9.9.9` decodes to the same config as one without it.

### Implementation for User Story 2

- [X] T015 [US2] Make `encode` in `…/config/ConfigCodec.kt` write the `bastion_version` line,
  taking the version as a parameter with default `BuildConfig.VERSION_NAME` so tests can pass a
  fixed value. `decode` stays unchanged.
- [X] T016 [US2] Add the contracts/update-ui.md "Version line" to the top of
  `…/ui/settings/UpdateSection.kt`, using `AppVersion.installed().displayText`.
  - It is shown always, including during kiosk.
  - In `…/ui/AdminActivity.kt`, keep `UpdateSection` composed while kiosk is on, but pass
    `kioskActive` so only the version line shows (FR-007).

**Checkpoint**: the version is visible and exported.

---

## Phase 5: User Story 3 - Bastion tells the admin a newer version exists (Priority: P2)

**Goal**: with kiosk off and the admin screen open, Bastion checks for updates (automatically
once per 24 h or on tap) and shows a notice. With kiosk on, it does nothing.

**Independent Test**: quickstart §5.2–§5.5.

### Tests for User Story 3

- [X] T017 [P] [US3] Add the seven fixtures listed in contracts/release-feed.md "Fixtures" to
  `app/src/test/resources/release/`. Use made-up notes and the real asset URL shape.
- [X] T018 [P] [US3] Write `test/…/update/ReleaseFeedTest.kt`.
  - `latest-ok.json` parses to a Release with all of these set: data-model.md `Release.version`,
    `Release.notes`, `Release.apkUrl` and `Release.sha256Url`.
  - Each of these is rejected: draft, prerelease, no APK, two APKs, bad tag, http asset.
  - Notes are cut to the data-model.md `Release.notes` limit.
- [X] T019 [P] [US3] Extend `test/…/update/UpdatePolicyTest.kt` (created in T009) to cover data-model.md "UpdatePolicy
  decisions":
  - `mayAutoCheck`: kiosk on → false. Within 24 h → false. At exactly 24 h → true. Clock set
    back → true. Never checked (0) → true.
  - `mayManualCheck`: false while kiosk is on.
  - `deliver`: drops the result when kiosk became active.
- [X] T020 [P] [US3] Extend `test/…/provision/LoopbackOnlyTest.kt` (research R5):
  - also allow `UpdateClient.kt`;
  - add a test that the only https host literal in `UpdateClient.kt` is `api.github.com`;
  - add a test that no file other than `UpdateManager.kt` references `UpdateClient`.

### Implementation for User Story 3

- [X] T021 [P] [US3] Implement `ReleaseFeed.parse(json: String): Release?` with `org.json` in
  `…/update/ReleaseFeed.kt` until T018 passes (contracts/release-feed.md "Fields read").
  - Apply the rules from data-model.md for `Release.version`, `Release.notes`,
    `Release.apkUrl` and `Release.sha256Url`.
  - Also apply the data-model.md Release rejection rules (draft, prerelease, missing or
    duplicate assets).
- [X] T022 [P] [US3] Add the check decisions to the pure object `UpdatePolicy` in `…/update/UpdatePolicy.kt`
  until T019 passes.
- [X] T023 [US3] Implement `UpdateClient` in `…/update/UpdateClient.kt` (contracts/release-feed.md
  "Request" and "Responses").
  - Define an interface with `latest(): FeedResult` (`Ok(json)`, `NoReleases`, `RateLimited`,
    `Unreachable`) and an `HttpsURLConnection` implementation.
  - Use 15 s timeouts and the Accept header only. Never send a body, query string or extra
    header.
- [X] T024 [US3] Add update-state keys to `…/config/KioskConfigStore.kt`:
  - data-model.md `UpdateState.update_last_auto_check`, `UpdateState.update_latest_version` and
    `UpdateState.update_latest_notes`;
  - a `Flow<UpdateState>`, plus setters.
  - Keep them out of export: confirm `ConfigCodec` never reads them.
- [X] T025 [US3] Implement `UpdateManager.check(auto: Boolean)` in `…/update/UpdateManager.kt`.
  - It goes through `UpdatePolicy`, then `UpdateClient`, then `ReleaseFeed`, then compares with
    `AppVersion.installed()`.
  - It stores the newer release, or clears the stored one when it is no longer newer.
  - Before storing anything, it re-reads the kiosk state through `UpdatePolicy.deliver`.
  - An automatic check stores `update_last_auto_check` before the request and never surfaces
    errors. A manual check returns a result for the UI.
- [X] T026 [US3] In `…/ui/AdminActivity.kt`'s `onResume`, run `UpdateManager.check(auto = true)`
  in `lifecycleScope` when `UpdatePolicy.mayAutoCheck` allows it. Leaving the screen cancels
  the check (research R6).
- [X] T027 [US3] Add to `…/ui/settings/UpdateSection.kt` the contracts/update-ui.md "Update
  notice" (version, first 6 lines of notes, "Show all"), the "Check for updates" button with
  its spinner, and the "Result text" (messages from contracts/release-feed.md "Responses").
  - With kiosk on, show neither the notice nor the button (FR-009a).
  - In development builds, show the note from contracts/update-ui.md.

**Checkpoint**: the admin is told about new releases; kiosk sessions stay silent.

---

## Phase 6: User Story 4 - Install an update from Bastion (Priority: P3)

**Goal**: one tap downloads, verifies and silently installs the newer release, then Bastion
reopens on the PIN with settings kept.

**Independent Test**: quickstart §6.

### Tests for User Story 4

- [X] T028 [P] [US4] Write `test/…/update/UpdateVerifierTest.kt` for the pure core, which takes
  digest, package name, certificate set and version code as inputs. Cover each data-model.md
  "Verification result" outcome:
  - `Ok`;
  - `ChecksumMismatch`, including that the digest comparison ignores case;
  - `WrongPackage`;
  - `WrongSigner`, both for a different set and for an empty set;
  - `NotNewer`, both for an equal and for a lower version.

  Also cover reading the first 64 hex characters from a `sha256sum`-format line.
- [X] T029 [P] [US4] Add `mayInstall` cases to `test/…/update/UpdatePolicyTest.kt`: kiosk on →
  false; release not newer → false.

### Implementation for User Story 4

- [X] T030 [US4] Implement `UpdateVerifier` in `…/update/UpdateVerifier.kt` until T028 passes.
  - The pure core does the comparisons.
  - An adapter reads the package with
    `PackageManager.getPackageArchiveInfo(path, UpdateVerifier.ARCHIVE_FLAGS)` and the installed
    certificates with `getPackageInfo` (research R7).
- [X] T031 [US4] Add `mayInstall` to `…/update/UpdatePolicy.kt` until T029 passes.
- [X] T032 [US4] Add downloads to `…/update/UpdateClient.kt` (contracts/release-feed.md
  "Downloads"):
  - `download(url, dest, onProgress)`;
  - follow redirects manually, up to 5, https only;
  - abort above 50 MB;
  - compute SHA-256 while streaming to `cacheDir/update/`.
- [X] T033 [P] [US4] Add `isInstallRestricted()` and `setInstallRestricted(Boolean)` to
  `…/policy/KioskPolicy.kt`.
  - Implement them in `…/policy/DpmKioskPolicy.kt` (`DISALLOW_INSTALL_APPS`) and in
    `test/…/policy/FakeKioskPolicy.kt` (research R8).
- [X] T034 [US4] Implement `UpdateInstaller` in `…/update/UpdateInstaller.kt`.
  - Create a `PackageInstaller` session with `MODE_FULL_INSTALL` and `setAppPackageName`, and
    write the APK into it.
  - If `isInstallRestricted()`, lift the restriction for the session and call
    `controller.reapply()` afterwards.
  - Store data-model.md `UpdateState.update_pending_to`, then commit with a `PendingIntent` to
    `UpdateInstallReceiver`.
- [X] T035 [US4] Create `UpdateInstallReceiver` in `…/update/UpdateInstallReceiver.kt`.
  - On `STATUS_PENDING_USER_ACTION`: log it and treat it as a failure. A device owner should
    never get this status.
  - On `STATUS_FAILURE*`:
    - store data-model.md `UpdateState.update_last_error` with the status message;
    - clear `update_pending_to`;
    - delete the file;
    - call `controller.reapply()` if the restriction was lifted.
- [X] T036 [US4] Update `app/src/main/AndroidManifest.xml`:
  - declare `android.permission.REQUEST_INSTALL_PACKAGES`, with a comment citing constitution
    III v1.4.0;
  - register `UpdateInstallReceiver` with `android:exported="false"`.
- [X] T037 [US4] In `…/boot/BootReceiver.kt`, handle `MY_PACKAGE_REPLACED` (contracts/update-ui.md
  "Install" step 4).
  - Keep `resumeAfterUpdate()` first.
  - If kiosk is inactive and `update_pending_to` is set, clear the pending key and
    `update_latest_*`, then open `AdminActivity` with `FLAG_ACTIVITY_NEW_TASK`. With kiosk
    off, AdminActivity opens without the PIN, which is the existing behaviour.
- [X] T038 [US4] Implement `UpdateManager.install(release, onState)` in
  `…/update/UpdateManager.kt`.
  - Steps: `mayInstall` → download the `.sha256` → download the APK → `UpdateVerifier` →
    `UpdateInstaller`.
  - Emit the data-model.md "Update flow states".
  - On any failure, delete the file and set `update_last_error` with the data-model.md message.
  - Check the kiosk state before each step.
- [X] T039 [US4] Wire Install in `…/ui/settings/UpdateSection.kt`:
  - the Install button, which opens `PinConfirmDialog` from T011; the install starts only on
    `PinGate.Result.Ok`;
  - the contracts/update-ui.md "Progress" texts;
  - the "Error text" with Try again;
  - Install is disabled while a step runs, and hidden while kiosk is on (FR-009d).

**Checkpoint**: updates install from the admin screen with one tap.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T040 [P] Add two sections to `README.md` (FR-014):
  - "Install a release": download the APK from the releases page, check its `.sha256`, and
    install it on a device without the debug build;
  - "Cut a release": the one-time key and secrets with a backup warning, then the tag commands
    from contracts/release-workflow.md.
  - Mention "Remove Bastion as device owner" under recovery.
- [X] T041 Run `./gradlew testDebugUnitTest lintDebug assembleRelease -PbastionVersion=0.4.0` and
  confirm the exit code is 0.
- [ ] T042 Run quickstart §5 and §6 on the tablet with the `v0.4.0` and `v0.4.1` releases. Record
  any failures as new tasks. Never change device settings with adb.

---

## Dependencies & Execution Order

### Phase Dependencies

Setup (T001–T003) → Foundational (T004–T005) → US1 → US2 → US3 → US4 → Polish.

- US1 needs T001–T002 only. AppVersion is not needed for the workflow, so US1 can start right
  after Setup.
- T009 creates `UpdatePolicy.kt` and `UpdatePolicyTest.kt`. T019 and T022 in US3 add to them
  and don't create them.
- US2 needs AppVersion. It also needs `UpdateSection` from T011; if US1 is not done yet, create
  the section shell in T016 instead.
- US3 needs AppVersion and UpdateSection.
- US4 needs US3's `UpdateClient`, `UpdateManager`, store keys and notice.
- Cut the first real tag only after US1 is complete, including T009–T013: a release must have
  its exit path (FR-015) and its notices (FR-016).

### Within Each User Story

- Tests come before implementation.
- In US3: T021 and T022 (pure) → T023 → T024 → T025 → T026 and T027.
- In US4: T030 and T031 → T032 and T033 → T034 → T035 and T036 → T037 → T038 → T039.

### Parallel Opportunities

- T004 alongside Setup.
- In US1: T008 and T010 alongside T006 and T007.
- T014.
- T017–T020 together, then T021 and T022.
- T028, T029 and T033.
- T040 alongside anything in Polish.

## Parallel Example: User Story 3

```text
T017 fixtures | T018 ReleaseFeedTest | T019 UpdatePolicyTest | T020 LoopbackOnlyTest
then T021 ReleaseFeed | T022 UpdatePolicy
then T023 UpdateClient → T024 store keys → T025 UpdateManager.check → T026 onResume | T027 UI
```

## Implementation Strategy

### MVP First (User Story 1)

Phases 1–3 let the maintainer publish signed releases that can be installed and removed safely.
Validate with quickstart §1, §3 and §4, then tag `v0.4.0` once US2 is also in, so the first
release shows its version.

### Incremental Delivery

1. US1 + US2 → tag `v0.4.0`. Admins install by hand and see the version.
2. US3 → admins are told about new releases.
3. US4 → one-tap updates. Tag `v0.4.1` to test the update from `v0.4.0` (quickstart §6).

## Notes

- Never commit the release keystore, its passwords, or anything in `app/libs/`.
- Commit only when the user asks.
- [P] means a different file with no dependency on an unfinished task.
