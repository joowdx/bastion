# Feature Specification: Smooth Kiosk Start and Stop

**Feature Branch**: `007-smooth-kiosk-transitions`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "Stopping and starting Bastion kiosk is not smooth. Make it smooth."

## Clarifications

### Session 2026-12-07

- Q: What does the admin see when tapping Stop kiosk? → A: The admin screen vanishes and reappears, the previous launcher flashes, and the screen freezes or lags after the tap.
- Q: What does the admin see when tapping Start kiosk? → A: The screen freezes after the tap; the rest of the handoff looks fine.
- Q: Which kiosk modes are in scope? → A: Both; single-app first.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Stop kiosk without the admin screen vanishing (Priority: P1)

An admin unlocks the admin screen during a kiosk session and taps Stop kiosk. The admin screen stays on screen the whole time and changes to show kiosk as off. It does not disappear, the device's normal launcher does not flash, and no blank or "starting" screen shows in between.

**Why this priority**: Today the admin screen closes and comes back, which looks like Bastion crashed, and the normal launcher flashes past. This is the most visible roughness and the one the user reported first.

**Independent Test**: Run a kiosk session in single-app mode, open the admin screen, tap Stop kiosk while screen-recording, and review the recording frame by frame: only the admin screen is ever visible.

**Acceptance Scenarios**:

1. **Given** kiosk is running in single-app mode and the admin screen is open, **When** the admin taps Stop kiosk, **Then** the admin screen stays visible without closing or re-opening, and shows kiosk as off.
2. **Given** kiosk is running in multi-app mode and the admin screen is open, **When** the admin taps Stop kiosk, **Then** the same holds: no other screen appears and the admin screen shows kiosk as off.
3. **Given** kiosk has just been stopped, **When** the admin presses Home, **Then** the device's normal launcher opens, as before this feature.
4. **Given** kiosk has just been stopped, **When** the admin looks at the device, **Then** the pinned app or app grid is gone and no kiosk protection that should be off is still on.

---

### User Story 2 - Start and Stop respond at once (Priority: P1)

The admin taps Start kiosk or Stop kiosk and the screen reacts immediately: the button shows that work is in progress, the screen keeps responding, and a second tap does not start a second run. The screen never hangs while the device is being switched over.

**Why this priority**: The user sees a freeze after tapping both Start and Stop. A frozen screen invites repeated taps and makes the admin unsure whether anything happened.

**Independent Test**: With several kiosk apps chosen and all hardening options on, tap Start kiosk, then later Stop kiosk; confirm the button reacts within a tenth of a second, the screen keeps animating, and tapping again during the switch does nothing extra.

**Acceptance Scenarios**:

1. **Given** the admin screen with kiosk off and nothing blocking start, **When** the admin taps Start kiosk, **Then** the button shows progress at once and the screen stays responsive until the kiosk content appears.
2. **Given** a start is in progress, **When** the admin taps Start kiosk again, **Then** no second start begins.
3. **Given** kiosk is running and the admin screen is open, **When** the admin taps Stop kiosk, **Then** the button shows progress at once and the screen stays responsive until it shows kiosk as off.
4. **Given** a stop is in progress, **When** the admin taps Stop kiosk or Back to kiosk, **Then** nothing else begins until the stop finishes.
5. **Given** something blocks start (for example no PIN set), **When** the admin taps Start kiosk, **Then** the admin screen stays and lists what blocks it, as before.

---

### User Story 3 - Clean handoff from admin to kiosk content (Priority: P2)

After the admin taps Start kiosk, the device goes from the admin screen to the kiosk content (the pinned app in single-app mode, the app grid in multi-app mode) without the admin screen reappearing and without the device's normal launcher showing.

**Why this priority**: The user reports the start handoff otherwise looks fine; this story guards it so the fixes for Stories 1 and 2 do not make it worse.

**Independent Test**: Screen-record a start in each mode and confirm the sequence is admin screen, then optionally Bastion's starting screen, then kiosk content, with no launcher and no return of the admin screen.

**Acceptance Scenarios**:

1. **Given** single-app mode, **When** the admin taps Start kiosk, **Then** the pinned app opens and the admin screen does not appear again.
2. **Given** multi-app mode, **When** the admin taps Start kiosk, **Then** the app grid opens and the admin screen does not appear again.

---

### Edge Cases

- The device is slow to apply the change (many kiosk apps, many permissions, Knox policies): the admin screen still never vanishes, never freezes, and the launcher still never flashes, however long the switch takes.
- A part of the switch fails (one setting refused by the device): the switch still finishes, the admin screen still ends up visible, and kiosk is never left half on with the admin unable to get back in.
- The admin opened the admin screen from the pinned app with the exit combo, and the pinned app is still open underneath: stopping closes the pinned app without it showing on top of the admin screen.
- Bastion is set to stay the home screen even when kiosk is off (always-kiosk boot behavior): stopping still leaves the admin screen visible and Home does not reopen kiosk content.
- Stop happens from other paths (the boot decision opening the admin screen, removing device owner): the same no-vanish, no-flash rules apply.
- The admin taps Start or Stop and the screen turns off or the device rotates during the switch: the switch completes and the right screen shows afterwards.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: When the admin stops kiosk from the admin screen, the admin screen MUST stay visible continuously; it MUST NOT close and re-open.
- **FR-002**: Between the Stop tap and the admin screen showing kiosk as off, no other screen MUST appear: not the device's normal launcher, not Bastion's starting or home screen, not a blank screen, and not the pinned app or app grid.
- **FR-003**: After stop, the admin screen MUST show kiosk as off and stay on the admin home page.
- **FR-004**: Tapping Start kiosk or Stop kiosk MUST show visible progress on the tapped control at once, and the admin screen MUST keep responding to touch and keep animating until the switch finishes.
- **FR-005**: While a start or stop is in progress, further Start, Stop, or Back to kiosk taps MUST NOT begin another switch.
- **FR-006**: Starting and stopping MUST NOT cause an "app not responding" message.
- **FR-007**: On start, the device MUST go from the admin screen to the kiosk content without the admin screen appearing again and without the device's normal launcher appearing.
- **FR-008**: Stopping MUST still fully end kiosk mode: the pinned app or app grid leaves the screen, and every protection that the kiosk-off state turns off is off, as before this feature.
- **FR-009**: Starting MUST still apply every protection the kiosk-on state requires, as before this feature.
- **FR-010**: After stop, pressing Home MUST behave as before this feature: the device's normal launcher opens, unless Bastion is set to stay the home screen.
- **FR-011**: The no-vanish and no-flash behavior MUST hold no matter how long the device takes to apply the change; it MUST NOT rely on the switch finishing within a fixed time.
- **FR-012**: If part of a switch fails, the switch MUST still finish, the admin screen MUST end up reachable, and the admin MUST NOT be locked out.
- **FR-013**: The same rules MUST apply to the other ways kiosk is stopped while a screen is showing: the boot decision that opens the admin screen and removing device owner.
- **FR-014**: Single-app and multi-app modes MUST both meet these requirements.

### Key Entities

- **Kiosk switch**: One start or stop, from the admin's tap to the final screen. It is either idle or in progress; only one runs at a time.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 20 consecutive Stop kiosk runs on the test tablet (10 single-app, 10 multi-app), reviewed frame by frame from screen recordings, the admin screen never disappears and no other screen appears in 20 of 20 runs.
- **SC-002**: After tapping Start kiosk or Stop kiosk, the tapped control visibly changes within 0.1 seconds in every run.
- **SC-003**: After tapping Stop kiosk, the admin screen shows kiosk as off within 1 second in at least 19 of 20 runs.
- **SC-004**: After tapping Start kiosk, the kiosk content begins to appear within 2 seconds in at least 19 of 20 runs (not counting the pinned app's own load time).
- **SC-005**: Across 50 start and stop cycles with all hardening options on, no "app not responding" message appears and the screen never stops responding to touch for longer than 0.5 seconds.
- **SC-006**: After every start and stop in the runs above, each protection is in the state the kiosk-on or kiosk-off rules require (no regressions).

## Assumptions

- Scope is the admin-initiated start and stop and the other stop paths in FR-013. The look of Bastion's starting screen, system bar timing on Bastion's own screens, and launching kiosk apps from the grid are out of scope unless a fix for this feature changes them.
- Likely causes, to be confirmed in planning: the kiosk on/off changes, including granting or releasing every kiosk app's permissions, run while the admin screen waits, which would explain the freeze; clearing the kiosk app list makes Android close every locked screen, the admin screen included, which is why it vanishes; and Bastion's home screen decides whether to forward Home to the normal launcher using a fixed time window, which would let the launcher flash when the switch is slow.
- The adb recovery broadcast, used only when the admin is locked out, is out of scope. It still ends kiosk fully, but it may close the admin screen and reopen it, as today.
- Stopping keeps the admin session, so the admin screen stays usable without another PIN entry until the admin leaves it or 5 minutes pass without a touch (001 FR-017).
- Verification runs on a release build installed through the normal release and update path, not a direct install.
- No change to constitution principles: Bastion stays Device Owner only, offline, with no lockout path, and the switch logic stays testable.
