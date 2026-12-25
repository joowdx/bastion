# Research: Kiosk Dock

## R1. One persistent row, widths by an animated fraction

- **Decision**: The dock row is a custom `Layout` with two children, "Back to kiosk" and the main
  button. An animated `backShare` (0 or 0.5) sets Back's width to `share × (width − gap)` and the
  gap to `gap × share / 0.5`. The main button takes the rest. Back is measured at that width with
  a one-line, unwrapped label clipped to its bounds, fades with the share, and isn't placed or
  hit-tested below 1 px. When a label wouldn't fit in half the row the two stack
  (contracts/kiosk-dock.md "Layout"), so a label is never clipped at rest.
- **Rationale**: Both buttons exist in every running/stopping frame, so the width change is
  continuous; nothing is swapped out (FR-013). A `Row` with weights can't take a weight of 0.
- **Alternatives**: `AnimatedVisibility(shrinkHorizontally)` on Back. It works, but the main
  button's width follows Back's clip one frame late, which can show a seam; `Row` weights were
  rejected as above.

## R2. One main button for both Start and Stop

- **Decision**: The same `ProgressButton` slot is Start or Stop. Its container colour animates
  (`animateColorAsState`) between primary (Start) and error (Stop), and its label crossfades.
  While a start or stop is in progress it keeps its colour and ignores taps, instead of going to
  Material's disabled grey.
- **Rationale**: Stop → Start after a stop then becomes a colour and label morph on a button that
  is already full width, which is the "no flash" requirement. Disabled grey mid-switch was the
  flash in today's bar.

## R3. Fill drawing

- **Decision**: Draw the fill behind the label in the button's own shape: a band of the content
  colour at 18% alpha. A stepped fill draws from the leading edge to `animateFloatAsState(fraction)`.
  A sweep is a 35%-wide band moved by `rememberInfiniteTransition` (1.2 s linear, leading →
  trailing). Fill alpha animates in and out, so a sweep hands over to a stepped fill by
  crossfading. With animations off there's no sweep. The button shows the still hourglass beside
  its label, as 008's busy-button rule does, and a stepped fill shows at its value at once.
- **Rationale**: Material's progress indicators can't be clipped into a filled pill without a
  second surface, and `NoRawProgressTest` keeps them in Busy.kt.

## R4. Relation to 008's progress forms

- **Decision**: The dock's stepped fill grows smoothly with animations on. 008 FR-007 made the
  Steps form a still bar so it looks the same in both motion modes. 011 FR-013 explicitly asks for
  continuous motion here, and with animations off the fill still snaps, so 008's goal
  (nothing frozen or misleading with animations off) holds. Other Steps bars stay as they are.

## R5. Text and height

- **Decision**: The state line `Crossfade`s on its text. The hours, skipped and run lines are
  each an `AnimatedVisibility(fadeIn + expandVertically / fadeOut + shrinkVertically)`. The dock
  column has `animateContentSize`. The dock is the scaffold's bottom bar, under a weighted, top-
  anchored scroll area, so a height change only moves the scroll area's bottom edge. Nothing
  above the dock moves (FR-013).

## R6. No replay on rotation or pane switch

- **Decision**: Rely on `animate*AsState`, `Crossfade` and `AnimatedVisibility` starting at their
  target on first composition (`AnimatedVisibility` with `initiallyVisible` = the current
  value via `MutableTransitionState(visible)`). Rotation and a pane switch compose the home fresh,
  so the first frame is the current stage (FR-015).

## R7. Which runs fill the button

- **Decision**: An app-control run fills the main button only while kiosk is off and no start or
  stop is in progress (in practice the restore after a stop, or setup from Hardening). While kiosk
  runs, a run shows only in the state line (FR-012). Waiting shows "Waiting for Wi-Fi to … apps."
  in the state line. Failures stay in the existing app-control warning row (spec FR-010).
- **Rationale**: Stop must never look blocked by a run; start must never wait for one
  (constitution III).
