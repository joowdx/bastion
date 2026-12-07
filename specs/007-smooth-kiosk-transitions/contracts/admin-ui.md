# Contract: Admin Screen During a Switch

## Bottom bar on the admin home

| State | Bottom bar |
|-------|------------|
| Kiosk off, `IDLE` | **Start kiosk** (enabled only when nothing blocks start), as today |
| `STARTING` | **Start kiosk** shows a small progress indicator in place of its label, and is disabled |
| Kiosk on, `IDLE` | **Back to kiosk** and **Stop kiosk**, as today |
| `STOPPING` | **Back to kiosk** is disabled. **Stop kiosk** shows a progress indicator and is disabled |

- The bar is chosen from `switching` first, then from `state.active`. So the bar doesn't flip to
  Start kiosk partway through a stop, even though stop writes `active = false` first.
- The progress indicator appears in the same frame as the tap. The screen keeps drawing while
  the switch runs (SC-002, SC-005).
- The status line ("Kiosk on" / "Kiosk off") changes when the switch returns to `IDLE`.
- Accessibility: while a switch runs, the busy button's label stays readable ("Starting kiosk",
  "Stopping kiosk") through its content description. The polite live region already on the
  status text announces the result.

## Screens

- **Stop**: the admin screen stays the same activity instance and stays on the admin home page.
  It is not reopened (FR-001, FR-003).
- **Start**: the admin screen finishes only after the kiosk home has been asked to open (as
  today).
- **During a session**, PIN and admin open in the kiosk home's task (research R3). From the
  admin's point of view nothing changes: the corner taps and the exit combo open the same PIN
  screen, then the same admin screen.
