# Research: Versioned Releases and In-App Update Checks

## R1. Where the version comes from

- **Decision**: The release tag is the only source of truth for releases.
  - CI passes the version to Gradle as `-PbastionVersion=X.Y.Z`, taken from tag `vX.Y.Z`.
  - `versionName = X.Y.Z`.
  - `versionCode = MAJOR*10000 + MINOR*100 + PATCH`; MAJOR is 0–999, and MINOR and PATCH are
    0–99.
  - Without the property (any local or debug build): `versionName = "dev"`, `versionCode = 1`
    and `BuildConfig.OFFICIAL_RELEASE = false`.
- **Rationale**:
  - Nothing to bump by hand, and no git calls inside Gradle, so the configuration cache stays
    valid.
  - The tag check in CI (R2) keeps versions rising.
  - The formula keeps versionCode rising with the version (FR-002). The first release
    `0.4.0` gets 400.
- **Alternatives considered**:
  - A version in `gradle.properties`: needs a bump commit every release and can drift from the
    tag.
  - `git describe` inside Gradle: breaks the configuration cache and shallow CI checkouts.

## R2. Release pipeline

- **Decision**: A GitHub Actions workflow `.github/workflows/release.yml`.
  - **Trigger**: a pushed tag matching `v*`.
  - **Tag checks**:
    - The tag must match `^v(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$`, so
      MAJOR is 0–999 and MINOR and PATCH are 0–99 (data-model.md AppVersion).
    - The tagged commit must be on `master`.
    - The version must be higher (`sort -V`) than the latest published release.
    - No release with that tag may already exist.
  - **Build**: JDK 21, then
    `./gradlew assembleRelease testDebugUnitTest lintRelease -PbastionVersion=…`.
  - **Signing**: four repository secrets (R3).
  - **Publish**: only if every step passed.
    - Command: `gh release create vX.Y.Z --verify-tag --title vX.Y.Z --notes-file notes.md`.
    - Assets: `bastion-X.Y.Z.apk` and `bastion-X.Y.Z.apk.sha256`.
    - `notes.md` is `git log <previous tag>..<tag> --format='- %s'` (FR-005). The maintainer
      edits the notes on GitHub after publishing. Draft releases are not used, so one tag push
      is enough (SC-001).
  - **Pinning**: third-party actions are pinned to full commit SHAs. The workflow has
    `permissions: contents: write` and nothing else.
- **Rationale**:
  - One tag push gives one release (SC-001).
  - A failed check or build publishes nothing (FR-003, SC-005).
  - `gh` is preinstalled on GitHub runners, so no extra release action is needed.
- **Alternatives considered**:
  - `--generate-notes`: lists pull requests only, and this repository commits directly.
  - release-please or semantic-release: more moving parts than one maintainer needs
    (principle VI).
- **Android SDK on the runner**: the ubuntu runner ships the SDK with licenses accepted. AGP
  downloads the missing `android-37.2` platform on first build. If it doesn't, the workflow
  runs `sdkmanager "platforms;android-37.2"`, to be checked on the first run.

## R3. Release signing

- **Decision**: The release `signingConfig` reads four values from the environment:
  `BASTION_KEYSTORE_B64`, `BASTION_KEYSTORE_PASSWORD`, `BASTION_KEY_ALIAS` and
  `BASTION_KEY_PASSWORD`.
  - CI decodes the keystore into the runner's temp directory and deletes it afterwards.
  - When the values are absent (local builds), the release build is left unsigned and no
    secrets are needed.
  - The maintainer creates the key once with `keytool` (RSA 4096, validity 30 years), stores
    the four secrets, and keeps an offline backup.
- **Rationale**:
  - The key never enters the repository (FR-004).
  - A lost key means devices can't be updated (spec edge case), so the backup is part of the
    quickstart.
- **Alternatives considered**: Play App Signing is out of scope, because distribution is GitHub
  only.

## R4. Update feed

- **Decision**:
  - Request: `GET https://api.github.com/repos/<owner>/<repo>/releases/latest` with
    `Accept: application/vnd.github+json`, no authentication and no extra headers.
  - Only the default User-Agent is sent; it carries no device identifier.
  - `<owner>/<repo>` is a `BuildConfig` constant set from Gradle, default `joowdx/bastion`.
  - Fields read: `tag_name`, `body` (the notes), `draft` and `prerelease` (both must be false),
    and the `browser_download_url` of the `.apk` and `.apk.sha256` assets.
  - Parsing uses `org.json`, which ships with Android.
- **Rationale**:
  - `/releases/latest` already skips drafts and prereleases, and unauthenticated reads are
    allowed 60 per hour per IP. A check at most every 24 h plus taps stays far below that.
- **Alternatives considered**:
  - The Atom feed: has no asset URLs.
  - A JSON file in the repository: one more file to keep in sync by hand.

## R5. HTTP client

- **Decision**:
  - Use `HttpsURLConnection` with 15 s connect and read timeouts.
  - Redirects are followed only to `https` hosts; GitHub sends asset downloads to its
    release-asset CDN.
  - No cleartext anywhere: `android:usesCleartextTraffic="false"` stays the default.
  - All update network code sits in one class, `UpdateClient`, behind an interface so tests use
    a fake.
  - `LoopbackOnlyTest` gains one more allowed file, `UpdateClient.kt`, and a new check that its
    only literal host is `api.github.com`. Every other file stays network-free.
- **Rationale**: no new dependency (principles IV and VI). The loopback-only adb code is
  unchanged, and the guard test still pins where network code can live (constitution III).
- **Alternatives considered**: OkHttp or Ktor would add a library for two GET requests.

## R6. When checks run

- **Decision**: A pure `UpdatePolicy` decides when a check may run.
  - **Automatic check**: allowed when all of these hold:
    - kiosk is inactive;
    - the admin screen is resumed;
    - the last automatic attempt was 24 h ago or longer (`now - lastAttempt >= 24 h`, using
      wall-clock time);
    - a clock set backwards counts as due.
  - **On-demand check**: allowed only when kiosk is inactive.
  - **Where it runs**: `AdminActivity` calls the policy in `onResume`. The check runs in its
    `lifecycleScope`, so it is cancelled when the screen goes away.
  - **Nothing in the background**: no WorkManager, no alarms and no service (constitution III).
  - **Kiosk starting mid-check**: if kiosk becomes active during a check, the result is
    dropped.
- **Rationale**: FR-009 and FR-009a, enforced in one tested place.
- **Alternatives considered**: WorkManager periodic work would run in the background and
  during kiosk sessions, which the constitution forbids.

## R7. Verifying a download

- **Decision**: Before installing, the downloaded file must pass all of these:
  1. its SHA-256 matches the published `.sha256` asset (FR-009e);
  2. `PackageManager.getPackageArchiveInfo(path, GET_SIGNING_CERTIFICATES or GET_SIGNATURES)`
     reports package `com.bastion.kiosk`. Both flags are needed: Android 9, 10 and early builds of
     13 collect an archive's certificates only when `GET_SIGNATURES` is asked for. Only
     `signingInfo` is judged, never `signatures`, and an APK whose signers can't be read is refused;
  3. its signing certificate set equals the installed one;
  4. its `longVersionCode` is higher than the installed one (FR-010).

  A failed check discards the file and names the reason.
- **Rationale**:
  - The checksum catches broken downloads.
  - The certificate and version checks give a clear message before Android refuses the
    package. Android enforces the same rules again at install.
- **Alternatives considered**: the checksum alone is not authenticity, because it comes from
  the same server.

## R8. Installing as device owner

- **Decision**:
  - **Session**: a `PackageInstaller` session in `MODE_FULL_INSTALL` with the package name set,
    committed with a `PendingIntent` to `UpdateInstallReceiver`. Device owner sessions install
    with no user prompt.
  - **Install restriction**: `DISALLOW_INSTALL_APPS` also blocks device owners. Updates only
    happen with kiosk off, and the planner already lifts the install restrictions then
    (KioskPlanner adds them only while active). Bastion checks `no_install_apps` before
    committing. If it is somehow set, Bastion clears it through `KioskPolicy` for the session and
    puts it back with `controller.reapply()`.
  - **Manifest**: declare `REQUEST_INSTALL_PACKAGES`.
  - **After the update**: Android kills Bastion. Before committing, Bastion stores
    `pendingUpdateTo`. On `MY_PACKAGE_REPLACED`, BootReceiver sees that kiosk is inactive and
    an update was pending, clears the flag and opens `AdminActivity`. With kiosk off,
    AdminActivity does not ask for the PIN, which is the existing behaviour.
  - **Failure**: the receiver gets `STATUS_FAILURE*` and the admin screen shows the message.
    The old version keeps running (FR-011).
- **Rationale**: it uses the device owner right Bastion already has (principle I), with no
  helper app and no prompt (US4).
- **Alternatives considered**: `ACTION_VIEW` on the APK opens the system installer, which needs
  "install unknown apps" for Bastion and extra taps.

## R9. Version in exported configuration

- **Decision**: The encoder writes `bastion_version=<versionName>` after `format=1`. The
  decoder ignores it, because unknown keys are already ignored (002 contract), so older and
  newer Bastion versions read each other's files.
- **Rationale**: FR-008 with no format bump.

## R10. Leaving device owner in release builds

- **Decision**: Add "Remove Bastion as device owner" to the admin screen.
  - It sits behind a confirmation dialog that asks for the admin PIN. The admin screen itself
    only asks for the PIN while kiosk is on, so the dialog has to ask.
  - It is allowed only with kiosk off.
  - It calls `controller.stop()`, then a new `KioskPolicy.clearDeviceOwner()`. `DpmKioskPolicy`
    implements it with `clearDeviceOwnerApp(packageName)`, so the call stays behind the one
    seam (principle IV).
- **Rationale**:
  - Debug builds are `testOnly`, so `dpm remove-active-admin` works for them (001 R-notes).
  - Release builds are not `testOnly`, so without this a released Bastion could only be
    removed by a factory reset.
  - Admins also need it to use Samsung Smart Switch, which Samsung blocks while a device owner
    exists. Principle II (no lockout) requires a way out.
- **Alternatives considered**: making release builds `testOnly` would block normal
  installation from a browser.

## R11. Licence notices

- **Decision**:
  - Ship `res/raw/licences.txt` listing every bundled library with its licence and source URL.
  - For libadb-android, which is GPL-3.0-or-later or Apache-2.0, the notice states the
    Apache-2.0 choice, as in 003.
  - For spake2-android, which is LGPL-3.0 (003 research R3), the notice includes the LGPL notice and a source link.
  - The admin screen shows the file from an "Open-source licences" button.
- **Rationale**: needed once packages are distributed (spec assumption).

## R12. Release build check

- **Decision**: R8 is on for release (003). The quickstart runs self-provisioning and an update
  check on a signed release build before the first tag. The existing `proguard-rules.pro` keeps
  libadb, Conscrypt and BouncyCastle entry points. Any rule found missing is added there.
