# Data Model: Config Export and Import

Builds on [001 data-model.md](../001-core-kiosk/data-model.md). No stored data changes.

## ConfigBundle (in memory)

| Field | Type | Notes |
|-------|------|-------|
| config | `KioskConfig` | every 001 kiosk setting (FR-003) |
| pin | `PinHasher.Hashed?` | salted PIN hash; null when the source device had no PIN |

## DecodeResult (sealed)

- `Ok(bundle: ConfigBundle)`
- `Error(reason: DecodeError, key: String?)` where `DecodeError` is one of `TOO_LARGE`,
  `NOT_BASTION` (no `format` line / not text), `NEWER_VERSION`, `BAD_VALUE` (key named),
  `BAD_PIN` (hash/salt malformed, or only one of them, or iterations mismatch).

Validation rules:

- `format` must be an integer; `1` accepted, `>1` → `NEWER_VERSION`, anything else →
  `NOT_BASTION`.
- Enums (`mode`, `boot_behavior`) must match a 001 enum name exactly.
- Booleans must be `true` or `false`.
- `apps` is a comma list; blanks dropped; each entry must look like a package name
  (`[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+`), else `BAD_VALUE`.
- A key repeated in the file → `BAD_VALUE` for that key.
- Missing keys take `KioskConfig()` defaults.

## ImportPreview (in memory)

| Field | Type | Notes |
|-------|------|-------|
| config | `KioskConfig` | what will be applied |
| missingApps | `List<String>` | allowed packages (Bastion removed, de-duplicated) not launchable here |
| replacesPin | `Boolean` | file carries a PIN hash |
| startable | `Boolean` | `config.hasRequiredApps(self)`; missing apps only warn |
