# Contract: What the Admin Sees

## Hardening page (`ui/admin/pages/HardeningPage.kt`)

There is a new group, "Performance", with two `SwitchRow`s:

| Row | Disabled when | Disabled reason |
|-----|---------------|-----------------|
| Quiet other apps | setup not ready | "Needs one-time setup." plus a **Set up app control** button |
| Turn off animations | `WRITE_SECURE_SETTINGS` not granted | same |

Titles, summaries, the footer and the rows for results and failed apps are defined by 008
contracts/admin-home-app-control.md "Hardening page", which supersedes this group's earlier wording.

The category summary count goes from 9 to 11 flags (`AdminCategories.hardeningFlags`).

## App control status

Superseded by 008 (spec FR-018). The admin home has no App control section: app control shows
inside the status card, and results and failed apps are on Hardening › Performance, as defined in
[008 contracts/admin-home-app-control.md](../../008-design-consistency/contracts/admin-home-app-control.md).
The step names and failure texts below are still the ones used there. On the home, UNAUTHORISED
and SETUP_NEEDED read "App control needs setup again.", and the **Set up app control** button is on
Hardening.

`<step>` is one of: turning on wireless debugging, connecting, reading apps, closing apps,
restricting apps, releasing apps, turning off wireless debugging.

| RunFailure | Text |
|------------|------|
| NO_WIFI | "Needs Wi-Fi. Will retry when Wi-Fi connects." |
| NETWORK_NOT_TRUSTED | "This Wi-Fi network isn't allowed for wireless debugging. Open Developer options › Wireless debugging on this network and allow it (tick Always allow)." |
| UNAUTHORISED / SETUP_NEEDED | "Setup needs to be done again." plus a **Set up app control** button |
| DEBUGGING_DID_NOT_START | "Wireless debugging wouldn't turn on." On Samsung, adds: "Check that Auto Blocker is off." |
| TIMEOUT / CONNECTION_LOST | "The run was interrupted. Will retry when Wi-Fi next connects." |

## "Set up app control" (reuses `SelfProvisionActivity` in app-control mode)

It has the steps Prepare, then Pair, then Connect, then Grant, then Done. Prepare, Pair and
Connect are the same screens as 003, and the status bar shows "Step N of 4".
- **Prepare**: turn on Developer options and Wireless debugging; tick "Always allow on this
  network" when asked.
- **Grant**: runs `GRANT_SECURE_SETTINGS`, then Bastion sets the authorisation timeout to never
  (shown as one line: "Bastion turns off the 7-day debugging authorisation timeout so it doesn't
  need setting up again.").
- **Done**: Bastion turns Wireless debugging back to how it was before Prepare.
- During each step: `Progress(label)`, with the button disabled, until the step ends. A failure
  shows the plain-words text and a Retry from that step.

## Remove device owner (existing 004 action)

- While restrictions are owed, it shows "Restoring apps…" with a spinner for up to 60 s.
- Then it puts the authorisation timeout back, deletes the key and gives up device owner.
- If anything is still owed, it shows the app list before finishing.

## Kiosk screen

Nothing is drawn by this feature while the kiosk app is in front (FR-018).
