# Contract: Admin Screens, Notifications and the Exit Path

Every screen and row follows the 005 design principles and the 008 design check (FR-024). Rows use
the existing `SwitchRow`, `StatusRow` and `RadioRow` components, and progress follows 008: it still
reads correctly when animations are off.

## Kiosk › Exit group (`KioskPage`)

Order: Admin PIN, Exit key combo, then **Exit from the notification shade**. Unlike the key combo,
the new row shows in both modes.

| State | Row |
|-------|-----|
| Off | `SwitchRow` "Exit from the notification shade", summary "Off" |
| On, usable | summary "On" |
| On, not usable | summary names the cause: "Bastion's notifications are blocked" (with an "Allow" action that grants the permission back where it can; while kiosk runs it is disabled with "Stop kiosk to change this"), or "Hidden by Knox system bars" |

- Footer while the row is on: "Swipe down and tap Exit kiosk to open the PIN. Other apps'
  notifications also show in the shade. They can't open apps outside the kiosk." (FR-007)
- The explanation lives in the footer and the summary shows only the current value (005 row
  anatomy, 008).
- In single-app mode the key combo row keeps its current text. When neither exit is usable, the
  Start problem reads "Turn on the exit key combo or Exit from the notification shade." (FR-008)

## Display › Kiosk display (`DisplayPage`)

- "Show status bar" summary: "Clock and battery only, no notification shade" becomes "Clock and
  battery only" while the shade exit is on. The shade exit then shows the status bar itself.
- When the R2 gate finds that full screen blocks the shade, the "Full screen" row shows
  "With the notification-shade exit on, the status bar stays visible", and the planner keeps the
  status bar visible (research R2).

## Startup › Kiosk hours (`StartupPage`)

A new group below "After a reboot":

1. `SwitchRow` "Kiosk hours":
   - summary "Off";
   - or "Mon–Fri, 08:00–18:00", "Daily, 22:00–06:00 (next day)", and so on.
2. "Starts" and "Ends" rows. Each opens the Material 3 time picker dialog in 24-hour or 12-hour
   format, following the device's setting.
3. A days row: seven toggle chips, Mon–Sun, ordered by the locale's first day of the week. Selected
   days are filled with the primary colour.
4. A footer that changes with the state:
   - On: "Kiosk starts and stops by itself at these times. Manual Start or Stop holds until the
     next scheduled change. While kiosk hours are on, they decide the state after a reboot."
   - While kiosk hours are on, the "After a reboot" rows are disabled with "Kiosk hours decide
     this".

Validation (FR-013), applied whether kiosk hours are on or off:
- The last selected day chip can't be turned off. Its row says "Pick at least one day".
- A time that would make Starts equal Ends isn't saved. The time row says "Starts and Ends can't
  be the same".
- Edits to an enabled schedule apply right away and reschedule alarms.

Inexact alarms (API 31–32 only, when Bastion can't set exact alarms): the group shows "Times may
be up to 10 minutes late. Allow Alarms & reminders for Bastion in Settings." (research R5).

## Admin home

- The kiosk status card adds one line while kiosk hours are on: "Next: stops today at 18:00" or
  "Next: starts Mon at 08:00" (FR-020).
- If a hold applies: "Stopped by hand · starts again Mon at 08:00".
- If a scheduled start was skipped: "Scheduled start at 08:00 skipped: <first StartProblem text>"
  (FR-019). It is shown until the next start.

## Notifications

| Channel id | Name | Importance | Used for |
|------------|------|------------|----------|
| `kiosk_exit` | "Kiosk exit" | LOW: silent, no heads-up | The ongoing "Exit kiosk" notification (FR-002) |
| `kiosk_hours` | "Kiosk hours" | HIGH | "Kiosk starts in 1 minute" (FR-016) |

"Exit kiosk" notification:
- Title "Kiosk is on", text "Tap to exit with the admin PIN".
- It is ongoing and can't be dismissed (research R4). Its content intent is a
  `PendingIntent.getActivity` for `SessionPinActivity`.
- It is posted after the on plan is applied. It is cancelled in the off plan and on every stop
  route (FR-010).

Warning notification:
- "Kiosk starts in 1 minute", text "Save your work. Kiosk mode starts at 08:00."
- It is auto-cancelled when kiosk starts, or when the start is skipped or held.

## Exit path

1. The notification tap opens `SessionPinActivity`, the activity the key combo opens while kiosk
   is on.
2. The right PIN leads to the session admin. A wrong PIN counts toward the 001 FR-009 limit
   (FR-004).
3. Nothing else in the shade can open an app outside the lock task allowlist (FR-005, research R1).
