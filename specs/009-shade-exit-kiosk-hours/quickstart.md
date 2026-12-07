# Quickstart: Validating the Shade Exit and Kiosk Hours

The owner runs these on the test tablet: Galaxy Tab A11, SM-X133, Android 17, One UI 9. Builds come
from a release and are never installed directly (constitution, Development Workflow).

## §0 Gating checks: first release of the shade exit

No adb command sets lock task features, so these checks can't be run before any code exists. The
first task phase builds only the shade exit (planner features, the notification and the setting)
and cuts a release. The owner then runs these checks on that release before the rest is built.
Bastion must be device owner. Changing kiosk settings is the owner's job on the device.

| # | Check | Steps | Pass |
|---|-------|-------|------|
| G1 | Shade under lock task | Single-app kiosk, Full screen off, shade exit on. Swipe down from the top edge. | The shade opens and shows "Exit kiosk"; quick settings don't open; no Home or Recents buttons are visible, or Home only returns to the kiosk app |
| G2 | Other notifications blocked | During G1, send yourself a message from another app (for example, an email to an account on the tablet) and tap its notification | No app outside the kiosk opens; the kiosk app stays in front |
| G3 | Full screen | Repeat G1 with Full screen on | Record: does one swipe show the bar, and does a second swipe open the shade? |
| G4 | Not dismissible | Swipe the "Exit kiosk" notification left and right; try "Clear all" | It stays |
| G5 | Home key | During G1, press the navigation bar's Home or use the Home gesture, if any is visible | You stay in kiosk: the pinned app comes back, or Bastion's kiosk home shows |

If G1 or G2 fails, stop: the shade exit isn't safe on this device. If G3 fails, the planner keeps
the status bar visible while the shade exit is on (research R2).

## §1 Shade exit (US1)

1. Kiosk › Exit: turn on **Exit from the notification shade**. The footer about other apps'
   notifications appears.
2. Start single-app kiosk. Swipe down, tap **Exit kiosk**, enter the PIN: the admin screen opens
   in under 15 s with no key pressed (SC-001).
3. Enter a wrong PIN 5 times: the 30 s block applies (001 FR-009).
4. Try 20 times to open something outside the kiosk from the shade (SC-002). Nothing opens.
5. Stop kiosk: the notification is gone and the shade behaves normally.
6. Turn the setting off and start kiosk: the shade can't be pulled down, as before.

## §2 Start without the key combo (US2)

1. Turn off the exit key combo in Accessibility settings. Keep the shade exit on.
2. Single-app Start kiosk works.
3. Turn the shade exit off as well. Start is unavailable, and the problem names both exits.
4. With only the shade exit on, during kiosk, block Bastion's notifications from the Settings app
   (reach it through adb: `adb shell am start -a android.settings.APP_NOTIFICATION_SETTINGS --es
   android.provider.extra.APP_PACKAGE com.bastion.kiosk`). Bastion's own screen comes forward with
   the lost-exit message (FR-009).

## §3 Kiosk hours (US3)

Set the times a few minutes ahead:
1. Set a window starting at now + 3 min and ending at now + 6 min, with today selected. Within 1 min
   of each end, kiosk starts and stops. The warning appears 1 min before the start.
2. Overnight: set a window of now + 3 min to now − 1 h. Kiosk starts at the first time. The admin
   home shows the stop as tomorrow.
3. Manual stop during the window: kiosk stays off until the next start. The admin home says "Stopped
   by hand".
4. Manual start outside the window: kiosk stays on until the next scheduled stop.
5. Reboot inside the window with boot behaviour set to Off: kiosk comes back on. Reboot outside
   the window with Always kiosk: kiosk stays off.
6. Change the time zone in Settings across a boundary: the state follows the new local time.
7. Remove the pinned app, then wait for a scheduled start: kiosk stays off. The admin home shows the
   skipped start.
8. Leave kiosk hours running for 7 days and note each change's time (SC-003).

## §4 Existing exits (SC-005)

With each new setting on, check each of these once:
- the key combo;
- the corner taps on the kiosk home and the fallback screen;
- the PIN;
- adb recovery: `adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n
  com.bastion.kiosk/.recovery.RecoveryReceiver`.

## §5 Export and import

Export with both features on. The file has `shade_exit=true` and the `kiosk_hours.*` keys, and no
hold or skipped-start data. Import it on a device with both off: both settings come back. An older
file without these keys imports with both off.

## §6 Design check (constitution Development Workflow)

To be filled in during implementation, then checked on previews and the device.

| Screen | Principles to check | Result (code and previews, 2026-12-07) |
|--------|---------------------|----------------------------------------|
| Kiosk › Exit (shade exit row) | Row anatomy: a one-line title, the current value as the summary, the explanation in the footer; a disabled or unusable state gives its reason | Pass: summary Off/On or the cause; footer carries the explanation; "Allow" row when notifications are blocked. Dark and light previews. |
| Display › Kiosk display | Dependent settings are disabled with a reason; the summaries match the actual behaviour | Pass: status bar summary reads "Clock and battery only" while the shade exit is on. Full-screen note waits for G3 (T019). |
| Startup › Kiosk hours | Row anatomy; dialogs are bottom or centre as in 005 FR-016/017; 48 dp targets for the day chips with spoken labels; the time follows the device's 12 or 24-hour setting | Pass: time picker in the shared `CenterDialog`; M3 chips keep the 48 dp touch target, each with the full day name as its spoken label; `DateFormat.is24HourFormat` drives the picker and summaries. |
| Admin home status card | Focus on the task; one emphasis; the next-change or skipped-start line uses the status card's warning row pattern | Pass: one line for next change, hold or skipped start, inside the existing status card. |
| Notifications | Short title and text; silent for the exit notification; no emoji | Pass: `kiosk_exit` is LOW (silent), ongoing; `kiosk_hours` HIGH for the 1-minute warning; plain text. |

On-device look is checked with §1–§3 on the release.

## Build gate

Final (009 merged, 2026-12-07): exit 0, 426 tests, 0 failures.

`./gradlew assembleDebug testDebugUnitTest lint` exits 0 (constitution V).

- Baseline (T001, HEAD `bb8332a`, before 009): exit code 0, 338 tests, 0 failures.
