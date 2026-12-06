# Quickstart: Versioned Releases and In-App Update Checks

## Prerequisites

- A JDK 21 toolchain and Android SDK, as for 001–003.
- A test tablet with Bastion as device owner. Never change rotation or settings with adb.
- Maintainer access to the GitHub repository.

## 1. One-time: release key (maintainer)

Create the key on your own machine and keep it outside the repository:

```bash
keytool -genkeypair -v -keystore ~/bastion-release.jks -alias bastion -keyalg RSA -keysize 4096 -validity 10950
```

Then store it as repository secrets: `BASTION_KEYSTORE_B64` holds the output of
`base64 -i ~/bastion-release.jks`, and you also need `BASTION_KEYSTORE_PASSWORD`,
`BASTION_KEY_ALIAS` and `BASTION_KEY_PASSWORD`. Keep an offline backup of the `.jks` and its
passwords. Without them, devices can't be updated.

## 2. Local checks

```bash
./gradlew testDebugUnitTest lintDebug
```

Expected: all pass, including AppVersion, ReleaseFeed, UpdatePolicy, UpdateVerifier, ConfigCodec
and the extended LoopbackOnlyTest.

```bash
./gradlew assembleRelease -PbastionVersion=0.4.0
```

Expected: an unsigned APK with versionName 0.4.0 and versionCode 400. Check with
`aapt2 dump badging`.

## 3. Signed release build on the tablet (before the first tag)

Build a signed release locally with the four `BASTION_*` values in your shell. Install it on a
device that does not have the debug build installed: Android refuses a release over a debug build
because the signers differ.

Then:
1. Run self-provisioning (003), set up kiosk mode, start it, exit with the PIN and export the
   config.
2. Check that R8 broke nothing (research R12), and that the export contains
   `bastion_version=0.4.0`.
3. Use "Remove Bastion as device owner": NotDeviceOwnerCard appears and Smart Switch opens.

## 4. Cut a release (US1)

```bash
git tag -a v0.4.0 -m "v0.4.0"
```

```bash
git push origin v0.4.0
```

Expected: the workflow passes, and the release page shows `bastion-0.4.0.apk`, its `.sha256`
and notes.

Tag-rule checks, on a test tag or fork:
- `v0.4` fails at Validate tag.
- Pushing `v0.3.9` after `v0.4.0` fails.
- A commit with a failing test fails at Build.

None of these publish a release.

## 5. Version and nag (US2, US3)

1. With kiosk off, open the admin screen. It shows "Bastion 0.4.0".
2. Publish `v0.4.1`. On the tablet, tap Check for updates: the notice "Version 0.4.1 is
   available" appears within 15 s.
3. **Automatic check**: reopen the admin screen more than 24 h after the last check. To test
   sooner, clear the app's update state from a debug build. The notice appears without a tap.
4. **Kiosk on**: start kiosk, then open the admin screen with the PIN mid-session. Only the
   version line shows, with no notice and no buttons.
   - `adb logcat | grep -i UpdateClient` shows nothing.
   - Optionally, watch traffic with the device's VPN-based capture: no connection to
     `api.github.com` (SC-006).
5. **Offline**: turn on airplane mode and tap Check. You get "Couldn't reach GitHub". An
   automatic check offline shows nothing.

## 6. Install (US4)

1. With kiosk off and "Block app installs" on in the kiosk settings, tap Install. The steps
   are Downloading → Checking → Installing.
2. Bastion closes and reopens on the PIN screen. The admin screen then shows 0.4.1, and the
   settings and PIN are unchanged.
3. **Damaged download**: point `-PbastionUpdateRepo` at a test repository whose `.sha256` is
   wrong. You get "The download was damaged", and 0.4.0 keeps running.
4. **Kiosk resume**: install an update from a computer while kiosk is on. Kiosk resumes
   (001 FR-012a regression).
