# Tasks: UI Redesign and Refined Rook Icon

**Input**: Design documents from `/specs/005-ui-redesign/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/admin-navigation.md,
contracts/config-file-appearance.md, quickstart.md

**Tests**: Pure decision code needs JVM tests (constitution V): appearance resolution, the codec
key, palette contrast, admin category visibility and summaries, and setup step numbering. Write
each test first and watch it fail. Visual scenarios are checked with quickstart.md. Existing tests
MUST pass unchanged (FR-002).

**Paths**:

- Kotlin sources live under `app/src/main/java/com/bastion/kiosk/`, abbreviated `…/`.
- Tests live under `app/src/test/java/com/bastion/kiosk/`, abbreviated `test/…/`.
- Resources live under `app/src/main/res/`, abbreviated `res/`.

**Never edit** anything under `…/policy/`, `…/boot/`, `…/auth/` or `…/exit/` (plan Constraints).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story this task belongs to (US1–US6 in spec.md)

---

## Phase 1: Setup (assets and window theme)

**Purpose**: Add the assets and window theme that every later phase uses.

- [X] T001 [P] Add the Figtree variable font as `res/font/figtree.ttf` (research R4).
  - Take it from the official Figtree release, under the SIL OFL 1.1, at development time.
  - Nothing may load it at runtime from the network.
- [X] T002 [P] Add the Material Symbols Rounded glyphs as single-path vector drawables (research
  R8), each 24 dp and tintable:
  - categories: `res/drawable/ic_cat_kiosk.xml`, `ic_cat_display.xml`, `ic_cat_startup.xml`,
    `ic_cat_hardening.xml`, `ic_cat_transfer.xml`, `ic_cat_updates.xml`, `ic_cat_knox.xml`,
    `ic_cat_about.xml`;
  - states and controls: `ic_check.xml`, `ic_warning.xml`, `ic_back.xml`, `ic_backspace.xml`,
    `ic_done.xml`, `ic_failed.xml`.
- [X] T003 [P] Create `res/drawable/ic_rook.xml`.
  - It's the v0.5.0 rook path from `res/drawable/ic_launcher_foreground.xml`, with the gate made
    an even-odd cut-out instead of a green fill.
  - Tintable, with no background.
  - It's a placeholder that US5 refines (data-model.md RookMark).
- [X] T004 Append the notices for the Figtree font (SIL OFL 1.1) and the Material Symbols glyphs
  (Apache 2.0) to `res/raw/licences.txt`, following the existing entry style. Depends on T001
  and T002.
- [X] T005 [P] Create the `Theme.Bastion` window themes (research R6 "Window background"):
  - `res/values/themes.xml`: parent `@android:style/Theme.Material.Light.NoActionBar`;
  - `res/values-night/themes.xml`: parent `@android:style/Theme.Material.NoActionBar`;
  - `windowBackground` and status/navigation bar colours set to the palette background colours
    (data-model.md DesignTokens.Palette `background`).
  - Switch the `<application android:theme>` in `app/src/main/AndroidManifest.xml` to
    `@style/Theme.Bastion`.

---

## Phase 2: Foundational (design system and Appearance model)

**Purpose**: The tokens, theme, components and the persisted Appearance that every story builds
on.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

### Tests (write first, must fail)

- [X] T006 [P] Write `test/…/config/AppearanceTest.kt`. It covers every row of data-model.md
  `Appearance` resolution: `Appearance.isDark(systemDark)` for SYSTEM, LIGHT and DARK, each with
  `systemDark` true and false.
- [X] T007 [P] Extend `test/…/config/ConfigCodecTest.kt` with tests 1–4 from
  contracts/config-file-appearance.md (data-model.md `KioskConfig.appearance`):
  1. round trip;
  2. a v0.5.0 file without the key decodes as SYSTEM;
  3. lowercase or unknown values give `BAD_VALUE("appearance")`;
  4. a duplicate key gives `BAD_VALUE`.
- [X] T008 [P] Write `test/…/ui/theme/PaletteContrastTest.kt`.
  - For both appearances, check every pair in data-model.md DesignTokens "Contrast pairs" with
    WCAG relative luminance.
  - It fails below 4.5:1 for text pairs and below 3:1 for large-text and UI pairs (FR-034,
    SC-004).
  - It also asserts that the accent and error colours differ in each appearance (FR-020).

### Implementation

- [X] T009 Add `enum class Appearance { SYSTEM, LIGHT, DARK }` with `fun isDark(systemDark:
  Boolean): Boolean`, and the field `appearance: Appearance = Appearance.SYSTEM`, to
  `…/config/KioskConfig.kt` (data-model.md `KioskConfig.appearance`, `Appearance`). Makes T006
  pass.
- [X] T010 In `…/config/KioskConfigStore.kt`, read and write the data-model.md
  `KioskConfig.appearance` field under the DataStore string key `appearance`, in
  `toConfig()` / `putConfig()`. Depends on T009.
- [X] T011 In `…/config/ConfigCodec.kt`, write and read the `appearance` key per
  contracts/config-file-appearance.md (data-model.md `KioskConfig.appearance`), keeping
  `FORMAT = 1`. Depends on T009. Makes T007 pass.
- [X] T012 [P] Create the pure `…/ui/theme/Palette.kt` (research R5; data-model.md
  DesignTokens.Palette and Contrast pairs):
  - dark and light palettes as ARGB `Long`s, using R5's starting values;
  - the list of contrast pairs with their minimum ratios;
  - a `contrastRatio(a, b)` helper.
  - No Compose or Android imports. Makes T008 pass; tune the colours until it does.
- [X] T013 [P] Create `…/ui/theme/Type.kt` (data-model.md DesignTokens.Type):
  - a Figtree `FontFamily` built from `R.font.figtree` with `FontVariation` weights 600, 700 and
    800, for display, headline, title, sub-header, button and PIN digit styles;
  - `FontFamily.Default` for body and label;
  - exposed as a Material 3 `Typography`.
- [X] T014 [P] Create `…/ui/theme/Shapes.kt` with the radii, spacing steps and motion durations
  from data-model.md DesignTokens.Shapes, Spacing and Motion.
  - Include a `rememberAnimationsEnabled()` that reads `ValueAnimator.areAnimatorsEnabled()`;
    when animations are off, durations are 0 (FR-037).
- [X] T015 Rewrite `…/ui/theme/Theme.kt` (research R5, R6). Depends on T009, T012, T013 and T014.
  - Signature: `BastionTheme(appearance: Appearance? = null, content)`, as in plan.md.
  - When `appearance` is null, it collects `KioskConfig.appearance` (data-model.md) from
    `BastionApp.from(context).store.config` with `collectAsStateWithLifecycle`, so a change reaches
    every open screen at once (SC-007a). It resolves the value with `isSystemInDarkTheme()`.
  - Previews and tests pass `appearance` explicitly and never touch `BastionApp`.
  - It maps the palette onto dark and light Material 3 `ColorScheme`s, with no dynamic colour
    (FR-005), and provides the `Typography` and shapes.
  - On Android 9–11 it sets the activity window background to the resolved palette background, in
    a `SideEffect` so it follows later changes too.
  - The callers in `…/ui/AdminActivity.kt`, `…/ui/PinActivity.kt`, `…/ui/KioskHomeActivity.kt`
    and `…/ui/setup/SelfProvisionActivity.kt` keep compiling unchanged.
- [X] T016 [P] Create `…/ui/components/ExtendedTopBar.kt` (research R2; FR-003, FR-004):
  - built on `TopAppBarDefaults.exitUntilCollapsedScrollBehavior` and the saveable
    `rememberTopAppBarState()`;
  - expanded height is 30% of window height, capped at 200 dp, and starts collapsed below 480 dp
    tall;
  - centred display title with an optional status line;
  - collapses to a 64 dp bar with the title left-aligned beside an optional back button;
  - at most three action slots;
  - snaps when animations are off.
- [X] T017 Create `…/ui/components/BastionScaffold.kt`. It combines `ExtendedTopBar`, a
  nested-scroll content column with readable maximum width (FR-006), and an optional bottom bar
  slot (FR-005). Depends on T016.
- [X] T018 [P] Create `…/ui/components/Groups.kt`: a rounded group container (24 dp radius,
  `container` colour on `background`, a 16 dp gap between groups), a group sub-header and a group
  footer text for explanations (FR-007, FR-008).
- [X] T019 [P] Create `…/ui/components/Rows.kt` (FR-008, FR-009, FR-010, FR-035). Every row has a
  48 dp minimum height and a content description. Row types:
  - `SwitchRow`: title, accent summary, switch at the right edge; the whole row toggles it;
  - `RadioRow`;
  - `NavRow`: icon in a 40 dp accent-tinted rounded container, title, summary, optional marker
    dot;
  - `ActionRow`: with a destructive variant in the error colour;
  - `StatusRow`: done/not-done icon with an optional tonal button at the right;
  - a `disabledReason` parameter that dims the row and shows the reason line.
- [X] T020 [P] Create `…/ui/components/Buttons.kt` (FR-017, FR-022): pill-shaped
  `PrimaryButton` (filled accent), `TonalButton`, `TextAction` and `DestructiveButton` (error
  colour), all at least 48 dp tall.
- [X] T021 [P] Create `…/ui/components/BottomDialog.kt` (research R3; FR-016):
  - `BottomDialog`: a Compose `Dialog` with `usePlatformDefaultWidth = false`, window gravity
    `Gravity.BOTTOM` through `DialogWindowProvider`, 16 dp margins, 28 dp corners, title, content
    slot, side-by-side text buttons, max width 560 dp, max height 80%;
  - `CenterDialog`: the same shape, centred, for progress and information.
- [X] T022 [P] Create `…/ui/components/RookMark.kt`: draws `R.drawable.ic_rook` at a given size,
  tinted with a given colour (data-model.md RookMark).
- [X] T023 Run `./gradlew assembleDebug testDebugUnitTest`. T006–T008 must pass, and every
  existing test must pass unchanged.

**Checkpoint**: The design system is ready. Screens still use the old layouts, but on the new
colours.

---

## Phase 3: User Story 1 - Admin rebuilt as a home screen with category pages (Priority: P1) 🎯 MVP

**Goal**: The single long admin page becomes the admin home plus eight category pages. On a tablet
in landscape they show as two panes.

**Independent Test**: quickstart.md §1 and §2. Every v0.5.0 control is found where
contracts/admin-navigation.md puts it and behaves the same. Kiosk state is readable in 5 seconds.
Back and session rules hold.

### Tests (write first, must fail)

- [X] T024 [P] [US1] Write `test/…/ui/admin/AdminCategoriesTest.kt`:
  - category order and data-model.md `AdminCategory.visible` (Knox only when available);
  - every rule in data-model.md "SummaryInput → summary", including single app with and without
    an app, multi-app with 0, 1 and N apps, and an update available or not;
  - the Updates row `marker` (FR-012).

### Implementation

- [X] T025 [US1] Create the pure `…/ui/admin/AdminCategories.kt` (research R7):
  - the `AdminCategory` enum with title and icon resource (data-model.md `AdminCategory.title`,
    `AdminCategory.icon`);
  - `visible(knoxAvailable)` (data-model.md `AdminCategory.visible`);
  - `summary(category, SummaryInput)` and `marker`, per data-model.md `AdminCategory.summary`.
  - No Compose imports. Makes T024 pass.
- [X] T026 [US1] Create `…/ui/admin/AdminNav.kt` (research R1; contracts/admin-navigation.md
  "Navigation rules"; FR-006, FR-014, FR-015):
  - `selected: AdminCategory?` in `rememberSaveable` (data-model.md `AdminNav.selected`);
  - `BackHandler` that is active only when a category is selected in one-pane mode;
  - `BoxWithConstraints`: under 840 dp, one pane; at 840 dp or more, the home in a fixed-width
    pane of about 400 dp beside the selected page, with the first visible category shown when
    nothing is selected;
  - a `reset()` that sets `selected` to null;
  - a rule for every page and dialog in T027–T037: whether a dialog is open, and any text typed into
    it, is held in `rememberSaveable`, so rotation and a one/two-pane switch keep both (spec edge
    case "Rotating mid-task").
- [X] T027 [US1] Create `…/ui/admin/AdminHome.kt` (contracts/admin-navigation.md "Admin home";
  FR-011, FR-012, FR-017):
  - `BastionScaffold` with `RookMark`, the title "Bastion" and the status line "Kiosk on" or
    "Kiosk off";
  - status card with state, mode and app(s), and problems as warning rows that open their
    category;
  - main action in `BastionScaffold`'s bottom bar slot, so it's in the lower half on a phone
    (FR-005, SC-006); in two-pane mode the bar spans only the home pane: `PrimaryButton` Start
    kiosk; or Stop kiosk (filled, error colour; the one filled action, per FR-017) plus Back to
    kiosk (`TonalButton`);
  - when not device owner, the not-device-owner card replaces the status card;
  - the setup checklist only while an item is not done;
  - the category list as `NavRow`s.
- [X] T028 [P] [US1] Create `…/ui/admin/pages/KioskPage.kt` (contracts/admin-navigation.md row
  "Kiosk"). Move the Mode radio rows from `…/ui/settings/SettingsScreen.kt`, the apps row that
  opens the app picker, and an **Exit** group:
  - Admin PIN (Set PIN / Change), opening the set-PIN dialog from `…/ui/setup/SetupSection.kt`;
  - Exit key combo status with "Open settings", in single-app mode only.
- [X] T029 [P] [US1] Create `…/ui/admin/pages/DisplayPage.kt` with the **Kiosk display** group:
  - Full screen;
  - Status bar, disabled with the reason "Only applies when Full screen is off" while Full screen
    is on (FR-009).
  - Leave a slot for US6's Bastion appearance group above it.
- [X] T030 [P] [US1] Create `…/ui/admin/pages/StartupPage.kt`: an **After a reboot** group with
  the three boot behaviour radio rows, moved from `SettingsScreen.kt`.
- [X] T031 [P] [US1] Create `…/ui/admin/pages/HardeningPage.kt`. Move the nine switches from
  `…/ui/settings/HardeningSection.kt` into groups, keeping each existing explanation as group
  footer text:
  - **Device**: safe mode boot, factory reset, keep screen on, camera;
  - **Inputs**: volume, USB file transfer, Wi-Fi and Bluetooth changes;
  - **Apps**: app installs and removals, grant kiosk apps' permissions.
- [X] T032 [P] [US1] Create `…/ui/admin/pages/TransferPage.kt`, moved from
  `…/ui/settings/TransferSection.kt`:
  - a **Configuration file** group with Export and Import action rows;
  - the import preview shown in a `BottomDialog`.
- [X] T033 [P] [US1] Create `…/ui/admin/pages/UpdatesPage.kt`, moved from
  `…/ui/settings/UpdateSection.kt`:
  - **This version** row;
  - **Updates** group: check, checking, up to date, update available with notes and "Show all",
    Install, error and retry;
  - the install progress states from `InstallState` (`…/update/UpdateManager.kt`): "Downloading…
    N%" with a determinate progress bar, "Checking the download…" and "Installing…", each shown in
    place of the Install button;
  - Install confirmation (`PinConfirmDialog`) on `BottomDialog`.
  - Callbacks are unchanged.
- [X] T034 [P] [US1] Create `…/ui/admin/pages/KnoxPage.kt`, moved from
  `…/ui/settings/KnoxSection.kt`: a **Licence** group (key entry, status) and an **Options**
  group (the four Knox switches).
- [X] T035 [P] [US1] Create `…/ui/admin/pages/AboutPage.kt`, moved from the About part of
  `UpdateSection.kt`:
  - version row;
  - Open-source licences in a `CenterDialog`;
  - Remove Bastion as device owner as the last `ActionRow`, destructive, confirmed by
    `PinConfirmDialog` on `BottomDialog` (FR-010).
- [X] T036 [P] [US1] Move `AppPickerDialog` in `…/ui/apps/AppPicker.kt` onto `BottomDialog`, with
  its scrolling list capped at 80% height. Selection logic is unchanged.
- [X] T037 [P] [US1] In `…/ui/setup/SetupSection.kt`:
  - move `PinDialog` onto `BottomDialog`, keeping 4–8 digit validation;
  - restyle `NotDeviceOwnerCard` and `SetupChecklist` with `Groups` and `StatusRow`;
  - checklist rows open Kiosk → Exit or the app picker instead of holding the PIN button
    (contracts/admin-navigation.md).
- [X] T038 [US1] Rewire `…/ui/AdminActivity.kt`. Depends on T025–T037.
  - Replace `AdminContent` with `AdminNav`, which hosts `AdminHome` and the page for `selected`.
  - Keep all session, PIN redirect, update, transfer, remove-owner and `controller.reapply()`
    wiring.
  - Call `reset()` in `onStop` and on a fresh unlock in `onNewIntent`.
- [X] T039 [US1] Delete `…/ui/settings/SettingsScreen.kt`, `Rows.kt`, `HardeningSection.kt`,
  `KnoxSection.kt`, `TransferSection.kt` and `UpdateSection.kt` once nothing references them. Keep
  the helpers still used, such as `message()`, moved into the page that uses them. Depends on T038.
- [ ] T040 [US1] Build, run the tests, and walk quickstart.md §1 and §2 on the test phone. That
  includes §2.1: Start kiosk in the lower half, and the whole home seen with at most one scroll
  (SC-003a).

**Checkpoint**: The admin area is fully redesigned and usable on its own (MVP).

---

## Phase 4: User Story 2 - PIN screen built for the thumb (Priority: P1)

**Goal**: A large-title PIN screen with a bottom-anchored keypad and unmistakable error and
lockout states.

**Independent Test**: quickstart.md §3.

- [X] T041 [US2] Rebuild `PinPad` in `…/ui/PinActivity.kt` (research R10; FR-005, FR-027,
  FR-028). The `PinGate` calls and `onSubmit` / `onCancel` contract are unchanged.
  - The viewing area holds "Admin PIN" and the dots, in Figtree. The digits are never shown.
  - The 3×4 keypad of 72 dp circular `TonalButton` keys sits in the bottom half, with Cancel and
    Backspace in the last row.
  - A wrong entry clears and shakes the dots (snapping when animations are off), shows an error
    line in the error colour, fires `HapticFeedbackType.Reject` and announces through a polite
    `liveRegion`.
  - While locked, the keys are disabled at 38% opacity and "Try again in N s" counts down.
  - At 840 dp wide or more, the viewing area and keypad sit side by side.
- [ ] T042 [US2] Walk quickstart.md §3.

**Checkpoint**: US1 and US2 make up the P1 set.

---

## Phase 5: User Story 3 - Kiosk-facing screens that look finished (Priority: P2)

**Goal**: A calm, neutral app grid, a branded starting screen and a clear fallback screen. The
hidden gesture is untouched.

**Independent Test**: quickstart.md §4.

- [X] T043 [US3] Rebuild `AppGrid` in `…/ui/KioskHomeActivity.kt` (research R10; FR-023):
  - `GridCells.Adaptive(128.dp)` with even spacing, 72 dp icons and two-line ellipsised labels in
    the body style, on the palette background;
  - a short loading state while `apps` is empty and still loading;
  - no title or brand mark.
  - Leave `CornerTaps(Modifier.align(Alignment.TopStart))` exactly as it is, with nothing drawn
    under it and no semantics (FR-026).
- [X] T044 [US3] Rebuild `StartingScreen` in `…/ui/KioskHomeActivity.kt`: a centred `RookMark` in
  the accent above an accent `LinearProgressIndicator` (FR-024). `CornerTaps` is unchanged.
  Depends on T043 (same file).
- [X] T045 [P] [US3] Rebuild `…/ui/FallbackScreen.kt` (FR-025):
  - `BastionScaffold` with no back button, the title "This device is in kiosk mode" and the
    reason as the status line;
  - Try again as a `PrimaryButton` in the lower half when `onRetry != null`;
  - the `onAdmin` corner route unchanged.
- [ ] T046 [US3] Walk quickstart.md §4.

---

## Phase 6: User Story 4 - Guided setup that feels like a step-by-step flow (Priority: P2)

**Goal**: Self-provisioning becomes a numbered step flow with a bottom action bar and distinct
end screens.

**Independent Test**: quickstart.md §5.

- [X] T047 [P] [US4] Write `test/…/ui/setup/SetupStepsTest.kt`, covering every row of
  data-model.md SetupStepIndex: Prepare → 1 through Provision → 5, and Done, Failed and
  Cancelled → null, out of a total of 5.
- [X] T048 [US4] Create the pure `…/ui/setup/SetupSteps.kt`, with `indexOf(step: SetupStep): Int?`
  and `TOTAL = 5` per data-model.md SetupStepIndex. Makes T047 pass.
- [X] T049 [US4] Restyle `…/ui/setup/SelfProvisionActivity.kt` (research R10; FR-029). Every
  step's logic and callbacks are unchanged. Depends on T048.
  - `BastionScaffold` with the step name as the title and "Step N of 5" as the status line.
  - Prepare: prerequisites as a group of `StatusRow`s, each with a tonal shortcut button (Accounts,
    Wi-Fi, Settings, Developer options).
  - Each step's primary action (I'm ready, Open Developer options, Continue, Try again) is a
    `PrimaryButton` in the bottom bar, with Cancel as a `TextAction`.
  - Progress steps use a progress indicator.
  - The Done end screen shows a success icon and accent; the Failed end screen shows the error
    icon, error colour and the reason.
- [ ] T050 [US4] Confirm the admin home checklist from T037 uses the same `StatusRow` styling as
  the Prepare step (US4 scenario 4), then walk quickstart.md §5.

---

## Phase 7: User Story 5 - A refined Rook icon (Priority: P3)

**Goal**: The same rook, better drawn, with a real monochrome layer and a matching in-app mark.

**Independent Test**: quickstart.md §7.

- [X] T051 [US5] Redraw the rook path in `res/drawable/ic_rook.xml` (research R9; data-model.md
  RookMark).
  - One even-odd path: wider notched merlons, a short flared collar, a tapered body, a stepped
    two-tier base and an arched gate cut-out.
  - It spans about x 34–74 and y 28–80 of the 108 canvas, inside the 66 dp safe zone, optically
    centred.
- [X] T052 [US5] Replace `res/drawable/ic_launcher_foreground.xml` with the T051 path filled white,
  and create `res/drawable/ic_launcher_monochrome.xml` with the same path (FR-030, FR-031).
  Depends on T051.
- [X] T053 [US5] Update the adaptive icon. Depends on T052.
  - Point `<monochrome>` in `res/mipmap-anydpi/ic_launcher.xml` at `@drawable/ic_launcher_monochrome`.
  - Set `ic_launcher_background` in `res/values/ic_launcher_background.xml` to the icon green
    (research R9, #1F8A5E). Add a pair for icon green behind white to the T012 palette contrast
    pairs, at ≥ 3:1.
- [ ] T054 [US5] Walk quickstart.md §7.

---

## Phase 8: User Story 6 - Choose Bastion's appearance (Priority: P3)

**Goal**: A System, Light or Dark choice that applies everywhere at once and is carried in config
files.

**Independent Test**: quickstart.md §6.

- [X] T055 [P] [US6] Extend `test/…/config/ImportPreviewTest.kt`: the preview exposes data-model.md
  `KioskConfig.appearance` from the imported file, as SYSTEM for a file without the key
  (contracts/config-file-appearance.md).
- [X] T056 [US6] Show "Appearance: System", "Appearance: Light" or "Appearance: Dark" in the import
  preview dialog in `…/ui/admin/pages/TransferPage.kt`. If T055 needs it, expose the value in
  `…/config/ImportPreview.kt`.
- [X] T057 [US6] Add the **Bastion appearance** group (System, Light, Dark `RadioRow`s) above Kiosk
  display in `…/ui/admin/pages/DisplayPage.kt`. It writes data-model.md `KioskConfig.appearance`
  through the existing admin `change` path (FR-019).
- [X] T058 [US6] Create `…/ui/theme/AppearanceSync.kt` (research R6). Call it from
  `BastionApp.onCreate` in `…/BastionApp.kt` and after every appearance change: the Display page
  (T057) and a configuration import that changes it (`…/ui/admin/pages/TransferPage.kt`).
  - On Android 12+ it calls `UiModeManager.setApplicationNightMode` (AUTO, NO or YES) for the
    data-model.md `KioskConfig.appearance` value.
  - On older versions it does nothing (T015 covers them).
- [ ] T059 [US6] Walk quickstart.md §6.

---

## Phase 9: Polish & Cross-Cutting

- [X] T060 [P] Add `@Preview` functions in dark, light and `fontScale = 2f` for:
  - the admin home (kiosk on, kiosk off, not device owner);
  - each category page;
  - the PIN screen (normal and locked);
  - the grid, starting and fallback screens;
  - each setup step.
  Put each preview in the file of the screen it shows, wrapped in
  `BastionTheme(appearance = Appearance.DARK)` or `Appearance.LIGHT` (T015).
- [X] T061 Accessibility pass across `…/ui/` (FR-035, FR-036, SC-005):
  - every icon and icon-only button has a content description;
  - touch targets are ≥ 48 dp;
  - nothing clips at maximum font and display size;
  - `CornerTaps` exposes no semantics.
- [X] T062 Motion pass: every animation in `…/ui/` reads `rememberAnimationsEnabled()` and snaps
  when it's false (FR-037).
- [X] T063 Run `git diff --stat master -- app/src/main/java/com/bastion/kiosk/policy
  app/src/main/java/com/bastion/kiosk/boot app/src/main/java/com/bastion/kiosk/auth
  app/src/main/java/com/bastion/kiosk/exit` and confirm it's empty. Confirm that no existing
  test's expectations changed (FR-002).
- [X] T064 Run `./gradlew assembleDebug testDebugUnitTest lint` and fix everything until it
  passes (constitution V). Check that the APK has grown by ≤ 500 KB against v0.5.0.
- [ ] T065 Walk quickstart.md §8 and §9: screenshots of every listed screen in dark and light, on
  the test phone and from an owner-cut release on the tablet. Record the result for the owner's
  sign-off (SC-008).

---

## Dependencies & Execution Order

### Phase dependencies

- **Setup (Phase 1)**: no dependencies. T004 waits for T001 and T002.
- **Foundational (Phase 2)**: needs Setup. It blocks every story.
- **US1 (Phase 3)**: needs Foundational. It's the MVP.
- **US2 (Phase 4)**: needs Foundational only, and can run beside US1.
- **US3 (Phase 5)**: needs Foundational only.
- **US4 (Phase 6)**: needs Foundational. T050 also needs T037 (US1).
- **US5 (Phase 7)**: needs T003 and T022 only. It can start any time after Foundational.
- **US6 (Phase 8)**: needs US1's `DisplayPage` (T029) and `TransferPage` (T032).
- **Polish (Phase 9)**: needs every story it touches.

### Within each phase

Tests come before the code that makes them pass: T006–T008 before T009–T012, T024 before T025,
and T047 before T048. Pure models come before UI, and screens before activity wiring (T038 is
last in US1).

### Parallel opportunities

- Setup: T001, T002, T003 and T005.
- Foundational tests: T006, T007 and T008.
- Foundational building blocks: T012, T013 and T014; then T016, T018, T019, T020, T021 and T022.
- US1 pages: T028–T037 all touch different files and can be built in parallel once T025–T027
  exist.
- Across stories: after Phase 2, US2 (T041), US3 (T043–T045) and US5 (T051–T053) can run beside
  US1.

### Parallel example: User Story 1

```text
After T025 (AdminCategories), T026 (AdminNav) and T027 (AdminHome):
  T028 KioskPage   T029 DisplayPage   T030 StartupPage   T031 HardeningPage
  T032 TransferPage   T033 UpdatesPage   T034 KnoxPage   T035 AboutPage
  T036 AppPicker → BottomDialog   T037 SetupSection restyle
Then T038 (AdminActivity rewire) → T039 (delete old sections) → T040 (quickstart §1–§2)
```

## Implementation Strategy

### MVP first

1. Phase 1 and Phase 2: the design system and the Appearance model.
2. Phase 3 (US1): the redesigned admin area. Stop and walk quickstart §1 and §2. This alone
   changes how Bastion feels for the owner.

### Incremental delivery

3. US2 (PIN) completes the P1 set.
4. US3 and US4 (the P2 screens) can go in either order.
5. US5 (icon) and US6 (appearance choice) are the P3 set.
6. Polish, the lint gate and the design review. Then the owner tags v0.6.0.
