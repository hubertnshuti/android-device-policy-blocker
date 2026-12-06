# Releasing

## Versioning
`version:` in `pubspec.yaml` sets `versionName+versionCode`. Bump the code for every release; Android refuses to install a lower code over a higher one.

## Signing
Release APKs must always be signed with the **same key**, or the installed Device Owner cannot be updated. Keep the keystore and its password backed up outside the repository.

Local builds read `android/key.properties` (git-ignored):
```properties
storeFile=/absolute/path/focuslock-release.jks
storePassword=...
keyAlias=focuslock
keyPassword=...
```
Then `scripts/build.sh --release` writes `artifacts/app-release.apk` and verifies it.

## CI releases (optional)
Add these repository secrets (Settings › Secrets and variables › Actions) to let `release.yml` build signed APKs on `v*` tags:

| Secret | Value |
| --- | --- |
| `FOCUSLOCK_KEYSTORE_BASE64` | `base64 -w0 focuslock-release.jks` |
| `FOCUSLOCK_KEYSTORE_PASSWORD` | store password |
| `FOCUSLOCK_KEY_ALIAS` | `focuslock` |
| `FOCUSLOCK_KEY_PASSWORD` | key password |

Without them the workflow skips the build and the locally signed APK is attached to the release by hand:
```sh
git tag v1.0.1 && git push origin v1.0.1
gh release create v1.0.1 artifacts/app-release.apk --notes-file CHANGELOG.md
```
