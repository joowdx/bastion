# Feature Specification: Admin Page Transitions

**Feature Branch**: `010-admin-page-transitions`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Add page transitions to Bastion's admin pages: a slide when a page opens and
when you go back, and a preview of the back swipe, both following the device's animation setting."

## Context

Opening a category on Bastion's admin screen, going back to the list, and moving between the setup
flow's steps all swap the screen in a single frame. The owner reads this as "the app has no
animation": every other app on the tablet slides or fades between pages. 005 already promised
short, purposeful motion that turns off with the system's remove-animations setting (005 FR-037,
edge case "Reduced motion"), but no page change ever got motion. This feature adds it.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Pages slide in and out (Priority: P1)

On a phone, or a tablet in portrait, the owner taps a category such as Hardening on the admin home.
The category page slides in from the trailing edge over the home, which drifts slightly toward the
leading edge and fades.
When the owner taps the header's back control or presses back, the page slides back out and the
home returns to where it was.

**Why this priority**: This is the change the owner asked for and the one they see on every visit.

**Independent Test**: With animations on, open and close each category page on a one-pane layout;
the change is visibly animated both ways and ends on the same screen as today.

**Acceptance Scenarios**:

1. **Given** the admin home in one pane and animations on, **When** the owner taps a category,
   **Then** the page slides in from the trailing edge and settles within half a second.
2. **Given** a category page in one pane, **When** the owner taps back (header control, system back
   button or back gesture), **Then** the page slides out toward the trailing edge and the home is
   shown with its earlier scroll position.
3. **Given** the device's remove-animations setting is on, **When** the owner opens or leaves a
   page, **Then** the new page appears at once with no motion.
4. **Given** a page is part-way through sliding in, **When** the owner presses back, **Then** it
   reverses from where it is and returns to the home; it never shows two pages settled at once.
5. **Given** a page is sliding in or out, **When** the owner taps the page that is leaving, **Then**
   the tap does nothing.

---

### User Story 2 - Back swipe shows where it goes (Priority: P2)

On Android 14 or later, the owner starts the back gesture on a category page. As their finger moves,
the page moves with it and the home shows behind. Letting go past the threshold
finishes the back; pulling back cancels it and the page returns to full size.

**Why this priority**: It's how back looks in other apps on the tablet and makes back predictable,
but the plain slide in Story 1 already covers the asked-for motion.

**Independent Test**: On Android 14+, start the back gesture on a category page, hold mid-swipe, then
cancel and then complete; the home is visible behind during the hold, cancel keeps the page, and
complete returns home.

**Acceptance Scenarios**:

1. **Given** a category page in one pane on Android 14+, **When** the owner drags the back gesture
   part-way and holds, **Then** the page follows the finger and the home is visible behind it.
2. **Given** that held gesture, **When** the owner cancels it, **Then** the page returns to full
   size and stays open with its scroll position, open dialog and typed text kept.
3. **Given** that held gesture, **When** the owner completes it, **Then** the page leaves and the
   home is shown, with no second jump or flash.
4. **Given** Android 13 or earlier, **When** the owner goes back, **Then** Story 1's slide-out plays.
5. **Given** the admin home with no page open, **When** the owner goes back, **Then** the system's
   own behaviour for leaving the screen applies, unchanged from today.

---

### User Story 3 - Steps and wide-screen switches move smoothly (Priority: P3)

On a tablet in landscape, the admin screen shows the list and a page side by side. Choosing another
category in the list fades the page across instead of swapping it. In the "Set up without a
computer" flow, each next step slides in, and the failure screen fades in.

**Why this priority**: Less common than one-pane navigation, but these are the remaining places
where the screen still swaps in one frame.

**Independent Test**: In two panes, pick three categories in turn; in the setup flow, move through
the steps and trigger a failure. Every change animates with animations on and snaps with them off.

**Acceptance Scenarios**:

1. **Given** two panes, **When** the owner chooses another category, **Then** the page area fades
   from the old page to the new one while the list stays still and highlights the new choice.
2. **Given** the setup flow, **When** a step completes and the next begins, **Then** the next step
   slides in from the trailing edge.
3. **Given** the setup flow, **When** a step fails, **Then** the failure screen fades in.
4. **Given** remove-animations is on, **When** any of the above happens, **Then** the change is
   immediate.

---

### Edge Cases

- **Rotation or window resize while a page is open**: the screen switches between one and two panes
  without a transition, and the open page, its dialog and typed text are kept, as today.
- **Rotation mid-transition**: the transition ends at once on the destination page.
- **Animation setting changes while the screen is open**: the next page change follows the new
  setting; one already running finishes as it started.
- **Animation scale other than 1×** (for example 0.5× in Developer options): durations scale with it,
  like the rest of the system.
- **Rapid taps on several categories**: only the last tap's page ends up open; nothing stacks.
- **Screen reader**: after a page change, the new page's title is announced once.
- **Right-to-left layout**: "trailing edge" follows the layout direction.
- **A category that disappears while open** (Knox removed): falls back to the home as today; with
  animations on this uses the slide-out.
- **Kiosk start turns animations off while the admin screen is open** (006): later changes snap.

## Requirements *(mandatory)*

### Functional Requirements

**Page changes in one pane**

- **FR-001**: Opening a category page in one pane MUST slide the page in from the trailing edge
  while the home moves a short way toward the leading edge and fades.
- **FR-002**: Leaving a category page in one pane (header back control, system back button, back
  gesture, or automatic fallback) MUST play the reverse of FR-001.
- **FR-003**: Each page change MUST take between 250 and 400 ms at an animation scale of 1×, use
  the system's standard emphasised easing, and start within 100 ms of the tap.
- **FR-004**: An interrupted change MUST continue from its current position toward the new
  destination; the screen MUST never settle showing two pages or a blank page.
- **FR-005**: The leaving page MUST NOT react to taps once its change has started.

**Back preview**

- **FR-006**: On Android 14 and later, the back gesture on a category page in one pane MUST show a
  live preview: the page moves with the finger and the home is visible behind it.
- **FR-007**: Cancelling the gesture MUST return the page to its resting state with its scroll
  position, open dialog and typed text unchanged; completing it MUST finish the slide-out from the
  preview's position.
- **FR-008**: On Android 13 and earlier, back MUST behave as FR-002.

**Two panes and setup**

- **FR-009**: In two panes, choosing another category MUST fade the page area across, with the
  list not moving.
- **FR-010**: In the setup flow, moving to a later step MUST slide the new step in from the
  trailing edge; showing the failure screen MUST fade it in.

**Motion setting and accessibility**

- **FR-011**: When the device's remove-animations setting is on (animator duration scale 0), every
  change in FR-001 to FR-010 MUST happen at once. Other scales MUST stretch or shorten durations in
  proportion.
- **FR-012**: A switch between one and two panes (rotation, resize) MUST NOT animate and MUST keep
  the open page and its state.
- **FR-013**: After a page change, screen readers MUST announce the new page's title once.
- **FR-014**: Transitions MUST follow layout direction: "trailing" is the right in left-to-right
  layouts and the left in right-to-left layouts.

**Scope guard**

- **FR-015**: This feature MUST NOT change what each page shows, the order of categories, the back
  destinations, or anything in kiosk mode. Kiosk home, the PIN screen and the pinned app are
  unchanged.

### Key Entities

- **Page change**: from-page, to-page, direction (forward into a category or back to the home), and
  how it was triggered (tap, back button, back gesture, fallback). Determines which motion plays.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: With animations on, 100% of category opens and closes in one pane show motion lasting
  250–400 ms at 1×; none swap in a single frame.
- **SC-002**: With remove-animations on, 100% of page changes complete in one frame.
- **SC-003**: On Android 14+, cancelling a back gesture leaves the page exactly as it was (scroll,
  dialog, typed text) in 10 out of 10 tries.
- **SC-004**: Ten rapid taps across categories and back always end on exactly one settled screen.
- **SC-005**: The owner, on their tablet, confirms the admin screen now "has animation" when moving
  between pages.

## Assumptions

- The motion follows Android's standard shared-axis pattern for forward/back navigation and a fade
  for peer switches; Bastion's existing motion durations (005 design tokens) are reused.
- Activity-to-activity changes (opening the admin from the kiosk home, the PIN screen) already use
  the system's window animations and are out of scope.
- The 008 rule that progress indicators show a still form when animations are off is unchanged.
- No new settings are added: transitions are always on, governed only by the device's animation
  setting.
