# Research: Admin Page Transitions

## R1. Transition mechanism

- **Decision**: Each host keeps a `SeekableTransitionState` of what it shows: `AdminCategory?` for
  the admin screen, `SetupStep` for setup. It renders through
  `rememberTransition(state).AnimatedContent(transitionSpec = …)`. A `LaunchedEffect` on the
  wanted value calls `animateTo` (or `snapTo` when the decision is `NONE`).
- **Rationale**: animation 1.13.1 (BOM 2026.12.00) already ships these APIs (signatures checked in
  the cached aar). A seekable state is what lets predictive back (R2) drag the same transition the
  slide-out uses. An interrupted `animateTo` continues from the current fraction (FR-004).
- **Alternatives**: Navigation Compose or Navigation 3 bring transitions and predictive back, but
  they add a library and replace `AdminNavState` (Principle VI). A plain `AnimatedContent` can't
  be seeked by a gesture.

## R2. Predictive back

- **Decision**: In one pane with a page open, `PredictiveBackHandler` collects the gesture and
  calls `seekTo(event.progress, targetState = null)`. On completion it calls `nav.reset()`, and the
  `LaunchedEffect` animates the rest of the way from the current fraction. On cancellation, a
  coroutine from `rememberCoroutineScope` calls `animateTo(currentState)` to settle back, then the
  `CancellationException` is rethrown. `AdminActivity` gets
  `android:enableOnBackInvokedCallback="true"`, so Android 14 and 15 deliver progress events.
  Android 16+ with targetSdk 36 already does, and the owner's tablet runs API 37.
- **Rationale**: on API 33 and lower, the handler gets a single completion event, so back plays
  the normal slide-out (FR-008). With animations off, the handler ignores progress and just
  resets (FR-011).
- **Alternatives**: a system-drawn preview through a separate activity per page would change the
  app's structure (FR-015).

## R3. Motion shapes and timing

- **Decision**:
  - **Forward** (home → page): the page slides in from full width at the trailing edge, on top
    (`targetContentZIndex = 1`). The home slides out a quarter of its width toward the leading
    edge and fades to 0.
  - **Back**: the reverse, with the page kept on top (`targetContentZIndex = -1` for the incoming
    home).
  - **Fade**: the old page fades out over 90 ms, then the new one fades in over 210 ms.
  - Duration `Motion.PAGE = 300` ms, easing `CubicBezierEasing(0.2f, 0f, 0f, 1f)`, the Material 3
    emphasised curve.
  - Offsets use `LayoutDirection` so "trailing" is right in LTR and left in RTL (FR-014).
  - `SizeTransform(clip = false)` stops the container from resizing between pages.
- **Rationale**: this is Material's forward/back pattern for list → detail, and fade-through for
  peer switches. 300 ms falls in FR-003's 250–400 window.

## R4. Animation setting

- **Decision**: Compose's window recomposer already applies `Settings.Global.ANIMATOR_DURATION_SCALE`
  through `MotionDurationScale`, so 0.5× halves every duration with no code (FR-011). The decision
  also takes `animationsOn` from `rememberAnimationsEnabled()` (008), and `NONE` snaps outright, so
  the result doesn't depend on that platform behaviour.

## R5. Keeping state

- **Decision**: The admin home is wrapped in `rememberSaveableStateHolder().SaveableStateProvider("home")`
  everywhere it's drawn, so its scroll position survives a page visit and a pane switch. Pages are
  not wrapped: a page still opens fresh, as today. The `AnimatedContent` call is the same in one
  and two panes. Only the content lambda branches, so a page keeps its tree position across a
  rotation or resize. A pane switch snaps (FR-012).
- **Rationale**: the existing comment in `AdminNav` relies on the page's tree position staying put.
  The home was previously dropped and rebuilt, losing its scroll position.
- **Guard**: in two panes the home is drawn in the fixed list pane only. The content lambda draws
  nothing for `null` there, so the same saveable key is never composed twice.

## R6. Input while moving

- **Decision**: Content whose `EnterExitState` target is `PostExit` gets a pointer-input modifier
  that consumes every event in the `Initial` pass (FR-005).

## R7. Screen readers

- **Decision**: The page area carries `semantics { paneTitle = category.title }`. Compose reports a
  pane change, and TalkBack announces the title once (FR-013).

## R8. Setup flow

- **Decision**: `SetupScreen` animates only its body (`when (step)`). The title and bottom bar
  change at once, as the scaffold already handles them.
  - Moving to a later step (by `SetupStep` order) slides forward.
  - Entering or leaving `Failed` fades.
  - Anything else, such as a retry back to an earlier step, fades.
  - The activity draws nothing for `Cancelled`.
