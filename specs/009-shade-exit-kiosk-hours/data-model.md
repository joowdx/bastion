# Data Model: Notification-Shade Exit and Kiosk Hours

## KioskConfig (existing, `config/KioskConfig.kt`): two new fields

| Field | Type | Default | Exported key | Rule |
|-------|------|---------|--------------|------|
| `shadeExit` | Boolean | `false` | `shade_exit` | FR-001 |
| `kioskHours` | `KioskHours` | `KioskHours()` | `kiosk_hours.*` (below) | FR-011–FR-013 |

A missing key on import means the default, the same as for `appearance` in 005. Older files import
unchanged.

## KioskHours (new, `schedule/KioskHours.kt`)

| Field | Type | Default | Exported key | Validation |
|-------|------|---------|--------------|------------|
| `enabled` | Boolean | `false` | `kiosk_hours.enabled` | — |
| `start` | Int, minutes after midnight | `480` (08:00) | `kiosk_hours.start` as `HH:MM` | 0–1439 |
| `end` | Int, minutes after midnight | `1080` (18:00) | `kiosk_hours.end` as `HH:MM` | 0–1439, ≠ `start` (FR-013) |
| `days` | `Set<DayOfWeek>` | Mon–Fri | `kiosk_hours.days` as `mon,tue,…` | not empty (FR-013) |

- `end < start` means the window crosses midnight and ends on the next day (FR-012). The window
  belongs to the day it starts on: for 22:00–06:00 on Friday only, kiosk runs from Friday 22:00 to
  Saturday 06:00.
- `isValid()` checks the rules above whether or not `enabled` is set, so a stored schedule is
  always valid. The Startup page won't save an invalid schedule, on or off. On import, an invalid
  schedule is a decode error, like any other bad value.
- Times are local wall-clock times in the device's current time zone (FR-021).

## ScheduleState (new, in the existing `KioskConfigStore` state, not exported)

| Field | Type | Meaning |
|-------|------|---------|
| `hold` | `ScheduleHold?` | A manual action that overrides the schedule (FR-017) |
| `skipped` | `SkippedStart?` | The last scheduled start that couldn't happen (FR-019) |

`ScheduleHold(active: Boolean, until: Long)`:
- `active` is the state the admin chose by hand.
- `until` is the epoch time of the next scheduled change. Once `now ≥ until`, the hold is void and
  gets cleared. While it is valid, editing the hours moves `until` to the next change of the new
  hours.
- It is written only when kiosk hours are on and the manual action goes against the schedule: a
  stop inside the window, or a start outside it. A manual action that agrees with the schedule
  writes no hold.
- Importing a configuration never starts or stops kiosk by itself (`KioskSchedule.keepingState`):
  if the new hours want the other state now, a hold keeps the current one. It replaces any earlier
  hold, which was a choice against the old hours.

`SkippedStart(at: Long, problems: List<StartProblem>)`:
- Written when a scheduled start returns problems.
- Cleared by the next successful start, by any manual start, or when kiosk hours are turned off.

## ScheduleCalc (new, pure, `schedule/ScheduleCalc.kt`)

Inputs are `KioskHours` and a `ZonedDateTime`. Outputs:
- `inWindow(hours, now)`: Boolean.
- `nextChange(hours, now)`: a `Change(at: ZonedDateTime, toActive: Boolean)`, or null when the
  schedule is off.

Daylight saving follows `java.time` rules. A start time that doesn't exist that day (a spring
gap) moves forward by the gap. A repeated time (an autumn overlap) uses the earlier offset.

## ScheduleDecider (new, pure)

`desired(hours, hold, now)`:
- returns `hold.active` while a hold is valid;
- otherwise returns `inWindow`;
- returns null when kiosk hours are off, meaning the schedule has no say.

Callers compare the desired state with the stored `active` and start or stop through
`KioskController` only when they differ.

## BootDecider (existing): one new input

`decide(..., scheduled: Boolean?)`:
- When `scheduled` is non-null, which means kiosk hours are on, it replaces `bootBehavior`'s
  wish (FR-018).
- `START_KIOSK`, `STAY_OFF` and `OPEN_ADMIN` keep their meaning.
- A scheduled start that isn't startable records a `SkippedStart` and stays off. It doesn't open
  the admin screen: the device is in normal mode outside kiosk and needs no rescue.

## OnDeviceExits (new, pure, `exit/OnDeviceExits.kt`)

`available(comboOn, shadeExitOn, shadeUsable)`: the set of exits from `{COMBO, SHADE}`.
- `shadeUsable` is false when:
  - Bastion's notifications are blocked;
  - its exit channel is off;
  - Knox `hideSystemBars` hides the status bar.
- Single-app start needs a non-empty set (FR-008). `StartProblem.COMBO_SERVICE_OFF` is renamed
  `NO_DEVICE_EXIT`, and its text names both choices.
- `comboOn` is false after Android unbinds the key-combo service, until it connects again, even if
  Accessibility settings still list it.
- `KioskHomeActivity.onSingleAppResume` shows the lost-exit fallback only when the set is empty
  (FR-009). The message says which exit isn't working, or that none is turned on, and names the
  corner taps on that screen. It clears by itself when the set is no longer empty.
- `KioskReturn` doesn't bring the pinned app forward when the set is empty.

## PolicyPlan (existing): changes in `KioskPlanner.features` / `plan`

| Config while active | Lock task features |
|---------------------|--------------------|
| `shadeExit = false` | Unchanged: `SYSTEM_INFO` if the status bar is effective, otherwise `NONE` |
| `shadeExit = true` | `SYSTEM_INFO + NOTIFICATIONS + HOME` |

- `HOME` is required because the platform rejects `NOTIFICATIONS` without it (research R1).
- Quick settings stay off under lock task with any features (research R1).
- `statusBarDisabled` is unchanged because it has no effect during lock task (research R1).
- Plans for kiosk off are unchanged.
- If gate G3 fails, `PolicyPlan` gets `keepStatusBarVisible = shadeExit` for `Immersive.kt`
  (research R2).
