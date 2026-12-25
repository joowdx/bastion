# Data Model: Smooth Kiosk Start and Stop

Nothing new is stored. Both types below live in memory only and are never exported.

## KioskSwitch

Which switch is running. `KioskController` exposes it as `switching: StateFlow<KioskSwitch>`.

| Value | Meaning |
|-------|---------|
| `IDLE` | No start or stop in progress |
| `STARTING` | `start()` is running: checks, then the kiosk-on plan |
| `STOPPING` | `stop()` is running its steps (contracts/kiosk-switch.md) |

Transitions:

```text
IDLE --start(), no problems--> STARTING --done or failed--> IDLE
IDLE --start(), problems-----> STARTING -> IDLE (returns the problems, as today)
IDLE --stop()----------------> STOPPING --done or failed--> IDLE
STARTING|STOPPING --start()/stop()--> unchanged (call returns at once, no effect: start() null, stop() false)
```

Rules:
- The state always returns to `IDLE`, even when a policy call throws (FR-012).
- `reapply()`, `allowFilePicker()` and the boot decision don't change it. They still take the
  existing mutex, so a switch waits for one that is running.

## StopStep

The ordered steps of a stop, from a pure planner (`StopSequence`), so the order is JVM-tested
(constitution V).

| Step | When included | Effect |
|------|---------------|--------|
| `CUT_KIOSK_APPS` | Kiosk was active and lock task is active | Allowlist = Bastion only; Android closes kiosk-app tasks |
| `LEAVE_LOCK_TASK` | A leave action was supplied and lock task is active | The session admin on screen at that moment calls `stopLockTask()` on the main thread |
| `APPLY_OFF_PLAN` | Always | `PlanApplier.apply(offPlan)` + Knox, exactly as today |

Inputs: `lockTaskActive: Boolean`, `hasLeaveAction: Boolean`. Output: the list of steps, always
ending in `APPLY_OFF_PLAN`.
