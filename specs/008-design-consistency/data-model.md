# Data Model: Design Consistency

Everything here lives in memory. Nothing is stored or exported, and the config file format does not
change.

## MotionPreference (`ui/theme/Motion.kt`)

| Field | Type | Rule |
|-------|------|------|
| `animationsOn` | Boolean | `false` only when `Settings.Global.ANIMATOR_DURATION_SCALE` parses to `0`; missing or unparsable counts as `true` |

- `MotionPreference.from(scale: String?): Boolean` is pure and tested.
- `rememberAnimationsEnabled(): Boolean` is Compose state, kept current by a `ContentObserver` that is
  registered while the composable is on screen (research R1).

## RunProgress (`appcontrol/RunProgress.kt`)

| Field | Type | Rule |
|-------|------|------|
| `kind` | `RunKind` | QUIET or RESTORE |
| `step` | `RunStep` | the step being run |
| `position` | Int? | 1-based index of `step` in the kind's step list; null when `step` is not in the list |
| `total` | Int | 7 for QUIET, 4 for RESTORE (research R3) |
| `fraction` | Float? | `position / total`; null when `position` is null |

Step lists:
- QUIET: TURNING_ON_DEBUGGING, CONNECTING, READING_APPS, CLOSING, RESTRICTING, RELEASING,
  TURNING_OFF_DEBUGGING.
- RESTORE: TURNING_ON_DEBUGGING, CONNECTING, RELEASING, TURNING_OFF_DEBUGGING.

Within one run, `position` never goes down.

## HomeAppControl (`ui/admin/HomeAppControl.kt`)

What the status card shows for app control. It is a pure function of the existing `RunPhase`,
`AppControlStatus`, kiosk `active`, setup readiness and hardening config.

| Variant | When | Card shows |
|---------|------|------------|
| `None` | idle, no failure, nothing owed while kiosk is off, setup fine or not needed | nothing |
| `Running(progress: RunProgress)` | `RunPhase.Running` | progress line and still bar |
| `Waiting(kind)` | `RunPhase.Waiting` | status line |
| `Warning(text, opens = HARDENING)` | in priority order: failure, then owed > 0 while kiosk is off, then setup needed with "Quiet other apps" on | one warning row |

Only one variant is shown at a time, with priority Running, then Waiting, then Warning, then None.
The texts come from `AppControlText` (006 contracts/admin-ui.md tables).

## ProgressForm (`ui/components/Busy.kt`)

| Form | Used for | Animations on | Animations off |
|------|----------|---------------|----------------|
| `Steps(position, total, label)` | known steps or percent | still bar plus position text | the same |
| `Busy(label)` | unknown length | moving indicator plus label | still hourglass plus label |

The full list of places that use each form is in contracts/progress-indicators.md.
