# Feature Specification: Notification-Shade Exit and Kiosk Hours

**Feature Branch**: `009-shade-exit-kiosk-hours`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "Add another exit. The physical button exit might wear the buttons on
devices used actively in both normal mode and kiosk mode. Options 1 (exit from the notification
shade) and 2 (kiosk hours)."

## Overview

Today the only on-device way out of single-app kiosk mode is the exit key combo: hold Volume Up and
Volume Down for 3 seconds. Tapping the top-left corner 5 times works only on Bastion's own screens,
so it can't be used while a pinned app covers the screen. The adb recovery broadcast needs a
computer.

On a device that switches between normal use and kiosk use several times a day, the owner wants a
way out that doesn't use the hardware keys. This feature adds two:

1. **Exit from the notification shade**: Bastion keeps an "Exit kiosk" notification in the shade
   while kiosk mode is on. Tapping it opens the admin PIN prompt.
2. **Kiosk hours**: kiosk mode turns itself on and off at set times on set days, so the daily
   switch needs no input at all.

Neither replaces the existing exits. The PIN rules, the key combo, corner taps and adb recovery are
unchanged.

The owner's tablet (Galaxy Tab A11, SM-X133) has no NFC hardware, so an NFC admin tag is out of
scope.

## Clarifications

### Session 2026-12-07

- Q: Which extra exits? → A: The notification-shade exit and kiosk hours. NFC is dropped because
  the test tablet has none.
- Q: Does the shade exit count as the on-device exit that single-app mode needs before it can start
  (001 FR-008a)? → A: Yes (assumed). Either the key combo or the shade exit is enough. This is what
  lets an owner stop relying on the buttons.
- Q: What happens to a manual start or stop during kiosk hours? → A: (assumed) A manual action
  holds until the next scheduled change, then the schedule takes over again.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Exit from the notification shade (Priority: P1)

The owner turns on **Exit from the notification shade**. While kiosk mode is on, they swipe down
from the top of the screen, tap Bastion's "Exit kiosk" notification, enter the PIN and reach the
admin screen. They never touch a hardware key.

**Why this priority**: This is the exit the owner asked for. It works over any app, including a
pinned app in single-app mode, and it needs no schedule.

**Independent Test**: Turn the setting on, start single-app kiosk with a pinned app in front, and
reach the admin screen using only the shade, the notification and the PIN.

**Acceptance Scenarios**:

1. **Given** the setting is on and single-app kiosk is running with the pinned app in front,
   **When** the user swipes down from the top edge, **Then** the notification shade opens and
   shows Bastion's "Exit kiosk" notification.
2. **Given** the shade is open, **When** the user taps "Exit kiosk", **Then** the shade closes and
   the admin PIN prompt appears over the kiosk app.
3. **Given** the PIN prompt opened from the notification, **When** the user enters the right PIN,
   **Then** the admin screen opens, the same as through the key combo.
4. **Given** the PIN prompt opened from the notification, **When** the user enters a wrong PIN or
   goes back, **Then** kiosk mode stays on and the wrong-PIN limits of 001 FR-009 apply.
5. **Given** the shade is open during kiosk, **When** the user taps another app's notification,
   **Then** no app outside the kiosk opens.
6. **Given** the shade is open during kiosk, **When** the user tries to open quick settings,
   **Then** quick settings stay unavailable.
7. **Given** the setting is on, **When** the user tries to swipe the "Exit kiosk" notification
   away, **Then** it stays.
8. **Given** the setting is off, **When** kiosk mode runs, **Then** the shade behaves exactly as it
   does today and no "Exit kiosk" notification is shown.

---

### User Story 2 - Start single-app kiosk without the key combo (Priority: P1)

An owner who has turned on the shade exit can start single-app kiosk mode even if the exit key
combo service isn't turned on.

**Why this priority**: Without this, single-app mode still forces the owner to set up the key
combo, and the shade exit adds nothing for the case the owner raised.

**Independent Test**: With the key combo service off and the shade exit on, start single-app kiosk.
It starts, and the setup list doesn't ask for the key combo.

**Acceptance Scenarios**:

1. **Given** single-app mode, the key combo service off and the shade exit on, **When** the owner
   taps Start kiosk, **Then** kiosk mode starts.
2. **Given** single-app mode with both the key combo service and the shade exit off, **When** the
   owner opens the admin screen, **Then** the setup list asks for one of the two, naming both, and
   Start kiosk stays unavailable as today.
3. **Given** single-app kiosk is running with only the shade exit available, **When** the shade
   exit stops working (for example, Bastion's notifications are blocked), **Then** Bastion brings
   its own screen forward with a message saying how to get to the admin PIN. This matches what
   001 FR-008b does when the key combo stops.

---

### User Story 3 - Kiosk hours (Priority: P2)

The owner sets kiosk hours, for example weekdays 08:00–18:00. Kiosk mode turns on by itself at 08:00
and off at 18:00 on those days. Outside those hours the device is a normal tablet.

**Why this priority**: It removes the daily routine switches entirely. It depends on nothing in
US1, but it is a larger change and less urgent than having a button-free exit.

**Independent Test**: Set hours that start and end a few minutes from now. Watch kiosk mode turn on
and off at those times with no input.

**Acceptance Scenarios**:

1. **Given** kiosk hours are on for today from 08:00 to 18:00 and kiosk mode is off, **When** the
   device clock reaches 08:00, **Then** kiosk mode starts within 1 minute.
2. **Given** kiosk mode is on during kiosk hours, **When** the clock reaches 18:00, **Then** kiosk
   mode stops within 1 minute, without a PIN, and the device returns to its normal home screen.
3. **Given** kiosk hours cross midnight (22:00–06:00), **When** the clock reaches each end, **Then**
   kiosk mode starts and stops at the right times, and the stop happens on the following day.
4. **Given** a day not selected for kiosk hours, **When** that day passes, **Then** kiosk mode is
   not started by the schedule.
5. **Given** kiosk mode is about to start on schedule, **When** it is 1 minute before the start,
   **Then** Bastion shows a notification saying kiosk mode starts in 1 minute.
6. **Given** the admin stops kiosk mode by hand during kiosk hours, **When** the rest of that window
   passes, **Then** kiosk mode stays off until the next scheduled start.
7. **Given** the admin starts kiosk mode by hand outside kiosk hours, **When** time passes, **Then**
   kiosk mode stays on until the next scheduled stop, or until the admin stops it.
8. **Given** the device was off or restarting at a scheduled start or stop, **When** it boots,
   **Then** kiosk mode matches the schedule for the current time, unless a manual action from
   scenario 6 or 7 still holds.
9. **Given** kiosk hours are on, **When** the owner opens the admin screen, **Then** it shows
   whether kiosk hours are on and when the next scheduled change is.
10. **Given** a scheduled start, **When** kiosk mode can't start (for example, the PIN isn't set or
    the pinned app is missing), **Then** kiosk mode stays off, no lockout happens, and the admin
    screen says why the scheduled start was skipped.

---

### Edge Cases

- **Full screen is on.** The status bar is hidden. A swipe from the top edge must still open the
  shade while the shade exit is on. If a configuration makes that impossible, the admin screen says
  so next to the setting and doesn't count the shade exit as an available exit.
- **The status bar is set off.** Turning on the shade exit needs the shade to be reachable. The
  admin screen explains that turning on the shade exit lets the shade open during kiosk.
- **Bastion's notifications are blocked or the channel is turned off.** Bastion is device owner and
  turns its own notification permission back on where the platform allows. Otherwise it treats the
  shade exit as unavailable (US2 scenario 3).
- **Notifications from other apps.** They appear in the shade during kiosk mode, which is a privacy
  trade-off the admin screen states. Lock task mode still stops them from opening apps outside the
  kiosk.
- **The time changes.** A manual clock change, a time zone change, or daylight saving time moves
  kiosk hours with the device's local time. A change that jumps over a start or stop applies the
  state the schedule gives for the new time.
- **Start and end are the same time.** The schedule can't be saved with a zero-length window.
- **Kiosk hours are on and boot behaviour is set.** While kiosk hours are on, the schedule decides
  the state after boot (US3 scenario 8). Boot behaviour applies again when kiosk hours are off. The
  Startup page says so.
- **A scheduled stop while the admin screen is open during kiosk.** Kiosk mode stops. The admin
  screen stays open, matching how Stop kiosk behaves today.
- **Someone is using the device in normal mode at a scheduled start.** They get the 1-minute warning
  (US3 scenario 5), then kiosk mode starts. Their apps are left as Android leaves them on kiosk
  start.
- **Quiet other apps (006) is on.** A scheduled start or stop triggers quiet and restore runs the
  same way a manual one does.
- **Export and import.** Both settings and the kiosk hours are exported and imported with the rest
  of the configuration. Manual-override state isn't exported.

## Requirements *(mandatory)*

### Functional Requirements

#### Notification-shade exit

- **FR-001**: Admins MUST be able to turn **Exit from the notification shade** on or off. It is off
  by default.
- **FR-002**: While kiosk mode is on and the setting is on, Bastion MUST show an ongoing "Exit
  kiosk" notification that the user can't dismiss. Tapping it MUST open the admin PIN prompt.
- **FR-003**: While kiosk mode is on and the setting is on, the notification shade MUST open with a
  swipe down from the top edge in single-app and multi-app mode, with or without full screen.
- **FR-004**: The PIN prompt opened from the notification MUST behave like the one opened by the key
  combo: the same PIN check, the same wrong-PIN limits (001 FR-009), and the same admin screen.
- **FR-005**: Opening the shade during kiosk mode MUST NOT let the user open any app outside the
  kiosk, open quick settings, or reach the home screen or recent apps.
- **FR-006**: When the setting is off, kiosk mode MUST behave exactly as before this feature.
- **FR-007**: The setting MUST state, where it is turned on, that notifications from other apps
  become visible in the shade during kiosk mode.
- **FR-008**: Single-app kiosk mode MUST be allowed to start when either the exit key combo or the
  shade exit is available. This extends 001 FR-008a. The setup list MUST name both choices when
  neither is available.
- **FR-009**: If the shade exit is the only on-device exit and it stops working during single-app
  kiosk mode, Bastion MUST bring its own screen forward with a message that says how to reach the
  admin PIN. This extends 001 FR-008b.
- **FR-010**: When kiosk mode stops by any route, the "Exit kiosk" notification MUST be removed and
  the shade MUST return to its normal behaviour.

#### Kiosk hours

- **FR-011**: Admins MUST be able to turn kiosk hours on or off. They are off by default.
- **FR-012**: Admins MUST be able to set one start time, one end time and the days of the week they
  apply to. An end time earlier than the start time means the window ends the next day.
- **FR-013**: A schedule with no selected days, or with the same start and end time, MUST NOT be
  saved.
- **FR-014**: At each scheduled start, Bastion MUST start kiosk mode within 1 minute, through the
  same path as a manual start, with the same checks.
- **FR-015**: At each scheduled end, Bastion MUST stop kiosk mode within 1 minute, without a PIN,
  through the same path as a manual stop.
- **FR-016**: Bastion MUST show a notification 1 minute before a scheduled start, while the device
  is in normal mode.
- **FR-017**: A manual start or stop MUST hold until the next scheduled change. After that the
  schedule applies again.
- **FR-018**: After a reboot, or after the device's time or time zone changes, Bastion MUST put
  kiosk mode in the state the schedule gives for the current time, unless a manual action under
  FR-017 still holds. While kiosk hours are on, this replaces the boot behaviour setting.
- **FR-019**: If a scheduled start can't happen, kiosk mode MUST stay off and the admin screen MUST
  show why the start was skipped. A failed scheduled start MUST NOT leave the device in a state
  with no exit (constitution II).
- **FR-020**: The admin screen MUST show whether kiosk hours are on and the next scheduled change,
  with its day and time.
- **FR-021**: Kiosk hours MUST use only the device's own clock. They MUST NOT need a network
  connection or any outside service (constitution III).

#### Both

- **FR-022**: Both settings and the kiosk hours schedule MUST be included in configuration export
  and import. Manual-override state MUST NOT be exported.
- **FR-023**: The existing exits MUST keep working unchanged: the key combo, the corner taps, the
  admin PIN and adb recovery.
- **FR-024**: New screens and controls MUST follow the 005 design principles and the 008 design
  check, including how progress looks when animations are off.

### Key Entities

- **Shade exit setting**: on or off. Part of the kiosk configuration and exported.
- **Kiosk hours**: on or off, a start time, an end time and a set of weekdays. Part of the kiosk
  configuration and exported.
- **Schedule hold**: whether a manual start or stop currently overrides the schedule, and until
  which scheduled change. Stored locally and not exported.
- **Skipped start**: the time of the last scheduled start that couldn't happen, and why. Shown on
  the admin screen and not exported.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With the shade exit on, a user reaches the admin screen from single-app kiosk mode
  with a pinned app in front in under 15 seconds. They use only touch: a swipe, a tap and the PIN.
  No hardware key is pressed.
- **SC-002**: With the shade exit on, no app outside the kiosk can be opened from the notification
  shade in 20 attempts across the shade's notifications and controls.
- **SC-003**: Over 7 days of kiosk hours on the test tablet, every scheduled start and stop happens
  within 1 minute of its set time. That includes at least one reboot during kiosk hours and one
  outside them.
- **SC-004**: A device used in normal mode and kiosk mode every working day needs no hardware-key
  presses and no manual Start or Stop for the routine daily switch.
- **SC-005**: Each existing exit still works after this feature: the key combo, corner taps, PIN
  and adb recovery, each checked once with each new setting on.

## Assumptions

- Lock task mode can show the notification shade while keeping quick settings, home and recent
  apps unavailable. Tapping another app's notification then can't open an app outside the kiosk.
  The plan's research must confirm this on the test tablet, Galaxy Tab A11 (SM-X133), Android 17, One UI 9.
- With full screen on, a swipe from the top edge can still reveal the shade under lock task. If it
  can't on the test tablet, the plan must either show the status bar while the shade exit is on, or
  report the conflict on the admin screen (Edge Cases).
- Kiosk hours are one daily window applied to selected weekdays. Several windows per day and
  date-based exceptions such as holidays are out of scope.
- The 1-minute warning before a scheduled start has no "postpone" action. The admin can stop kiosk
  mode afterwards through any exit, and that holds until the next scheduled start (FR-017).
- A scheduled stop doesn't warn the user first. Leaving kiosk mode never takes anything away from
  the user.
- An NFC admin tag is out of scope because the test tablet has no NFC hardware. It can be its own
  feature later.
- The Knox options (`KnoxOptions.hideSystemBars`) aren't extended. When they hide the status bar,
  the shade exit is reported as unavailable on the admin screen. The owner has asked not to build
  on Knox.
