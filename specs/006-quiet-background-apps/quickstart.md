# Quickstart: Validating Quiet Other Apps

Run by a person on the test tablet (constitution, Development Workflow). Install builds from a
release, not directly.

## §0 Gating checks: before implementation

These use a computer with USB adb and only stand in for what Bastion will do. Writing a Global
setting from `adb shell` goes through the same observer as Bastion's write.

| # | Check | Steps | Pass |
|---|-------|-------|------|
| Q0.1 | Toggle works | On a trusted Wi-Fi: `adb shell settings put global adb_wifi_enabled 1`, wait 3 s, `adb shell settings get global adb_wifi_enabled` | prints `1`; Developer options shows Wireless debugging on |
| Q0.2 | Untrusted network resets | Join a Wi-Fi never allowed for debugging, repeat Q0.1 | prints `0` within 2 s; the "Allow wireless debugging on this network?" dialog appears |
| Q0.3 | No dialog over kiosk | Start kiosk (Bastion v0.6.x), stay on the untrusted Wi-Fi, repeat the `put` | nothing appears over the kiosk app; value is `0` |
| Q0.4 | Auto Blocker | Settings › Security › Auto Blocker on, trusted Wi-Fi, repeat Q0.1 | record result: if `0`/blocked, the status must name Auto Blocker |
| Q0.5 | Expiry setting | `adb shell settings get global adb_allowed_connection_time` | record value (`null` = default 7 days) |
| Q0.6 | Afterwards | `adb shell settings put global adb_wifi_enabled 0` and put back any setting changed | device as before |

If Q0.3 fails, switch to the fallback in research R1 before tasks are generated.

## §1 Setup on an already-provisioned device (US3)

1. Admin › Hardening: both new rows are disabled with "Needs one-time setup".
2. Tap **Set up app control** and follow it. Each step shows a spinner and the step name, and
   the button can't be tapped twice.
3. At Done, check that `adb_wifi_enabled` is back to its earlier value and
   `adb_allowed_connection_time` is `0`.
4. Both rows are now enabled. The whole setup took under 3 minutes (SC-006).

## §2 Quiet during kiosk (US1)

1. Open five ordinary apps, then turn on **Quiet other apps during kiosk**, then start kiosk.
2. The kiosk app appears with no visible delay (SC-002).
3. After 1 minute: `adb shell ps -A -o NAME` lists none of the five apps.
   `adb shell cmd appops get <app> RUN_ANY_IN_BACKGROUND` prints `ignore` for each app in the
   quiet set.
4. The keyboard, web content and Play services work in the kiosk app (US1 scenario 3).
5. `adb_wifi_enabled` is `0` again within 60 s of the run (SC-005). Repeat this at every run
   below.
6. Reboot during kiosk. After Wi-Fi connects, apps that started during boot are closed again.

## §3 Restore on every way out (US2)

Before starting, set one app to Battery › Restricted by hand. Then run kiosk with quiet on, and
stop it in each of these ways:
- admin Stop kiosk;
- adb recovery broadcast;
- reboot with the boot behaviour set to Off;
- turning the setting off during kiosk;
- Remove device owner.

After each:
1. Within 1 minute, every app Bastion restricted reads `allow` or default again (SC-004).
2. The hand-restricted app still reads `ignore`.
3. The admin screen shows "Restoring apps…" with a spinner, then the result, without leaving
   the screen (US4 scenario 3).

Also check stopping with Wi-Fi off: the status shows the number of apps still owed, and
restores happen once Wi-Fi is back.

## §4 Home screen unchanged (SC-003)

Take a home screen screenshot. Run 10 start/stop cycles, one of them with a reboot during kiosk.
Compare: the same icons, folders and widgets are in the same places.

## §5 Animations (US5)

Set Developer options › Window animation scale to 0.5×. Turn on **Turn off animations during
kiosk** and start kiosk: no animations. Stop kiosk: the scale is 0.5× again.

## §6 Failures

- Revoke debugging authorisations, then start kiosk: kiosk works, and the status says setup is
  needed again.
- Untrusted Wi-Fi during kiosk: the status shows the network text, and nothing appears over the
  kiosk app.
- Force-stop Bastion mid-run (`adb shell am force-stop com.bastion.kiosk` while the status shows
  a spinner): within 60 s Wireless debugging is off and the next run finishes the job.

## §7 Export / import

Export with both settings on. The file has `hardening.quiet_other_apps=true` and
`hardening.no_animations=true`, and no key, record or pairing data.

## Build gate

`./gradlew assembleDebug testDebugUnitTest lint` passes (constitution V).

## Results

- `./gradlew assembleDebug testDebugUnitTest lint` exits 0: 309 JVM tests, 0 failures, 0 skipped.
  Lint reports no errors, and no warnings in 006 code.
- 105 new tests. There were 204 before 006.
- §0–§7 (the on-device checks) are pending the owner's release (T001, T047).
