# Quickstart: Config Export and Import

## Build and test (no device needed)

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew assembleDebug testDebugUnitTest lint
```

All three must exit 0. New unit tests: `ConfigCodecTest` (round trip, every rejection case,
defaults, unknown keys, PIN fields) and `ImportPreviewTest` (missing apps, Bastion dropped, PIN
replacement, startable flag).

## On-device validation (a person runs this)

Prerequisites: two devices (A and B) provisioned as in
[001 quickstart](../001-core-kiosk/quickstart.md) steps 1–2, each with the same target app
installed on A only at first. A USB drive, SD card or shared folder to move the file.

1. On A: set a PIN, pick one app, change several settings (e.g. boot "Always kiosk", lock volume
   on). Admin screen → **Export configuration** → enter the PIN → save `bastion-config.txt`.
   Expected: "Saved" message with the private-file reminder (US1-1, US1-4, FR-004a).
2. Open the file in any text viewer. Expected: values match A's admin screen; `pin_hash`,
   `pin_salt`, `pin_iterations` present; no plain PIN or Knox key (US1-2, US1-3).
3. Export again, enter the PIN and cancel the picker. Expected: no message, nothing written (US1-5).
4. Copy the file to B (target app **not** installed). Admin screen → **Import configuration** →
   pick the file. Expected: summary shows A's settings, "PIN will be replaced", and the target app
   listed as missing (US2-1, US3-4). Cancel. Expected: B unchanged (US2-3).
5. Import again and confirm (with B's current PIN if it has one). Expected: B's admin screen
   matches A and marks the app as not installed; B's PIN is now A's PIN (US2-2, US2-4). Kiosk
   shows Bastion's fallback screen for the missing app (US3-5).
6. Install the target app on B, start kiosk. Expected: runs like A.
7. With kiosk running on B, open the admin screen via the combo + PIN, import a file with
   status bar / full screen changed, confirm. Expected: the change shows within 2 s (US2-6).
8. Pick a photo, then a copy of the file with `format=2`, then one with `mode=KIOSK`. Expected:
   the matching error from [contracts/config-file.md](contracts/config-file.md); settings
   unchanged (US3-1..3).
9. Lost-PIN check: run 001's adb recovery on B. Expected: kiosk ends and the imported PIN is
   cleared (constitution II).

10. US2-5: delete the three `pin_*` lines from a copy of the file, import it on B, confirm.
    Expected: the summary does not mention the PIN, and B's existing PIN still opens the admin
    screen.

The codec and preview edge cases are covered by unit tests.
