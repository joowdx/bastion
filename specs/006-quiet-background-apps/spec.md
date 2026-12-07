# Feature Specification: Quiet Other Apps While Kiosk Is On

**Feature Branch**: `006-quiet-background-apps`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "hide apps while kiosk is on. But, will that affect the homescreen layout?"
Revised the same day: hiding apps makes the normal home screen drop their icons, folder places and
widgets, so instead Bastion uses its own wireless-debugging connection (the one self-provisioning
already uses) to stop other apps and keep them from running in the background, without touching
the home screen.

## Clarifications

### Session 2026-12-07

- Q: Which apps are affected: every non-kiosk, non-protected app, or only apps the admin picks?
  → A: Every app that is not Bastion, not in the kiosk and not protected.
- Q: Hide apps, pause them, or stop them through Bastion's own wireless-debugging connection?
  → A: Stop them and restrict their background running through Bastion's own connection. Hiding
  loses home screen icons and widgets; pausing keeps them but doesn't stop background work.
- Q: Samsung Knox or Shizuku? → A: Neither. Bastion does it itself.
- Q: Wi-Fi pairings expire 7 days after pairing even when used. Turn off the device's adb
  authorisation timeout during setup? → A: Yes. Bastion puts the earlier value back when it gives
  up device owner.
- Q: Apps that weren't running at the sweep can still be started briefly by a broadcast or push
  message. What does "quiet" promise? → A: No other app runs background work during the session.
  Bastion sweeps again 10 minutes after kiosk starts and on every Wi-Fi reconnect.
- Q: Runs take a few seconds; how does the admin know something is happening? → A: Every run the
  admin can see (setup, and quieting or restoring while the admin screen is open) shows a
  progress indicator with the current step, and finishes with a clear result. Nothing is ever
  drawn over the kiosk app.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Other apps stop using the tablet during kiosk (Priority: P1)

The admin turns on "Quiet other apps during kiosk" and starts kiosk mode. Shortly after, Bastion
closes every app that isn't part of the kiosk and keeps them from running in the background for
as long as kiosk mode is on. They can't wake up to sync, update, check messages or run scheduled
work, so the kiosk app and Bastion have the processing power and memory to themselves. The apps
stay installed and keep their data, and their icons, folders and widgets on the normal home
screen don't move.

**Why this priority**: This is the point of the feature: background apps on low-end tablets take
processing power and memory from the kiosk app.

**Independent Test**: With the setting on and Wi-Fi connected, start kiosk mode, wait one minute
and list the running apps. Only the kiosk apps, Bastion and protected apps are running. Over the
next 30 minutes, none of the other apps starts again.

**Acceptance Scenarios**:

1. **Given** the setting is on, Wi-Fi is connected and kiosk mode is off, **When** the admin
   starts kiosk mode, **Then** the kiosk app appears as quickly as it does with the setting off,
   and within one minute every app in the quiet set is closed and restricted from background
   running.
2. **Given** the setting is off, **When** kiosk mode starts, **Then** no app is closed or
   restricted.
3. **Given** kiosk mode is on and other apps are quiet, **When** the kiosk app uses the keyboard,
   web content or system prompts, **Then** they work as they do without this feature.
4. **Given** kiosk mode is on and other apps are quiet, **When** the device reboots and kiosk mode
   resumes, **Then** the other apps are still restricted and, once Wi-Fi is connected, any that
   started during boot are closed again.

---

### User Story 2 - Everything is back to normal when kiosk stops (Priority: P1)

When kiosk mode stops, by any way out (admin screen, recovery path, a boot decision that leaves
kiosk off, turning the setting off, giving up device owner), Bastion lifts every restriction it
added. Apps run in the background again exactly as before. Apps the admin had restricted before
kiosk mode (for example in the device's battery settings) stay restricted.

**Why this priority**: Leaving apps restricted after kiosk stops would quietly break the device
(no message sync, late notifications). Principle II (No Lockout) makes undoing as important as
applying.

**Independent Test**: Restrict one app by hand in the device's battery settings, then run kiosk
with the setting on and stop it through each way out in turn. After each, every app Bastion
restricted runs in the background again, and the hand-restricted app is still restricted.

**Acceptance Scenarios**:

1. **Given** kiosk mode is on with apps quiet, **When** kiosk mode stops through any way out and
   Wi-Fi is connected, **Then** within one minute every restriction Bastion added is lifted.
2. **Given** an app was restricted before kiosk mode started, **When** kiosk mode stops, **Then**
   it is still restricted.
3. **Given** kiosk mode stopped while Wi-Fi was off, **When** Wi-Fi next connects, **Then**
   Bastion lifts the restrictions it still owes, and until then the admin screen says how many
   apps are waiting.
4. **Given** apps are restricted, **When** the admin removes Bastion as device owner, **Then**
   Bastion lifts its restrictions first, or tells the admin which apps are still restricted if it
   can't.

---

### User Story 3 - Set it up once on devices already running Bastion (Priority: P1)

New devices get everything this feature needs during self-provisioning, in the same wireless
debugging session. A device that was provisioned before this feature (like the current test
tablet) gets a one-time "Set up app control" step in the admin screen. It walks the admin
through turning on wireless debugging and entering the pairing code, the same way
self-provisioning does, then turns wireless debugging off again.

**Why this priority**: Without the one-time setup the feature can't run at all, and the only
device in use today was provisioned before it existed.

**Independent Test**: On a device provisioned with an earlier version, open the admin screen,
run "Set up app control" and confirm the setting becomes available and wireless debugging is off
afterwards. On a fresh device, self-provision and confirm no separate setup step is asked for.

**Acceptance Scenarios**:

1. **Given** a device self-provisioned with this version, **When** provisioning finishes, **Then**
   the setting is available with no further setup.
2. **Given** a device provisioned before this version, **When** the admin opens the setting,
   **Then** it says one-time setup is needed and offers "Set up app control".
3. **Given** the admin completes "Set up app control", **When** it finishes, **Then** the setting
   is available and wireless debugging is back to how it was before setup.
4. **Given** setup was never done, **When** kiosk mode starts, **Then** kiosk mode works normally
   and nothing is closed or restricted.
5. **Given** the admin starts "Set up app control", **When** each step is running (turning on
   wireless debugging, connecting, pairing, checking access), **Then** a progress indicator and
   the step's name are shown, the setup action can't be started twice, and the screen ends with
   a success or a plain-words failure that says what to try next.

---

### User Story 4 - See what it did (Priority: P2)

The admin screen shows the state of the feature: whether setup is done, when Bastion last quieted
or restored apps, how many apps it closed and restricted, how many restrictions it still owes, and
any app it couldn't handle.

**Why this priority**: The work happens in the background after kiosk starts, so without a status
line the admin can't tell whether it ran.

**Independent Test**: Run kiosk with the setting on, open the admin screen and compare the counts
with the device's list of running and restricted apps.

**Acceptance Scenarios**:

1. **Given** kiosk mode is on and the last run succeeded, **When** the admin opens the admin
   screen, **Then** it shows the time and the number of apps closed and restricted.
2. **Given** the last run failed (for example no Wi-Fi), **When** the admin opens the admin
   screen, **Then** it says so in plain words and says what will make it retry.
3. **Given** the admin stops kiosk mode and stays on the admin screen, **When** restoring is in
   progress, **Then** the status shows a progress indicator with "Restoring apps…" and updates
   to the result when it finishes, without the admin leaving or refreshing the screen.
4. **Given** a quieting or restoring run is in progress, **When** the admin opens the admin
   screen, **Then** the status shows it as in progress, not as the previous result.

---

### User Story 5 - Turn off animations during kiosk (Priority: P3)

A second setting, "Turn off animations during kiosk", removes window and transition animations
while kiosk mode is on and puts the previous animation settings back when it stops. Low-end
tablets feel noticeably faster without them.

**Why this priority**: A cheap speed-up that comes with the same one-time setup, but not needed
for the main goal.

**Independent Test**: Turn the setting on, start kiosk, switch screens in the kiosk app and see
no animations. Stop kiosk and confirm the device's animation settings match what they were.

**Acceptance Scenarios**:

1. **Given** the setting is on and setup is done, **When** kiosk mode starts, **Then** animations
   are off.
2. **Given** animations were at custom values before kiosk, **When** kiosk mode stops, **Then**
   those custom values are back.

---

### Edge Cases

- **No Wi-Fi when kiosk starts**: kiosk mode starts normally. Bastion quiets apps when Wi-Fi next
  connects while kiosk is still on.
- **Wireless debugging was already on**: Bastion leaves it on afterwards; it only turns off what
  it turned on.
- **Pairing no longer accepted** (for example after the device's debugging authorisations were
  revoked): the run fails, the status says setup is needed again, and kiosk mode is unaffected.
- **App installed during kiosk**: it is quieted on the next run (next kiosk start, next Wi-Fi
  connection during kiosk, or next reboot into kiosk).
- **App added to the kiosk list during kiosk**: its restriction is lifted on the next run, before
  it is launched if possible. It can be opened right away regardless, since restriction only
  affects background running.
- **App removed from the kiosk list during kiosk**: it is quieted on the next run.
- **Setting turned off during kiosk**: restrictions are lifted on the next run.
- **Bastion stops or crashes mid-run**: the record of what it restricted survives, so the next run
  finishes or undoes it.
- **One app fails**: Bastion records it, carries on with the rest and never blocks kiosk mode.
- **Someone tries to use the debugging window**: the window is open only for the seconds a run
  takes, and a connection still needs the device's existing pairing.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Bastion MUST offer a hardening setting "Quiet other apps during kiosk", off by
  default.
- **FR-002**: The quiet set MUST be every installed app that is not Bastion, not in the kiosk and
  not protected.
- **FR-003**: Bastion MUST never close or restrict itself, a kiosk app or a protected app.
  Protected apps are those the device or the kiosk apps need: system interface and settings,
  keyboards and other input methods, the web content component, Google Play services and its
  framework, phone and emergency services, the normal home screen app, and any app Android marks
  as required.
- **FR-004**: When the setting is on and kiosk mode starts, Bastion MUST close every running app
  in the quiet set and restrict every app in the quiet set from running in the background.
- **FR-005**: Quieting MUST NOT hide, disable, pause or uninstall apps, and MUST NOT change their
  data, their icons, folders and widgets on the normal home screen, or default-app choices.
- **FR-006**: Bastion MUST keep a record, on the device, of exactly which restrictions it added,
  and MUST lift only those. Restrictions that existed before stay as they were.
- **FR-007**: Every way out of kiosk mode MUST lead to Bastion lifting the restrictions it added.
  If it can't right away, it MUST retry each time Wi-Fi connects or Bastion starts, until the
  record is empty.
- **FR-008**: Starting and stopping kiosk mode MUST NOT wait for quieting or restoring. Both run
  after the kiosk change, and a failure MUST NOT affect kiosk mode.
- **FR-009**: Bastion MUST do this work through the device's own wireless debugging service, using
  the pairing made at self-provisioning or at "Set up app control". It MUST connect only to the
  device itself, MUST run only a fixed list of commands needed for this feature, and MUST NOT run
  anything else.
- **FR-010**: Bastion MUST turn wireless debugging on only for the run, turn it off again within
  60 seconds, and leave it as it found it if it was already on.
- **FR-011**: Self-provisioning MUST complete this feature's one-time setup in its existing
  session. Devices provisioned earlier MUST be able to complete it from the admin screen with
  "Set up app control". Setup MUST turn off the device's adb authorisation timeout so the pairing
  doesn't expire, MUST say so on screen, and Bastion MUST put the earlier value back when it gives
  up device owner.
- **FR-012**: When setup isn't done, the settings MUST show as unavailable with a short
  explanation and the setup action.
- **FR-013**: Kiosk app list changes, the setting being turned off, and newly installed apps MUST
  be reflected on the next run without restarting kiosk mode.
- **FR-014**: The admin screen MUST show the status described in User Story 4.
- **FR-015**: Bastion MUST offer a second setting "Turn off animations during kiosk", off by
  default, that turns animations off while kiosk mode is on and restores the previous values when
  it stops.
- **FR-016**: Both settings MUST be included in config export and import. The restriction record
  and pairing MUST NOT be exported.
- **FR-017**: A failure for one app MUST NOT stop the run for the others.
- **FR-018**: While a run is in progress and the admin screen or setup step is showing, Bastion
  MUST show a progress indicator with the current step ("Setting up…", "Quieting apps…",
  "Restoring apps…"), keep the screen responsive, prevent starting the same run twice, and
  replace the indicator with the result when the run ends. A run in progress MUST NOT draw
  anything over the kiosk app, and MUST NOT block the admin from stopping kiosk mode.

### Key Entities

- **Quiet setting** and **animation setting**: on/off hardening options, exported with the config.
- **Restriction record**: the apps Bastion restricted and the device's earlier animation values.
  Kept on the device, survives reboots, emptied once everything is restored, never exported.
- **App control setup**: whether Bastion has the one-time permissions and pairing it needs.
  Device-local, never exported.
- **Run status**: time, counts and failures of the last quiet or restore run, shown to the admin.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With Wi-Fi connected, within 1 minute of kiosk mode starting, no app outside the
  kiosk, Bastion and protected apps is running, and during a 30-minute session none runs
  background work (scheduled jobs, alarms, background services); any app started briefly by a
  system message is closed again at the next sweep (10 minutes after start, or Wi-Fi reconnect).
- **SC-002**: Kiosk mode starts no more than 0.5 seconds slower with the setting on than off.
- **SC-003**: After 10 kiosk start/stop cycles, including a reboot during kiosk, the normal home
  screen looks identical to before: same icons, folders and widgets in the same places.
- **SC-004**: With Wi-Fi connected, within 1 minute of kiosk mode stopping, 100% of the
  restrictions Bastion added are lifted, and none that existed before is lifted.
- **SC-005**: Wireless debugging is never left on by Bastion for more than 60 seconds.
- **SC-006**: An admin can complete "Set up app control" on an already-provisioned device in under
  3 minutes.

## Assumptions

- Bastion is device owner and was installed with a release that includes this feature.
- The device has Wi-Fi when the quiet and restore runs happen; wireless debugging needs it.
- The pairing made at self-provisioning or setup stays valid until debugging authorisations are
  revoked or the device is reset, because setup turns off the 7-day authorisation timeout
  (research R2). Side effect, accepted: computers authorised over USB also stop expiring.
- Bastion can turn wireless debugging on and off by itself once the one-time setup grants it
  permission to change system settings (research R1). Gated on quickstart §0 on the tablet.
- Restricting background running doesn't stop an app from being opened, so if a restriction is
  left behind (no Wi-Fi), apps still open normally; only their background work waits.
- This needs a constitution amendment: principle III currently allows the wireless-debugging
  connection only during self-provisioning. The amendment must keep it loopback-only and limited
  to a fixed command list. It is a prerequisite for planning.
- Samsung Knox and third-party tools like Shizuku are out of scope.
