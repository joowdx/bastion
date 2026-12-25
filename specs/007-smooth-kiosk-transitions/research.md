# Research: Smooth Kiosk Start and Stop

Sources: the current start/stop code (`KioskController`, `PlanApplier`, `DpmKioskPolicy`,
`KioskHomeActivity`, `AdminActivity`, `PinActivity`, `ComboKeyService`) and AOSP `main`
`services/core/java/com/android/server/wm/LockTaskController.java`, `Task.java`,
`ActivityTaskSupervisor.java` (read 2026-12-07). The lock task code paths quoted below date from
Android 9's `LockTaskController` refactor, but behavior on the target tablet is confirmed by gate
G1 in quickstart.md before tasks are generated.

## R1. Why Start and Stop freeze

**Finding**: `AdminActivity` calls `controller.start()`/`stop()` in `lifecycleScope.launch`, which
runs on the main thread. `KioskController` never changes dispatcher, so every policy call in
`PlanApplier.apply` and every Knox call runs on the UI thread. The slowest part is
`setAppPermissionsGranted`. For each kiosk app it reads the package's permissions, then makes one
`setPermissionGrantState` binder call per dangerous permission (43ebfb3). Start also has to
launch the next screen. Stop releases the same permissions.

**Decision**: `KioskController` runs the whole switch on a background dispatcher. The UI thread
only does its own steps: showing progress, leaving lock task (R2), and finishing or keeping the
screen. The existing mutex still serialises switches.

**Rationale**: DPM and Knox calls are binder calls and safe from any thread. Moving them off the
main thread removes the freeze without dropping or reordering any policy. On start, permissions
must still be granted before the pinned app opens (no prompts, 43ebfb3), so the apply order is
kept.

**Alternatives considered**: applying only the fast policies before showing kiosk content and the
rest afterwards was rejected: the pinned app would start before its permissions are granted.
Making the permission grants cheaper was left for later, since the freeze goes away either way. It
is done now: a permission that already has the planned state is skipped.

## R2. Why the admin screen vanishes on Stop

**Finding** (AOSP):
- `updateLockTaskPackages`: when the allowlist changes, each locked task that loses
  authorisation is removed from the locked list *and* `performClearTaskForReuse` finishes its
  activities.
- `stop()` sets the allowlist to empty. Every locked task loses authorisation, including the
  admin task, which Android added to the locked list when it opened during the session
  (`ActivityTaskSupervisor.realStartActivityLocked` auto-locks allowlisted tasks started while
  `LOCK_TASK_MODE_LOCKED`). So Android finishes the admin screen. f1cbbb4 then reopens it, which
  is the vanish-and-reappear the user sees.
- `clearLockedTask(task)` (the path behind `Activity.stopLockTask()`): if `task` is the
  **root** (first) locked task, every other locked task is cleared, but the root itself only
  leaves the list and keeps its activities. If `task` is not the root, it is cleared.
- Removing a task whose activities have all finished also calls `clearLockedTask`
  (`Task.removeIfPossible`). So finishing the root task clears all the others too.

**Decision**: stop in a fixed order (contracts/kiosk-switch.md):
1. **Cut the kiosk apps**: set the allowlist to Bastion alone. Android closes the pinned app or
   grid apps underneath the admin screen. Bastion's own task stays locked.
2. **Leave lock task from the admin's own task**: `stopLockTask()` from the activity on screen.
   That task is then the only locked task, so it is the root, and Android keeps it. The activity
   is looked up when the step runs, not captured when Stop is tapped, so a rotation during the
   stop still leaves from the live instance.
3. **Apply the rest of the kiosk-off plan** with nothing locked: empty allowlist, features,
   status bar, restrictions, camera, permissions, stay-on, persistent home, Knox.

Step 2 only works if exactly one Bastion task is locked and it is the one showing the admin
screen. R3 makes that true.

**Rationale**: these are the only two platform paths that end lock task without clearing the task
on screen: being the last locked task, or being the root. Step 1 removes the kiosk apps the
supported way. Step 2 leaves through the supported `Activity.stopLockTask()`, with no hidden API.

**Alternatives considered**:
- **Keep the order and reopen faster** (today): it still closes and reopens, which fails FR-001.
- **Cover the switch with an overlay**: rejected. Constitution I bans screen overlays, and the
  accessibility service may only read keys.
- **Have the kiosk home leave lock task**: when it is the root (multi-app, single-app fallback),
  Android clears the admin task.

## R3. Keeping the admin screen in the kiosk home's task during a session

**Finding**: during a session the PIN screen opens with `FLAG_ACTIVITY_NEW_TASK` into the
`com.bastion.kiosk.admin` task affinity. It opens from `KioskHomeActivity` corner taps, the
fallback screen, or `ComboKeyService`. `AdminActivity` is `singleTask` with the same affinity.
So the locked list looks like this:

| Mode | Locked list | Admin task position |
|------|-------------|---------------------|
| Single-app | [pinned app, admin task] | Root after step 1 cuts the pinned app. Works. |
| Multi-app | [kiosk home, grid apps…, admin task] | Not root after step 1. Fails. |
| Single-app fallback screen | [kiosk home, admin task] | Not root after step 1. Fails. |

**Decision**: while kiosk is on, open the PIN and admin screens inside the kiosk home's own task,
so Bastion holds a single locked task.
- **Session entries**: two subclasses, `SessionPinActivity` and `SessionAdminActivity`. Each
  reuses its parent's UI and actions. Both are declared with the package's default task affinity
  (the kiosk home's) and the standard launch mode. A `NEW_TASK` start from `ComboKeyService`, or
  a start from the kiosk home, therefore joins the kiosk home's task. The kiosk home itself does
  not resume, so the pinned app is not relaunched.
- **Who opens them**: corner taps, the fallback screen and the exit combo open
  `SessionPinActivity`. On unlock it opens `SessionAdminActivity`. When the session admin needs
  the PIN again, it reopens `SessionPinActivity`. The launcher admin entry and the combo-lost path
  stay as they are.
- **Returning to kiosk** (`KioskReturn`): Back to kiosk, and Back or Cancel on the session PIN,
  must not reveal the kiosk home. In single-app the kiosk home would treat that as the pinned app
  ending and run its relaunch path, which drops lock task from a non-root task. So in single-app,
  when the fallback screen isn't showing and an on-device exit is left (009 FR-009), the session
  screen first brings the pinned app's existing task forward. It does this with the app's launch
  intent and `NEW_TASK`, without touching lock task. Then it finishes, together with a session admin
  under it (the exit combo can open the PIN over one). In every other case it opens
  the kiosk home before it finishes, and the grid or fallback screen resumes. Finishing alone isn't
  enough: the PIN can be on top of the session admin or its file picker, or in a task of its own.
  With kiosk off, when a session admin left open after Stop asks for the PIN again (001 FR-017),
  the pinned app is never brought forward: the kiosk home forwards Home.

After Stop, the session admin stays on top of the kiosk home. When it is closed, the kiosk home
resumes, sees kiosk off, and forwards Home as today.

**Rationale**: this is the smallest change that makes R2's step 2 safe in every mode. It needs no
new permission and no hidden API.

**Open (gate G1)**: whether the kiosk home task accepts these activities when the kiosk home was
started as HOME at boot (home activity type), not by `KioskHomeActivity.open`. If G1 shows
Android puts them in a separate task, the fallback is G1-F in quickstart.md.

**Alternatives considered**:
- **Share one affinity between all Bastion activities**: mixes the HOME activity and the launcher
  admin in one task, and changes the off-kiosk admin. Riskier than one session entry.
- **Draw the admin UI inside `KioskHomeActivity`**: duplicates navigation and lifecycle code.

## R4. Why the normal launcher flashes on Stop

**Finding**: after Android finishes the admin task (R2), the persistent HOME is still Bastion,
because `setPersistentHome(false)` runs last. So `KioskHomeActivity` resumes, sees kiosk off, and
calls `forwardHome`. It skips the forward only if `AdminActivity.reopenedAfterStop()` is true,
and that flag is set only *after* `controller.stop()` returns. Until then, or after its 3-second
window, the previous launcher opens and shows before the admin screen comes back.

**Decision**: with R2 and R3, the kiosk home is never resumed during a stop. The admin stays on
top of it in the same task, and the pinned app closes underneath. Remove `reopenedAt`,
`reopenedAfterStop()` and the reopen in `AdminActivity.stop()`, so no timing window remains
(FR-011).

**Alternatives considered**: a stored "stopping" flag checked by `forwardHome` was rejected. It
hides the flash but keeps the vanish, and R2 makes it unnecessary.

## R5. One switch at a time, with visible progress

**Decision**: `KioskController` exposes `switching: StateFlow<KioskSwitch>` (Idle, Starting,
Stopping; data-model.md).
- `start()` and `stop()` return at once, with no effect, if another start or stop is already
  running. The check is on the switch state, not a queue. A running `reapply()` or file-picker
  update still holds the existing mutex, and the switch waits for it as today. This covers
  FR-005.
- The admin home shows a progress indicator on the tapped button and disables Start, Stop and
  Back to kiosk while the switch state isn't Idle (contracts/admin-ui.md). This covers FR-004.

**Rationale**: queued taps would run a stop straight after a start. Dropping them matches what
the admin means.

## R6. Start order

**Decision**: keep today's order but run it off the main thread:
1. Apply the kiosk-on plan, with the allowlist first.
2. Open the kiosk home.
3. Finish the admin screen.

The user reports the handoff itself looks fine. Only the freeze (R1) changes. SC-004's 2-second
budget is checked in quickstart.md with logged timings.

## R7. Other stop paths (FR-013)

- **Boot "open admin"**: lock task never survives a reboot, so nothing is locked when
  `handleBootIfNeeded` stops. The same stop runs: step 1 has nothing to cut and step 2 is
  skipped when lock task isn't active. Then the admin opens as today.
- **Remove device owner**: refused while kiosk is on (`UpdatePolicy.mayRemoveOwner`), so its
  `stop()` runs with nothing locked. Same result.
- **Recovery broadcast** (`RecoveryReceiver`): out of scope (spec Assumptions). It stops with no
  leave action, so it may still close the admin screen before reopening it, as today.
- **Stop with no activity to leave from**: the controller is given no leave step. It then applies
  the full off plan as today, so kiosk always ends (FR-012, no lockout).

## R8. Coordination with 006 (quiet other apps)

006 is planned and tasked but not started. Both features change `KioskController`,
`AdminActivity` and `AdminHome`.
- **006 T031** (start adds no wait) and **R7** (stop only schedules) hold under 007: the
  scheduling collector watches stored state, which the switch still writes first.
- **006's animation settings** are applied in `applyPlan`, so they move off the main thread with
  everything else. Animations are turned back on in step 3 of stop, after the admin screen is
  settled, so the stop itself isn't drawn with a sudden change in animation speed.
- **006 T036** (`removeDeviceOwner` waits for restore) is unaffected: kiosk is already off.
- **006 T039** adds an app-control status card to `AdminHome`. The 007 button states sit in the
  same file, a different block.

**Decision**: build 007 first. It is smaller, it reshapes `KioskController.start/stop/applyPlan`
which 006 builds on, and its gate G1 is independent of 006's gate §0. 006 tasks that touch
`KioskController` apply to the new switch structure. See the 006 plan note.

## R9. Verification without direct installs

Per the owner's rules, nothing is installed straight onto the tablet and no device settings are
changed. On-device checks use a release build delivered through Bastion's own update path
(004), the system screen recorder, and logcat. The switch logs each step with elapsed time under
tag `Bastion.Switch` (quickstart.md).
