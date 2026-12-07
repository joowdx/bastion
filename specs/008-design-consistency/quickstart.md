# Quickstart: Design Consistency

## Automated

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

Expected: exit 0, with new tests for `MotionPreference`, `RunProgress`, `HomeAppControl` and the
Hardening summary text passing.

## On-device checks

A person runs these, because they change device settings. Use a release build on the test tablet,
with "Quiet other apps" and "Turn off animations" both on.

1. **Home during a run (US1, US2, FR-001, FR-002, FR-007)**: start kiosk and open the admin area at
   once with the exit combo and PIN. The home shows the viewing area, the status card, the Settings
   list and the bottom bar, with no App control section. The status card shows "Quieting apps · step
   n of 7", the step text and a still bar. The step advances without leaving the screen.
2. **Still forms (US2, FR-008, FR-009, SC-002)**: animations are now off. Check that no indicator
   moves or looks frozen: the Stop button while stopping, the App picker (Kiosk › Apps), and the
   multi-app grid loading if multi-app mode is used. Each shows the hourglass with its label.
3. **Live switch (FR-009, SC-004)**: from the admin home with kiosk off and animations on, tap Start
   kiosk. While the button is busy, kiosk turns animations off. The button changes from the moving
   indicator to the hourglass and "Starting…" within a second, and the start completes normally.
4. **Success adds nothing (FR-005)**: after the run, the status card shows only the state, mode and
   apps. Hardening › Performance › "Quiet other apps" shows "Quieted <n> apps at <time>. <m> closed."
5. **Warning row (FR-003, US1 scenario 3)**: turn Wi-Fi off, then stop kiosk. The status card shows
   one warning row ("… apps still restricted …"). Tapping it opens Hardening, which shows the same
   warning at the top of Performance. On the two-pane tablet layout, Hardening opens in the detail
   pane. Turn Wi-Fi back on and confirm the row clears after the restore.
6. **Waiting (FR-004)**: with Wi-Fi off and a run owed, the card shows "Waiting for Wi-Fi to restore
   apps." with no warning styling.
7. **Owner's own setting (edge case)**: with kiosk off, the person turns on Settings › Accessibility ›
   Remove animations and opens Updates › Check. It shows the hourglass and "Checking…". Turn the
   setting back off afterwards.
8. **Largest font (005 FR-036)**: at maximum font and display size, the progress line and warning row
   wrap and the bar stays visible.
9. **Nothing reachable lost (FR-015, SC-006)**: every element of the 006 App control section
   (step line, last result, owed warning, failure, failed apps, Set up app control) is found within two
   taps of home, using the mapping in contracts/admin-home-app-control.md.
10. **Animations on (US2 scenario 4)**: turn "Turn off animations" off in Hardening, then start kiosk
    and open the admin home during the run. The status card shows "Quieting apps · step n of 7" with
    the still bar, and the Start and Stop buttons show the moving indicator while busy, as before
    this feature.
11. **Failed apps listed (US3 scenario 3, FR-006)**: after a run that couldn't handle some apps (for
    example, one where an app refused to stop), open Hardening › Performance. A "Couldn't handle" row
    lists those app names, and the admin home shows nothing about them.

## Design check (FR-017, constitution Development Workflow)

| Screen | Principles checked | Result |
|--------|--------------------|--------|
| Admin home (status card with app control) | Focus on the task; viewing and interaction areas; status card problems as warning rows that open their category; one emphasis; motion off with the system setting | Pass (build and previews). The App control group is gone; run progress, Wi-Fi wait and one warning row sit in the status card, and the warning opens Hardening. The bottom bar keeps the single filled action. |
| Hardening › Performance | Row anatomy (one-line title, accent current value, explanation beneath the group); dependent settings disabled with a reason | Pass (build and previews). Titles "Quiet other apps" and "Turn off animations"; summaries carry the last run or "While kiosk runs"; explanation in the footer; disabled reasons unchanged, with Set up app control directly under the quiet row. |
| Busy buttons (Start, Stop, others) | One emphasis; 48 dp targets with spoken label; motion off | Pass (build). Size unchanged; spoken "Starting…" / "Stopping…"; hourglass plus label when animations are off. |
| Updates, About restore, App picker, Starting screen, App grid, Setup steps | Progress readable with motion off; spoken labels | Pass (build; NoRawProgressTest). Every place uses `BusyIndicator` or `StepProgress`. Setup and Remove device owner keep one filled action per screen; PIN confirmation is a bottom dialog and Licences a centre dialog (005 FR-016, FR-017). |

On-device checks 1–11 are still to be run by a person on a release build.

## Baseline (T001)

2026-12-07, before any 008 code: `./gradlew assembleDebug testDebugUnitTest lint` exits 0 on
`fe7e273`.
