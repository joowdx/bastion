# Quickstart: Admin Page Transitions

## Build and unit tests

```bash
./gradlew assembleDebug testDebugUnitTest lint
```

Expect exit code 0. `PageMotionsTest` covers every rule in [data-model.md](data-model.md).

## Device checks

Install the release built from this branch's tag. Settings are read with adb only; nothing on the
device is changed by the checker.

```bash
adb shell settings get global animator_duration_scale
```

1. **Forward and back (US1)**: phone, or tablet in portrait. With animations on, open each
   category. The page slides in from the right and the home drifts left and fades. Go back with
   the header control, the back button and the back gesture. Each time the page slides out and the
   home is at its earlier scroll position. Motion starts the moment the finger lifts (FR-003).
2. **Interrupt (US1-4, SC-004)**: tap a category and press back at once. The change reverses
   without a blank frame. Tap categories quickly ten times, then back. The screen ends on one
   settled page.
3. **Leaving page ignores taps (US1-5)**: open a page and tap the home's rows while it slides in.
   Nothing else opens.
4. **Predictive back (US2)**: Android 14 or later. Start the back gesture and hold. The page
   follows the finger with the home behind it. Cancel: the page stays, with its dialog and typed
   text kept (SC-003). Complete: the page leaves with no jump. From the admin home, back leaves the
   admin screen exactly as before (US2-5). On an Android 13 or earlier device, if one is at hand,
   back plays the plain slide-out (US2-4); otherwise this rests on the platform delivering a
   single completion event (research.md R2).
5. **Two panes (US3-1)**: tablet in landscape. Choose three categories in turn. The page area
   fades and the list doesn't move.
6. **Rotation (FR-012)**: with a page open and a dialog showing, rotate. There's no transition,
   and the page and dialog stay.
7. **Setup (US3-2, US3-3)**: run "Set up app control". Steps slide forward; a failure, for
   example Wi-Fi off at Pair, fades in.
8. **Animations off (US1-3, US3-4, SC-002)**: with the remove-animations setting on, repeat 1, 5
   and 7. Every change is instant.
9. **TalkBack (FR-013)**: open a category. The page title is announced once.

## Results (2026-12-08, SM-X133, Android SDK 37, v0.11.0, animator scale 0.5, portrait one pane)

- 1 Forward and back: pass (checked with the back key; a screen recording shows
  the page sliding in from the right over the home and out again).
- 4 Predictive back: pass. The page follows the finger with the home behind; a cancelled swipe
  settles back on the page; a completed swipe slides off with no jump and lands on the home.
- 2, 3, 6, 9 not checked: need fast manual taps, rotation or TalkBack.
- 5 Two panes: pass (landscape, owner rotated). Display, Startup and About in turn: the page
  area fades out then in, the list stays still and only its highlight moves.
- 7, 8 not checked: need running setup or changing the animation setting, which the checker
  doesn't do on the owner's device.
