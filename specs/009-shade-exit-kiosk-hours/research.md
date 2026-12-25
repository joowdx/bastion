# Research: Notification-Shade Exit and Kiosk Hours

Sources:
- AOSP `frameworks/base` main, read 2026-12-07. Paths are relative to
  `cs.android.com/android/platform/superproject/main/+/main:frameworks/base/`.
- developer.android.com, linked below.

One UI can change SystemUI, so anything about the UI is gated on the device in quickstart §0.

## R1. Showing the shade under lock task

- **Decision**: While kiosk is active and `shadeExit` is on, set the lock task features to
  `SYSTEM_INFO | NOTIFICATIONS | HOME`. Otherwise leave them unchanged.
- **Why HOME**:
  - `DevicePolicyManagerService.setLockTaskFeatures()` throws "Cannot use
    LOCK_TASK_FEATURE_NOTIFICATIONS without LOCK_TASK_FEATURE_HOME".
  - Home then goes through `PhoneWindowManager.launchHomeFromHotKey()` to the persistent preferred
    HOME, which is Bastion's `KioskHomeActivity`. Bastion is allowlisted, so the start passes
    `LockTaskController.getLockTaskAuth()`.
  - In single-app mode, `KioskHomeActivity` (singleTask) gets the intent and relaunches the pinned
    app, so Home keeps the user in the kiosk.
  - Without exit records, a Home press within 5 s of a launch would count as a failure in
    `RelaunchTracker`. So `onNewIntent` with `CATEGORY_HOME` marks the next resume as a Home press,
    which doesn't count.
- **What the shade allows**:
  - `LockTaskController.getStatusBarDisableFlags()` starts from the full disable masks and clears
    only the flags of enabled features. `NOTIFICATIONS` clears `DISABLE2_NOTIFICATION_SHADE`, and
    no feature clears `DISABLE2_QUICK_SETTINGS`, so quick settings stay off (FR-005). The
    `DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS` javadoc says the same.
  - Tapping a notification whose PendingIntent starts a non-allowlisted app is refused in
    `ActivityStarter` with `START_RETURN_LOCK_TASK_MODE_VIOLATION`. In LOCKED mode no toast is
    shown.
  - The dedicated-devices guide (Table 2) agrees:
    https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode
- **`setStatusBarDisabled`**: it has no effect during lock task. DPMS lifts it when lock task
  starts and puts it back on exit (`notifyLockTaskModeChanged`). The plan's
  `statusBarDisabled = true` stays as it is, and the shade exit doesn't touch it.
- **Device gates**: quickstart G1 (shade opens, quick settings blocked), G2 (other notifications
  blocked) and G5 (Home stays in the kiosk). Whether the shade collapses after a refused tap isn't
  confirmed, and it doesn't matter for safety.
- **Alternatives rejected**:
  - An overlay or edge-swipe accessibility gesture: constitution I forbids overlays, and the
    accessibility exception covers only key events.
  - Knox: the owner asked not to build on Knox.

## R2. Full screen and the shade

- **Finding**: lock task only sets StatusBarManager disable flags; it doesn't touch immersive mode.
  With `NOTIFICATIONS`, nothing in the framework stops a swipe from revealing the transient bars and
  opening the shade. The gesture itself is SystemUI's, which One UI may change. UNCONFIRMED.
- **Decision**: gate G3.
  - If the shade opens with full screen on, keep full screen as it is.
  - If not, `KioskPlanner` drops immersive hiding of the status bar while `shadeExit` is on. The
    navigation bar stays hidden. `Immersive.kt` then shows the status bar, and the Display page says
    so.
  - The fallback is decided from G3 on the first shade-exit release, before the rest of US1.

## R3. Bastion's own notification permission

- **Decision**: if `POST_NOTIFICATIONS` isn't granted, grant it to Bastion with
  `setPermissionGrantState(admin, self, POST_NOTIFICATIONS, GRANTED)`, through `KioskPolicy`. Do this
  when the shade exit is turned on, at every start, and at boot before the exit check.
- **Source**: `DevicePolicyManagerService.setPermissionGrantState()` / `canGrantPermission()`. Any
  runtime permission outside `SENSOR_PERMISSIONS` can be granted, and no rule stops the admin from
  targeting itself. The manifest already declares `POST_NOTIFICATIONS`.
- **What it can't fix**: if the user turns the `kiosk_exit` channel off (importance NONE), Bastion
  can't turn it back on. `OnDeviceExits` treats that as unusable (FR-009). The check uses
  `NotificationManager.areNotificationsEnabled()` and the channel's importance.

## R4. A notification that can't be dismissed

- **Finding**: since Android 14, notifications with `FLAG_ONGOING_EVENT` can be dismissed, except
  for enterprise-exempt apps. An active device owner keeps `FLAG_NO_DISMISS`
  (`NotificationManagerService.canBeNonDismissible()` / `isEnterpriseExempted()`).
  https://developer.android.com/about/versions/14/behavior-changes-all
- **Decision**: `setOngoing(true)` on the `kiosk_exit` notification. Gate G4 checks it on One UI.
- If Bastion stops being device owner, kiosk can't run, so the case doesn't arise.

## R5. Firing kiosk hours on time

- **Decision**: `AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, …)` with a `PendingIntent` to a
  new `ScheduleReceiver`. It is backed by `USE_EXACT_ALARM`.
  - `USE_EXACT_ALARM` is `protectionLevel="normal"` and granted at install
    (`AlarmManagerService.hasUseExactAlarmInternal()`).
  - The alarm-clock/calendar limit on it is Play policy. Bastion is published on GitHub releases,
    not Play.
- **Why not the others**:
  - `SCHEDULE_EXACT_ALARM` is denied by default for target 33+ and needs the admin to open a
    settings screen. There's no device-owner exemption (`isExemptFromExactAlarmPermissionNoLock()`).
  - `setAlarmClock` would show an alarm icon and Bastion's schedule as the user's "next alarm" in
    the clock and lock screen.
  - `setWindow` without a power allowlist stretches windows to at least 10 min
    (`getMinimumAllowedWindow()`), which breaks FR-014's 1 min.
- **Doze**: allow-while-idle alarms fire on time, within the 72-per-hour quota. Bastion sets at
  most 3 a day: the warning, the start and the stop.
- **Alternatives rejected**: WorkManager or JobScheduler give no exact timing (constitution VI).
  `MANAGE_DEVICE_POLICY_APP_EXEMPTIONS` is internal or role-only.

## R6. Starting kiosk from an alarm

- **Finding**: a device owner is exempt from background activity start limits
  (`BackgroundActivityStartController`, `BAL_ALLOW_ALLOWLISTED_COMPONENT`), and so is the HOME app.
  `ScheduleReceiver` can call `KioskController.start()`, which opens `KioskHomeActivity`, using
  `goAsync()` and the app scope.
  https://developer.android.com/guide/components/activities/background-starts
- The `kiosk_exit` notification's content intent is started by a user tap, so the Android 15+
  creator opt-in doesn't apply.
- **Decision**: no new permission beyond `USE_EXACT_ALARM`.

## R7. Reboots and clock changes

- **Findings**:
  - `BOOT_COMPLETED`, `TIME_SET` and `TIMEZONE_CHANGED` are on the implicit-broadcast exception
    list: https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions
  - Alarms are cleared at reboot.
  - On `TIME_SET` the system re-evaluates RTC alarms, but they keep their UTC instant.
  - On a time zone change the UTC instant stays, but local wall-clock times move.
- **Decision**: one `reconcile()` entry point. It:
  - computes the desired state (data-model `ScheduleDecider`);
  - starts or stops kiosk if needed;
  - schedules the next change and the warning. The next change is set before the start or stop, so
    a crash during the switch still leaves an alarm.
- **When it runs**:
  - at boot, from `handleBootIfNeeded`, which replaces `BootDecider`'s wish while hours are on;
  - each time Bastion's process starts, once this boot's decision is made (`AppStart`): a stop time
    that passed while the process was dead is caught up. A start already skipped in this window is
    not tried again;
  - on `TIME_SET` and `TIMEZONE_CHANGED`;
  - on `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. Android sends it only when exact
    alarms are allowed again. Taking them away cancels the alarms without a broadcast, and the next
    process start sets them again;
  - on `MY_PACKAGE_REPLACED`;
  - on every alarm;
  - whenever the kiosk hours config changes;
  - after every manual start or stop, which writes or clears the hold first.
- Because `reconcile()` recomputes from the clock rather than trusting the alarm, a late or
  duplicate alarm is harmless.
- While kiosk hours are on, the boot decision itself runs inside `reconcile()`, under its mutex, so
  boot and the config collector can't both start kiosk.
- If a scheduled start finds another switch running (`start()` returns `null`, as it also
  does when the state can't be saved), reconcile sets a RETRY alarm 30 s out instead of dropping the change.

## R8. Hold semantics (FR-017)

- **Decision**:
  - `KioskController.start`/`stop` take a `source` of MANUAL, SCHEDULE or BOOT. Only MANUAL
    writes or clears a hold.
  - Other routes into stop (adb recovery, `onDisabled`, the session admin) count as MANUAL.
  - The hold's `until` is `ScheduleCalc.nextChange(now).at` for the hours as they are now: an edit
    during a valid hold moves it. An expired hold is dropped first, never moved.
  - A hold that can't be written (full storage) stays in memory until a later write works, so no
    reconcile undoes the manual switch while Bastion's process lives (001 research R10).
  - A scheduled stop keeps an open admin screen open, like Stop kiosk on that screen.
- **Rationale**: the owner who stops kiosk at 10:00 on a workday expects it not to come back until
  tomorrow's start.

## R9. No-device-exit start problem (FR-008, FR-009)

- **Decision**:
  - Rename `StartProblem.COMBO_SERVICE_OFF` to `NO_DEVICE_EXIT`. `OnDeviceExits.available()` must
    be non-empty for single-app mode.
  - `ComboKeyService.onUnbind` and `KioskHomeActivity.onSingleAppResume` show the lost-exit
    fallback only when `available()` is empty, and `KioskReturn` goes to it instead of the pinned
    app. The service connecting again, or notifications being unblocked, clears it.
  - A `NotificationManager` channel or permission change during kiosk is caught at the next
    resume of `KioskHomeActivity`, and also by a check on `ACTION_APP_BLOCK_STATE_CHANGED` and
    `ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED`. Both are delivered to manifest receivers of
    the affected app.
