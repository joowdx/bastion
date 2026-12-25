# Research: Config Export and Import

## R1. File format and parser

- **Decision**: UTF-8 plain text, one `key=value` per line, `#` comments, parsed by a
  hand-written pure Kotlin codec. Lists are comma-separated.
- **Rationale**: readable and hand-editable (FR-006); package names never contain `,` or `=`;
  Base64 values contain `=` only at the end, so splitting on the first `=` is safe. Pure Kotlin
  runs in JVM tests without Android stubs.
- **Alternatives considered**: JSON via `org.json`: framework class, stubbed out in JVM unit
  tests (`isReturnDefaultValues`), would need a test-only third-party jar. kotlinx.serialization:
  a new library and compiler plugin for ~22 keys, against principle VI. `java.util.Properties`:
  loses key order and escapes `:`/`=` oddly in hand-edited files.

## R2. Reading and writing the file

- **Decision**: `ActivityResultContracts.CreateDocument("text/plain")` for export (default name
  `bastion-config.txt`) and `OpenDocument(arrayOf("text/plain", "application/octet-stream"))`
  for import; streams through `ContentResolver`.
- **Rationale**: Storage Access Framework needs no permission (FR-013) and reaches USB/SD/cloud
  providers the admin already has. `application/octet-stream` covers providers that do not
  label `.txt` files.
- **Alternatives considered**: `MediaStore` Downloads: fixed location, no USB drives.

## R3. Size limit

- **Decision**: read at most 64 KB + 1 byte; more than 64 KB is rejected before decoding.
- **Rationale**: a real file is under 2 KB; the limit stops a mis-picked large file from being
  loaded into memory.

## R4. PIN hash portability

- **Decision**: export `pin_hash`, `pin_salt` (Base64, from `PinHasher`) and
  `pin_iterations=120000`. Import rejects a file whose iterations differ from
  `PinHasher.ITERATIONS`, or whose salt/hash do not decode to 16/32 bytes.
- **Rationale**: owner chose to carry the PIN (spec Clarifications). Recording the iteration
  count lets a later version change the KDF cost without silently importing an unusable hash.
- **Alternatives considered**: no PIN in the file (recommended, declined by the owner).

## R5. Applying an import

- **Decision**: `KioskConfigStore.importConfig(config, pin)` writes all config keys and, when
  present, the PIN hash/salt with reset attempt counters in a single `DataStore.edit`; the UI
  then calls `KioskController.reapply()`.
- **Rationale**: one edit is atomic (FR-007/FR-010); `reapply()` is the path 001 already uses for
  settings changes (FR-015), so live sessions update the same way and the planner keeps every
  safety rule (FR-012). Lost-PIN recovery (`RECOVER` over adb, 001 FR-018) clears an imported
  PIN like any other.

## R6. Missing apps

- **Decision**: the preview checks each allowed package with
  `PackageManager.getLaunchIntentForPackage`; non-launchable ones are listed as missing. The
  check is passed into `ImportPreview` as a predicate so the logic stays pure.
- **Rationale**: the manifest's existing launcher `<queries>` makes launchable apps visible;
  only launchable apps can be pinned in 001 anyway.

## R7. Format versioning

- **Decision**: `format=1` is required. Unknown keys are ignored; missing keys take 001
  defaults; `format` greater than 1 is rejected with "needs a newer Bastion".

## R8. File picker while kiosk runs

- **Decision**: before launching the picker, the UI resolves the package that handles
  `ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT` and calls
  `KioskController.allowFilePicker(pkg)`, which re-applies the plan with that package appended to
  the lock-task allowlist (`KioskPlanner.plan(..., extraPackages)`); on the picker result (or
  cancel) `allowFilePicker(null)` re-applies without it. When kiosk is off nothing changes. Stopping
  kiosk, coming back to the kiosk home and leaving an admin or PIN screen for the kiosk also end it,
  because the picker's result never arrives when its caller is gone.
- **Rationale**: lock task mode blocks activities of packages not on the allowlist, so the system
  file picker cannot open during a kiosk session (US2-6). The window is opened only from the
  PIN-protected admin screen and closes on return; any boot or later `reapply()` drops it.
- **Alternatives considered**: refusing import/export while kiosk runs (contradicts the
  owner's clarification); an in-app file browser (needs storage permissions, against FR-013).
