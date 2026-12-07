# Contract: `appearance` key in the configuration file

This extends the 002 configuration file contract (`specs/002-config-export-import/contracts/config-file.md`).

| Key | Values | Written | On import |
|-----|--------|---------|-----------|
| `appearance` | `SYSTEM`, `LIGHT`, `DARK` (exact, uppercase) | Always, by v0.6.0 and later | Missing: `SYSTEM`. Any other value: `BAD_VALUE` error naming `appearance`; nothing is imported |

- `format` stays `1`. Older Bastion versions ignore the key and import the rest unchanged.
- The import preview lists "Appearance: System", "Appearance: Light" or "Appearance: Dark".
- Example line: `appearance=DARK`

## Tests (ConfigCodecTest / ImportPreviewTest)

1. Encode and then decode each value: they match.
2. A v0.5.0-style file without the key decodes as `SYSTEM`, with every other field equal.
3. `appearance=dark` (lowercase) or `appearance=BLUE` gives `BAD_VALUE("appearance")`.
4. A duplicate `appearance` key gives `BAD_VALUE` (the existing duplicate rule).
