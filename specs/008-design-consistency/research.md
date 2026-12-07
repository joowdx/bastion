# Research: Design Consistency

## R1. Where Bastion learns that animations are off

**Decision**: one live `MotionPreference` read from `Settings.Global.ANIMATOR_DURATION_SCALE`
through a `ContentObserver`. Animations count as off when the value is `0`; a missing value counts
as on (`1`). A composable `rememberAnimationsEnabled()` exposes it as state. The existing
one-shot version in `ui/theme/Shapes.kt:51` is replaced, so `motion(ms)` (used by `PinActivity` and
`ExtendedTopBar`) also follows live changes.

**Rationale**: Compose's own animation clock takes its duration scale from the same global setting
and also watches it live. Reading the same value means Bastion switches to the still form at the
moment Compose would freeze the spinner, which FR-009 and SC-004 require. Kiosk's "Turn off
animations during kiosk" writes all three scales (`appcontrol/Animations.kt:22`), and the owner's own
"Remove animations" also sets the animator scale to 0. Both cases are therefore covered (spec edge
case "The owner turned animations off themselves").

**Alternatives considered**:
- `ValueAnimator.areAnimatorsEnabled()`: correct value, but there is no change notification. The
  current code reads it once and goes stale when kiosk start changes the setting mid-screen. That is
  exactly the v0.8.1 bug.
- Reading Compose's `MotionDurationScale` from the coroutine context: internal behaviour, not a
  documented contract.
- Window and transition scales: they don't affect Compose indicators, so they are not consulted.

## R2. The still busy mark

**Decision**: a still hourglass icon (`res/drawable/ic_hourglass.xml`, Material Symbols "hourglass
top", Apache 2.0, the same family as the existing icons) in the accent colour, at the spinner's size,
always paired with a text label. For buttons: the button keeps its size, shows the hourglass followed
by the busy label ("Starting…", "Stopping…") and is disabled. A new shared component
`BusyIndicator(label, …)` picks the moving or still form from R1.

**Rationale**: an hourglass reads as "wait" without motion. The label carries the meaning for the
owner and for spoken feedback (FR-008, FR-011). The icon ships inside the app (005 FR-039).

**Alternatives considered**:
- A still partial ring: it looks like a frozen spinner, which is exactly what FR-009 forbids.
- Text only ("…"): too weak beside the other rows. The label alone doesn't show that the state is
  busy rather than finished.
- A slow pulse or fade: still motion, so it is off-limits under FR-037.

## R3. Step position for an app control run

**Decision**: each run kind has a fixed, ordered list of steps:
- QUIET: turning on wireless debugging, connecting, reading apps, closing apps, restricting apps,
  releasing apps, turning off wireless debugging (7).
- RESTORE: turning on wireless debugging, connecting, releasing apps, turning off wireless debugging
  (4).

The position is the current step's index in that list, so a skipped step is passed over and the
position only moves forward. The bar fills to `position / total`. A pure function
`RunProgress.of(kind, step)` computes it.

**Rationale**: the runner decides which steps run only after reading apps (`plan.stop`,
`plan.restrict`, `plan.release`) and after turning debugging on (whether to turn it off). If the total
were counted from the steps that actually run, it would change mid-run and the bar could move
backwards: 3 of 4 is 0.75, then 4 of 6 is 0.67. A fixed list never goes backwards and never claims
more than the list. The spec's assumption about counting only the steps a run takes is replaced by
this. Its intent, that "step n of m" never jumps backwards, is kept.

`PAIRING` and `CHECKING_ACCESS` belong to the setup flow and are never emitted by the runner
(`AppControlRunner.kt:15`). They are not in the run lists. If one appears anyway, it shows without a
position rather than crashing.

**Alternatives considered**:
- Announcing the total once the plan is known: the total still jumps once, and the run's early steps
  have none.
- No position at all, only the step name: this fails FR-002 and FR-007.

## R4. Where each App control element goes

**Decision**: the admin home shows app control only inside the status card (the kiosk card in
`AdminHome.kt:106-126`):
- Running: a line such as "Quieting apps · step 3 of 7 · Reading apps" and a still bar.
- Waiting for Wi-Fi: a status line.
- Failure, restrictions owed while kiosk is off, or setup needed: one `WarningRow` that opens
  Hardening (`onOpen(AdminCategory.HARDENING)`).

The separate `AppControlStatus` group and `showAppControl()` are removed. The last run's result
becomes the summary of the "Quiet other apps" row on the Hardening page. The "Couldn't handle" list
becomes an `InfoRow` in the Performance group. "Set up app control" stays directly under the disabled
row there. The full mapping is in contracts/admin-home-app-control.md.

**Rationale**: 005 contracts/admin-navigation.md defines the status card as "state, mode, app(s);
problems as warning rows, each opening its category". Hardening owns both app control settings, so it
is the category to open, and the place for results and per-app detail. Every 006 element keeps a
place at most two taps from home (FR-015).

**Alternatives considered**:
- Keeping a slimmer App control group: it still breaks FR-001.
- A new "App control" category page: a new category for one setting pair, which goes against
  principle VI and the 005 category list.
- Showing a successful last run in the status card: 005 principle 1 says to focus on the task. A
  routine success isn't something the owner needs on every visit.

## R5. Inventory of in-progress places (FR-010)

**Decision**: contracts/progress-indicators.md lists every place, with the form each one takes. It
covers 12 Compose places, from the scan of `CircularProgressIndicator`, `LinearProgressIndicator` and
busy buttons, plus one system notification. The scan found no infinite transitions or animation-based
loaders. The pairing notification's progress bar (`PairingNotification.kt:57`) is drawn by the system
and follows the system's own setting. It is listed as outside Bastion's drawing.

## R6. Row and page fixes for 006 and 007 (FR-012–FR-014)

**Decision**:
- Hardening › Performance titles become "Quiet other apps" and "Turn off animations". The "during
  kiosk" scope and the explanations move into the group footer.
- Summaries show the current value. "Quiet other apps" shows the last run's result, "Waiting for
  Wi-Fi", "Needs setup" or "While kiosk runs". "Turn off animations" shows "While kiosk runs" when on.
- The disabled reasons stay.
- The setup flow (`SelfProvisionActivity` in app-control mode) and Remove device owner's restore
  wait already use bottom dialogs and one filled action. Only their progress forms change (R5).
- 007 added no rows or dialogs. Only the Start and Stop busy form changes.

**Rationale**: 005 FR-008 requires a one-line title, the current value as an accent summary and
explanations beneath the group. The present summaries are explanations.

## R7. Keeping the design check in later features (FR-017)

**Decision**: amend the constitution's Development Workflow with one bullet, a MINOR bump from 1.5.0
to 1.6.0 via `/speckit-constitution`. The bullet says that a feature which adds or changes a screen
records, in `quickstart.md`, a design check naming each screen and the 005 Design Principles checked,
and that a feature changing no screen says so in one line. This feature's own quickstart is the first
example.

**Rationale**: every plan reads the constitution in its Constitution Check, so the rule is seen where
it applies. No template change is needed.

**Alternatives considered**:
- Editing the plan template: quickstart content is generated per plan, so the template has no
  quickstart section to carry the rule.
- A note in README: plans don't read it.

## R8. Testing

**Decision**: the decisions are pure Kotlin with JVM tests (principle V):
- `MotionPreference.from(scale)`.
- `RunProgress.of(kind, step)`.
- `HomeAppControl.of(phase, status, active, setup, config)`, which picks Running, Waiting, Warning
  or nothing for the status card.
- The Hardening summary text.

The visual checks are on-device steps in quickstart.md. The project has no Compose UI-test or
Robolectric dependency, and adding one isn't justified for this feature (principle IV).
