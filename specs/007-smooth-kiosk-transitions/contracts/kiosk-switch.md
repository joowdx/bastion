# Contract: Kiosk Switch (`KioskController`)

The internal contract between the screens and `KioskController` for starting and stopping kiosk.
`KioskPolicy` stays the only DPM seam (constitution IV). `stopLockTask()` is an `Activity` call,
not a DPM call, so the screen passes it in as an action.

## API

```kotlin
val switching: StateFlow<KioskSwitch>              // data-model.md

suspend fun start(): List<StartProblem>?          // null = nothing done (busy or not saved); empty = kiosk now on
suspend fun stop(leaveLockTask: (suspend () -> Unit)? = null): Boolean   // false = busy, nothing done
```

## start()

1. If `switching` isn't `IDLE`: return `null` at once and do nothing. The caller is already
   showing progress. `null` also means the new state couldn't be saved (step 3.1). Then
   `switching` is `IDLE` again, and the caller says that kiosk didn't start.
2. `switching = STARTING`. Check problems as today. If there are any: return them, and go back to
   `IDLE`.
3. On a background dispatcher, under the existing mutex:
   1. `store.setActive(true)`. If that can't be saved: return `null` with no policy changed.
   2. Apply the kiosk-on plan in today's `PlanApplier` order (allowlist first), then Knox.
4. On the main thread: `AdminSession.lock()`, then `KioskHomeActivity.open(context)`. An unlock from
   before kiosk never carries into it, whatever started kiosk (001 FR-017).
5. `switching = IDLE`, in a `finally` block. Return `emptyList()`.

The caller finishes the admin screen only after `start()` returns empty (as today).

## stop(leaveLockTask)

1. If `switching` isn't `IDLE`: return `false` at once. Otherwise it returns `true` when done.
2. `switching = STOPPING`. Under the mutex:
   1. `store.setActive(false)` first, so 006's scheduling collector and HOME see kiosk off. If that
      can't be saved, kiosk is off in memory and the stop goes on (constitution II).
   2. `StopSequence.steps(lockTaskActive, hasLeaveAction = leaveLockTask != null)` gives the steps.
   3. Run each step in order:
      - `CUT_KIOSK_APPS`: `policy.setLockTaskPackages(listOf(self))`. Runs on a background
        dispatcher and returns after Android has updated its locked list.
      - `LEAVE_LOCK_TASK`: `withContext(Main) { leaveLockTask() }`.
      - `APPLY_OFF_PLAN`: the full off plan through `PlanApplier`, then Knox, on a background
        dispatcher.
3. `switching = IDLE`, in a `finally` block.

**Failure rule**: if a step throws, the stop goes straight on to `APPLY_OFF_PLAN` and still
finishes (FR-012). If `LEAVE_LOCK_TASK` throws, the empty allowlist in `APPLY_OFF_PLAN` still ends
lock task, as today. The admin screen may then close, but it is never left half-locked.

## Callers

| Caller | Leave action |
|--------|--------------|
| Session admin (`SessionAdminActivity`), Stop kiosk | `{ (SessionAdminActivity.onScreen() ?: error(...)).stopLockTask() }`, resolved when the step runs |
| Launcher admin entry (`AdminActivity`), Stop kiosk | none; it isn't in the kiosk home's task, so it isn't the root locked task |
| Scheduled stop (009 kiosk hours) | the same as Stop kiosk while the session admin is on screen; otherwise none |
| Boot decision (`handleBootIfNeeded`) | none; lock task isn't active after boot |
| `removeDeviceOwner()` | none; refused while kiosk is on |
| Recovery broadcast (`RecoveryReceiver`) | none; out of scope (spec Assumptions) |

Rules:
- A leave action is passed only while the session admin is on screen, because only it is guaranteed to be in the
  single locked Bastion task (research R3).
- The leave action looks up the activity on screen when `LEAVE_LOCK_TASK` runs. It never
  captures an activity instance: a rotation during the stop would destroy that instance, the
  call would not end lock task from the live screen, and the off plan's empty allowlist would
  then clear the admin task (FR-001).

## Threading

- The switch body runs under `NonCancellable`. Closing or finishing the calling screen never
  cancels a half-applied switch.
- The main thread runs only `LEAVE_LOCK_TASK`, the screens' own UI updates, and
  `startActivity` for the kiosk home.
- Every `KioskPolicy` and `KnoxPolicy` call runs on a background dispatcher.

## Logging

Each step logs `Bastion.Switch: <step> <ms>`, the elapsed time since the call. Step names:
- Start: `on-plan`, `open-home`, `done`.
- Stop: `cut-apps`, `leave`, `off-plan`, `done`.
- A dropped call logs `busy`.

No device data is logged. quickstart.md uses these timings.
