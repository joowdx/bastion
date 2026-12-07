# Contract: Every place Bastion shows work in progress (FR-010)

Forms (data-model.md "ProgressForm"):
- **Steps**: a still bar plus position text, the same in both motion modes.
- **Busy**: when animations are on, a moving indicator plus its label. When they are off, a still
  hourglass plus the same label.

No place may draw a moving indicator while animations are off (FR-009).

| # | Place (file) | Work | Form | Label |
|---|--------------|------|------|-------|
| 1 | Admin home status card (`AdminHome.kt`) | App control run | Steps (n of 7 or n of 4) | "Quieting apps · step n of 7" / "Restoring apps · step n of 4" |
| 2 | Stop kiosk button (`AdminHome.kt`, `DestructiveButton`) | Stop | Busy in button | "Stopping…" |
| 3 | Start kiosk button (`AdminHome.kt`, `PrimaryButton`) | Start | Busy in button | "Starting…" |
| 4 | Any other `PrimaryButton`, `TonalButton` or `DestructiveButton` with `busy` (`components/Buttons.kt`) | per caller | Busy in button | the caller's `busyLabel` |
| 5 | About › Remove device owner (`AboutPage.kt` `RestoringApps`) | Restore before removal | Busy | "Restoring apps…" |
| 6 | Updates › Check (`UpdatesPage.kt:75`) | Feed check | Busy | "Checking…" |
| 7 | Updates › Download (`UpdatesPage.kt:113`) | Download with percent | Steps (percent) | "<n>%" |
| 8 | Updates › Verify or install (`UpdatesPage.kt:115`) | No percent | Busy | the existing `update.progress` text |
| 9 | App picker (`AppPicker.kt:62`) | Loading installed apps | Busy | "Loading apps…" |
| 10 | Starting screen (`KioskHomeActivity.kt:263`) | Boot decision | Busy | "Starting…" |
| 11 | Multi-app grid (`KioskHomeActivity.kt:287`) | Loading the grid | Busy | "Loading apps…" |
| 12 | Setup flow step (`SelfProvisionActivity.kt` `Progress`) | Connect, check, provision or grant | Busy, with "Step N of M" already in the viewing area | the step's existing label |
| — | Pairing notification (`PairingNotification.kt:57`) | Pairing | drawn by the system and follows the system setting | outside Bastion's drawing |

## Busy button rules (FR-011)

- The button keeps its size and position and is disabled while busy.
- When animations are on, the label is replaced by the moving indicator, as now.
- When animations are off, the button shows the hourglass and the `busyLabel` text side by side.
- Either way, the spoken description is `busyLabel`.

## Switching (FR-009)

Every place reads `rememberAnimationsEnabled()`, so a change to the setting recomposes each
indicator into the other form. The work underneath is not restarted or interrupted.
