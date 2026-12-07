# Data Model: UI Redesign and Refined Rook Icon

Only one persisted value is new (Appearance). Everything else is UI-side structure used by the
redesign. Pure types live outside Compose so they can be unit-tested.

## Appearance (persisted)

| Field | Type | Default | Notes |
|-------|------|---------|-------|
| `KioskConfig.appearance` | `Appearance` enum: `SYSTEM`, `LIGHT`, `DARK` | `SYSTEM` | FR-019 |

- **Storage**: DataStore string key `appearance`. A missing or unknown value reads as `SYSTEM`.
- **Config file**: key `appearance`, with values `SYSTEM`, `LIGHT` or `DARK`. See
  [contracts/config-file-appearance.md](contracts/config-file-appearance.md).
- **Resolution**: `Appearance.isDark(systemDark)` returns `systemDark` for `SYSTEM`, `false` for
  `LIGHT` and `true` for `DARK`.
- **Policy**: `KioskPlanner` and `PlanApplier` never read this field.

## AdminCategory (UI, pure)

An enum in display order: `KIOSK`, `DISPLAY`, `STARTUP`, `HARDENING`, `TRANSFER`, `UPDATES`, `KNOX`,
`ABOUT`.

| Attribute | Notes |
|-----------|-------|
| title | "Kiosk", "Display", "Startup", "Hardening", "Backup & transfer", "Updates", "Samsung Knox", "About" |
| icon | Drawable resource (research R8) |
| visible | `KNOX` only when Knox is available; all others always |
| summary | One line, from `AdminCategories.summary` (below) |
| contents | Which v0.5.0 controls it holds: [contracts/admin-navigation.md](contracts/admin-navigation.md) |

**Navigation state** (`AdminNav.selected`): `selected: AdminCategory?`, saved across rotation. `null` means the admin
home. It's reset to `null` when the admin area is left or re-unlocked.

## SummaryInput → summary (pure)

`AdminCategories.summary(category, input)`, where `input` holds the config, the kiosk state, the
update state, the Knox licence and `appLabel: (String) -> String`.

| Category | Summary rule |
|----------|--------------|
| KIOSK | Single app: "Single app · ‹label›", or "Single app · No app chosen". Multi-app: "Multi-app · N apps" ("1 app" when N = 1; "No apps chosen" when N = 0) |
| DISPLAY | "‹Appearance›" + " · " + ("Full screen" or "Status bar shown" or "Status bar hidden") |
| STARTUP | The selected boot behaviour's label |
| HARDENING | "N of M on", where M is the number of hardening controls |
| TRANSFER | "Export or import settings" (static) |
| UPDATES | "Update available: X.Y.Z" when a newer release is known; otherwise "Version X.Y.Z" or "Development build" |
| KNOX | The licence status label, for example "Licence active" or "No licence" |
| ABOUT | "Version X.Y.Z" |

The Updates row also carries a `marker = true` flag when an update is available (FR-012).

## SetupStepIndex (pure)

`SetupSteps.indexOf(step)`:

| Step | Result |
|------|--------|
| `Prepare` | 1 |
| `Pair` | 2 |
| `Connect` | 3 |
| `Check` | 4 |
| `Provision` | 5 |
| `Done`, `Failed`, `Cancelled` | `null` (no step number) |

The total is 5.

## DesignTokens (UI, pure palette + Compose mapping)

| Group | Contents |
|-------|----------|
| Palette (pure, ARGB `Long`) | For each of dark and light: `background`, `container`, `containerHigh`, `onBackground`, `onBackgroundMuted`, `accent`, `onAccent`, `accentContainer` (accent at low alpha over the container), `error`, `onError`, `outline`, `disabled` |
| Contrast pairs | The list of (foreground, background, minimum) pairs that `PaletteContrastTest` checks: text 4.5, large text and UI 3.0. Also white on the icon green (`ic_launcher_background`) at 3.0 |
| Type | Display (Figtree 800), Headline (Figtree 700), Title (Figtree 600), Sub-header (Figtree 700, small caps-like tracking), Body and Label (system default), PIN digits (Figtree 700) |
| Shapes | Container 24 dp, dialog 28 dp, key full circle, button full pill, icon container 12 dp |
| Spacing | 4, 8, 12, 16, 24, 32 dp; container gap 16 dp; side margin 16 dp on phones, 24 dp or more on tablets |
| Motion | Short 150 ms, medium 250 ms; set to 0 when animations are off |

## RookMark (asset)

| Asset | Content |
|-------|---------|
| `ic_rook.xml` | Rook path only, even-odd gate cut-out, tintable |
| `ic_launcher_foreground.xml` | The same path in white, on the 108 dp canvas inside the safe zone |
| `ic_launcher_monochrome.xml` | The same path; colour supplied by the launcher |
| `ic_launcher_background` | Icon green colour (research R9) |
| `mipmap-anydpi/ic_launcher.xml` | Adaptive icon with background, foreground and monochrome layers |
