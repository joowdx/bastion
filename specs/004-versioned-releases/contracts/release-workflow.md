# Contract: Release Workflow

File: `.github/workflows/release.yml`

## Trigger

```yaml
on:
  push:
    tags: ['v*']
permissions:
  contents: write
```

No other trigger, and the workflow needs no other permissions.

## Steps

The workflow runs these steps in order. Any failure stops it and nothing is published.

1. **Validate tag**:
   - `GITHUB_REF_NAME` matches `^v(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$`.
   - The tagged commit is reachable from `origin/master` (checkout uses `fetch-depth: 0`).
   - No release with this tag exists (`gh release view` fails).
   - The version is higher than the newest existing `v*` tag other than this one, by `sort -V`.
     A first release passes.
2. **Set up**: `actions/setup-java` (temurin 21) and `gradle/actions/setup-gradle`, both pinned
   by commit SHA.
3. **Decode keystore**: `BASTION_KEYSTORE_B64` is decoded into `$RUNNER_TEMP/release.jks`. A
   missing secret fails the run.
4. **Build**: `./gradlew assembleRelease testReleaseUnitTest lintRelease -PbastionVersion=X.Y.Z`
   - Environment: `BASTION_KEYSTORE_FILE=$RUNNER_TEMP/release.jks`, `BASTION_KEYSTORE_PASSWORD`,
     `BASTION_KEY_ALIAS` and `BASTION_KEY_PASSWORD`.
   - `app/libs/` is empty on the runner, so the APK has no Knox SDK (FR-013).
5. **Check APK**:
   - `apksigner verify --print-certs` succeeds.
   - `aapt2 dump badging` shows `versionName='X.Y.Z'` and the expected versionCode.
6. **Package**:
   - Copy the APK to `bastion-X.Y.Z.apk`.
   - Write `bastion-X.Y.Z.apk.sha256` containing `<64 hex>  bastion-X.Y.Z.apk`
     (`sha256sum` format).
7. **Notes**: `git log <previous v* tag>..HEAD --no-merges --format='- %s'` goes into `notes.md`.
   For the first release, the notes say "First release." followed by the log.
8. **Publish**:

   ```bash
   gh release create "vX.Y.Z" --verify-tag --title "vX.Y.Z" --notes-file notes.md \
     bastion-X.Y.Z.apk bastion-X.Y.Z.apk.sha256
   ```

9. **Clean up**: an `if: always()` step deletes `$RUNNER_TEMP/release.jks`.

## Secrets

| Name | Content |
|------|---------|
| `BASTION_KEYSTORE_B64` | base64 of the release `.jks` |
| `BASTION_KEYSTORE_PASSWORD` | keystore password |
| `BASTION_KEY_ALIAS` | key alias |
| `BASTION_KEY_PASSWORD` | key password |

## Gradle contract (`app/build.gradle.kts`)

- **With `-PbastionVersion=X.Y.Z`**:
  - The version is validated with the same rule as AppVersion; an invalid value fails the build.
  - `versionName = X.Y.Z`.
  - `versionCode = X*10000 + Y*100 + Z`.
  - `BuildConfig.OFFICIAL_RELEASE = true`.
- **Without it**: `versionName = "dev"`, `versionCode = 1`, `OFFICIAL_RELEASE = false`.
- **Signing**: the release build type uses the `release` signingConfig only when all four
  `BASTION_*` environment values are set. Otherwise it is unsigned.
- **Update repository**: `BuildConfig.UPDATE_REPO = "joowdx/bastion"`, overridable with
  `-PbastionUpdateRepo`.

## Tagging (maintainer)

```bash
git tag -a v0.4.0 -m "v0.4.0"
git push origin v0.4.0
```
