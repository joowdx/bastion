# Data Model: Self-Provisioning

Nothing is persisted. All state lives in memory for one setup attempt (R6).

Spec entities: **Setup attempt** = `SelfProvisionSession` plus its `SetupState`; **Pairing
credentials** = `SelfProvisionSession.keyPair` and `certificate`; **Readiness check** = the
Prepare checklist items (contracts/setup-flow-ui.md) and the Check-step results below.

## SetupStep (enum, pure)

`Prepare` → `Pair` → `Connect` → `Check` → `Provision` → `Done`, plus `Failed` and `Cancelled`.

| Step | Meaning | Leaves when |
|------|---------|-------------|
| Prepare | Guided checklist: no accounts, Wi-Fi on, Developer options, Wireless debugging | Admin taps "I'm ready" (notification posted) |
| Pair | Waiting for the code from the notification reply | Pairing succeeds → Connect; fails → Failed |
| Connect | Loopback connection to Wireless debugging | Connected → Check |
| Check | Read-only checks (accounts, users, owners) | All pass → Provision |
| Provision | `dpm set-device-owner` | Success → Done |
| Done | Bastion is device owner; session closed | Terminal |
| Failed | Holds a `SetupFailure` and the step it came from | Retry → the failure's `retryFrom` step |
| Cancelled | Admin left the flow; session closed | Terminal |

Cancel from any non-terminal step moves to `Cancelled`, closes the session and returns to the setup
screen. `Done` and `Cancelled` are terminal: no event changes them.

## SetupFailure (sealed, pure)

| Variant | Data | Retry from |
|---------|------|------------|
| AccountsPresent | `types: List<String>` (account types only, deduplicated) | Check |
| MultipleUsers | `count: Int` (a work profile counts as a user; message: "another user or a work profile is on the device") | Check |
| OtherDeviceOwner | `pkg: String?` | Check |
| NoWifi | none ("I'm ready" tapped or Wi-Fi lost in Prepare/Pair) | Prepare |
| PairingServiceNotFound | none (pairing dialog not open, or Wireless debugging off) | Pair |
| WrongCode | none (covers expired codes) | Pair |
| WirelessDebuggingOff | none (no connect service found) | Prepare |
| ConnectionLost | none | Pair |
| NotificationsDenied | none (Android 13+, notification permission refused) | Prepare |
| Unknown | `systemMessage: String` (verbatim, account names redacted) | Check |

Each variant has a plain-language message and an optional settings shortcut (Accounts, Wi-Fi,
Developer options, notification settings).

## SetupState (pure)

`step: SetupStep`, `failure: SetupFailure?`, `failedFrom: SetupStep?`. Changed only by the
pure reducer `SelfProvisionFlow.reduce(state, event)`. Events: `Ready`, `Paired`,
`Connected`, `ChecksPassed`, `AlreadyOwner` (→ Done), `Provisioned`, `Fail(f)`, `Retry`,
`Cancel`. A `Fail` while already Failed keeps the original `failedFrom`.

## SelfProvisionSession (process-scoped, not pure)

- `keyPair: KeyPair` (RSA-2048) and `certificate: X509Certificate`, generated when the
  session opens.
- `shell: AdbShell?`, the open loopback connection.
- `state: StateFlow<SetupState>`.
- `close()` closes the shell and drops the key, certificate and state. It is called on Done,
  Cancel, failure exit and activity finish (FR-011).

## AdbShell (interface, the seam for tests)

```text
pair(port: Int, code: String)
connect(port: Int)
run(command: AllowedCommand): String
close()
```

There is no host parameter: the real implementation always uses `127.0.0.1` (R4). `run`
accepts only the `AllowedCommand` enum, so FR-007 holds by type (see
[contracts/adb-commands.md](contracts/adb-commands.md)).

## Validation rules

- The pairing code is exactly 6 digits after trimming. Anything else is rejected before
  pairing, with "Enter the 6-digit code".
- Account types come from `type=` fields only. Names are never stored; an `Unknown` message
  has `name=…` values redacted before it is shown.
