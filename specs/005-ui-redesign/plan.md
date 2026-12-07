# Implementation Plan: UI Redesign and Refined Rook Icon

**Branch**: `005-ui-redesign` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/005-ui-redesign/spec.md`

## Summary

Every Bastion screen is rebuilt on a small Bastion design system that applies One UI's principles
and patterns, with a dark-first, bold presentation.

**Design system**:

- a pure palette with a contrast test;
- a Figtree display face over the system body font;
- rounded shapes;
- an extended, collapsing title bar;
- grouped rounded lists;
- bottom-anchored dialogs;
- a shared rook mark.

**Admin**: the single long admin page becomes an admin home and eight category pages. Navigation
is a saved `selected` state with `BackHandler`, and tablets in landscape get two panes.

**Other screens**: the PIN screen, kiosk home grid, starting and fallback screens, and
self-provisioning are re-laid out with a viewing area on top and an interaction area below.

**New setting**: Appearance (System, Light or Dark), stored on `KioskConfig` and carried in the
config file as a new optional key.

**Icon**: the rook is redrawn as one even-odd path shared by the launcher foreground, a real
monochrome layer and the in-app mark.

No policy, boot, auth or exit code changes.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JDK 21 toolchain (unchanged)

**Primary Dependencies**:

- no new libraries;
- existing Compose BOM 2026.12.00 (Material 3, ui), activity-compose (`BackHandler`), and
  lifecycle-runtime-compose;
- new assets only:
  - the Figtree variable font (SIL OFL 1.1) in `res/font/`;
  - about 14 Material Symbols vector drawables (Apache 2.0).

**Storage**: one new Preferences DataStore key, `appearance` (data-model.md); one new optional
config-file key, `appearance` (contracts/config-file-appearance.md).

**Testing**:

- JUnit 4 on the JVM:
  - `PaletteContrastTest`;
  - `AppearanceTest`;
  - `AdminCategoriesTest`;
  - `SetupStepsTest`;
  - `ConfigCodecTest` and `ImportPreviewTest` extended.
- Existing tests unchanged.
- Compose `@Preview`s for review.
- On-device checks and the design review list in quickstart.md.

**Target Platform**: Android 9+ (minSdk 28), target 36, compile 37.2; phones and tablets, portrait
and landscape

**Project Type**: mobile app, single `app` module

**Performance Goals**:

- scrolling and the title-bar collapse hold 60 fps on the test phone;
- an appearance change reaches every open screen in ≤ 1 s (SC-007a);
- the APK grows by ≤ 500 KB.

**Constraints**:

- no runtime network use; fonts are bundled, not downloadable;
- no dynamic colour;
- the hidden corner gesture is untouched;
- `policy/`, `boot/`, `auth/` and `exit/` sources are not edited;
- contrast ≥ 4.5:1 for text and 3:1 for large text and UI;
- 48 dp minimum touch targets;
- usable at maximum font and display size.

**Scale/Scope**:

- about 20 new Kotlin files (theme, components, admin pages) and about 8 reworked;
- about 20 new drawables, 1 font, 2 theme XML files;
- 4 new and 2 extended test files.

## Constitution Check

Checked against constitution v1.4.0, before Phase 0 and again after Phase 1.

| Principle | Status |
|-----------|--------|
| I. Device Owner only enforcement | PASS: no enforcement changes. The redesign adds no accessibility or overlay behaviour. Screen-reader labels (FR-035) are ordinary content descriptions. `UiModeManager.setApplicationNightMode` only changes Bastion's own appearance |
| II. No lockout (NON-NEGOTIABLE) | PASS: PIN logic (`PinGate`, rate limit, salted hash) and the corner gesture and combo are untouched. The PIN screen keeps every state, including the lockout countdown (FR-027, FR-028). The fallback screen still offers Try again and the hidden admin route (FR-025, FR-026). Change PIN moves to Kiosk → Exit but stays reachable (contracts/admin-navigation.md). The quickstart re-checks every exit route |
| III. Local / offline | PASS: the font and icons ship in the APK (research R4, R8). No new network code, so `LoopbackOnlyTest` is unchanged. The config-file key carries no device data |
| IV. Native Kotlin/Compose, one seam | PASS: Compose and Material 3 only, with no new libraries (R1–R3 rejected navigation-compose, material3-adaptive and Paparazzi). `KioskPolicy` is untouched, and no UI calls `DevicePolicyManager` |
| V. Policy logic is tested | PASS: the new decisions are pure and JVM-tested: appearance resolution, category visibility and summaries, setup step numbering, palette contrast, and the codec key. Each acceptance scenario maps to a test or a quickstart check (below). The `assembleDebug testDebugUnitTest lint` gate applies |
| VI. Simplicity | PASS: one module. Hand-rolled navigation instead of a library. The only new setting is the spec's Appearance (FR-019); no search, wallpaper or branding options |

**Post-design re-check (after Phase 1)**: unchanged, all PASS. Moving Change PIN out of the setup
checklist was the one design point affecting principle II; it is covered in
contracts/admin-navigation.md and quickstart §1.

### Acceptance scenario → verification map

| Spec scenarios | Verified by |
|----------------|-------------|
| US1 1–9 | quickstart §1, §2; `AdminCategoriesTest` (summaries, Knox visibility, update marker) |
| US2 1–5 | quickstart §3; existing `PinTest` (logic unchanged) |
| US3 1–4 | quickstart §4 |
| US4 1–4 | quickstart §5; `SetupStepsTest` |
| US5 1–4 | quickstart §7 |
| US6 1–5 | `AppearanceTest`, `ConfigCodecTest`, `ImportPreviewTest`; quickstart §6 |
| SC-004 | `PaletteContrastTest` |
| SC-005, SC-007b, SC-008 | quickstart §8, §9 |

## Project Structure

### Documentation (this feature)

```text
specs/005-ui-redesign/
├── plan.md              # This file
├── research.md          # Phase 0: decisions R1–R11
├── data-model.md        # Phase 1: Appearance, AdminCategory, summaries, tokens, rook assets
├── quickstart.md        # Phase 1: on-device checks and design review list
├── contracts/
│   ├── admin-navigation.md        # Every v0.5.0 control → its new place; navigation rules
│   └── config-file-appearance.md  # New config-file key
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
app/src/main/java/com/bastion/kiosk/
├── config/
│   ├── KioskConfig.kt          # + Appearance enum, appearance field, isDark()
│   ├── KioskConfigStore.kt     # + appearance key read/write
│   ├── ConfigCodec.kt          # + appearance key (format stays 1)
│   └── ImportPreview.kt        # + appearance line
├── ui/
│   ├── theme/
│   │   ├── Palette.kt          # NEW pure ARGB palette, dark + light, contrast pairs
│   │   ├── Type.kt             # NEW Figtree display + system body scale
│   │   ├── Shapes.kt           # NEW radii, spacing, motion tokens
│   │   └── Theme.kt            # BastionTheme(appearance) → ColorScheme, window background
│   ├── components/             # NEW Bastion design-system pieces
│   │   ├── ExtendedTopBar.kt   # Viewing area + collapse (R2)
│   │   ├── BastionScaffold.kt  # Extended bar + scroll content + optional bottom bar
│   │   ├── Groups.kt           # Rounded group container, sub-header, footer text
│   │   ├── Rows.kt             # Switch, radio, navigation, action and status rows (FR-008/9/10)
│   │   ├── Buttons.kt          # Pill primary, tonal, text, destructive
│   │   ├── BottomDialog.kt     # Bottom-anchored dialog shell (R3)
│   │   └── RookMark.kt         # In-app brand mark
│   ├── admin/                  # NEW admin home + category pages
│   │   ├── AdminCategories.kt  # Pure: order, visibility, summaries (R7)
│   │   ├── AdminNav.kt         # selected state, BackHandler, one/two pane (R1)
│   │   ├── AdminHome.kt        # Status card, main action, checklist, category list
│   │   └── pages/              # KioskPage, DisplayPage, StartupPage, HardeningPage,
│   │                           # TransferPage, UpdatesPage, KnoxPage, AboutPage
│   ├── settings/               # Existing sections: their logic moves into admin/pages;
│   │                           # files are removed once empty
│   ├── setup/                  # SelfProvisionActivity, SetupSection restyled; + SetupSteps.kt (pure)
│   ├── apps/AppPicker.kt       # Moved onto BottomDialog
│   ├── AdminActivity.kt        # Session, update and transfer wiring kept; UI → admin/
│   ├── PinActivity.kt          # New layout (R10); PinGate calls unchanged
│   ├── KioskHomeActivity.kt    # New grid and starting screen; CornerTaps untouched
│   └── FallbackScreen.kt       # New layout
app/src/main/res/
├── font/figtree.ttf                       # NEW (OFL)
├── drawable/ic_rook.xml, ic_launcher_foreground.xml, ic_launcher_monochrome.xml, ic_*.xml
├── mipmap-anydpi/ic_launcher.xml          # monochrome → ic_launcher_monochrome
├── values/ic_launcher_background.xml      # icon green
├── values/themes.xml, values-night/themes.xml   # NEW Theme.Bastion window themes
└── raw/licences.txt                       # + Figtree (OFL), Material Symbols (Apache 2.0)
app/src/main/AndroidManifest.xml           # application theme → @style/Theme.Bastion

app/src/test/java/com/bastion/kiosk/
├── ui/theme/PaletteContrastTest.kt        # NEW
├── config/AppearanceTest.kt               # NEW
├── ui/admin/AdminCategoriesTest.kt        # NEW
├── ui/setup/SetupStepsTest.kt             # NEW
├── config/ConfigCodecTest.kt              # + appearance cases
└── config/ImportPreviewTest.kt            # + appearance line
```

**Structure Decision**: single `app` module (constitution VI). New UI code is grouped by role:

- `ui/theme`: tokens;
- `ui/components`: reusable design-system pieces;
- `ui/admin`: the new admin area.

Every screen draws from the same components, which keeps the One UI patterns consistent
(FR-033). Pure decision code (`AdminCategories`, `SetupSteps`, `Palette`, `Appearance`) has no
Compose or Android imports, so it runs in JVM tests.

## Delivery order (input for /speckit-tasks)

1. **Foundation**:
   - the Appearance model, store, codec and tests;
   - Palette, Type, Shapes and Theme, plus the contrast test;
   - window themes;
   - the components package.
   Nothing visible changes yet beyond colours.
2. **US1, admin**: AdminCategories and its tests, AdminNav, AdminHome and the eight pages. The old
   settings sections are folded in, and AdminActivity is slimmed. This is the MVP slice.
3. **US2, PIN screen.**
4. **US3, kiosk-facing screens**: grid, starting, fallback.
5. **US4, setup**: SetupSteps and its tests, self-provisioning and checklist restyle.
6. **US5, icon**: the rook path, foreground, monochrome, background, RookMark.
7. **US6, appearance UI**: the Display page group, live switching, Android 12+ night-mode sync.
8. **Polish**: previews, font-scale and TalkBack pass, licences, the quickstart run, and the
   `assembleDebug testDebugUnitTest lint` gate.

## Complexity Tracking

No constitution violations to justify.
