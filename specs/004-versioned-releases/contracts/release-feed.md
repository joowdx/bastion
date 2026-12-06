# Contract: Release Feed

## Request

```text
GET https://api.github.com/repos/{UPDATE_REPO}/releases/latest
Accept: application/vnd.github+json
```

- No authentication.
- No custom headers beyond Accept.
- No query string.
- No body.
- Connect timeout 15 s, read timeout 15 s.

## Responses

| Status | Meaning in Bastion |
|--------|--------------------|
| 200 | parse (below) |
| 404 | no published release yet; shows "No releases published yet" |
| 403 or 429 | rate limited; shows "GitHub is busy. Try again later." |
| other / IO error / timeout | shows "Couldn't reach GitHub. Check the connection." |

An automatic check never shows these messages. It only updates `update_last_auto_check`
(FR-009, spec: automatic checks fail silently).

## Fields read (everything else ignored)

```json
{
  "tag_name": "v0.4.0",
  "draft": false,
  "prerelease": false,
  "body": "- Add update checks\n- ...",
  "assets": [
    { "name": "bastion-0.4.0.apk",        "browser_download_url": "https://github.com/.../bastion-0.4.0.apk" },
    { "name": "bastion-0.4.0.apk.sha256", "browser_download_url": "https://github.com/.../bastion-0.4.0.apk.sha256" }
  ]
}
```

The validity rules are in data-model.md (Release). An invalid release counts as "no update"
and logs a warning. It is never shown as an error on an automatic check.

## Downloads

- **Order**: `.sha256` first, which is small, then `.apk`.
- **Redirects**: each is followed manually, up to 5. Each must be `https`. Any other scheme
  aborts.
- **Checksum file**: the first 64 hex characters of the `.sha256` file are the expected digest,
  case-insensitive.
- **APK**: streamed to `cacheDir/update/bastion.apk` while the SHA-256 is computed. The file is
  deleted after install or failure.
- **Size limit**: 50 MB. A larger file aborts with "The download is too large."

## Fixtures (tests)

`app/src/test/resources/release/`:
- `latest-ok.json`
- `latest-draft.json`
- `latest-prerelease.json`
- `latest-no-apk.json`
- `latest-two-apks.json`
- `latest-bad-tag.json`
- `latest-http-asset.json`
