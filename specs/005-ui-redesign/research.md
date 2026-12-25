# Research: UI Redesign and Refined Rook Icon

All decisions keep to constitution v1.4.0: no new third-party libraries, no network at runtime,
policy code untouched. Spec references are to [spec.md](spec.md).

## R1. Admin navigation (home → category pages, two panes on tablets)

- **Decision**: Hand-rolled navigation inside `AdminActivity`.
  - One piece of state, `selected: AdminCategory?`, held in `rememberSaveable`. `null` means the
    admin home is showing.
  - `BackHandler` (activity-compose, already a dependency) clears `selected`. With nothing
    selected, back falls through to the activity's v0.5.0 behaviour (FR-014).
  - Layout from the available width, measured with `BoxWithConstraints`:
    - below 840 dp: one pane, showing either the home or the category page;
    - 840 dp or more (a tablet in landscape): home on the left (fixed width, about 400 dp) and the
      selected category on the right; the first category is selected if none is (FR-006).
  - `onStop` / `onNewIntent` with a fresh unlock resets `selected` to `null`, so the next unlock
    always opens the home (spec edge case "Leaving from a category page").
- **Rationale**: there are eight destinations, one level deep, and no deep links. A nullable enum
  plus `BackHandler` covers that in about 60 lines, survives rotation (`rememberSaveable`) and keeps
  the PIN/session logic in `AdminActivity` exactly where it is (FR-015).
- **Alternatives considered**:
  - `navigation-compose`: a new dependency and a route graph for one level of pages.
  - `material3-adaptive` `ListDetailPaneScaffold`: does the two-pane work, but it's a new artifact
    group with experimental APIs that would churn across Compose BOM updates.
  - One `Activity` per category: breaks the single admin session and singleTask handling in the
    manifest.

## R2. Extended (collapsing) title bar

- **Decision**: A Bastion `ExtendedTopBar` composable built on Material 3's
  `TopAppBarDefaults.exitUntilCollapsedScrollBehavior` and `rememberTopAppBarState()`.
  - Expanded height is 30% of the window height on phones in portrait. On wide or short windows
    it's capped at 200 dp, and on windows under 480 dp tall (phones in landscape) it starts
    collapsed, so content isn't squeezed out.
  - The title is centred and large (display style) when expanded. It cross-fades and moves to a
    left-aligned standard bar (64 dp) beside the back button as `collapsedFraction` → 1. An
    optional status line sits under the expanded title.
  - Up to three action slots on the right (FR-003); nothing else may be tappable in the viewing
    area.
  - `rememberTopAppBarState` is saveable, so the bar comes back collapsed or expanded as it was
    left (FR-004).
  - With "remove animations" on, the bar snaps between states (`ValueAnimator.areAnimatorsEnabled()`
    checked once per composition) (FR-037).
- **Rationale**: Material 3's built-in `LargeTopAppBar` collapses well, but its expanded title is
  left-aligned and capped at a short height. One UI's viewing area is taller and centred. Reusing
  the M3 scroll behaviour keeps nested scrolling correct, and only the drawing is custom.
- **Alternatives considered**:
  - `LargeTopAppBar` with a custom `expandedHeight`: can't centre the title.
  - Expressive "flexible" top app bars: experimental APIs, and their look varies with each BOM.
  - A non-collapsing header: wastes a third of the screen once the user starts scrolling.

## R3. Bottom-anchored dialogs and pickers

- **Decision**: A Bastion `BottomDialog` built on Compose `Dialog`.
  - `DialogProperties(usePlatformDefaultWidth = false)`. The dialog window's gravity is set to
    `Gravity.BOTTOM` through `LocalView`'s `DialogWindowProvider`. This is the same placement
    Samsung's One UI guidelines show for choice and confirmation dialogs.
  - It floats as a card with 16 dp side margins and 16 dp above the navigation bar, with large
    rounded corners and side-by-side text buttons (FR-016). On wide windows its width is capped at
    560 dp and it stays centred horizontally.
  - The app picker uses the same shell with a scrolling list, at most 80% of the window height.
  - Progress and information dialogs (licences, installing) keep a centred `Dialog` with the same
    shape.
  - Every existing `AlertDialog` (set PIN, confirm install, remove device owner, single-choice
    settings) moves onto `BottomDialog`. Their text fields, validation and callbacks are unchanged.
- **Rationale**: matches the guideline exactly ("choice and confirmation dialogs appear at the
  bottom"), and it's a small wrapper over a stable API.
- **Alternatives considered**:
  - `ModalBottomSheet`: an edge-to-edge sheet with a drag handle and swipe-to-dismiss. That's a
    different pattern from One UI's floating bottom dialog, and swipe-to-dismiss is risky for the
    install and remove-owner confirmations.
  - Keeping `AlertDialog` centred: fails FR-016.

## R4. Typefaces (FR-021, FR-039)

- **Decision**: Two typefaces.
  - **Display and titles**: Figtree, bundled as one variable TTF in `res/font/` under the SIL Open
    Font License 1.1. It's used for screen titles, sub-headers, buttons and the PIN digits, in
    weights 600–800.
  - **Body**: the device's default sans (`FontFamily.Default`). On Samsung devices that's the
    system's own font, so body text sits naturally beside the rest of One UI.
  - The font file is added to the repository once, at development time. Its OFL notice is appended
    to `res/raw/licences.txt`. Nothing is fetched at runtime; Downloadable Fonts are not used
    (constitution III).
- **Rationale**: a confident geometric display face gives the bold, Spotify-like headers that the
  system font at heavy weights can't, and one variable file covers every weight for roughly 100–300
  KB. Keeping body text in the system font respects the device's font settings and the owner's
  Samsung look.
- **Alternatives considered**:
  - System font only, at Black weight: no asset, but looks generic, especially on non-Samsung
    devices.
  - Inter, Manrope or Plus Jakarta Sans: also OFL and fine. Figtree's rounder geometry pairs best
    with pill buttons and rounded containers.
  - Samsung One UI Sans or Spotify Circular: proprietary, and banned by FR-038.

## R5. Colour system and contrast check (FR-018, FR-020, FR-034)

- **Decision**: A pure-Kotlin palette, `ui/theme/Palette.kt`, holds every colour as an ARGB `Long`
  for both appearances (data-model.md DesignTokens). `Theme.kt` maps it onto Material 3
  `ColorScheme`s.
  - **Dark**: near-black background (#0E1110), raised containers a little lighter (#1A1F1D), text
    #F2F5F3 and secondary text #A9B3AE.
  - **Light**: light grey-green background (#F1F4F2), white containers, text #101412.
  - The contrast between the background and its containers stays low on purpose (One UI
    principle 3).
  - **Accent**: Bastion green, brightened on dark (#3DDC97) and deepened on light (#1E7A55). Both
    come from the existing Rampart #2F6F5E, so the brand stays continuous.
  - **Error**: #FF6B5E on dark and #C3352B on light; never the accent.
  - Dynamic colour (`dynamicDarkColorScheme`) is not used (FR-005).
  - A JVM test, `PaletteContrastTest`, computes WCAG relative-luminance contrast for every
    text/background pair and every essential non-text pair in both appearances. It fails below
    4.5:1 for text and 3:1 for large text and UI elements (SC-004).
- **Rationale**: the colours stay testable without Android. The hex values are starting points;
  the test is the gate, so tuning them during implementation is safe.
- **Alternatives considered**:
  - Defining colours directly as Compose `Color`: works in JVM tests too, but ties the test to the
    Compose artifact on the unit-test classpath for no gain.
  - Material Theme Builder output: produces tonal palettes with many accent-like roles, which goes
    against "one accent, used sparingly".

## R6. Appearance setting: storage, export and resolution (FR-019)

- **Decision**:
  - **Model**: a new enum, `Appearance { SYSTEM, LIGHT, DARK }`, as a field on `KioskConfig`
    defaulting to `SYSTEM`.
  - **Storage**: one new DataStore string key, `appearance`. A missing or unknown value reads as
    `SYSTEM`.
  - **Config file**: a new key, `appearance=SYSTEM|LIGHT|DARK`, written by `ConfigCodec.encode` and
    read by `decode`. `FORMAT` stays 1:
    - v0.5.0's decoder already ignores unknown keys, so new files still import into old versions
      (minus the appearance);
    - old files have no key and import as `SYSTEM` (spec US6 scenario 5);
    - an invalid value is `BAD_VALUE`, like every other key.
  - **Import preview**: shows the appearance as a line.
  - **Resolution**: a pure `Appearance.isDark(systemDark: Boolean)` decides, unit-tested.
    `BastionTheme` reads the config flow plus `isSystemInDarkTheme()`, so a change applies at once
    to every open screen, and System follows the device live.
  - **Window background**: `values/themes.xml` and `values-night/themes.xml` define a
    `Theme.Bastion` window theme (parent `Theme.Material.NoActionBar` / `.Light.NoActionBar`) whose
    `windowBackground` matches the palette background, so there's no white flash in dark.
    - On Android 12+ `UiModeManager.setApplicationNightMode` is set whenever the appearance
      changes, so the window theme follows the override too.
    - On Android 9–11 the activity sets its window background colour in `onCreate` from the
      resolved appearance.
  - The admin's `change` path already calls `controller.reapply()` after any config change.
    `KioskPlanner` ignores `appearance`, so reapplying is a no-op for policy and nothing in
    `policy/` changes.
- **Rationale**: the spec makes appearance part of the saved and exported configuration. Keeping it
  on `KioskConfig` reuses the store, codec, import and preview paths that already exist and are
  already tested.
- **Alternatives considered**:
  - A separate DataStore key outside `KioskConfig`: still needs codec and import plumbing, and
    splits "the configuration" in two.
  - Bumping `FORMAT` to 2: v0.5.0 would refuse files exported by v0.6.0 for no real reason.

## R7. Category summaries and visibility (FR-011, FR-012)

- **Decision**: A pure `AdminCategories` object in `ui/admin/`.
  - `visible(knoxAvailable: Boolean): List<AdminCategory>` returns the categories in order,
    dropping Knox when Knox is unavailable.
  - `summary(category, SummaryInput): String` builds each row's one-line summary from config,
    kiosk state, update state and Knox licence. For example:
    - "Multi-app · 4 apps" or "Single app · Chrome";
    - "Full screen";
    - "Restore previous state";
    - "5 of 9 on";
    - "Update available: 0.6.1";
    - "Licence active".
  - App labels come in through `SummaryInput` as a lookup function, so the logic stays pure and is
    tested by `AdminCategoriesTest`.
- **Rationale**: summaries are decisions about what the owner sees, and constitution V wants that
  in tested Kotlin. The categories themselves are pure UI.

## R8. Icons for categories and states

- **Decision**: About 14 vector drawables in `res/drawable/ic_*.xml`: the eight categories plus
  check, warning, chevron-free back arrow, keypad backspace, done, failed and update dot.
  - Each is a single path, drawn from Material Symbols Rounded (Apache 2.0), and the attribution is
    added to `licences.txt`.
  - They're loaded with `painterResource`. Category icons sit in a 40 dp rounded container tinted
    with the accent at low opacity, with the glyph in the accent (spec assumption: a single
    accent).
- **Rationale**: since Material 3 1.4 the core icons artifact is no longer transitive, and
  `material-icons-extended` is several MB for 14 glyphs.
- **Alternatives considered**: adding `material-icons-core` back (the artifact is deprecated);
  drawing every icon from scratch (unnecessary work).

## R9. Refined Rook icon (FR-030–FR-032)

- **Decision**: Redraw `ic_launcher_foreground.xml` on the 108 dp canvas and add a separate
  `ic_launcher_monochrome.xml`.
  - **Silhouette**: still a rook, built from three merlons and two crenels as today, with:
    - slightly wider merlons, and small notches so the battlements read at 48 dp;
    - a short flared collar under the battlements;
    - a gently tapered body;
    - a stepped two-tier base;
    - an arched gate.
  - It's kept inside the 66 dp safe-zone circle (spanning about x 34–74, y 28–80) and optically
    centred, with its weight sitting slightly high.
  - **Colours**: the rook is white on the Bastion green background. The gate is cut out of the path
    with even-odd fill rather than painted green, so it stays transparent in every layer.
  - **Monochrome layer**: the same path with no colour fill, so themed icons show the gate as a
    cut-out (fixing v0.5.0, where the monochrome layer reused a green-painted gate that disappeared
    in themed mode).
  - **Background**: `ic_launcher_background` becomes the accent green, adjusted for an icon
    (#1F8A5E). It must stay legible under the white rook at ≥ 3:1.
  - **In-app mark**: a `RookMark` composable uses the same path data, through a shared vector
    drawable `ic_rook.xml` with the same path and no background, tinted by the theme (accent on
    the starting screen, on-surface in the admin header).
  - Checks: a preview grid in `quickstart.md` (masks and themed mode), plus a lint pass for vector
    path complexity.
- **Rationale**: the spec asks for a polish that is recognisably the same rook. One path shared by
  the foreground, monochrome layer and in-app mark keeps them identical.
- **Alternatives considered**:
  - A raster or WebP icon: loses crispness and the monochrome layer.
  - A gradient or long-shadow style: dated, and fights themed icons.

## R10. Screen-by-screen layout decisions

- **PIN**: the viewing area holds "Admin PIN" and the dots. The keypad is a 3×4 grid of 72 dp
  circular tonal keys, anchored to the bottom with 24 dp padding, with Cancel and Backspace in the
  bottom row.
  - Wrong entry: the dots shake (snapping when animations are off), an error line appears, a
    `HapticFeedbackType.Reject` haptic fires, and a `LiveRegion` announcement is made (FR-027).
  - Checking: the hash runs off the main thread; the keys are disabled and Unlock shows it is busy.
  - Rate-limited: the digit keys are disabled at 38% opacity and Cancel stays at full strength. "Too
    many wrong PINs." replaces the error line, with the wait below it ("Try again in 3 min 20 s").
    Only the first line is a live region, so TalkBack hears the start and the end, not every second.
    A lockout that is already running shows as soon as the screen opens (FR-028).
  - On tablets in landscape, the viewing area and keypad sit side by side.
  - On short landscape windows (under 480 dp high, phones) they also sit side by side, with Unlock
    under the PIN text and keys of 48 to 72 dp sized to the height (`pinLayout`).
- **Kiosk home grid**: a dark or light background from the palette, adaptive columns (minimum 128 dp
  cells), 72 dp app icons and two-line labels in the body style. No title or brand mark, keeping
  the screen neutral.
  - `CornerTaps` keeps its exact position, size and behaviour. Nothing is drawn under it, and it
    stays unlabelled (FR-026).
- **Starting**: the `RookMark` centred, with an indeterminate linear progress bar below it in the
  accent.
- **Fallback**: the extended-bar layout without a back button. The title and reason sit in the
  viewing area, and Try again is a pill button in the lower half.
- **Setup and self-provisioning**:
  - The extended bar shows the step name, with "Step N of 5" as its status line. The five steps
    map from the existing `SetupStep`: Prepare, Pair, Connect, Check, Provision. Done and Failed are
    end screens with no step number; Cancelled shows nothing, as today. The mapping is a pure
    function with a test (`SetupStepsTest`).
  - Prerequisites are a grouped container of rows with done/not-done icons and a tonal shortcut
    button at the right, or under the text where the text would get less than 160 dp beside it.
  - The primary action (I'm ready, Continue, Try again) sits in a bottom bar with Cancel as a text
    button.
- **Not device owner / setup checklist**: on the admin home they take the status card's place, using
  the same done/not-done row anatomy as self-provisioning.
- **Hardening, Knox, Display**: on/off rows follow FR-008. The Status bar row is disabled with the
  reason "Only applies when Full screen is off" while Full screen is on (FR-009, existing
  `effectiveStatusBar` rule).
- **About**: version, licences and update entry rows, with Remove Bastion as device owner last, in
  the error colour (FR-010).

## R11. Verification approach (constitution V)

- **Decision**:
  - **JVM tests** (new):
    - `PaletteContrastTest` (R5);
    - `AppearanceTest` (R6 resolution);
    - `AdminCategoriesTest` (R7);
    - `SetupStepsTest` (R10 step numbering);
    - `ConfigCodecTest` and `ImportPreviewTest` extended for the `appearance` key: round trip, an
      old file without it, an invalid value.
  - **Existing tests** keep passing unchanged (FR-002, SC-001). No file under `policy/`, `boot/`,
    `auth/` or `exit/` is edited.
  - **Visual scenarios**: on-device checks plus a screenshot list in `quickstart.md`, in both
    appearances on a phone and the owner's tablet.
  - **Compose previews**: `@Preview` functions per screen, in dark and light and at font scale 2.0,
    so screens can be reviewed in Android Studio without a device. They're for review, not for
    tests.
- **Alternatives considered**: screenshot-test libraries (Paparazzi, Roborazzi). They'd be a new
  third-party dependency, and constitution IV wants that justified; the payoff for a one-person
  project doesn't clear that bar now.
