# Contract: Commands Bastion Sends Over Its Own adb Connection

This is the complete list (FR-009, constitution III v1.5.0). Anything not here MUST NOT reach the
socket. It extends [003's list](../../003-self-provisioning/contracts/adb-commands.md).

## Types

- `AdbShell.run` takes a `ShellCommand`, a sealed interface with two implementations:
  - `AllowedCommand`: the existing enum of fixed strings, plus one new entry.
  - `AppCommand`: a new sealed class, one subclass per row below.
- Commands are rendered by one pure function. Nothing else produces a shell string.
- A `PackageName` value class validates on construction against
  `^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$` with a maximum length of 255. Invalid input
  throws before any socket I/O. Shell metacharacters can't pass this pattern.
- An `AppOpMode` enum allows only `ignore`, `allow` and `default`.

## Fixed commands (`AllowedCommand`)

| Name | Shell | When | Read-only |
|------|-------|------|-----------|
| *(003, unchanged)* `ACCOUNTS`, `USERS`, `OWNERS`, `SET_OWNER`, `GRANT_EXIT_INFO` | — | self-provisioning | — |
| `GRANT_SECURE_SETTINGS` | `pm grant com.bastion.kiosk android.permission.WRITE_SECURE_SETTINGS` | self-provisioning (after `SET_OWNER`) and "Set up app control" | no |
| `LIST_PROCESSES` | `ps -A -o NAME` | quiet runs | yes |

## Per-app commands (`AppCommand`)

| Type | Shell | Output parsed as |
|------|-------|------------------|
| `GetBackgroundMode(pkg)` | `cmd appops get <pkg> RUN_ANY_IN_BACKGROUND` | `ignore` / `allow` / default (`No operations.`); anything else → per-app failure |
| `SetBackgroundMode(pkg, mode)` | `cmd appops set <pkg> RUN_ANY_IN_BACKGROUND <mode>` | empty = success; any text = per-app failure |
| `ForceStop(pkg)` | `am force-stop <pkg>` | empty = success |

## Batches

- `AppBatch(commands: List<AppCommand>)` holds 1–25 commands. It renders as
  `c1; echo @@B1; c2; echo @@B2; …; cN; echo @@BN`.
- Output is split on the `@@B<n>` markers. A missing marker fails that command and every one
  after it. They are retried on the next run (FR-017).
- `ps` and `pm grant` always run on their own, never in a batch.

## End marker

- Every shell command Bastion sends, a batch or a single command, ends with a fixed
  `; echo @@END`. Bastion reads until a whole `@@END` line arrives and never reads again.
- Why: libadb 3.1.1 `AdbStream.read()` hangs when adbd's close arrives while output is still
  queued. The close is only marked pending, and once the queue drains the next read waits
  forever. This stalled v0.8.0 at "Quieting apps…: reading apps".
- A stream that ends without `@@END` returns what arrived, so a batch's missing markers fail
  its later commands as above.
- Reads still run interruptibly, so the run's 45 s timeout ends a read that never returns.

## Settings Bastion writes itself (no adb, `WRITE_SECURE_SETTINGS`)

| Setting (Global) | Values | Rule |
|------------------|--------|------|
| `adb_wifi_enabled` | `1` / `0` | `1` only for a run; `0` within 60 s; left on if it was on (R1, R9) |
| `adb_allowed_connection_time` | `0` | Set once at setup; earlier value put back when Bastion gives up device owner (R2) |
| `window_animation_scale`, `transition_animation_scale`, `animator_duration_scale` | `0` / earlier value | FR-015 |

## Tests (JVM)

- **`AppCommandTest`**: renders every command exactly as above, and rejects package names with
  spaces, `;`, `&`, `|`, `$`, backticks, quotes, newlines, `..`, a leading digit or a single
  segment.
- **`AppBatchTest`**: covers rendering, splitting, a missing marker, more than 25 commands, and
  an empty batch.
- **`AppOpsParserTest`** and **`ProcessListParserTest`**: fixture outputs in
  `app/src/test/resources/appcontrol/`.
- **`LoopbackOnlyTest`**: unchanged, and still passes. No new file opens a socket.
