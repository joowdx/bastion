# Contract: Admin home and category pages

Every v0.5.0 control maps to exactly one place below (FR-002, FR-013, SC-001). "Home" is the
admin home; every other place is one tap from it.

On a phone the main action sits in a bar pinned to the bottom of the admin home, so it's in the
lower half whatever the status card holds (FR-005, SC-006). In two-pane mode the bar spans only
the home pane.

## Admin home

| Area | Content | Shown when |
|------|---------|------------|
| Viewing area | `RookMark` and "Bastion"; status line "Kiosk on" or "Kiosk off" | Always |
| Primary card | Not-device-owner guidance (computer route, "Set up without a computer") | Not device owner |
| Primary card | Status card: state, mode, app(s); problems and chosen apps that aren't installed as warning rows, each opening its category | Device owner |
| Primary card | Setup checklist (PIN set, exit combo service) | Device owner and an item not done |
| Main action (bottom bar) | Start kiosk (filled) | Kiosk off |
| Main action (bottom bar) | Stop kiosk (filled, error tone; the screen's one filled action, not "destructive" per FR-010) and Back to kiosk (tonal) | Kiosk on and unlocked |
| Category list | One grouped container with a row per visible `AdminCategory`: icon, title, summary, update marker | Always |

## Category pages

| Category | Groups → rows (v0.5.0 source) |
|----------|-------------------------------|
| Kiosk | **Mode**: Single app or Multi-app (radio rows; switching to Single app asks first when it drops apps from the list) · **Apps**: chosen app(s) row, opening the app picker, with "(not installed)" after a missing app · **Exit**: Admin PIN (Set PIN or Change, opening the set-PIN dialog; Change asks for the current PIN first), Exit key combo (on/off status, opens Accessibility settings; single-app mode only; "Stop kiosk to change this" instead of the button while kiosk runs) (`SettingsScreen` Mode, `AppPicker`, `SetupChecklist`) |
| Display | **Bastion appearance**: System, Light or Dark (radio rows, new) · **Kiosk display**: Full screen (switch), Status bar (switch; disabled while Full screen is on) (`SettingsScreen` Display) |
| Startup | **After a reboot**: the three boot behaviours (radio rows) (`SettingsScreen` After a reboot) |
| Hardening | **Device**, **Inputs** and **Apps** groups splitting the nine hardening switches; explanations under each group (`HardeningSection`) |
| Backup & transfer | **Configuration file**: Export configuration (asks for the PIN when one is set), Import configuration; import preview in a bottom dialog, then the current PIN if the file replaces it (`TransferSection`) |
| Updates | **This version**: version row · **Updates**: Check for updates, update available card with notes and Install, error and retry rows (`UpdateSection`) |
| Samsung Knox | **Licence**: key entry and status · **Options**: four Knox switches (`KnoxSection`) |
| About | **Bastion**: version, Open-source licences · last item: Remove Bastion as device owner (error colour, confirms with PIN as today) (`UpdateSection` About) |

In v0.5.0 the setup checklist was always on screen, and it held the only "Change PIN" button. Now
the checklist shows on the home only while an item is not done, so the PIN and exit-combo controls
live permanently in Kiosk → Exit, with unchanged behaviour. Checklist rows open Kiosk → Exit or the
app picker.

## Navigation rules

| Event | Result |
|-------|--------|
| Tap a category row | `selected = category` (one pane: the page replaces the home; two panes: the right pane shows it) |
| Back or the title bar's back button on a category page (one pane) | `selected = null` |
| Back on the home | v0.5.0 behaviour (the activity handles it) |
| Back to kiosk, Stop kiosk, session lock, `onStop` | Same as v0.5.0; `selected` is reset to `null`. The session also locks on an open screen, and when the admin leaves it, with kiosk on or off (001 FR-017) |
| Rotation or pane-count change | `selected` and open dialogs are kept |
| Window ≥ 840 dp wide | Two panes; if `selected == null`, the first visible category is shown on the right but not "entered" (back still leaves the admin) |
| A warning row on the status card | Opens the category that fixes it (no app chosen → Kiosk) |
