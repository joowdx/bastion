# Tasks: Config Export and Import

**Input**: Design documents from `/specs/002-config-export-import/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/config-file.md, quickstart.md

**Tests**: Required for pure logic (constitution V). Kotlin sources live under
`app/src/main/java/com/bastion/kiosk/` (abbreviated `…/`) and tests under
`app/src/test/java/com/bastion/kiosk/` (abbreviated `test/…/`).

## Phase 1: Setup

No setup: no new dependencies, permissions or modules (plan.md).

## Phase 2: Foundational

- [X] T001 Define `ConfigBundle` (data-model.md `ConfigBundle.config`, `ConfigBundle.pin`), `DecodeError` and `DecodeResult` (data-model.md `DecodeResult.Ok`, `DecodeResult.Error`) in `…/config/ConfigCodec.kt`

- [X] T021 Add `extraPackages: List<String> = emptyList()` to `KioskPlanner.plan` (appended to `lockTaskPackages` only when active, never duplicating Bastion or allowed apps) with tests in `test/…/policy/KioskPlannerTest.kt` (research R8)
- [X] T022 Add `allowFilePicker(pkg: String?)` to `…/policy/KioskController.kt`: stores the extra package and re-applies; `start`/`reapply`/boot use it; cleared by `allowFilePicker(null)` (research R8)

T021–T022 were added after `/speckit-analyze` found the picker is blocked in lock task mode.

**Checkpoint**: shared types exist; US1 and US2 can start.

## Phase 3: User Story 1 - Export the kiosk configuration to a file (P1) 🎯 MVP

**Goal**: admin saves every 001 setting plus the PIN hash to a file of their choosing.

**Independent test**: export, open the file; values match the admin screen, PIN only as hash
(quickstart steps 1–3).

- [X] T002 [P] [US1] Write encode tests in `test/…/config/ConfigCodecTest.kt`: every key from contracts/config-file.md written with the config's values; `format=1` first after the header comment; `pin_*` lines present only when `ConfigBundle.pin` is non-null; no plain PIN or Knox key keys ever written (FR-004)
- [X] T003 [US1] Implement `ConfigCodec.encode(bundle): String` per contracts/config-file.md in `…/config/ConfigCodec.kt`
- [X] T004 [US1] Add `exportBundle(): ConfigBundle` (config + `pinHash()`) to `…/config/KioskConfigStore.kt`
- [X] T005 [US1] Create `TransferSection` composable (Export / Import buttons, result message incl. the keep-private reminder, FR-004a/FR-014) in `…/ui/settings/TransferSection.kt`
- [X] T006 [US1] In `…/ui/AdminActivity.kt` call `controller.allowFilePicker(pkg)` before and `allowFilePicker(null)` after the picker (research R8), register a `CreateDocument("text/plain")` launcher (default name `bastion-config.txt`, research R2), write `ConfigCodec.encode(store.exportBundle())` through `contentResolver`, report success/failure; a cancelled picker shows nothing (US1-5); add `TransferSection` to the admin screen

**Checkpoint**: US1 works alone.

## Phase 4: User Story 2 - Import a configuration file (P1)

**Goal**: admin picks a file, reviews a summary, confirms; settings (and PIN, if present) are replaced and a running kiosk updates.

**Independent test**: quickstart steps 4–7.

- [X] T007 [P] [US2] Write decode tests in `test/…/config/ConfigCodecTest.kt`: encode→decode round trip equals input (with and without PIN); missing keys → `KioskConfig()` defaults; unknown keys ignored; comments and blank lines ignored; whitespace trimmed
- [X] T008 [P] [US2] Write `ImportPreview` tests in `test/…/config/ImportPreviewTest.kt`: `ImportPreview.replacesPin` true only with a PIN; `ImportPreview.config` passes through; `ImportPreview.startable` follows `hasRequiredApps`
- [X] T009 [US2] Implement `ConfigCodec.decode(text): DecodeResult` happy path per contracts/config-file.md and research R7 in `…/config/ConfigCodec.kt`
- [X] T010 [US2] Implement `ImportPreview.of(bundle, self, isLaunchable: (String) -> Boolean)` (data-model.md `ImportPreview.config`, `ImportPreview.replacesPin`, `ImportPreview.startable`) in `…/config/ImportPreview.kt`
- [X] T011 [US2] Add `importConfig(config, pin)` to `…/config/KioskConfigStore.kt`: one `ds.edit` writing all config keys and, when `pin != null`, hash + salt with failed attempts and lockout reset (research R5, FR-010); PIN untouched when null (US2-5)
- [X] T012 [US2] Add import preview dialog to `…/ui/settings/TransferSection.kt`: summary of mode, apps, display, boot, hardening, Knox options, "PIN will be replaced", Confirm / Cancel (FR-009)
- [X] T013 [US2] In `…/ui/AdminActivity.kt` register an `OpenDocument` launcher (research R2) wrapped in `allowFilePicker` as in T006, read ≤ 64 KB + 1 bytes (research R3), decode, build the preview with `packageManager.getLaunchIntentForPackage` (research R6), and on confirm call `store.importConfig` then `controller.reapply()` (FR-011)

**Checkpoint**: export on A, import on B works.

## Phase 5: User Story 3 - Reject or warn about files that do not fit (P2)

**Goal**: invalid files change nothing and say why; missing apps are listed.

**Independent test**: quickstart step 8; unit tests below.

- [X] T014 [P] [US3] Write rejection tests in `test/…/config/ConfigCodecTest.kt`: > 64 KB → `TOO_LARGE`; binary / no `format` → `NOT_BASTION`; `format=2` → `NEWER_VERSION`; bad enum, bad boolean, bad package name, repeated key → `BAD_VALUE` with key; only one of hash/salt, bad Base64, wrong byte lengths, iterations ≠ `PinHasher.ITERATIONS` → `BAD_PIN` (data-model.md `DecodeResult.Error` validation rules; research R4)
- [X] T015 [P] [US3] Write missing-app tests in `test/…/config/ImportPreviewTest.kt`: non-launchable apps listed in order (data-model.md `ImportPreview.missingApps`); Bastion and duplicates dropped; missing apps make `startable` false
- [X] T016 [US3] Implement all `DecodeError` cases in `ConfigCodec.decode` (size check on the UTF-8 byte length, research R3/R4) in `…/config/ConfigCodec.kt`
- [X] T017 [US3] Implement `ImportPreview.missingApps` (data-model.md `ImportPreview.missingApps`) in `…/config/ImportPreview.kt`
- [X] T018 [US3] Show decode error messages from contracts/config-file.md and the missing-apps warning in `…/ui/settings/TransferSection.kt` (FR-008, FR-009)

**Checkpoint**: all stories complete.

## Phase 6: Polish

- [X] T019 Run `JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew assembleDebug testDebugUnitTest lint`; fix every failure and lint warning introduced by this feature
- [X] T020 [P] Confirm the manifest gained no permissions (FR-013) with `git diff 001-core-kiosk -- app/src/main/AndroidManifest.xml`

## Dependencies

- T001 blocks everything. US1 (T002–T006) and US2 (T007–T013) depend only on T001; US2's
  round-trip test (T007) also needs T003. US3 extends T009/T010 and T012.
- Within a story: tests first, then codec/preview, then store, then UI.

## Parallel examples

- US1: T002 alongside T004.
- US2: T007 and T008 together; then T009 and T011 (different files).
- US3: T014 and T015 together.

## Implementation strategy

MVP is US1 (export = backup). Then US2 for fleet setup, then US3 hardening of import. Each
checkpoint builds and passes unit tests.
