# Research: Self-Provisioning

## R1. adb client library

- **Decision**: `com.github.MuntashirAkon:libadb-android:3.1.1` from JitPack, checksum-pinned in
  `gradle/verification-metadata.xml` (only the JitPack group is pinned; other repositories
  are trusted). The rest of this decision is unchanged:, used under its
  Apache-2.0 option (the project is dual-licensed GPL-3.0-or-later or Apache-2.0). Pull JitPack in
  `settings.gradle.kts` with a content filter (`includeGroupByRegex("com\\.github\\.MuntashirAkon.*")`)
  so no other artifact can resolve from it.
- **Rationale**: it implements the full adb wire protocol plus Wireless debugging pairing
  (SPAKE2 over TLS 1.3) and TLS connect, which is what Shizuku and App Manager use. Writing
  pairing ourselves means SPAKE2 plus TLS keying-material export: weeks of work and a security
  risk (constitution VI).
- **API used**: subclass `AbsAdbConnectionManager` (`getPrivateKey`, `getCertificate`,
  `getDeviceName`, `setApi(Build.VERSION.SDK_INT)`), then `pair(host, port, code)`,
  `connect(host, port)`, `openStream("shell:<cmd>")`, `close()`.
- **Alternatives considered**: Shizuku (rejected by the spec: needs a second app); writing the
  protocol by hand (rejected above); `dadb` (no pairing support).

## R2. TLS provider for pairing

- **Decision**: `org.conscrypt:conscrypt-android:2.5.3` (Apache-2.0), installed as the TLS
  provider for the adb sockets only.
- **Rationale**: pairing needs TLS keying-material export, which the platform's public API does
  not expose. The library's other option, `hiddenapibypass` to reach the platform Conscrypt,
  relies on hidden APIs, which conflicts with constitution I.
- **Cost**: Conscrypt ships one native library per ABI. Measure the per-ABI installed size
  after adding it; the spec allows ≤ 6 MB (SC-006). If it is over, limit `abiFilters` to
  `arm64-v8a`, `armeabi-v7a` and `x86_64`.
- **Measured (T004)**: libadb also pulls in `bcprov-jdk15to18` 1.81, used for pairing
  (HKDF, AES-GCM), and `spake2-android` 2.2.1 (native). Unshrunk, they add about 2.1 MB of
  arm64 native code plus about 5.8 MB of dex, which is over the limit. Release builds
  now use R8 (`isMinifyEnabled = true`, keep rules in `app/proguard-rules.pro`).
  - Release before: 26.9 MB dex, 0.02 MB arm64 libs.
  - Release after: 2.9 MB dex, 2.15 MB arm64 libs.
  - Later: the release is one APK for every device, so unused ABIs do cost download size. Leaving
    out 32-bit `x86` and BouncyCastle's unused Picnic tables took it from 14.2 MB to 10.7 MB.

  The install shrinks overall. The R8 release build still has to be checked on a device.

## R3. Certificate for the adb key

- **Decision (revised in T002)**: build the self-signed certificate with BouncyCastle's ASN.1
  classes (`V3TBSCertificateGenerator`), which are already in the `bcprov` that libadb
  requires, and sign it with the platform's `Signature("SHA256withRSA")`. No extra
  dependency (libadb only exposes `bcprov` at runtime, so it is also declared directly at the same
  version, 1.81).
- **Rationale**: `sun-security-android` 1.1's POM declares plain GPL-2.0 (no Classpath
  Exception), which is not acceptable to link. `bcprov` is MIT-style licensed and already
  present, and R8 keeps only what is used.
- **License note**: libadb's transitive `spake2-android` is LGPL-3.0. It is a separate,
  unmodified library; keep its license notice with the app.
- **Alternatives considered**: sun-security-android (license); bcpkix (another dependency
  for one builder class).

## R4. Finding the ports, and connecting only to this device

- **Decision**: discover `_adb-tls-pairing._tcp` (while the pairing dialog is open) and
  `_adb-tls-connect._tcp` with `NsdManager`. Accept a service only when its resolved address is
  one of this device's own interface addresses. Use only its **port**, and always connect to
  `127.0.0.1`.
- **Rationale**: Wireless debugging's adbd listens on all interfaces, so loopback works. Other
  devices on the same Wi-Fi also advertise these services, and filtering by our own address
  avoids pairing with them. Connecting only to loopback makes FR-006 and constitution III
  structural: the client never receives a non-loopback host.
- **Risk**: Android's planned local-network permission. Loopback is exempt, but mDNS discovery
  may become gated for apps targeting SDK 37+. We target 36, so recheck when targetSdk is raised.

## R5. Entering the code without closing the pairing dialog

- **Decision**: a notification with a `RemoteInput` reply ("Enter pairing code"). On Android
  13+ Bastion asks for `POST_NOTIFICATIONS` at the start of the flow. The reply goes to a
  non-exported `PairingCodeReceiver` (an explicit, mutable `PendingIntent`, which
  `RemoteInput` requires). The receiver uses `goAsync()` to find the pairing port and pair
  within its roughly 10 s budget; loopback pairing takes under 2 s. It then updates the
  notification to "Paired, return to Bastion" or to the error.
- **Rationale**: the system cancels pairing when its dialog closes, so the code must be typed
  over it. A notification reply works on phones and tablets alike; split screen does not
  exist on every device. Pairing is the only step that has to run while Settings is in front.
  Connect, checks and `dpm` run once the admin is back in Bastion, so no foreground service is
  needed.
- **Alternatives considered**: a foreground service doing everything in the background
  (Android 14+ needs a service type and permissions for little gain); split screen only (not
  universal; documented as an extra tip).

## R6. Key lifetime (FR-011, Story 3)

- **Decision**: a new RSA key pair is generated per setup attempt and kept only in memory, in
  a process-scoped `SelfProvisionSession`. When the flow ends the session is closed and
  cleared. Nothing goes to disk or the keystore.
- **Rationale**: there is no standing credential to leak. A repeat attempt pairs again, which
  satisfies SC-005. The pairing entry that stays in the device's Wireless debugging list is
  harmless once the key is gone; the admin can forget it in Settings.
- **Superseded by 006 research R3**: since 006 (quiet other apps) Bastion keeps one RSA key per
  device, wrapped by an Android Keystore key in `noBackupFilesDir`, so app-control runs connect
  without pairing again. Removing Bastion as device owner deletes it.

## R7. Commands and how failures are read

- **Decision**: a fixed command list (see [contracts/adb-commands.md](contracts/adb-commands.md)):
  - `dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver`;
  - read-only checks: `dumpsys account`, `pm list users` and `dpm list-owners`.

  Pure Kotlin parsers turn the output into results. Only account **types** are extracted;
  names are never kept, shown or logged.
- **Rationale**: FR-007 and FR-008. The parsers are pure, so they get JVM tests (constitution
  V) against output captured from real devices, including the user's SM-X133 output for the
  "accounts present" case.
- **Order**: the checks run before `dpm`, so the common failures get a specific message and
  `dpm` is attempted only when the checks pass. `dpm` output is still parsed in case a check
  missed something.

## R8. Availability

- **Decision**: offer the flow only when `Build.VERSION.SDK_INT >= 30` and Bastion is not
  device owner (FR-001). The rest of the app keeps minSdk 28.
- **Rationale**: Wireless debugging appeared in Android 11.
