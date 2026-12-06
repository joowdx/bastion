# Feature Specification: Self-Provisioning (Become Device Owner Without a Computer)

**Feature Branch**: `003-self-provisioning`
**Created**: 2026-12-06
**Status**: Draft
**Input**: User description: "Make Bastion become device owner from inside the app using the device's own Wireless debugging. The admin types the Wireless debugging pairing code into Bastion; Bastion pairs, connects to the device itself, and sets itself as device owner. No Shizuku: Bastion carries its own debugging client."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Become device owner with no computer (Priority: P1)

An admin has a phone or tablet with Bastion installed but no computer or USB cable at hand. Bastion's setup screen says it is not yet the device owner and offers "Set up without a computer". The admin follows Bastion's guided steps: turn on Developer options, connect to Wi-Fi, turn on Wireless debugging, open "Pair device with pairing code", and type the six-digit code shown there into Bastion. Bastion pairs with the device, connects to it, makes itself device owner, and the setup screen moves on to the normal kiosk setup checklist.

**Why this priority**: This is the whole feature. Today, becoming device owner needs a computer running a command, which many admins (small shops, schools, event staff) don't have where the device is.

**Independent Test**: On a device with no accounts, on Wi-Fi, with Bastion installed and not device owner, follow the in-app steps only (no computer attached). Bastion reports success and the existing "device owner" state appears on its setup screen; starting kiosk mode works.

**Acceptance Scenarios**:

1. **Given** Bastion is not device owner, the device runs a version that has Wireless debugging, and no accounts are on the device, **When** the admin opens Bastion's setup screen, **Then** "Set up without a computer" is offered next to the existing computer instructions.
2. **Given** the admin is on the pairing step and the device's "Pair device with pairing code" dialog is showing a code, **When** the admin enters that code into Bastion without closing the dialog, **Then** the notification reports the pairing result within 10 seconds, and once the admin returns to Bastion it connects, becomes device owner, and shows a success message within 30 seconds.
3. **Given** Bastion just became device owner this way, **When** the success message shows, **Then** it tells the admin they may now turn Wireless debugging off and re-add their accounts, and the setup screen shows the normal kiosk setup checklist.
4. **Given** the admin entered a wrong or expired code, **When** pairing fails, **Then** Bastion says the code was not accepted and lets the admin enter a fresh code without starting over.

---

### User Story 2 - Clear guidance when the device is not ready (Priority: P2)

Before and during setup, Bastion checks what would block it and tells the admin exactly what to fix, in plain words, with a button that opens the right system settings page where possible.

**Why this priority**: The commonest failure (accounts on the device) otherwise surfaces as a cryptic system error. Without guidance the P1 flow fails for most first-time admins.

**Independent Test**: Try the flow on a device with an account signed in, then with Wi-Fi off, then with Wireless debugging off. Each attempt stops with a specific message naming the problem and how to fix it; none leaves the device changed.

**Acceptance Scenarios**:

1. **Given** one or more accounts are on the device, **When** Bastion tries to become device owner, **Then** it stops, says accounts must be removed first, lists the account types it found (not account names), explains they can be re-added afterwards, and offers to open the Accounts settings.
2. **Given** the device is not on Wi-Fi, **When** the admin reaches the Wireless debugging step, **Then** Bastion says Wi-Fi is required and offers to open Wi-Fi settings.
3. **Given** Developer options or Wireless debugging are off, **When** the admin reaches that step, **Then** Bastion explains how to turn each on and offers to open the relevant settings page where the system allows it.
4. **Given** another app is already device owner, or the device has more than one user or a work profile, **When** Bastion tries to become device owner, **Then** it stops and names the specific reason (another device owner, or "another user or a work profile is on the device").
5. **Given** any failure, **When** Bastion reports it, **Then** the device is in the same state as before the attempt (no partial device owner, no changed settings).

---

### User Story 3 - Leave nothing open behind (Priority: P3)

After setup, whether it succeeded or failed, Bastion closes its debugging connection and forgets the credentials it used, so the device's debugging access isn't left usable by Bastion.

**Why this priority**: Security hygiene. The main outcome works without it, but a kiosk device should not keep a standing debugging session.

**Independent Test**: Complete setup, then check that Bastion holds no open debugging connection and that a new setup attempt requires a fresh pairing code.

**Acceptance Scenarios**:

1. **Given** setup finished (success or failure), **When** the admin leaves the setup flow, **Then** Bastion has closed its connection to the device's debugging service.
2. **Given** setup succeeded, **When** the admin later opens the setup flow again for any reason, **Then** Bastion asks for a new pairing code rather than reusing stored credentials.

---

### Edge Cases

- The device runs an Android version without Wireless debugging: the option is not shown; only the existing computer instructions appear.
- Bastion is already device owner: the option is not shown.
- The pairing dialog closes when the admin switches to Bastion (system behavior): Bastion lets the admin enter the code without leaving the dialog (for example from a notification), and says so in its instructions.
- Wi-Fi drops or changes network mid-setup (Wireless debugging turns itself off): Bastion reports the lost connection and asks the admin to turn Wireless debugging back on and pair again.
- The admin takes too long and the pairing code expires: treated as a wrong code (Story 1, scenario 4).
- The device's debugging service shows an "Allow wireless debugging on this network?" prompt: Bastion's instructions tell the admin to allow it.
- The system refuses the device owner request for a reason Bastion does not recognize: Bastion shows the system's message, with any account names removed, alongside a generic "could not become device owner" explanation.
- The admin backs out of the flow midway: Bastion closes any connection it opened and nothing is changed.
- The device reboots during setup: Wireless debugging is off after reboot; the admin restarts the flow.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Bastion MUST offer "Set up without a computer" on its setup screen only when it is not device owner and the device supports Wireless debugging; the existing computer instructions MUST remain available.
- **FR-002**: Bastion MUST guide the admin step by step through: removing accounts, connecting to Wi-Fi, enabling Developer options, enabling Wireless debugging, and opening the pairing-code dialog, offering to open each relevant settings page where the system permits.
- **FR-003**: Bastion MUST let the admin enter the six-digit pairing code without dismissing the system pairing dialog.
- **FR-004**: Bastion MUST find the device's pairing and connection endpoints itself; the admin MUST NOT need to type an address or port.
- **FR-005**: After pairing, Bastion MUST connect to the device's own debugging service and request that Bastion be set as device owner.
- **FR-006**: Bastion MUST only ever connect to the device itself; it MUST NOT open any connection to another host.
- **FR-007**: Bastion MUST run only a fixed set of commands through the debugging connection: the device owner request, read-only checks needed to explain failures (accounts, users, existing device owner), and one grant that lets Bastion read the kiosk app's exit records (001 FR-016a). It MUST NOT run any other command.
- **FR-008**: Bastion MUST detect and explain, in plain language, each of these failures: accounts present (listing account types, never names), not on Wi-Fi, Wireless debugging off, wrong or expired code, connection lost, another device owner present, multiple users or work profile present, and unrecognized system refusal (showing the system message with account names removed).
- **FR-009**: A failed attempt MUST leave the device unchanged and let the admin retry from the failed step.
- **FR-010**: On success, Bastion MUST confirm it is device owner, show the existing kiosk setup checklist, and tell the admin they may turn off Wireless debugging and re-add accounts.
- **FR-011**: When the flow ends (success, failure, or cancel), Bastion MUST close its debugging connection and discard the pairing credentials it created.
- **FR-012**: Bastion MUST NOT require any other app (such as a helper or permission-broker app) to be installed.
- **FR-013**: The project constitution MUST be amended before implementation to permit network access limited to the device itself for this one-time setup; no other network use is permitted.

### Key Entities

- **Setup attempt**: one run of the guided flow; has a current step, the last failure (if any), and ends in success, failure, or cancel. Not persisted across app restarts.
- **Pairing credentials**: the key material Bastion generates to pair with the device's debugging service; lives only for the duration of a setup attempt.
- **Readiness check**: the result of checking one precondition (accounts, Wi-Fi, Wireless debugging, users, existing device owner), with a plain-language message and an optional settings shortcut.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: An admin with a ready device (no accounts, on Wi-Fi) becomes device owner using only the device, with no computer, in under 5 minutes on a first attempt.
- **SC-002**: The pairing result appears in the notification within 10 seconds of entering the code, and Bastion reaches success or a specific failure message within 30 seconds of the admin returning to it.
- **SC-003**: Every failure listed in FR-008 produces its own specific message; 0 failures end in a generic or blank error when the cause is one of those listed.
- **SC-004**: During and after setup, network monitoring shows no connection from Bastion to any address other than the device itself.
- **SC-005**: After setup ends, Bastion holds no open debugging connection, and a repeat attempt requires a new pairing code.
- **SC-006**: Bastion's install size grows by no more than 6 MB.

## Assumptions

- Wireless debugging exists from Android 11; on older supported versions (Android 9 and 10) only the computer route is offered.
- The same system rule as the computer route applies: no accounts and a single user on the device when becoming device owner. Accounts can be re-added afterwards.
- The device must be on a Wi-Fi network for Wireless debugging to turn on; mobile data alone is not enough.
- Developer options must be enabled by the admin (tapping the build number); Bastion cannot do this for them.
- The pairing code is entered from a notification reply (or split screen where available) because the system cancels pairing if its dialog is closed.
- Bastion carries its own debugging client; no helper app is installed. This adds a few megabytes for the encryption library that pairing requires.
- Constitution principle III ("no INTERNET permission") is amended, as a MINOR version change, to allow the network permission strictly for connections to the device itself during this setup.
- Lockout safety (constitution II) is unchanged: Wireless debugging turns off on reboot, so the exit PIN remains the admin's path out of kiosk mode, as it is today.
- Removing device owner, and recovering a device without a computer, are out of scope.
