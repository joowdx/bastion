# Contract: Commands Run over the Loopback adb Connection

`AllowedCommand` is the complete list. No other string can reach `shell:` (FR-007).

| AllowedCommand | Shell string | Read-only |
|----------------|--------------|-----------|
| ACCOUNTS | `dumpsys account` | yes |
| USERS | `pm list users` | yes |
| OWNERS | `dpm list-owners` | yes |
| SET_OWNER | `dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver` | no |
| GRANT_EXIT_INFO | `pm grant com.bastion.kiosk android.permission.DUMP` | no |

## Parsing (pure, `DeviceChecks`)

| Input | Rule | Result |
|-------|------|--------|
| `dumpsys account` | Collect `type=([^,}]+)` inside `Account {…}` lines under the top `Accounts:` block; dedupe | `List<String>` types; empty means OK |
| `pm list users` | Count `UserInfo{` lines | `> 1` → MultipleUsers |
| `dpm list-owners` | `no owners` → none; a line with `DeviceOwner` → its package from `admin=<pkg>/` | owner package or null |
| `dpm set-device-owner` | Contains `Success: Device owner set` | Provisioned |
| | `already some accounts` | AccountsPresent (types from a fresh ACCOUNTS run) |
| | `already several users` | MultipleUsers |
| | `device owner` + `is already set` | OtherDeviceOwner |
| | anything else | Unknown(output, names redacted) |

Order: ACCOUNTS → USERS → OWNERS (stop at the first failure) → SET_OWNER → GRANT_EXIT_INFO.
GRANT_EXIT_INFO also runs when Bastion is already owner. It lets Bastion read the kiosk app's
exit records (001 FR-016a); its output is ignored and a failure doesn't fail setup.

An owner equal to `com.bastion.kiosk` counts as Done (already owner). Fixtures for tests are
real outputs captured from devices, stored under `app/src/test/resources/provision/`.
