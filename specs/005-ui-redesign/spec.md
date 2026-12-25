# Feature Specification: UI Redesign and Refined Rook Icon

**Feature Branch**: `005-ui-redesign`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "We have functional app. But it looks barebone. So, a better updated UI
should be better. Something how spotify or samsung designs their app. Using their principles. This
also means enhancing icon. I mean current Rook looks ok. But needs a bit enhancement."

**Target release**: v0.6.0

## Overview

Bastion works, but every screen is a plain column of default text, buttons and switches. This
feature redesigns every Bastion screen around the design principles of Samsung's One UI (how its
apps, and its Settings app above all, are structured, laid out and grouped) and the dark, bold
presentation Spotify is known for. Bastion adopts their principles and patterns, never their brand
(FR-038).

This is a redesign of structure and presentation: screens are split, regrouped and reorganised
(most visibly, the single long admin page becomes an admin home with category pages), and one
setting is added: the appearance (System, Light or Dark). Every other option and all kiosk policy
behaviour stay exactly as they are in features 001–004.

It also refines the existing Rook launcher icon: same rook, better drawn.

## Design Principles

These principles are the yardstick for every screen in this feature; the functional requirements
below make each one testable. Sources: Samsung's published One UI design guidelines
(developer.samsung.com/one-ui: principles, layout, app bar, lists, dialogs, buttons, colour) and
the layout of Samsung's own apps, chiefly Settings.

### One UI principles

1. **Focus on the task at hand.** Each screen does one job. The most important state and action
   come first, journeys are short, and nothing decorative competes with the content.
2. **Interact naturally.** Every screen is split into a *viewing area* at the top (a large title and
   at most a line of status; nothing to tap) and an *interaction area* below it (everything you
   tap), so controls sit where a thumb reaches them.
3. **Be visibly comfortable.** Readable type, clear text contrast in both light and dark, low
   contrast between cards and their background so screens feel calm, and respect for the system
   font size.
4. **Make things responsive.** Layouts adapt to phone and tablet, portrait and landscape.

### One UI patterns Bastion adopts

- **Screen layout.** A large, centred title in a spacious viewing area that collapses into a
  standard bar (back at the left, at most three actions at the right) as the page scrolls, expands
  again when scrolled back, and is restored as it was when the user returns.
- **Settings home and category pages.** Settings are a hierarchy: a home list of categories, each
  row with an icon, a title and a summary of its current state, opening a page of its own.
- **Grouped lists.** Rows are gathered into rounded containers separated by space, not lines;
  sub-headers name the groups; containers sit on a background of a slightly different tone.
- **Row anatomy.** A short title that fits on one line; under it, the current value as a summary
  in the accent colour; a switch at the right edge for on/off settings, with the whole row
  toggling it; explanations belong on the setting's own page, not crammed into the list.
- **Dependent settings.** A setting that only matters when another is in a given state shows as
  disabled, with the reason, until it applies.
- **Rare and destructive actions last.** They sit at the end of their page, in the error colour,
  and always confirm first.
- **Dialogs at the bottom.** Choice and confirmation dialogs rise from the bottom of the screen with
  side-by-side text buttons; only progress and information dialogs sit in the centre.
- **One emphasis per screen.** One high-emphasis (filled, accent) button per screen; moderate
  actions are tonal, low ones are text-only.
- **Wide screens get two panes.** On a tablet in landscape, a list and its detail sit side by side,
  and content never stretches across the full width.

### Spotify-style presentation

- **Dark-first.** The dark appearance is designed first and is the reference look; the light
  appearance is its faithful counterpart.
- **Bold type.** Big, heavy headers and a short, clear type scale.
- **One accent, used sparingly.** A single accent colour for the primary action, selected states,
  current values and key status; everything else is neutral. On the kiosk grid, the apps' own
  icons are the colour.
- **High contrast and generous targets.** Crisp text, large rounded touch targets, pill-shaped
  primary buttons.

## Clarifications

### Session 2026-12-07

- Q: Should the admin stay one scrolling page restyled with cards, or be restructured? → A:
  Restructured — an admin home with status, main action and a category list, and a separate page
  per category (User Story 1, FR-011–FR-015). A restyled single page is not a redesign.
- Q: Should the redesign follow how Samsung's apps are actually designed — layout, settings,
  groupings? → A: Yes, explicitly. The Design Principles section sets out One UI's principles and
  the patterns Bastion adopts, and FR-003–FR-017 make each testable.
- Q: Dark only, or a light appearance too? → A: Configurable — System (default), Light or Dark
  (FR-018, FR-019).
- Q: Which accent colour? → A: Bastion's existing green, brightened for dark backgrounds; the icon
  keeps it as its background (FR-020, FR-030).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Admin rebuilt as a home screen with category pages (Priority: P1)

Today the admin area is one long page that stacks every setting, button and section on top of each
other. It becomes a small app of its own, structured the way a well-designed settings app is:

- **Admin home**: a large "Bastion" header with the rook mark; a status card that says in one line
  whether kiosk mode is on, which mode it is in and which app(s) it locks to; the main action
  (Start kiosk / Stop kiosk / Back to kiosk) as a prominent button in thumb reach; any problems
  that block starting kiosk mode shown as warnings on the status card; setup guidance or the setup
  checklist when they still apply; and below that, a short list of categories.
- **Category pages**, each opened from the home list and each with its own large header and
  grouped cards:
  - *Kiosk* — single-app or multi-app mode and the chosen app(s).
  - *Display* — Bastion's appearance (System, Light, Dark) and the kiosk's full-screen and status
    bar options, as two named groups.
  - *Startup* — what happens after a reboot.
  - *Hardening* — hardening options.
  - *Backup & transfer* — export and import the configuration file.
  - *Updates* — current version, update check, release notes and Install.
  - *Samsung Knox* — shown only when Knox is available.
  - *About* — version, open-source licences, and Remove Bastion as device owner.
- Each category row on the home list shows its title and a one-line summary of its current state
  (for example "Multi-app · 4 apps" or "Update available"), so the owner can see the state of the
  whole kiosk without opening anything.

**Why this priority**: The admin area is where the owner spends almost all their time and the part
that most looks "barebone" today. Its structure and visual language are reused by every other
screen.

**Independent Test**: Install the build on a provisioned device, open the admin home and confirm
the owner can tell kiosk state, mode and locked app(s) within a few seconds, open every category,
find every setting that exists in v0.5.0, return home, and start and stop kiosk mode — with no
feature missing or behaving differently.

**Acceptance Scenarios**:

1. **Given** kiosk mode is off and the configuration is valid, **When** the owner opens the admin
   home, **Then** a status card shows "Kiosk off" with the selected mode and app(s), and Start
   kiosk is the most prominent control on the screen.
2. **Given** kiosk mode is on and the owner entered the PIN, **When** the admin home opens,
   **Then** the status card shows kiosk is on, and Stop kiosk and Back to kiosk are both present,
   with Stop kiosk visually marked as the stronger action.
3. **Given** the configuration has problems (for example no app chosen), **When** the admin home
   opens, **Then** each problem is shown as a warning on the status card that opens the category
   where it can be fixed, and Start kiosk is unavailable, exactly as in v0.5.0.
4. **Given** any setting or action that exists in v0.5.0, **When** the owner looks for it, **Then**
   it is reachable in at most two taps from the admin home (open category, then the control), and
   changing it has the same effect as before.
5. **Given** a category page is open, **When** the owner taps back or the header's back control,
   **Then** they return to the admin home with its status and summaries updated to reflect what
   they changed.
6. **Given** a newer release is available, **When** the admin home shows, **Then** the Updates row
   carries a visible "update available" marker.
7. **Given** Bastion is not the device owner, **When** the admin home opens, **Then** the setup
   guidance replaces the status card as the screen's primary card, with both the computer and
   self-provisioning routes reachable.
8. **Given** a phone held in portrait, **When** the admin home or any category page first opens,
   **Then** the header fills roughly the top third and the content starts in the lower two thirds;
   scrolling up collapses the header to a compact title bar.
9. **Given** a tablet in landscape, **When** the admin area is open, **Then** the home (status and
   category list) stays visible in one pane and the selected category page shows beside it.

---

### User Story 2 - PIN screen built for the thumb (Priority: P1)

Someone with the admin PIN uses the hidden gesture or key combo in kiosk mode. The PIN screen shows
a large header ("Admin PIN"), clear dots for entered digits, and a large keypad in the lower half
of the screen. Wrong entries and the rate-limit wait are shown clearly, including a visible
countdown while entry is locked.

**Why this priority**: The PIN screen is the only way out of kiosk mode on the device (constitution
principle II). It must be both better looking and impossible to misread.

**Independent Test**: In kiosk mode, open the PIN screen, enter a wrong PIN until rate-limited,
wait out the countdown, enter the right PIN and reach the admin home.

**Acceptance Scenarios**:

1. **Given** the PIN screen is open on a phone in portrait, **When** it appears, **Then** every
   keypad key is in the lower half of the screen and each key is a large, easy touch target.
2. **Given** the owner enters a wrong PIN, **When** they submit, **Then** the entered dots clear,
   an error message appears in the accent-independent error colour, and a non-visual cue
   (haptic or screen-reader announcement) confirms the error.
3. **Given** entry is rate-limited, **When** the PIN screen is shown, **Then** the keypad is
   visibly disabled and the remaining wait counts down in seconds, as in v0.5.0.
4. **Given** the correct PIN, **When** it is submitted, **Then** the admin home opens, unchanged
   from v0.5.0 behaviour.
5. **Given** a PIN of 4 to 8 digits, **When** digits are entered, **Then** the dots reflect the
   number entered without revealing the digits.

---

### User Story 3 - Kiosk-facing screens that look finished (Priority: P2)

People using the locked device see Bastion only on the multi-app home grid, the brief "starting"
screen, and the fallback screen shown when the pinned app cannot open. These screens should look
calm and intentional: the grid shows larger app icons with readable labels on a dark surface; the
starting screen shows the rook mark and a progress indication instead of bare "Starting…" text;
the fallback screen explains in plain words that the device is in kiosk mode, why the app is not
showing, and offers Try again when available.

**Why this priority**: These are the screens end users (not the owner) see, so they shape how the
kiosk is perceived, but they are few and simple.

**Independent Test**: Start kiosk mode in multi-app mode with 3 or more apps and check the grid;
reboot to see the starting screen; set single-app mode to an app, disable or uninstall it and check
the fallback screen.

**Acceptance Scenarios**:

1. **Given** multi-app mode with several allowed apps, **When** the home grid shows, **Then** each
   app appears as a large icon with its full name readable (up to two lines) and the grid fills
   the screen width evenly on phones and tablets, in both orientations.
2. **Given** kiosk mode is starting, **When** the starting screen shows, **Then** it displays the
   rook mark and a progress indication on a dark background.
3. **Given** the pinned app is missing or fails to launch, **When** the fallback screen shows,
   **Then** it shows a clear title, a one-sentence reason and a prominent Try again button when a
   retry is possible.
4. **Given** any of these three screens, **When** someone performs the hidden admin gesture in the
   top-left corner, **Then** it opens the PIN screen exactly as in v0.5.0, and nothing on screen
   hints at where the gesture is.

---

### User Story 4 - Guided setup that feels like a step-by-step flow (Priority: P2)

A new owner provisions Bastion either with a computer or through self-provisioning over Wireless
debugging. The setup screens present this as a sequence of clear steps: a large header naming the
current step, a visible step indicator (for example "Step 2 of 4"), a checklist card with
done/not-done states, and the step's main action in the lower part of the screen. Success and
failure end screens are distinct and unmistakable.

**Why this priority**: Setup happens once per device but is the first impression, and its many
states (prepare, pairing, progress, done, failed) are currently plain text.

**Independent Test**: On a non-provisioned device, walk through self-provisioning from start to
"Bastion is now the device owner", and separately force a failure (for example wrong pairing code)
to see the failure screen and retry.

**Acceptance Scenarios**:

1. **Given** self-provisioning is in progress, **When** any step is shown, **Then** the screen names
   the step, shows which step of how many it is, and shows the step's main action as the most
   prominent control.
2. **Given** a prerequisite (Wi-Fi, accounts removed, developer options) is not met, **When** the
   prepare step shows, **Then** that item is visibly marked not done with its shortcut button next
   to it, and met items are visibly marked done.
3. **Given** provisioning finishes, **When** the done screen shows, **Then** it clearly reads as
   success; **Given** it fails, **When** the failure screen shows, **Then** it clearly reads as a
   failure with the reason and Try again / Cancel.
4. **Given** the setup checklist on the admin home (PIN set, exit combo service), **When** it is
   shown, **Then** it uses the same done/not-done styling as self-provisioning.

---

### User Story 5 - A refined Rook icon (Priority: P3)

The owner sees Bastion's icon on the launcher, in settings, in the recent-apps view and in themed
(monochrome) icon mode. It is still clearly the same rook, but better proportioned and detailed:
crisper battlements, a defined base, a visible gate, and it sits well inside every launcher mask
shape. The same rook appears inside the app as Bastion's brand mark (admin header, starting
screen).

**Why this priority**: The owner asked for a polish, not a new identity; it is visible but small in
scope.

**Independent Test**: Install the build and compare the icon on the launcher with circle, squircle
and rounded-square icon shapes, with themed icons on and off, and at the smallest size the launcher
uses.

**Acceptance Scenarios**:

1. **Given** the launcher uses any icon mask shape, **When** the icon shows, **Then** no part of
   the rook is clipped and it appears visually centred.
2. **Given** themed (monochrome) icons are on, **When** the icon shows, **Then** the rook is
   rendered in the launcher's theme colour with the gate still visible as a cut-out.
3. **Given** the icon at the smallest launcher size, **When** viewed, **Then** the battlements and
   the gate remain distinguishable.
4. **Given** the v0.5.0 icon and the new icon side by side, **When** the owner compares them,
   **Then** they recognise it as the same rook.

---

### User Story 6 - Choose Bastion's appearance (Priority: P3)

The owner opens Display and picks how Bastion looks: System (the default, following the device's
light/dark setting), Light or Dark. Every Bastion screen, including the kiosk home grid, starting
and fallback screens, switches immediately and keeps the choice after reboots and updates.

**Why this priority**: The dark design is the reference look, but owners whose devices run in light
mode, or whose kiosks sit in bright rooms, need Bastion to match.

**Independent Test**: With the device in light mode, confirm Bastion is light under System; switch
the device to dark and confirm Bastion follows; choose Dark and Light explicitly and confirm both
apply at once and survive a reboot.

**Acceptance Scenarios**:

1. **Given** a fresh install, **When** the owner opens Display, **Then** the appearance is System.
2. **Given** appearance System, **When** the device switches between light and dark, **Then** every
   open Bastion screen follows without a restart.
3. **Given** appearance Dark (or Light), **When** the device's own setting is the opposite, **Then**
   Bastion stays Dark (or Light).
4. **Given** the owner changes the appearance while kiosk mode is set up, **When** they return to
   kiosk, **Then** the kiosk-facing screens use the new appearance.
5. **Given** a configuration file exported before v0.6.0, **When** it is imported, **Then** the
   appearance is System and every other setting imports as before.

---

### Edge Cases

- **Large font and display size**: with system font size and display size at their maximum, no
  text is clipped or overlaps, headers wrap rather than truncate essential words, and every
  control stays reachable by scrolling.
- **Tablets and landscape**: on wide screens (including the owner's tablet in landscape), content
  does not stretch edge to edge; cards keep a readable maximum width, and thumb-reach placement
  gives way to a centred or two-column arrangement where a lower-half layout makes no sense.
- **Very long app names or many apps**: labels wrap to two lines and then ellipsise; a grid with
  more apps than fit on screen scrolls.
- **No apps loaded yet**: the home grid shows a short loading state instead of an empty screen.
- **Device language with longer words**: Bastion's own text is English only, but app labels
  follow the device language; on the home grid and in the app picker they wrap and ellipsise, and
  buttons and headers grow or wrap instead of cutting text.
- **Reduced motion**: when the system "remove animations" setting is on, transitions and the
  collapsing header snap rather than animate.
- **Appearance in both modes**: every screen, state and dialog is checked in both light and dark;
  nothing is legible in one appearance only.
- **Screen reader**: every control, status and icon-only button has a spoken label; the hidden
  admin corner remains unlabelled so it is not announced to kiosk users.
- **Rotating mid-task**: rotating the device or switching between one- and two-pane layouts keeps
  the open category page and any unsaved dialog input.
- **Leaving from a category page**: if the admin session ends, or the owner uses Back to kiosk
  while a category page is open, kiosk mode resumes exactly as in v0.5.0; the next unlock opens the
  admin home, not the last category page.
- **Knox unavailable**: the Samsung Knox category is absent from the list rather than shown empty
  or disabled.
- **Update and Knox states**: every state of the update card (checking, up to date, update
  available, downloading with percentage, verifying the download, installing, failed) and of the Knox card is styled and still
  reachable.

## Requirements *(mandatory)*

### Functional Requirements

**Scope and behaviour preservation**

- **FR-001**: The redesign MUST cover every screen and dialog Bastion shows: admin home and category
  pages, PIN screen, multi-app home grid, starting screen, fallback screen, setup checklist,
  not-device-owner guidance, self-provisioning steps, the app picker, the set-PIN dialog, and every
  confirmation, licence and update dialog.
- **FR-002**: The redesign MAY move, regroup, reorder and relabel controls and split screens into
  new pages, but MUST NOT add, remove or change the behaviour of any setting, action or kiosk
  policy, apart from adding the appearance setting (FR-019). Every control available in v0.5.0 MUST
  remain available with the same effect, and all existing policy tests MUST keep passing without
  changes to their expectations.

**Screen layout (One UI principles 1, 2 and 4)**

- **FR-003**: Every full screen with a title (admin home, category pages, PIN, setup steps) MUST be
  split into a viewing area at the top, holding only the title and at most one line of status or
  description with nothing to tap, and an interaction area below it holding every control. The only
  controls allowed in the title bar are back (left) and at most three actions (right).
- **FR-004**: On a phone in portrait the viewing area MUST open at roughly the top third of the
  screen with a large, centred title; it MUST collapse into a standard title bar as the content
  scrolls, expand again when scrolled back, and reopen collapsed or expanded as the user left it.
- **FR-005**: On a phone in portrait, each screen's primary action and the PIN keypad MUST sit in
  the lower half of the screen when the screen first opens. Page-level actions on setup steps MUST
  sit in a bar at the bottom of the screen.
- **FR-006**: On wide screens content MUST keep a readable maximum width. On a tablet in landscape
  the admin area MUST show the admin home and the selected category page side by side.

**Lists and settings (One UI patterns)**

- **FR-007**: Settings rows MUST be gathered into rounded containers separated by space, set on a
  background of a slightly different tone; a page with more than one group MUST name each group with
  a sub-header.
- **FR-008**: Each settings row MUST have a short title that fits on one line at default font size;
  a row with a current value MUST show it as a summary under the title in the accent colour; an
  on/off setting MUST have its switch at the right edge and MUST toggle when any part of the row is
  tapped. Explanatory text MUST appear on the setting's page beneath its group, not inside the row.
- **FR-009**: A setting that only applies when another setting is in a given state MUST appear
  disabled, with a one-line reason, while it does not apply (for example Status bar while Full
  screen is on).
- **FR-010**: Rare or destructive actions MUST be the last item on their page, shown in the error
  colour, and MUST ask for confirmation as in v0.5.0. "Destructive" means irreversible from inside
  Bastion (for example Remove Bastion as device owner); Stop kiosk is reversible and is not
  destructive.

**Admin structure and navigation**

- **FR-011**: The admin area MUST consist of an admin home and separate category pages (Kiosk,
  Display, Startup, Hardening, Backup & transfer, Updates, Samsung Knox when available, About), as
  described in User Story 1. The admin home MUST hold only the status card, the main kiosk action,
  blocking problems, setup guidance or checklist while they apply, and the category list.
- **FR-012**: Each category row MUST show an icon, the category title and a one-line summary of the
  category's current state; the Updates row MUST show a marker when a newer release is available.
- **FR-013**: Every v0.5.0 setting and action MUST be reachable in at most two taps from the admin
  home.
- **FR-014**: Back from a category page MUST return to the admin home; back from the admin home MUST
  behave exactly as back from the v0.5.0 admin screen. Leaving the admin area by any route (Back to
  kiosk, Stop kiosk, the session ending) MUST behave exactly as in v0.5.0, whichever page is open.
- **FR-015**: Moving between the admin home and category pages MUST NOT ask for the PIN again within
  one unlocked admin session.

**Dialogs and emphasis**

- **FR-016**: Choice and confirmation dialogs and pickers (app picker, set PIN, Install, Remove
  device owner) MUST rise from the bottom of the screen with their buttons
  side by side; progress and information dialogs MUST appear centred.
- **FR-017**: Each screen MUST have at most one high-emphasis (filled, accent) action; moderate
  actions MUST be tonal and low-emphasis actions text-only; destructive actions MUST use the error
  colour. Stop kiosk, the admin home's main action while kiosk is on, is that screen's one filled
  action and uses the error colour to set it apart from Start kiosk.

**Appearance, colour and type (Spotify-style presentation)**

- **FR-018**: Bastion MUST have a dark and a light appearance. The dark appearance is the primary
  design; the light appearance MUST use the same layout, hierarchy and accent, adjusted for a light
  background.
- **FR-019**: The owner MUST be able to choose the appearance as System (the default), Light or
  Dark, in the Display category. System MUST follow the device's light/dark setting, including when
  it changes while Bastion is open. The choice MUST apply at once to every Bastion screen, including
  the kiosk-facing ones, without a restart, and MUST survive reboots and updates.
- **FR-020**: Bastion MUST use exactly one accent colour: its existing green, brightened for dark
  backgrounds and deepened as needed for light ones so both meet FR-034. It MUST be used for the
  primary action, selected states, current-value summaries and key status. Warnings and errors MUST
  use a separate error colour. The accent MUST NOT come from the device wallpaper or system colour
  theme.
- **FR-021**: Typography MUST use a short scale with a large, bold display style for screen titles,
  a distinct style for group sub-headers and card titles, and readable body text; at most two
  typefaces in total.
- **FR-022**: Corners MUST be consistently rounded from one small set of radii (containers,
  dialogs, keys) and primary buttons MUST be pill-shaped.

**Kiosk-facing screens**

- **FR-023**: The multi-app grid MUST show each allowed app as a large icon with its label, sized
  for use at arm's length, and MUST adapt the number of columns to screen width.
- **FR-024**: The starting screen MUST show the rook brand mark and a progress indication.
- **FR-025**: The fallback screen MUST show a title, a plain-language reason and, when available, a
  prominent Try again action.
- **FR-026**: The hidden admin gesture area and hardware exit combo MUST keep working exactly as in
  v0.5.0 on every kiosk-facing screen, and no visual element MUST cover, reveal or hint at the
  gesture area.

**PIN screen**

- **FR-027**: The PIN keypad MUST use large touch targets, show entered digits only as dots, and
  give a visual and a non-visual cue on a wrong entry.
- **FR-028**: While PIN entry is rate-limited the keypad MUST appear disabled and a countdown of the
  remaining wait MUST be visible.

**Setup**

- **FR-029**: Self-provisioning MUST show the current step name in the viewing area, its position in
  the sequence, and done/not-done state for each prerequisite Bastion can check before it connects
  (it can't see accounts, so that one shows no state); success and failure end states MUST be
  visually distinct.

**Icon and brand mark**

- **FR-030**: The launcher icon MUST remain a rook, refined in proportion and detail, on the accent
  green, and MUST stay an adaptive icon with a separate monochrome layer for themed icons.
- **FR-031**: The icon MUST fit within the adaptive-icon safe zone under every mask shape and remain
  legible at the smallest launcher size; in the monochrome layer the gate MUST read as a cut-out.
- **FR-032**: The same rook MUST be available inside the app as a brand mark for the admin home and
  starting screen, legible in both appearances.

**Accessibility, motion and constraints**

- **FR-033**: The redesign MUST follow the Design Principles section; where a requirement here and
  a principle seem to disagree, the requirement wins.
- **FR-034**: In both appearances, text MUST meet a contrast ratio of at least 4.5:1 against its
  background (3:1 for large text and essential non-text elements such as switch tracks and focus
  outlines).
- **FR-035**: Every interactive element MUST have a touch target of at least 48 × 48 dp and a spoken
  label for screen readers (except the hidden admin gesture area).
- **FR-036**: All screens MUST remain usable with system font size and display size at maximum.
- **FR-037**: Motion MUST be short and purposeful, and MUST be turned off when the system's
  remove-animations setting is on.
- **FR-038**: The design MUST NOT use Samsung's or Spotify's logos, names, proprietary typefaces or
  signature brand colours; it follows their principles only.
- **FR-039**: All visual assets, including any typeface, MUST ship inside the app and work with no
  network connection; any bundled typeface MUST be openly licensed and listed in the in-app
  licences.

### Key Entities

- **Admin category**: one page of the admin area (title, one-line state summary, the settings and
  actions it holds, whether it is shown on this device).
- **Appearance**: the owner's choice of System, Light or Dark; part of the saved configuration and
  of exported configuration files.
- **Design tokens**: the shared set of colours (surfaces, text, one accent, error), type styles,
  corner radii, spacing steps and motion durations every screen draws from.
- **Rook mark**: the single rook drawing used for the launcher icon (colour and monochrome layers)
  and the in-app brand mark.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the settings and actions in v0.5.0 are present and behave the same in v0.6.0,
  confirmed by a screen-by-screen checklist in the quickstart and by the existing automated tests
  passing unchanged.
- **SC-002**: Starting kiosk mode from a freshly opened admin home takes no more taps than in
  v0.5.0, and on a phone in portrait the Start/Stop kiosk button is visible without scrolling.
- **SC-003**: The owner can state kiosk state, mode and locked app(s) within 5 seconds of opening
  the admin home, and the current state of every category without opening any of them.
- **SC-003a**: 100% of v0.5.0 settings and actions are reachable in at most two taps from the admin
  home, and the admin home fits on one phone screen in portrait with no more than one scroll.
- **SC-004**: 100% of text and essential non-text elements on every screen meet the contrast
  ratios in FR-034, in both appearances.
- **SC-005**: At maximum system font and display size, 0 screens have clipped, overlapping or
  unreachable content.
- **SC-006**: On a phone in portrait, 100% of PIN keypad keys and every screen's primary action are
  in the lower half of the screen on first open.
- **SC-007**: The refined icon is unclipped under circle, squircle and rounded-square masks, shows
  the gate in themed mode, and the owner recognises it as the same rook.
- **SC-007a**: Changing the appearance updates every open Bastion screen within 1 second, with no
  restart, and the choice is still in effect after a reboot.
- **SC-007b**: 100% of screens pass the quickstart's design review list: viewing and interaction
  areas split, settings grouped in rounded containers with sub-headers, current values shown as
  accent summaries, at most one high-emphasis action, choice dialogs at the bottom.
- **SC-008**: The owner signs off that every screen in the quickstart's screenshot list looks
  finished and consistent, with no screen still reading as "barebone".

## Assumptions

- The owner's tablet (Samsung, landscape-capable) and an ordinary phone are the reference devices
  for layout checks; both are covered by FR-005 and FR-006.
- "Spotify and Samsung principles" means the principles and patterns in the Design Principles
  section, not their brand identity (FR-038). Some patterns (rounded grouped containers, accent
  value summaries) come from Samsung's own apps rather than its published guidelines.
- Category icons on the admin home are simple glyphs in the accent colour family, not One UI's
  multi-coloured icons, to keep to a single accent.
- Settings search and "looking for something else?" suggestions are left out: with eight categories
  every setting is two taps away, and constitution principle VI applies.
- The appearance is the only new setting. It is saved with the rest of the configuration and
  included in exported files (extending 002 FR-003); files without it import as System. No wallpaper
  or kiosk branding options are added; that would be a separate feature.
- Kiosk-facing screens show the rook mark only on the starting screen; the home grid and fallback
  stay neutral so the kiosk does not advertise Bastion to end users.
- The status-bar icon of the self-provisioning notification (a shield) is out of scope and stays as
  is.
- Most acceptance scenarios here are visual and are verified through on-device checks and a
  screenshot list in the feature's quickstart (constitution principle V); any measurable rule that
  can be checked without a device, such as colour contrast of the design tokens, gets an automated
  test.
- Version v0.6.0 is a minor release: existing settings carry over with the appearance set to
  System, and the in-app updater from 004 delivers it as usual.
- Choosing the effective appearance from the setting and the device's mode is a decision with an
  automated test (constitution principle V).
