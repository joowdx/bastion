# Quickstart: UI Redesign and Refined Rook Icon

This guide checks the scenarios in [spec.md](spec.md) that automated tests can't cover. Run it on
a **test** phone (Android 11+), and as screenshots on the owner's tablet from a release the owner
cuts. Never install directly on the owner's tablet.

## Prerequisites

- A debug build: `./gradlew assembleDebug testDebugUnitTest lint`. This must pass (constitution
  V). It includes `PaletteContrastTest`, `AppearanceTest`, `AdminCategoriesTest`, `SetupStepsTest`
  and the extended `ConfigCodecTest` / `ImportPreviewTest`.
- A phone provisioned as in the 001 quickstart, with at least four launchable apps installed.
- A configuration file exported from v0.5.0 (for check 6.5).

## 1. Behaviour preserved (SC-001)

Walk through [contracts/admin-navigation.md](contracts/admin-navigation.md) row by row. Each
v0.5.0 control must be found in the place listed and must do what it did in v0.5.0:

- start and stop kiosk;
- change mode and apps;
- full screen and status bar;
- boot behaviour;
- each hardening switch;
- export and import;
- check for updates;
- Knox (on a Knox device);
- set and change the PIN;
- exit combo;
- licences;
- remove device owner: cancel at the confirmation.

## 2. Admin home and category pages (US1)

1. With kiosk off and a valid config, open Bastion. The status card reads "Kiosk off", with the
   mode and app(s). Start kiosk is the only filled button, sits in the bottom bar in the lower half
   of the screen, and is visible without scrolling. The whole home, category list included, is
   seen with at most one scroll (SC-003a).
2. Count the taps from opening Bastion to kiosk running. It must be no more than in v0.5.0
   (SC-002).
3. Each category row shows a summary matching the current settings (SC-003). Change the mode and
   go back: the Kiosk summary has updated.
4. Choose single-app mode with no app. A warning appears on the status card and Start kiosk is
   unavailable. Tap the warning: the Kiosk page opens.
5. Open every category and press back each time: the home returns. Press back on the home: same as
   v0.5.0.
6. Start kiosk, unlock with the PIN, open Hardening and tap Back to kiosk. The kiosk resumes.
   Unlock again: the home opens, not Hardening.
7. Rotate on a category page with a dialog open and half-typed input (for example the set-PIN
   dialog): the page, the dialog and the input are all kept.
8. On a tablet in landscape: the home and the category page are side by side, and no row stretches
   across the whole screen.
9. Make a newer release available (or use a dev feed): the Updates row shows the marker.

## 3. PIN screen (US2)

1. Phone in portrait: every key is in the lower half of the screen (SC-006).
2. Enter a wrong PIN: the dots clear and shake, an error line appears and the phone vibrates. With
   TalkBack on, the error is announced.
3. Keep entering wrong PINs until rate-limited: the digit and backspace keys are dimmed and
   disabled, "Try again in N s" counts down, and Cancel still works at full strength.
4. Enter the correct PIN: the admin home opens.

## 4. Kiosk-facing screens (US3)

1. Multi-app mode with four or more apps: large icons, readable two-line labels, even columns, in
   portrait and landscape.
2. Reboot into kiosk: the starting screen shows the rook and a progress bar.
3. Pin an app, then disable it with `adb shell pm disable-user <pkg>`. The fallback screen shows a
   title, a reason and Try again. Re-enable the app afterwards.
4. On each of these screens, the top-left hidden gesture opens the PIN screen, and nothing on
   screen marks the spot.

## 5. Setup (US4)

On a non-provisioned test device, run self-provisioning:

- each step shows its name and "Step N of 5";
- prerequisites show as done or not done with shortcut buttons;
- the primary action sits in the bottom bar.

Force a failure with a wrong pairing code: the failure screen is unmistakable, and Try again works.

## 6. Appearance (US6)

1. Fresh install: Display → Bastion appearance is System.
2. System: toggle the device's dark mode from quick settings while the admin is open. Bastion
   follows at once, with no white flash on reopening.
3. Choose Dark with the device in light mode: every screen is dark, including the PIN, home grid,
   starting and fallback screens. Reboot: still dark (SC-007a). Repeat with Light.
4. Export a configuration: the file contains `appearance=…`.
5. Import the v0.5.0 file: it imports, with the appearance set to System.

## 7. Icon (US5, SC-007)

1. On the launcher, switch the icon shape (circle, squircle, rounded square, where the launcher
   allows): the rook is never clipped.
2. Turn on themed icons (Android 13+): the rook takes the theme colour and the gate shows as a
   cut-out.
3. Compare with a screenshot of the v0.5.0 icon: recognisably the same rook.
4. Find the icon at the smallest size the launcher shows (for example the app drawer's search
   results or the Settings app list): the merlons and the gate are still distinguishable (FR-031).

## 8. Comfort and accessibility (SC-004, SC-005)

1. Set font size and display size to maximum. Visit every screen: nothing is clipped or
   overlapping, and everything is reachable by scrolling.
2. Turn on "Remove animations": the title bar collapse and dialogs snap.
3. With TalkBack, every control is announced and the hidden corner is not.
4. Bastion's own text is English only, so longer words come from other apps' labels. Switch the
   device language to German and open the home grid and the app picker: long app names wrap to two
   lines and then ellipsise, and no tile or row overlaps its neighbour.

## 9. Design review list (SC-007b, SC-008)

Take each screen below in dark and light, on a phone (portrait) and the tablet (landscape). Each
must pass every point:

- The viewing area holds only the title and status, with nothing tappable except back and at most
  three actions.
- Controls are in the interaction area, and the primary action is in the lower half on a phone.
- Settings are in rounded containers separated by space, with group sub-headers when there's more
  than one group.
- Current values appear as summaries in the accent colour, and switches are at the right edge.
- There's at most one filled accent button, and destructive actions are in the error colour.
- Choice and confirmation dialogs rise from the bottom.

Screens:

1. Admin home: kiosk off.
2. Admin home: kiosk on.
3. Admin home: not device owner.
4. Each of the 8 category pages.
5. App picker.
6. Set-PIN dialog.
7. Install confirmation.
8. Remove-owner confirmation.
9. PIN screen.
10. PIN screen, rate-limited.
11. Home grid.
12. Starting screen.
13. Fallback screen.
14. Each self-provisioning step, plus Done and Failed.

The owner signs off on the set (SC-008).
