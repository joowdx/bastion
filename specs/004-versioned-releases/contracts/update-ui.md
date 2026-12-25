# Contract: Update UI (admin screen)

## UpdateSection

The section sits on the admin screen below TransferSection. It is shown only when Bastion is
device owner and kiosk is off. While kiosk is on, the section shows only the version line,
because the admin screen can open mid-session after the PIN.

| Element | Shown when | Content |
|---------|-----------|---------|
| Version line | always | "Bastion 0.4.0", or "Bastion (development build)" |
| Update notice | `update_latest_version` is newer than installed | "Version X.Y.Z is available", the first 6 lines of the notes with a "Show all" link, and an **Install** button |
| Check for updates | kiosk off | button; shows a spinner and "Checking…" while running |
| Result text | after a manual check | "Bastion is up to date", or an error message from release-feed.md |
| Progress | while downloading or installing | "Downloading… 42%", "Checking the download…", "Installing…" |
| Error text | `update_last_error` set | the message from data-model.md, with Try again |
| Open-source licences | always | opens a dialog with `res/raw/licences.txt` |
| Remove Bastion as device owner | kiosk off | outlined, error-coloured button |

Development builds still check, so the flow can be tested. Any official release is newer than
"dev". The notice explains: "Installing replaces this development build with the signed release.
Android will refuse it unless this device already runs a signed release." Install then fails at
the signer check with `WrongSigner`.

## Flows

**Automatic check**
1. In `AdminActivity.onResume`, if `UpdatePolicy.mayAutoCheck` is true, Bastion stores
   `update_last_auto_check = now` and starts the check in `lifecycleScope`.
2. On success, a newer release is stored in `update_latest_*` and the notice appears.
3. On failure, nothing is shown.

**Manual check**: tap → `mayManualCheck` → check → show the result text.

**PIN confirmation (Install, Remove, Change PIN, Export, and an import that replaces the PIN)**

One PIN entry keeps the admin screen open for a while (001 FR-017), and someone else may pick the
device up meanwhile. So each action's confirmation dialog has its own PIN field (FR-009d, FR-015).
- The dialog shows the PIN field only when a PIN is set. If no PIN is set yet, it asks for a
  plain confirmation, because the admin screen is already open to whoever holds the device.
- It checks the PIN the way `PinActivity` does, through `PinGate.attempt`, with the same
  stored attempt counter, so wrong guesses count toward the same lockout. If the counter can't be
  saved, the right PIN still works and wrong guesses are counted in memory.
- A wrong PIN shows the remaining tries, and a lockout shows until when. The action runs only on
  `PinGate.Result.Ok`.

**Install**
1. The admin taps Install, then confirms with the PIN in the dialog.
2. Kiosk must be off: `mayInstall` is checked again.
3. Download (its progress counts as a touch for 001 FR-017) → verify (R7) → store `update_pending_to` → commit the session.
4. Android replaces Bastion. `MY_PACKAGE_REPLACED` arrives, and BootReceiver checks:
   - kiosk active → `resumeAfterUpdate` (001 FR-012a, unchanged);
   - else, if `update_pending_to` is set → clear it and open AdminActivity, which asks for the
     PIN when one is set (001 FR-017).
5. On a failure status, the receiver stores `update_last_error`, clears `update_pending_to` and
   deletes the file.

**Remove Bastion as device owner**
1. A confirmation dialog explains that kiosk mode will stop working until Bastion is set up
   again, and that Smart Switch and similar tools will then work.
   The dialog also asks for the PIN (see "PIN confirmation" above).
2. On confirm: `UpdatePolicy.mayRemoveOwner(kioskActive)` → `controller.stop()` →
   `KioskPolicy.clearDeviceOwner()` → the screen shows NotDeviceOwnerCard.

## Kiosk-on guarantees (FR-009a, SC-006)

While kiosk is active:
- no check starts;
- no notice is shown;
- Install and Check are hidden;
- any check in flight is dropped when its result arrives;
- `UpdateClient` is never called.

`UpdatePolicyTest` covers each of these decisions.
