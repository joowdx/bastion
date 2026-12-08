# Data Model: Admin Page Transitions

No stored data. One in-memory decision.

## PageMotion (enum)

| Value | Meaning |
|-------|---------|
| `FORWARD` | New content slides in from the trailing edge on top; old drifts toward the leading edge and fades (spec FR-001, FR-010). |
| `BACK` | Reverse of `FORWARD`; leaving content stays on top (FR-002). |
| `FADE` | Old fades out, new fades in; nothing moves (FR-009, FR-010). |
| `NONE` | Instant change (FR-011, FR-012). |

## PageMotions.admin(from, to, twoPane, animationsOn) → PageMotion

Inputs: `from` and `to` are `AdminCategory?`, where `null` is the admin home. `twoPane` and
`animationsOn` are booleans. The first matching rule wins.

1. `!animationsOn` → `NONE`
2. `from == to` → `NONE`
3. `twoPane` → `FADE`
4. `from == null` → `FORWARD`
5. `to == null` → `BACK`
6. otherwise, page → page in one pane → `FADE`

A pane switch is handled by the host, which snaps instead of animating (FR-012). It is not an
input.

## PageMotions.setup(from, to, animationsOn) → PageMotion

Inputs: `from` and `to` are `SetupStep`, and `animationsOn` is a boolean. The first matching rule
wins.

1. `!animationsOn` → `NONE`
2. `from == to` → `NONE`
3. `from == Failed || to == Failed` → `FADE`
4. `to.ordinal > from.ordinal` → `FORWARD`
5. otherwise → `FADE`

## Validation

- The functions have no Compose or Android imports beyond the two enums, and are deterministic.
