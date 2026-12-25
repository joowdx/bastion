# Contract: Kiosk Dock (admin home bottom bar)

## Layout

- Admin home header: RookMark + "Bastion"; no status line (FR-001).
- Content: not-device-owner card or, for a device owner, a group of problem rows (no-apps warning,
  app-control warning) only when one applies, then the setup checklist, then Settings (FR-002).
- Bottom bar (device owner only, FR-003), top to bottom:
  1. State line, `bodyMedium`, `onSurfaceVariant`, wraps (FR-004).
  2. Hours next/hold line and skipped line when kiosk hours are on (009 wording).
  3. Run line (step or waiting) when present.
  4. Button row, 52dp tall: [Back to kiosk (tonal)] [main (ProgressButton)]. If any label the dock
     can show wouldn't fit on one line in half the row (large fonts), the buttons stack at full
     width instead, main on top, and labels may wrap. The choice depends only on the font and the
     width, so it never changes during a start or stop.
- One pane: full width. Two panes: the 400dp home pane's width.

## Motion (all durations through `motion()`)

| Change | Motion |
|--------|--------|
| Back share 0.5 ↔ 0 | 300 ms emphasized; Back fades with its share. Stacked, the dock's height follows the share and Back slides out below the main button |
| Main colour START ↔ STOP, enabled ↔ disabled look | 300 ms colour animation |
| Label change | 150 ms crossfade, same width |
| Fill alpha in/out | 250 ms |
| Steps fraction | 300 ms emphasized, never decreases within a run |
| Sweep | 1.2 s linear loop; absent with animations off |
| Line appears/disappears | 250 ms fade + expand/shrink; dock height animates |
| State text change | 150 ms crossfade |

## Interaction

- A tap on the main button while `mainEnabled` is false does nothing; no ripple (FR-017).
- Back can't be tapped from the frame the stop begins (FR-008).

## Accessibility

- The state lines form one merged, polite live region (FR-016).
- The main button reads its label; with a fill it adds `progressDescription`. A stepped fill
  reports its range as progress info.
- Touch targets: 52dp-tall buttons; Back isn't hit-testable once its width drops under 48dp.
