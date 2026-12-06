# Data Model: Versioned Releases and In-App Update Checks

## AppVersion

| Field | Type | Rule |
|-------|------|------|
| major | Int | 0–999 |
| minor | Int | 0–99 |
| patch | Int | 0–99 |

- **Parsing**:
  - `parse("1.2.3")` and `parse("v1.2.3")` both work.
  - Anything else gives null: leading zeros, a suffix, missing parts, or values out of range.
- **Ordering**: by major, then minor, then patch.
- **versionCode**: `major*10000 + minor*100 + patch`.
- **Display**: `"1.2.3"`. A build without `OFFICIAL_RELEASE` shows "development build".

## Release (from the feed, not stored except as LatestKnown)

| Field | Type | Rule |
|-------|------|------|
| version | AppVersion | from `tag_name`; the release is rejected if this doesn't parse |
| notes | String | `body`, up to 4 000 characters; empty if missing |
| apkUrl | String | `browser_download_url` of the only asset whose name ends in `.apk`; must be https |
| sha256Url | String | asset named `<apk name>.sha256`; must be https |

The release is rejected if `draft` or `prerelease` is true, either asset is missing, or more than
one `.apk` asset exists.

## UpdateState (Preferences DataStore, key prefix `update_`)

| Key | Type | Meaning |
|-----|------|---------|
| `update_last_auto_check` | Long (epoch ms) | when the last automatic check started, whether it succeeded or failed; 0 if never |
| `update_latest_version` | String? | newest release version seen (`X.Y.Z`); cleared once installed or no longer newer |
| `update_latest_notes` | String? | its notes |
| `update_pending_to` | String? | version being installed; set just before commit, cleared on `MY_PACKAGE_REPLACED` or failure |
| `update_last_error` | String? | message from the last failed manual check or install; cleared on the next success |

None of these keys is exported (002 export covers settings only).

## UpdatePolicy decisions (pure)

`mayAutoCheck(kioskActive, now, lastAutoCheck)` is true when kiosk is inactive and one of these
holds:
- `now - lastAutoCheck >= 24 h`;
- `now < lastAutoCheck` (the clock was set back).

`mayManualCheck(kioskActive)` is true when kiosk is inactive.

`mayInstall(kioskActive, release, installed)` is true when kiosk is inactive and
`release.version > installed`.

`mayRemoveOwner(kioskActive)` is true when kiosk is inactive (FR-015).

`deliver(result, kioskActiveNow)` drops the result when kiosk became active during the check
(R6).

## Verification result (UpdateVerifier)

`Ok`, or one of these failures, each with a message on the admin screen:

| Failure | Message |
|---------|---------|
| `ChecksumMismatch` | "The download was damaged. Try again." |
| `WrongPackage` | "This file is not Bastion." |
| `WrongSigner` | "This package is not signed by the Bastion release key." |
| `NotNewer(installed, offered)` | "Version X is not newer than the installed Y." |

## Update flow states (admin screen)

```text
Idle ──check──▶ Checking ──▶ UpToDate | Available(release) | CheckFailed(msg)
Available ──Install──▶ Downloading(%) ──▶ Verifying ──▶ Installing ──▶ (process replaced)
                              │               │             │
                              └──────── Failed(msg) ◀───────┘
```

Kiosk turning on, or the admin screen closing, cancels Checking and Downloading. Installing
can't be cancelled once committed.

## Config export (002 format, unchanged version)

A new line is added after `format=1`: `bastion_version=<versionName>`. The decoder ignores it
(unknown key). Development builds write `bastion_version=dev`.
