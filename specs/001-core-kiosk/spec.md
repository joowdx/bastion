# Feature Specification: Core Kiosk Mode

**Feature Branch**: `001-core-kiosk`
**Created**: 2026-12-06
**Status**: Draft
**Input**: User description: "An app that can turn any mobile or tablet to kiosk mode. This can
enable app full screen, status bar enable disable, etc. Rebooting defaults back to kiosk mode or
whatever is its previous state (configurable)."

## Clarifications

### Session 2026-12-06

- Q: How does the admin reach the PIN prompt while the pinned app fills the screen? → A: Hold
  Volume Up and Volume Down together for 3 seconds, over any app. A key-reading accessibility
  service is used only for this, never to block anything.
- Q: Which hardening beyond lock task mode goes into v1? → A: Block safe-mode boot, block
  factory reset from Settings, keep the screen on, lock volume, block USB file transfer, block
  app installs and uninstalls, disable the camera, block Wi-Fi and Bluetooth changes. Each one
  is an admin toggle.
- Q: What happens when the pinned app crashes or is closed? → A: Relaunch it automatically;
  after 3 failed launches within one minute, show the locked fallback screen.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Lock the device to one app (Priority: P1)

A device admin (shop owner, IT person) installs Bastion on a phone or tablet, makes it the device
owner once, picks one installed app, sets an admin PIN and starts kiosk mode. The device now shows
only that app. People using the device cannot leave it, open other apps, pull down
notifications or reach settings. The admin can leave kiosk mode at any time with the PIN.

**Why this priority**: this is the core promise of the product. On its own it already serves the
most common kiosk use: a single app on a counter, wall or stand.

**Independent Test**: on a provisioned device, choose an app, set a PIN, start kiosk mode, try
every normal way to leave the app (home, back, recents, notification shade, power menu), then
exit with the PIN.

**Acceptance Scenarios**:

1. **Given** Bastion is device owner and an admin PIN is set, **When** the admin picks an app and
   starts kiosk mode, **Then** that app opens full screen and is the only app reachable.
2. **Given** kiosk mode is running, **When** a user presses home, back or recents, or swipes
   from a screen edge, **Then** the device stays in the pinned app.
3. **Given** kiosk mode is running, **When** the admin holds Volume Up and Volume Down together
   for 3 seconds and enters the correct PIN, **Then** the admin screen opens with kiosk mode still
   running; choosing "Stop kiosk" there ends kiosk mode and returns the device to normal use.
4. **Given** kiosk mode is running, **When** someone enters a wrong PIN 5 times in a row,
   **Then** further attempts are blocked for an increasing wait time and the device stays locked.
5. **Given** Bastion is not device owner, **When** the admin opens Bastion, **Then** it shows
   that kiosk mode is unavailable and shows the setup steps instead of a start button.
6. **Given** single-app kiosk mode is running, **When** the pinned app crashes or closes,
   **Then** Bastion reopens it within 3 seconds.

---

### User Story 2 - Choose what happens after a reboot (Priority: P1)

The admin chooses what the device does when it restarts: always come back in kiosk mode, come
back in whatever state it was in before the restart, or never start kiosk mode on its own.

**Why this priority**: kiosks are rebooted by power cuts, updates and curious users. A kiosk that
falls out of kiosk mode on reboot is not a kiosk. It was named explicitly in the request.

**Independent Test**: for each of the three boot settings, set kiosk on or off, reboot the
device, and check the state after boot.

**Acceptance Scenarios**:

1. **Given** boot setting is "Always kiosk" and kiosk mode was off, **When** the device
   reboots, **Then** kiosk mode starts automatically after boot.
2. **Given** boot setting is "Restore previous state" and kiosk mode was on, **When** the
   device reboots, **Then** kiosk mode starts automatically with the same app(s) and display
   settings.
3. **Given** boot setting is "Restore previous state" and kiosk mode was off, **When** the
   device reboots, **Then** the device starts in normal use.
4. **Given** boot setting is "Off", **When** the device reboots, **Then** the device starts in
   normal use whatever the previous state was.
5. **Given** kiosk mode is set to start at boot, **When** the device finishes booting,
   **Then** no other app's screen is reachable before kiosk mode is in place.

---

### User Story 3 - Control full screen and the status bar (Priority: P2)

The admin decides how much system interface stays visible during kiosk mode: full screen (no
status bar and no navigation bar), or with the status bar shown for time, battery and network
but with nothing in it usable (no notification shade, no quick settings). These settings can be
changed from the admin screen and apply right away.

**Why this priority**: named in the request, and it decides whether a kiosk looks like a product
or like a phone. The device is already locked without it.

**Independent Test**: start kiosk mode with each display setting and check what system UI is
visible and what reacts to touch.

**Acceptance Scenarios**:

1. **Given** "Full screen" is on, **When** kiosk mode runs, **Then** Bastion's own screens show
   no status or navigation bar; for a pinned third-party app the status bar is blank and the
   home and recents buttons are gone (bars fully hidden for any app only on Samsung devices with
   Knox, see User Story 5).
2. **Given** "Full screen" is off and "Status bar" is on, **When** kiosk mode runs, **Then** the
   status bar shows time, battery and network, and pulling it down does nothing.
3. **Given** "Status bar" is off, **When** kiosk mode runs, **Then** the status bar is hidden
   or blank and cannot be pulled down.
4. **Given** kiosk mode is running, **When** the admin changes a display setting and saves it,
   **Then** the change applies without restarting kiosk mode.

---

### User Story 4 - Allow a set of apps (Priority: P2)

Instead of one app, the admin picks several apps. During kiosk mode the device shows Bastion's
own home screen with only those apps on it. Users can switch between allowed apps and nothing
else.

**Why this priority**: common for shared tablets (for example a browser, a calculator and a
payment app) but less common than the single-app case.

**Independent Test**: choose three apps, start kiosk mode, open each from the kiosk home screen,
and confirm no other app or system screen can be reached.

**Acceptance Scenarios**:

1. **Given** multi-app mode with apps A, B and C, **When** kiosk mode starts, **Then** the
   kiosk home screen shows exactly A, B and C.
2. **Given** a user is in app A, **When** they press home, **Then** they return to the kiosk
   home screen, not to the normal launcher.
3. **Given** a user is in app A, **When** app A tries to open an app that is not allowed,
   **Then** the other app does not open.

---

### User Story 5 - Samsung Knox extras (Priority: P3)

On a Samsung device, the admin enters a Knox license key once. Bastion then adds controls that
plain Android cannot provide: the status and navigation bars are hidden for any app in full
screen, split screen and pop-up windows are blocked, edge panels and the recent-apps manager
are blocked, and turning the device off from the power menu can be blocked. Holding the volume
keys can also be picked up through Knox as an extra exit path.

**Why this priority**: valuable on Samsung fleets, but the kiosk is already complete on any
Android device without it.

**Independent Test**: on a Samsung device with a valid key, enable each Knox control and check
it; on a non-Samsung device or a build without the Knox SDK, confirm the Knox section and every Knox mention are hidden and nothing
else changes.

**Acceptance Scenarios**:

1. **Given** a Samsung device and a valid license key, **When** the admin activates it,
   **Then** Bastion shows Knox as active and its controls become available.
2. **Given** Knox is active and full screen is on, **When** a third-party app is pinned,
   **Then** neither the status bar nor the navigation bar is visible.
3. **Given** Knox is active and "Block power off" is on, **When** a user opens the power menu
   or holds the power key, **Then** the device cannot be turned off from it.
4. **Given** a non-Samsung device, or a Samsung device without a valid key, **When** the admin
   opens settings, **Then** Knox controls are shown as unavailable with the reason, and every
   other feature works the same.
5. **Given** Knox is active, **When** kiosk mode ends, **Then** every Knox control Bastion
   turned on is turned off again.

---

### Edge Cases

- The pinned app is uninstalled or disabled, or fails to launch 3 times within one minute:
  Bastion shows its own locked screen saying the app is unavailable, with the admin exit still
  reachable. It never drops to the normal launcher.
- The key-combo accessibility service is turned off (for example by an OS update): Bastion's
  kiosk home and fallback screens still accept the combo and the corner gesture, and Bastion
  brings its own screen forward so the admin can exit.
- The volume lock is on: the exit key combo still works, because keys are read before the
  volume change is refused.
- Every app in the multi-app list is removed: same locked fallback screen, with Try again
  loading the list again.
- The admin forgets the PIN: recovery over a USB debugging connection (documented in the
  quickstart) clears kiosk mode and the PIN without wiping the device.
- Bastion stops being device owner (removed with an adb command): kiosk mode ends, Bastion shows
  that kiosk mode is unavailable, and boot never tries to start it.
- Kiosk mode is set to start at boot but no app is configured: kiosk does not start, and
  Bastion's admin screen opens instead.
- An incoming phone call during kiosk mode: not handled in this feature. The call screen is
  blocked unless the dialer is in the allowed list (documented limit).
- A system update reboots the device: treated like any other reboot.
- The Knox license expires or cannot be revalidated: Knox controls switch off and Bastion falls
  back to standard Android behavior, without leaving kiosk mode.
- Activating the Knox license needs a network connection; with none, activation fails with a
  clear message and can be retried.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Bastion MUST detect whether it is the device owner and show either the kiosk
  controls or the provisioning steps.
- **FR-002**: Bastion MUST show the exact provisioning command and a reminder that the device
  must have no accounts on it, when it is not device owner.
- **FR-003**: Admins MUST be able to choose one of two kiosk modes: single app or multiple
  apps.
- **FR-004**: Admins MUST be able to pick the app(s) from a list of launchable apps installed
  on the device, showing each app's name and icon.
- **FR-005**: Admins MUST set an admin PIN of 4 to 8 digits before kiosk mode can start for the
  first time.
- **FR-006**: While kiosk mode runs, Bastion MUST keep users out of every app not on the allowed
  list and out of system settings, the notification shade, recents and the power menu.
- **FR-007**: In multi-app mode, Bastion MUST act as the home screen and show only the allowed
  apps.
- **FR-008**: Admins MUST be able to open the PIN prompt by holding Volume Up and Volume Down
  together for 3 seconds, whichever app is on screen. On Bastion's own kiosk home and fallback
  screens, 5 taps within 3 seconds in the top-left corner MUST also open it. The corner is the
  physical top left, also in right-to-left languages.
- **FR-008a**: Bastion MUST NOT let single-app kiosk mode start until the key-combo service is
  enabled, and MUST guide the admin to enable it once during setup.
- **FR-008b**: If the key-combo service stops running during kiosk mode, Bastion MUST bring its
  own fallback screen forward so the corner gesture is reachable.
- **FR-009**: After 5 wrong PIN entries in a row, Bastion MUST block PIN entry for 30 seconds,
  doubling with each further failed round, up to 15 minutes. If the count can't be saved (a full
  disk), a correct PIN MUST still open the admin and a wrong one MUST still count.
- **FR-010**: Admins MUST be able to set the boot behavior to "Always kiosk", "Restore previous
  state" or "Off". The default is "Restore previous state".
- **FR-011**: Bastion MUST record whether kiosk mode is on, every time it starts or stops, so
  "Restore previous state" uses the last state before power was lost.
- **FR-012**: On boot, Bastion MUST apply the boot behavior before the user can reach any other
  app.
- **FR-012a**: When Bastion itself is updated while kiosk mode is on, it MUST return to kiosk
  mode without anyone pressing HOME.
- **FR-013**: Admins MUST be able to turn full screen on or off for kiosk mode.
- **FR-014**: Admins MUST be able to turn the status bar on or off for kiosk mode. When on, it
  shows information only and cannot be expanded.
- **FR-015**: Changes to display settings MUST apply to a running kiosk session within 2
  seconds of saving.
- **FR-016**: If the configured app cannot be launched, Bastion MUST show a locked fallback
  screen with the admin exit available. The fallback MUST clear by itself, while it is in front,
  once its cause is gone: the app can be opened, another app is pinned, or an on-device exit works
  again.
- **FR-016a**: In single-app mode, when the pinned app crashes or closes, Bastion MUST relaunch
  it within 3 seconds; after 3 failed launches within one minute it MUST show the fallback
  screen (FR-016) with a Retry action. That one clears only by Retry or by pinning another app. On Android 11+ with exit records readable (granted over
  adb at setup), only a crash counts as a failure; any other close (for example Back on the
  app's first screen) is relaunched without counting. Otherwise a launch failed when the app
  closes less than 5 seconds after Bastion started it.
- **FR-016b**: Admins MUST be able to turn each of these hardening controls on or off; each
  applies only while kiosk mode runs unless noted:
  - block safe-mode boot (default on, applies at all times while Bastion is device owner);
  - block factory reset from Settings (default on; recovery-mode reset stays possible);
  - keep the screen on while charging (default on);
  - lock volume at its current level (default off);
  - block USB file transfer (default off);
  - block installing and uninstalling apps (default off);
  - disable the camera (default off);
  - block Wi-Fi and Bluetooth setting changes (default off).
- **FR-016c**: Turning kiosk mode off MUST lift every hardening control that applies only
  during kiosk mode.
- **FR-017**: Once a PIN is set, the admin screen MUST be reachable only through it, with kiosk
  mode on or off. It MUST ask for it again after the admin leaves Bastion, and after 5 minutes
  without a touch, also while it is open. Coming back from a system screen Bastion itself opened
  (file picker, Settings) isn't leaving. Setting the first PIN keeps the open screen open.
- **FR-018**: Bastion MUST support recovery over a USB debugging connection that ends kiosk
  mode and clears the PIN without a factory reset.
- **FR-019**: All settings MUST be stored on the device and survive reboots and app updates.
- **FR-020**: On Samsung devices, admins MUST be able to enter and activate a Knox license key;
  Bastion MUST show whether Knox is unavailable (not Samsung, Knox SDK not built in), not
  activated, or active.
- **FR-021**: With Knox active, admins MUST be able to turn on or off: hide system bars in full
  screen (default on), block multi-window and pop-up view (default on), block edge panels and
  the task manager (default on), and block power off (default off).
- **FR-022**: With Knox active, holding Volume Up and Volume Down MUST also open the PIN prompt
  through Knox key reports, in addition to FR-008.
- **FR-023**: Ending kiosk mode MUST turn off every Knox control Bastion applied (FR-016c).

### Key Entities

- **Kiosk Configuration**: the mode (single or multi), the allowed apps, display settings (full
  screen, status bar), hardening toggles and boot behavior.
- **Kiosk State**: whether kiosk mode is currently on, and when it last changed.
- **Admin Credential**: the PIN (stored only as a salted hash), the failed-attempt count and the
  lockout end time.
- **Knox License**: the license key entered by the admin and its activation status.
- **Allowed App**: an installed app chosen by the admin, identified by its package, with its
  display name and icon.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An admin can go from installed-and-provisioned to a running single-app kiosk in
  under 2 minutes.
- **SC-002**: In a test of every standard way out (home, back, recents, edge swipes, the
  notification shade, the power button menu, a launcher shortcut), 100% of attempts leave the
  device inside the allowed app(s).
- **SC-003**: Across 20 reboots for each boot setting, the state after boot matches the setting
  every time.
- **SC-004**: When kiosk mode starts at boot, it is in place within 10 seconds of the device
  showing its first screen.
- **SC-005**: An admin with the PIN can leave kiosk mode in under 15 seconds.
- **SC-006**: An admin who lost the PIN can regain control by following the quickstart's
  recovery steps without losing data on the device.

## Assumptions

- Target devices run Android 9 or later. iOS is out of scope.
- The admin can connect the device to a computer once over USB to make Bastion the device owner,
  and the device has no accounts added at that time (a platform requirement).
- Bastion manages only one kiosk profile per device. Profiles, schedules and remote management
  are later features.
- Knox requires a Samsung device, the Knox SDK built into the app, and a Knox Platform for
  Enterprise license key the admin gets from Samsung (currently free). Custom boot animation is
  out of scope: Samsung removed it in Knox 3.11.
- Kiosk mode for a web page (URL kiosk) is out of scope; a browser app can be pinned instead.
- Phone calls, alarms and other system interruptions are not specially handled in this feature.
- The admin enables Bastion's key-combo accessibility service once in system settings during
  setup; the platform does not let a device owner turn it on silently.
- The device's own lock screen (PIN or pattern) is not changed by Bastion; admins are advised to
  turn it off for kiosk devices.
