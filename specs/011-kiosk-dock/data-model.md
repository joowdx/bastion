# Data Model: Kiosk Dock

No stored data. One derived, pure model.

## DockModel

Built by `DockModel.of(input)` on every recomposition of the admin home.

| Field | Type | Meaning |
|-------|------|---------|
| `backShown` | Boolean | "Back to kiosk" takes half the row (true only while running and idle) |
| `backEnabled` | Boolean | Back reacts to taps (same as `backShown`) |
| `main` | `DockMain` | `START` (primary colour) or `STOP` (error colour) |
| `label` | String | "Start kiosk", "Starting…", "Stop kiosk", "Stopping…" |
| `mainEnabled` | Boolean | the main button reacts to taps |
| `mainDisabledLook` | Boolean | draw the main button disabled (start problems only, never mid-switch) |
| `fill` | `DockFill` | `None`, `Sweep`, or `Steps(fraction)` |
| `state` | String | "Kiosk off · {Kiosk summary}" / "Kiosk running · {Kiosk summary}" |
| `runLine` | String? | "Restoring apps · step 2 of 4", "Setting up app control…", "Waiting for Wi-Fi to restore apps." |
| `progressDescription` | String? | spoken with the main button while it has a fill |

### Input

`KioskDock.Input(active, switching, problems, phase, summary, text)`: the kiosk state, the
`KioskSwitch`, the live start problems, the app-control `RunPhase`, the Kiosk category summary and
`AppControlText`.

### Stage rules (first match wins)

| Condition | back | main | label | mainEnabled | fill | runLine |
|-----------|------|------|-------|-------------|------|---------|
| switching = STARTING | hidden | START | Starting… | no | Sweep | — |
| switching = STOPPING | hidden | STOP | Stopping… | no | Sweep | — |
| active (idle) | shown | STOP | Stop kiosk | yes | None | run step or waiting, if any |
| off, run Running | hidden | START | Start kiosk | problems empty | Steps(f) or Sweep | step line |
| off, run Waiting | hidden | START | Start kiosk | problems empty | None | waiting line |
| off, idle | hidden | START | Start kiosk | problems empty | None | — |

`state` uses "Kiosk running" while active or STOPPING and "Kiosk off" otherwise, which matches the
007 rule (stop writes inactive first, start writes active early).
