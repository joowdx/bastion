# Feature Specification: Kiosk Dock

**Feature Branch**: `011-kiosk-dock`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Can you overhaul the starting and stopping of kiosk? It looks off being
under the app name." Agreed in discussion: a bottom kiosk dock whose button carries the progress.

## Context

The admin home says the kiosk state three times: "Kiosk off" under the Bastion name, a "Kiosk is
off" card, and the card's "Single app · Home Assistant" line repeated in the Kiosk row. The Start
button sits at the very bottom of the screen, far from the state it changes, and the progress of a
start, a stop and an app restore shows in the card instead of on the button the owner just tapped.
When the owner taps Stop, the "Back to kiosk" button goes grey, "Stop kiosk" swaps its label, and
the card grows new lines, so things jump about.

This feature moves the kiosk state and its actions into one place, a dock pinned at the bottom of
the admin home. The button the owner taps also shows the progress, and every change to the dock
moves smoothly into place.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - State and action in one dock (Priority: P1)

The owner opens the admin home with kiosk off. The header shows only the Bastion mark and name.
At the bottom, a dock reads "Kiosk off · Single app · Home Assistant" above a full-width "Start
kiosk" button. Nothing else on the screen repeats the state. With kiosk running (the admin screen
opened from kiosk), the dock reads "Kiosk running · …" above "Back to kiosk" and "Stop kiosk" side
by side.

**Why this priority**: It's the structure the owner asked for; the other stories build on the dock.

**Independent Test**: Open the admin home with kiosk off and with kiosk on, in portrait and
landscape; the state shows once, in the dock, next to its buttons.

**Acceptance Scenarios**:

1. **Given** kiosk is off and Bastion is device owner, **When** the owner opens the admin home,
   **Then** the header shows the Bastion mark and name with no state line under it, there is no
   kiosk status card, and the dock shows the state line above a full-width "Start kiosk" button.
2. **Given** kiosk is running and the owner opened the admin screen from kiosk, **When** the admin
   home shows, **Then** the dock shows "Kiosk running" with the mode and app above "Back to kiosk"
   and "Stop kiosk", each half the dock's width.
3. **Given** kiosk hours are on, **When** the admin home shows, **Then** the dock shows the next
   scheduled change (or the hold) under the state line, and a skipped scheduled start in the error
   colour, as the status card did before.
4. **Given** a start problem such as no allowed apps, a missing PIN or a missing exit combo,
   **When** the admin home shows, **Then** "Start kiosk" is unavailable and the problem rows (the
   no-apps warning, the app-control warning and the setup checklist) show above the Settings list,
   where they keep opening the page that fixes them.
5. **Given** a tablet in landscape (two panes), **When** the admin home shows, **Then** the dock is
   pinned to the bottom of the left home pane, not under the page on the right.
6. **Given** Bastion is not device owner, **When** the admin home shows, **Then** there is no dock
   and the not-device-owner card shows as today.

---

### User Story 2 - The button shows the progress (Priority: P1)

The owner taps "Start kiosk". The button fills with a moving sweep and reads "Starting…", and the
screen leaves into kiosk as quickly as it does today. Later, from kiosk, the owner opens admin and
taps "Stop kiosk". "Back to kiosk" shrinks away while "Stop kiosk" grows to the dock's full width
and reads "Stopping…" with a sweep. When kiosk has stopped, the label becomes "Start kiosk", and
while Bastion restores the quieted apps the same button fills left to right step by step behind
that label, with the state line reading "Restoring apps · step 2 of 4". The owner can tap it to
start again at any time. When the restore finishes, the fill fades.

**Why this priority**: This is the overhaul the owner described: the tapped button carries the
progress, and Stop grows from half to full width to show it.

**Independent Test**: With "Quiet other apps" on, start kiosk, then stop it from admin; the button
shows each stage in place and ends as "Start kiosk".

**Acceptance Scenarios**:

1. **Given** kiosk is off with no start problems, **When** the owner taps "Start kiosk", **Then**
   the button fills with an indeterminate sweep and reads "Starting…", and the screen leaves into
   kiosk no later than it does today.
2. **Given** a start that finds a new problem and does not go ahead, **When** it returns, **Then**
   the sweep fades out, the button reads "Start kiosk" again and the problem rows show.
3. **Given** kiosk is running, **When** the owner taps "Stop kiosk", **Then** "Back to kiosk"
   shrinks to nothing while "Stop kiosk" grows to the full width of the dock and fills with an
   indeterminate sweep reading "Stopping…"; "Back to kiosk" can't be tapped while it shrinks.
4. **Given** the stop has finished and an app restore with a known step list starts, **When** each
   step begins, **Then** the button reads "Start kiosk", its fill advances to that step's share of
   the whole, and the state line shows "Restoring apps · step n of 4".
5. **Given** an app-control run with no fixed step list (setup) is running while kiosk is off,
   **When** the dock shows, **Then** the "Start kiosk" button shows an indeterminate sweep behind
   its label instead of a stepped fill.
6. **Given** the restore finishes, **When** the dock updates, **Then** the fill fades and the
   button stays "Start kiosk", available if there are no start problems.
7. **Given** "Quiet other apps" is off, **When** the owner stops kiosk, **Then** there is no
   restore stage: the button goes from "Stopping…" straight to "Start kiosk".
8. **Given** an app restore is running and there are no start problems, **When** the owner taps
   the filling "Start kiosk" button, **Then** kiosk starts at once, the same way as scenario 1;
   the start never waits for the restore (constitution principle III).

---

### User Story 3 - Nothing jumps (Priority: P2)

Every change in the dock moves into place: button widths, the fill, labels, colours, and the
dock's own height when a line is added or removed. Nothing above the dock shifts while it
changes, and nothing flashes. With the device's remove-animations setting on, each change
happens at once.

**Why this priority**: The owner was clear the overhaul must feel smooth. It changes no behaviour,
so it ranks below the structure and the progress.

**Independent Test**: Run Story 2's start and stop with animations on and record the screen;
step through the recording frame by frame, then repeat with animations off.

**Acceptance Scenarios**:

1. **Given** animations on, **When** any of Story 2's changes happens, **Then** widths, fill,
   label and colour move continuously from the old look to the new one; no frame shows the old and
   new button both settled, a blank dock, or a button at the wrong size.
2. **Given** animations on, **When** a line is added to or removed from the dock (an hours line,
   a waiting or failure line), **Then** the dock's height changes smoothly and the content above
   it stays still.
3. **Given** a progress change arrives while an earlier one is still animating, **When** the dock
   updates, **Then** it carries on from where it is to the new state and never jumps back.
4. **Given** the remove-animations setting is on, **When** any dock change happens, **Then** the
   dock shows the new state at once.
5. **Given** a stop or restore in progress, **When** the device rotates or the window changes
   between one and two panes, **Then** the dock shows the same stage and fill afterwards; it does
   not restart from empty or replay a width change.

---

### Edge Cases

- **Restore waits for Wi-Fi**: the fill fades from "Start kiosk" and the state line adds
  "Waiting for Wi-Fi to restore apps."
- **Restore fails**: the fill fades from "Start kiosk" and the app-control warning row above
  Settings names the failure in today's wording; the dock doesn't repeat it.
- **App quieting while kiosk runs** (the re-sweep after start, or on Wi-Fi): the buttons stay
  "Back to kiosk" and "Stop kiosk" and stay usable; the step shows in the state line only.
  Stopping kiosk never waits for a run.
- **Admin home opened mid-run**: the dock shows the run's current stage and fill straight away,
  without animating up from empty.
- **Kiosk hours stop kiosk while the admin home is open**: the dock changes from the running look
  to the stopped look the same way a tapped stop does.
- **Second tap**: a tap on a button that is already showing progress does nothing.
- **Long state text** (long app names, big font sizes): the state line wraps rather than
  truncating the mode, and the dock grows smoothly to fit it.
- **Screen reader**: the state line is a polite live region; a change of stage or step is
  announced once, not on every frame of the fill.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The admin home header MUST show only the Bastion mark and name, with no kiosk state
  under it.
- **FR-002**: The admin home MUST NOT show a kiosk status card. The no-apps warning, the
  app-control warning and the setup checklist MUST show above the Settings list, each opening the
  same place it opens today.
- **FR-003**: When Bastion is device owner, the admin home MUST show a kiosk dock pinned to the
  bottom of the home: the full screen width in one pane, the home pane's width in two panes. When
  it isn't device owner, there MUST be no dock.
- **FR-004**: The dock MUST show a state line made of the kiosk state, the mode and the app or
  app count (for example "Kiosk off · Single app · Home Assistant"), with, when they apply, the
  kiosk-hours next change or hold, a skipped scheduled start, an app-control step ("Restoring apps
  · step 2 of 4") or a waiting-for-Wi-Fi line. A run failure shows only in the app-control
  warning row above Settings, where it can be acted on, not in the dock as well.
- **FR-005**: With kiosk off, the dock MUST show one full-width "Start kiosk" button, unavailable
  while a start problem exists.
- **FR-006**: With kiosk running, the dock MUST show "Back to kiosk" and "Stop kiosk" side by
  side, each half the dock's width; at a font size where a label wouldn't fit in its half, stacked
  at full width with "Stop kiosk" on top.
- **FR-007**: Tapping "Start kiosk" MUST show an indeterminate fill with "Starting…" on the same
  button. Start MUST take no longer than it does today and MUST NOT wait for app quieting.
- **FR-008**: Tapping "Stop kiosk" MUST shrink "Back to kiosk" to nothing and grow "Stop kiosk"
  to full width, showing an indeterminate fill with "Stopping…". "Back to kiosk" MUST NOT respond
  to taps from that moment on.
- **FR-009**: Once a stop finishes, the full-width button MUST read "Start kiosk". While an
  app-control run is active with kiosk off, the button MUST show behind that label a fill
  proportional to the steps done (a stepped run) or an indeterminate fill (a run with no fixed
  step list), and the state line MUST name the step.
- **FR-010**: When the run finishes, waits for Wi-Fi or fails, the fill MUST fade. A wait MUST
  show in the state line; a failure MUST show in the app-control warning row.
- **FR-011**: "Start kiosk" MUST stay available during an active app-control run (unless a start
  problem exists), and tapping it MUST start kiosk at once without waiting for the run.
- **FR-012**: An app-control run while kiosk is running MUST NOT change or disable "Back to
  kiosk" or "Stop kiosk"; its step shows in the state line only.
- **FR-013**: With animations on, every change of the dock's buttons (width, fill, label, colour,
  availability) and of the dock's height MUST animate continuously from its current look, and
  MUST NOT move content above the dock.
- **FR-014**: With the system's remove-animations setting on, every dock change MUST apply at
  once.
- **FR-015**: A rotation, a pane switch or reopening the admin home MUST show the current stage
  and fill straight away, without replaying earlier animations.
- **FR-016**: The state line MUST be a polite live region that announces each stage or step
  change once. Buttons showing progress MUST say what's in progress, and their step, to
  accessibility services. Every dock button MUST keep a touch target of at least 48dp.
- **FR-017**: A tap on a button that is already showing progress MUST do nothing.
- **FR-018**: The Kiosk row in the Settings list MUST keep its current summary.

### Key Entities

- **Dock stage**: what the dock is showing. It's one of: off and ready, off and blocked,
  starting, running, stopping, restoring (stepped or indeterminate), or off after a restore that
  is waiting or failed. It comes from the kiosk state, the start or stop in progress and the
  app-control run phase, and decides the button layout, fill and state line.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The kiosk state appears exactly once on the admin home, in the dock, in every stage
  and in both pane layouts.
- **SC-002**: On the owner's tablet, the time from tapping "Start kiosk" to the kiosk app showing
  is no longer than in v0.11.0.
- **SC-003**: In a frame-by-frame screen recording of start, stop and restore with animations on,
  no frame shows a jump in button width, a jump back in fill, a blank dock, two settled buttons
  overlapping, or movement of content above the dock.
- **SC-004**: With animations off, each dock change completes in the next frame.
- **SC-005**: From the moment "Stop kiosk" is tapped until the app restore ends, the owner can
  see what is happening (stopping, restoring with its step, waiting or failed) without leaving
  the admin home or scrolling.

## Assumptions

- The dock's look follows the 005/008 design system (button styles, the dock's colours, spacing).
  The colours of the fill and the stage are a plan decision within that system.
- The screen still leaves into kiosk with the 007 transition right after a start; the sweep may
  only be seen briefly.
- Run steps, wording for waiting and failure, and the 4-step restore list are the ones app
  control uses today (006, 008); this feature changes where they show, not what they say.
- Kiosk hours text (009) moves into the dock without changing its wording or refresh rate.
- The two-pane split (400dp home pane) and the 010 page transitions are unchanged.
- "Back to kiosk" leaves admin the way it does today, with no fill.

## Revision (2026-12-09)

The admin home keeps its pre-011 title section: "Bastion" with "Kiosk on/off", and the status card
with "Kiosk is running/off", the mode summary and the kiosk-hours lines. No progress shows there.
The dock at the bottom holds every start/stop and app-control progress line and the buttons.
After a stop, the app restore shows only as the line above the buttons; "Start kiosk" has no fill
(a still partial fill read as a frozen animation). FR-009's fill is withdrawn.
