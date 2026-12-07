# Feature Specification: Design Consistency

**Feature Branch**: `008-design-consistency`

**Created**: 2026-12-07

**Status**: Implemented

**Input**: User description: "please maintain design principle consistency."

## Overview

The 005 redesign set the design principles every Bastion screen follows: the One UI principles, the
patterns Bastion adopts and the Spotify-style presentation (005 spec "Design Principles",
FR-003–FR-037). Two later features added screens and controls without being checked against them:

- **006 Quiet background apps** added an "App control" section to the admin home. The 005 admin home
  has no such area. It also added two Hardening rows whose summaries are explanations rather than
  current values.
- **006 and 007** show spinning progress indicators. When kiosk turns on "Turn off animations during
  kiosk", the system's remove-animations setting is on, so every spinner stops moving. The owner sees
  a frozen spinner on the App control status, the Start and Stop buttons and elsewhere, and can't
  tell whether anything is happening. 005 FR-037 already says motion turns off with that setting. It
  doesn't say what shows instead.

This feature brings the 006 and 007 additions back in line with the design principles. It defines
how progress looks when motion is off, and makes a design check part of every later feature.

The App control section was meant to tell the owner whether quieting or restoring other apps is
running, how the last run went, and what needs attention. All of that stays available, in the
places the design already has for it.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Admin home keeps the 005 layout (Priority: P1)

The owner opens the admin area while kiosk is on. They see the same home the redesign defined: the
viewing area with the rook and status line, the status card, the category list and the bottom bar.
Whatever app control is doing shows inside the status card, not as an extra section between the
card and the category list. A problem shows as a warning row in the status card and opens the page
where it can be fixed.

**Why this priority**: The admin home is the screen the owner sees every time, and the extra section
is the most visible break from the design.

**Independent Test**: Turn on "Quiet other apps during kiosk", start kiosk, open the admin area during
and after the run, and compare the home's areas with 005 contracts/admin-navigation.md "Admin home".

**Acceptance Scenarios**:

1. **Given** kiosk is on and app control is quieting apps, **When** the owner opens the admin home,
   **Then** the status card shows a line naming the work and its position, for example "Quieting apps ·
   step 3 of 7", with a progress indication, and there is no separate App control section.
2. **Given** the last run finished without problems, **When** the owner opens the admin home, **Then**
   the status card shows only the kiosk state, mode and apps, and the run's result is on the
   Hardening page.
3. **Given** the last run failed, or some apps are still restricted after kiosk stopped, **When** the
   owner opens the admin home, **Then** the status card shows one warning row with the plain-words
   reason, and tapping it opens the Hardening page.
4. **Given** app control needs its one-time setup again, **When** the owner taps the warning row,
   **Then** they reach the place where setup starts in at most two taps from the home.
5. **Given** neither app control setting is on and nothing is owed, **When** the owner opens the admin
   home, **Then** nothing about app control appears.

---

### User Story 2 - Progress that reads clearly with motion off (Priority: P1)

The owner starts kiosk with "Turn off animations during kiosk" on, or has turned off animations on
the device themselves. Every place Bastion shows work in progress still makes it obvious that work
is happening and, where the steps are known, how far along it is. No indicator ever appears frozen
mid-motion.

**Why this priority**: A frozen spinner looks like a hang. It drew the owner's attention the moment
v0.8.1 was installed, and it contradicts 005 FR-037.

**Independent Test**: With the device's remove-animations setting on, trigger each in-progress state in
the inventory (FR-010) and check that each one shows the still form described in FR-007 and FR-008.

**Acceptance Scenarios**:

1. **Given** animations are off and app control is running, **When** the owner looks at the status
   card, **Then** they see the step name and its position ("step 3 of 7") with a still bar filled to
   that position, and the line changes as each step starts.
2. **Given** animations are off, **When** the owner taps Start kiosk or Stop kiosk, **Then** the
   tapped button changes at once to a still busy form with a label such as "Starting…" or "Stopping…",
   and no spinner is drawn.
3. **Given** animations are off and Bastion is checking for updates or loading the app list,
   **When** the owner looks at the screen, **Then** they see a still busy mark with a label saying what
   is happening.
4. **Given** animations are on, **When** any of the above happens, **Then** the moving indicators
   behave as they did before this feature, except that step-based work also shows its position.
5. **Given** the admin screen is open and kiosk start turns animations off part-way through, **When**
   the setting changes, **Then** every indicator on screen switches to its still form within one
   second, without the owner leaving the screen.

---

### User Story 3 - Later additions follow the row and page patterns (Priority: P2)

The owner opens Hardening › Performance and the other places 006 and 007 changed. Rows look like
every other row in Bastion: a short one-line title, the current value as an accent summary, the
explanation beneath the group, a disabled state with a one-line reason when a setting can't apply
yet, and at most one filled action per screen.

**Why this priority**: These pages are visited less often than the home, but inconsistent rows are
what make an app feel stitched together.

**Independent Test**: Walk the inventory in FR-010 and check each element against 005 FR-007–FR-010,
FR-016, FR-017 and FR-035–FR-037.

**Acceptance Scenarios**:

1. **Given** the Hardening page, **When** the owner reads the Performance group, **Then** each row's
   title fits on one line at default font size, its summary shows the current state (for example the
   last run's result, "On" or "Needs setup"), and the explanations sit beneath the group.
2. **Given** app control setup is not done, **When** the owner views "Quiet other apps", **Then** the
   row is disabled with a one-line reason, and the way to start setup is the single next step on that
   page.
3. **Given** some apps couldn't be handled in the last run, **When** the owner opens the Hardening
   page, **Then** the app names are listed there, in the Performance group.
4. **Given** the setup flow, the Remove device owner restore wait, and the Start and Stop progress,
   **When** each is checked, **Then** dialogs follow the 005 placement rule and each screen has at
   most one filled action.

---

### User Story 4 - Consistency stays checked in later features (Priority: P3)

Whoever builds the next feature checks every screen it adds or changes against the design principles
before calling the feature done, and records that check where the feature's other on-device checks
live.

**Why this priority**: It prevents a repeat of this feature. It matters less to the owner today than
the visible fixes.

**Independent Test**: Read the next feature's validation guide after this one ships and find a
design check covering each screen it touches.

**Acceptance Scenarios**:

1. **Given** a feature that adds or changes a screen, **When** it is called done, **Then** its
   validation guide contains a design check that names each screen and the principles checked.
2. **Given** a feature that changes no screen, **When** it is called done, **Then** its validation
   guide says so in one line.

---

### Edge Cases

- **Animations setting changes mid-screen**: kiosk start turns animations off while the admin screen
  is still showing the Start button's progress. The indicator switches to its still form without the
  start being affected (FR-009).
- **The owner turned animations off themselves**: still forms apply whenever the setting is off,
  whatever turned it off, including outside kiosk and on setup screens.
- **Run fails while the home is open**: the status card's progress line is replaced by the warning
  row without leaving the screen.
- **Kiosk off with restrictions still owed**: the warning row shows in the status card while kiosk is
  off, as the old section did.
- **Waiting for Wi-Fi**: it shows as a plain status line in the status card ("Waiting for Wi-Fi to
  restore apps"), not as a warning, until it becomes a failure.
- **Largest font and display size**: the progress line and warning row wrap rather than truncate,
  and the still bar stays visible (005 FR-036).
- **Two-pane tablet layout**: the status card holds the same content in the home pane. Opening
  Hardening from the warning row shows it in the detail pane.
- **Very short work**: no minimum display time is added. A step or busy form shows only while it is
  the current state, so work that has already finished leaves nothing behind.

## Requirements *(mandatory)*

### Functional Requirements

**Admin home**

- **FR-001**: The admin home MUST contain only the areas listed in 005 contracts/admin-navigation.md
  "Admin home": viewing area, status card, category list, bottom bar. App control MUST NOT add a
  section of its own.
- **FR-002**: While app control is running, the status card MUST show one line naming the work
  (quieting or restoring apps), the current step and its position among the run's steps, together with
  a progress indication (FR-007).
- **FR-003**: When app control has a failure, restrictions still owed while kiosk is off, or needs
  setup again, the status card MUST show exactly one warning row with the plain-words reason from 006
  contracts/admin-ui.md. Tapping it MUST open the Hardening page.
- **FR-004**: While app control waits for Wi-Fi, the status card MUST show that as a status line,
  not a warning.
- **FR-005**: A successful last run MUST NOT add anything to the admin home. Its result ("Quieted 292
  apps at 12:09. 27 closed." or "All apps back to normal at 12:30.") MUST be shown on the Hardening page
  as the summary of "Quiet other apps".
- **FR-006**: The list of apps that couldn't be handled MUST be shown on the Hardening page in the
  Performance group, not on the admin home.

**Progress with motion off**

- **FR-007**: Work whose steps are known (an app control run, an update download with a known size)
  MUST show its position as text, such as "step 3 of 7" or a percentage, and as a still bar filled to
  that position. This applies whether animations are on or off. The setup flow keeps showing its
  position as "Step N of M" text in its viewing area; the wait within the current step uses the
  FR-008 form.
- **FR-008**: Work of unknown length (Start and Stop, update check, loading the app list, Remove device
  owner's restore wait) MUST show a moving indicator when animations are on. When the device's
  remove-animations setting is on, it MUST show a still busy mark together with a label saying what is
  happening, such as "Starting…", "Checking…" or "Loading apps…".
- **FR-009**: No screen MUST ever show an indicator that normally moves standing still. When the
  remove-animations setting changes while a screen is showing, every indicator on it MUST switch to
  the matching form within one second, without interrupting the work it describes.
- **FR-010**: The plan MUST list every place Bastion shows work in progress, and FR-007 or FR-008 MUST
  apply to each one. A place left out of the list fails this requirement.
- **FR-011**: A busy button MUST keep its size and position, appear disabled, and carry the busy
  label for spoken feedback, so the owner can tell it is busy without motion (005 FR-017, FR-035).

**Row and page patterns**

- **FR-012**: Every row added by 006 or 007 MUST meet 005 FR-008. Its title fits on one line at default
  font size, it has a current value as an accent summary, and its explanation appears beneath its
  group rather than inside the row.
- **FR-013**: A 006 or 007 setting that can't apply yet MUST appear disabled with a one-line reason
  (005 FR-009). When a one-time setup can fix it, the way to start that setup MUST sit directly with
  the disabled row on the same page.
- **FR-014**: Every screen and dialog added or changed by 006 or 007 MUST meet 005 FR-016 (dialog
  placement) and FR-017 (one filled action per screen).
- **FR-015**: This feature MUST NOT remove any information or action 006 or 007 provides. Each one MUST
  be reachable in at most two taps from the admin home, and the plan MUST map each one to where it now
  lives.
- **FR-016**: The kiosk-facing screens (starting screen, multi-app grid) MUST keep their layout; only
  their progress form changes (FR-008). Nothing in this feature appears while the kiosk app is in
  front (006 FR-018).

**Keeping it consistent**

- **FR-017**: Each later feature that adds or changes a screen MUST include, in its validation guide,
  a design check naming each such screen and the 005 Design Principles it was checked against. A
  feature that changes no screen MUST say so in one line.
- **FR-018**: Where this feature and an earlier feature's interface description disagree, this feature
  wins. The earlier description, 006 contracts/admin-ui.md "App control status", MUST be updated to
  match.

### Key Entities

- **Progress state**: A piece of work Bastion shows as in progress. It has a label saying what is
  happening and is either step-based (current position and total) or of unknown length.
- **Motion preference**: Whether the device's remove-animations setting is on. It is read live, and
  it decides between moving and still forms.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In every app control state (idle, waiting, running, succeeded, failed, owed, needs
  setup), the admin home shows exactly the four 005 areas and no others.
- **SC-002**: With animations off, a check of every place in the FR-010 list finds no indicator that
  looks frozen.
- **SC-003**: With animations off, an owner glancing at the admin home during an app control run can
  say within 2 seconds whether a run is in progress and which step it is on.
- **SC-004**: Within one second of the animations setting changing while a screen is open, every
  indicator on that screen shows the matching form.
- **SC-005**: All 006 and 007 rows, screens and dialogs pass the 005 checks for row anatomy, disabled
  states, dialog placement and single emphasis. There are zero exceptions.
- **SC-006**: Every piece of information and every action that 006 or 007 offered before this feature
  is still reachable in at most two taps from the admin home.
- **SC-007**: The next feature to change a screen ships with a design check in its validation guide.

## Assumptions

- "Design principle consistency" means the 005 Design Principles and the 005 requirements that make
  them testable. No new visual language is introduced.
- The App control status moves into the status card because 005 puts problems in the status card as
  warning rows, each opening its category. Run results and per-app failures move to Hardening, the
  category that owns the settings.
- "Animations off" means the device's remove-animations setting, whether Bastion's "Turn off animations
  during kiosk" set it or the owner did.
- Step-based work shows its position in both motion modes, because a known position is clearer than a
  moving indicator and needs no motion.
- An app control run's "step n of m" never moves backwards. Each run kind has a fixed list of steps,
  and a skipped step is passed over (research R3).
- The 007 Start and Stop behaviour stays the same apart from how its busy state looks when animations
  are off.
- Out of scope: changing what app control does, the kiosk-facing screens, the PIN screen, and any new
  setting.
