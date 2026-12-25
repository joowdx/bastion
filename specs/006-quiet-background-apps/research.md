# Research: Quiet Other Apps While Kiosk Is On

Sources: AOSP `main` (spot-checked against android-11.0.0_r1 and android-16.0.0_r1).
- ADM = `frameworks/base/services/core/java/com/android/server/adb/AdbDebuggingManager.java`.
- AS = `…/adb/AdbService.java`.
- adbd = `packages/modules/adb`.

Items marked **VERIFY** are gating checks in [quickstart.md](quickstart.md) §0, run on the test
tablet before implementation starts.

## R1. Turning Wireless debugging on and off from Bastion

- **Decision**: Bastion writes `Settings.Global.ADB_WIFI_ENABLED` (`adb_wifi_enabled`) directly,
  using `WRITE_SECURE_SETTINGS` granted once by `pm grant` during setup. No adb command is needed
  for the toggle itself.
  - Before writing `1`, Bastion reads the current value.
  - If it was already `1`, Bastion leaves it on afterwards (FR-010).
- **How it works**:
  - AS `AdbSettingsObserver` → `setAdbEnabled(true, WIFI)` → ADM `MSG_ADBDWIFI_ENABLE`.
  - Neither `adb_enabled` (USB debugging) nor `development_settings_enabled` is checked by the
    framework.
  - Writing `0` makes adbd tear down its TLS server and kick every TLS connection immediately.
- **What makes it fail** (the setting snaps back to `0`):
  - Wi-Fi isn't connected.
  - The BSSID isn't trusted. ADM then also launches SystemUI's "Allow wireless debugging on this
    network?" activity. "Always allow on this network" saves the BSSID.
  - Wi-Fi drops or the BSSID changes during the run, which includes roaming to another access
    point with the same name.
  - `DISALLOW_DEBUGGING_FEATURES` is set. Bastion never sets it, and the plan keeps it that way.
- **Consequences for the design**:
  - The admin enables Wireless debugging by hand during setup, so the trust dialog appears then.
    Setup text tells them to tick "Always allow on this network".
  - Runs detect an untrusted network by the setting snapping back to `0` within 2 s.
    The run fails as `NETWORK_NOT_TRUSTED` and the status says how to fix it (open the admin
    screen on this network and allow it).
  - During kiosk, the trust dialog is a SystemUI activity in a package outside the lock task
    allowlist. Lock task should refuse to launch it.
    **VERIFY Q0.3**: write `1` on an untrusted network while kiosk is on, and confirm nothing
    appears over the kiosk app.
  - If the dialog does appear during kiosk, the fallback is to run quiet runs during kiosk only
    on a network where a run has already succeeded. That needs the BSSID, which costs the
    location permission plus location on, so it is held back unless Q0.3 fails.
- **Samsung Auto Blocker** (closed source): community reports say it blocks USB and wireless
  debugging, and that on One UI 8.5 it can switch itself back on.
  - **VERIFY Q0.4**: with Auto Blocker on, does Bastion's direct settings write still start
    Wireless debugging?
  - If it doesn't, the status names Auto Blocker as the cause (`DEBUGGING_DID_NOT_START` with an
    Auto Blocker hint on Samsung).
- **Alternatives rejected**:
  - Legacy `adb tcpip`: listens on every network interface, needs USB debugging on, and lets
    strangers trigger "Allow debugging?" prompts over the kiosk.
  - Leaving Wireless debugging on permanently: violates FR-010 and constitution III.
- **Status**: T001 (quickstart.md §0, Q0.1–Q0.6) is still pending on the device; the code assumes
  Q0.3 passes and that Auto Blocker may block the write, so the T041 Samsung hint is in.

## R2. Keeping the pairing valid: the 7-day expiry

- **Finding**: Wi-Fi-paired keys expire 7 days after pairing, even if used every day.
  - ADM `onPairingResult` stores the key in `/data/misc/adb/adb_keys` and in
    `adb_temp_keys.xml` with a `lastConnection` time.
  - USB connections refresh that time. Wi-Fi connections (`MSG_WIFI_DEVICE_CONNECTED`) never
    call `setLastConnectionTime`.
  - After `adb_allowed_connection_time` (default 604800000 ms, 7 days), `filterOutOldKeys()`
    drops the key.
  - Without a change, "Set up app control" would have to be redone every week. That contradicts
    the spec assumption that the pairing lasts until authorisations are revoked.
- **Decision (approved by the owner 2026-12-07; spec FR-011)**:
  - Setup sets `adb_allowed_connection_time` to `0`, which means never expire. This is the
    Developer options switch "Disable adb authorisation timeout".
  - Bastion writes it directly with `WRITE_SECURE_SETTINGS`, right after pairing, well before
    day 7.
  - The previous value is stored. When Bastion gives up device owner (004 "Remove device
    owner"), Bastion puts that value back and deletes its key, after the restore run. There is
    no separate "remove" button (VI).
  - Setup states plainly that it does this.
- **Side effect**: computers authorised over USB also stop expiring. Anyone holding a paired key
  still needs Wireless debugging on, and Bastion keeps it off except during runs. "Revoke USB
  debugging authorisations" still clears everything.
- **Alternatives rejected**:
  - Re-pairing weekly: the admin has to type a code each time.
  - Refreshing the key over USB: needs a computer.
  - Writing `adb_keys` directly: shell can't.

## R3. One persisted adb key

- **Decision**: one RSA-2048 key per device, stored encrypted in `noBackupFilesDir/adb_key.bin`.
  - The encryption is AES-256-GCM under a non-exportable AndroidKeyStore key.
  - Each connection makes a fresh one-day self-signed certificate from the stored key.
  - adbd matches only the public key and never checks the certificate's dates: adb
    `tls_connection.cpp` replaces chain verification, and adbd `auth.cpp adbd_tls_verify_cert`
    only does `EVP_PKEY_cmp` against `adb_keys`, read fresh each handshake.
- **This reverses 003 R6** (keys in memory only). Self-provisioning now generates the stored key
  and keeps it, so new devices need no second pairing (FR-011).
  - With a single key per process, `LibAdbShell.sessionKeys`' reflection reset of libadb's TLS
    context is no longer needed after this change. It stays only for the key-replacement case,
    when setup is redone.
- **Alternatives rejected**:
  - Using AndroidKeyStore keys directly for TLS: bundled Conscrypt support for opaque keys is
    uncertain, and the gain is small.
  - Storing the key in plain form: it is a standing credential.

## R4. Finding the port

- **Decision**: reuse `AdbPortFinder` (`NsdManager`, `_adb-tls-connect._tcp`, own address only).
  It already works on the test tablet from 003.
- The port is random on every start (adbd `TlsServer(0)`), so the finder runs every time.
- It waits up to 5 s after Wireless debugging reports on. No port scan.

## R5. What to run, and what it blocks

- **Decision**: only running apps in the quiet set are force-stopped. Every app in the quiet set
  gets `RUN_ANY_IN_BACKGROUND` = `ignore`. Standby buckets are not touched.
- **Why running-only stops**: `am force-stop` puts an app in the stopped state, which clears its
  alarms and blocks broadcasts until someone opens it. Stopping every installed app would leave
  alarms and message sync broken after kiosk ends, which breaks "back to normal" (US2).
- **What `ignore` blocks** while the app isn't in the foreground (AppStateTrackerImpl
  `areJobsRestricted`/`areAlarmsRestricted`; ActiveServices forced-standby and FGS demotion):
  - jobs and alarms;
  - starting a background service;
  - keeping a foreground service.

  It is the same op the Battery "Restricted" option sets (BatteryOptimizeUtils).
- **Limitation**: `ignore` doesn't block every broadcast. An app can still be started briefly by
  a system broadcast or a high-priority push message; its process then sits in the cached state,
  which the system reclaims first.
  - So SC-001's "none starts again in 30 minutes" can't be guaranteed for apps that weren't
    running at the sweep.
  - Mitigation: a re-sweep that stops anything newly running runs at every Wi-Fi reconnect
    during kiosk, and once 10 minutes after kiosk starts.
  - Spec SC-001 now says "none runs background work" (approved 2026-12-07).
- **Standby bucket rejected**:
  - Shell sets `REASON_MAIN_FORCED_BY_USER`, so restoring "exactly as before" isn't possible.
    The original bucket was predicted, and writing it back would pin it.
  - It adds only stricter quotas on work that `ignore` already blocks.
- **Earlier state**:
  - `cmd appops get <pkg> RUN_ANY_IN_BACKGROUND` prints `RUN_ANY_IN_BACKGROUND: ignore…`, or
    `allow`, or `No operations.` (meaning default).
  - Battery "Optimized" sets `allow` explicitly, so the record keeps `allow` vs `default` and
    restore writes back the same one.
  - Apps already at `ignore` are never recorded or released (FR-006, US2 scenario 2).
- **Running apps**: `ps -A -o NAME` as shell, which sees all processes. Each name has its
  `:suffix` stripped, and only names that are installed packages count.

## R6. Batching

- **Decision**: one adb shell stream per batch of at most 25 commands, joined with
  `; echo @@B<n>; ` separators, so output splits per command. Every command in a batch is built
  from the typed command set (contract), never from free text.
- **Rationale**: about 100 apps × 2–3 commands as separate streams would take 10–25 s. Batches
  keep a run around 3–6 s, well inside the 60 s window (SC-005).

## R7. When runs happen

- **Decision**: one `JobService` (`AppControlJob`), scheduled through the platform
  `JobScheduler` with a Wi-Fi network requirement (`setRequiredNetwork` with
  `TRANSPORT_WIFI`) and persisted across reboots.
  - The job's work is idempotent: plan from the current state, then reconcile.
  - The same job serves quiet, restore and retry.
- **Triggers**: `BastionApp` collects `store.state.active` together with the config's kiosk
  packages, `quietOtherApps` and `noAnimations`, and schedules the job on every change. That
  covers every way out, including `BastionAdminReceiver.onDisabled`, because all of them end in
  `store.setActive(false)`.
  - It is also scheduled at app start and boot, while the record isn't empty or kiosk is active.
  - It is also scheduled 10 minutes after kiosk starts (the re-sweep in R5).
- **Why**: the job survives process death and reboots, waits for Wi-Fi on its own (FR-007
  retries), and adds no library. Bastion is device owner, so standby doesn't defer it.
- **Kiosk start is never delayed**: scheduling takes milliseconds (SC-002, FR-008).
- **Animations**: applied and restored inline in `KioskController.applyPlan`. They need no adb or
  Wi-Fi, only `WRITE_SECURE_SETTINGS`.
- **Rejected**:
  - WorkManager: a new dependency for one job.
  - `NetworkCallback` in the app: doesn't survive process death.
  - A foreground service: more than this needs (VI).

## R8. Protected apps

- **Decision**: computed on each run (data-model.md ProtectedApps). Beyond the spec's list,
  "required by Android" means:
  - `FLAG_PERSISTENT` apps;
  - active device admins;
  - the permission controller and package installer;
  - anything with uid < 10000.
- Default dialer and SMS come from `RoleManager` (API 29+), or `TelecomManager` on API 28.
- **Rationale**: closing any of these can break the kiosk app (keyboard, web content, push) or
  emergency calls, or the system just restarts it.

## R9. Never stranding the device with Wireless debugging on

- **Decision**: before writing `1`, Bastion stores `debuggingOnSince`, then schedules a one-off
  job (`AppControlJob` with the "off" extra) with a 60 s minimum latency.
  - Every run ends in `finally { if (turnedOn) write 0 }` with a hard 45 s run timeout.
  - At app start, a stored `debuggingOnSince` older than 45 s, or later than the clock now (the
    clock went back), is turned off at once.
  - Together these cover crash, process kill and reboot (SC-005).

## R10. Progress shown to the admin (FR-018)

- **Decision**: a process-wide `StateFlow<RunPhase>` in `AppControl`. The admin home status card
  and the setup screen collect it.
- Existing patterns are reused:
  - `CircularProgressIndicator` + liveRegion text (UpdatesPage);
  - `Progress(label)` + "Step N of M" (SelfProvisionActivity).
- Start buttons are disabled while a run of the same kind is in progress.
- Stop kiosk never waits: `stop()` only schedules.
- "Remove device owner" waits for the restore run, up to 60 s with a spinner ("Restoring
  apps…"), then proceeds. If restrictions are still owed, it lists them (US2 scenario 4).
- Nothing is drawn while the kiosk app is in front.

## R11. Shell permission for `pm grant WRITE_SECURE_SETTINGS`

- WRITE_SECURE_SETTINGS is `signature|privileged|development|role|installer`.
- `PermissionManagerServiceImpl` grants development permissions to any app that requests them in
  its manifest, still true on Android 14–16. One fixed command is added to the setup command list.
