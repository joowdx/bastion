# Contract: App control on the admin home and Hardening page

This replaces 006 contracts/admin-ui.md "App control status" (spec FR-018). The 006 file is updated
to point here.

## Admin home: status card (`AdminHome.kt` kiosk card)

The areas stay as listed in 005 contracts/admin-navigation.md "Admin home". There is no App control
group. Inside the status card, under the state and the mode/apps summary:

| HomeAppControl | Content | Tap |
|----------------|---------|-----|
| None | nothing | — |
| Running QUIET | "Quieting apps · step <n> of 7" on one line, "<step text>" under it, and a still bar at n/7 | none |
| Running RESTORE | "Restoring apps · step <n> of 4", the step text and a still bar at n/4 | none |
| Running, step outside the list | "Quieting apps" or "Restoring apps", the step text and a `Busy` indicator | none |
| Waiting | "Waiting for Wi-Fi to quiet apps." or "…to restore apps." as `bodyMedium`, without warning styling | none |
| Warning | a `WarningRow` with the 006 failure text, or "<n> apps still restricted. Bastion will retry when Wi-Fi connects." or "App control needs setup again." | opens Hardening |

- The card's live region (polite) covers these lines, so screen readers announce step changes.
- Step text comes from `AppControlText.step` (006 list: turning on wireless debugging, connecting,
  reading apps, closing apps, restricting apps, releasing apps, turning off wireless debugging).
- The existing NO_APPS warning row keeps priority. When both apply, the kiosk warning shows first
  and the app control row second.

## Hardening page: Performance group

| Row | Title | Summary (accent) | Disabled reason |
|-----|-------|------------------|-----------------|
| SwitchRow | Quiet other apps | the last run's text ("Quieted 292 apps at 12:09. 27 closed." or "All apps back to normal at 12:30."). If there is no run yet: "While kiosk runs" when on, none when off. While running: "Running…". | "Needs Android 11 or later." or "Needs one-time setup." (unchanged) |
| ActionRow (only when setup is supported but not ready) | Set up app control | — | "Stop kiosk to change this" while kiosk runs |
| InfoRow (only when some apps failed) | Couldn't handle | the app labels, comma-separated | — |
| SwitchRow | Turn off animations | "While kiosk runs" when on | unchanged |

The group footer is: "While kiosk runs, Bastion can close other apps and stop their background work,
and turn off animations for faster screen changes. Both are undone when kiosk stops. Bastion uses the
device's own Wireless debugging over Wi-Fi for this and turns it off again afterwards."

A failure or owed restriction is also shown on this page, as a `WarningRow` at the top of the group,
with the same text as on the home. The home's warning row therefore opens a page that explains it.

## Removed

- `AppControlStatus` composable and `AdminUi.showAppControl()`.
- The "On while kiosk runs." and "Applies when kiosk starts." filler rows. The row summaries now
  carry that information.
