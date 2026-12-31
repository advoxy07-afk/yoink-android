# Yoink Production Release Pipeline & In-App Update System

Yoink is distributed **exclusively via GitHub Releases** (`advoxy07-afk/yoink-android`). No Google Play Store dependencies or APIs are used.

## 1. Workflow Architecture

| Workflow | Trigger | Signing | Publishes Release? | Purpose |
| --- | --- | --- | --- | --- |
| `.github/workflows/ci.yml` | PRs & pushes to `main` | Debug only | **No** | Compilation, Python + JUnit unit tests, parallel `githubDebug` & `fossDebug` builds. |
| `.github/workflows/release.yml` | Tag `vX.Y.Z` or manual `workflow_dispatch` | **Mandatory release keystore (fail-closed)** | **Yes** (`latest`, `prerelease: false`) | Signed `github` & `foss` release APKs, `apksigner` verification, `SHA256SUMS.txt`, `update-manifest.json`. |
| `.github/workflows/beta-release.yml` | Tag `vX.Y.Z-beta.N` or manual `workflow_dispatch` | **Mandatory release keystore (fail-closed)** | **Yes** (`prerelease: true`, `make_latest: false`) | Opt-in beta channel with `beta-manifest.json`. Never delivered to Stable users. |

## 2. One-Time Setup Before Your First Production Release

1. **Create a persistent release keystore** following [RELEASE_SIGNING.md](RELEASE_SIGNING.md).
2. Add GitHub Actions secrets (**Settings → Secrets and variables → Actions**):
   - `RELEASE_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
3. Create a GitHub **Environment** named `release` (**Settings → Environments → New environment**) and add **yourself as a Required Reviewer** so every production & beta release requires explicit approval before signing/publishing.
4. Keep `main` branch protection enabled requiring `Build, Test & Release Yoink Hybrid` to pass before merging.

## 3. First Production Release Checklist (Manual Approval)

1. Verify all changes on the feature branch / PR pass `.github/workflows/ci.yml`.
2. Merge to `main`.
3. Go to **Actions → YOINK Production Stable Release → Run workflow**:
   - `version`: e.g. `3.4.0` (strict semver `X.Y.Z`)
   - `title`: e.g. `Yoink 3.4.0`
   - Leave `version_code` blank to auto-compute monotonically (`MAJ*10000 + MIN*100 + PAT`, guaranteed strictly higher than `app/build.gradle.kts`).
4. Approve the paused `release` environment deployment gate in GitHub Actions.
5. Verify the published release contains:
   - `app-github-arm64-v8a-release.apk`, `app-github-armeabi-v7a-release.apk`, `app-github-universal-release.apk`
   - `app-foss-arm64-v8a-release.apk`, `app-foss-armeabi-v7a-release.apk`, `app-foss-universal-release.apk`
   - `SHA256SUMS.txt`
   - `update-manifest.json`
6. Install the release APK over the previous signed build (or perform initial transition install if migrating off a debug-signed preview) and verify user data, Flow history/downloads, and BitChord/ReChord music settings are preserved.

## 4. Ongoing Releases

After the first production release, simply merge approved PRs to `main`, confirm CI is green, and either push an annotated tag (`git tag v3.4.1 && git push origin v3.4.1`) or click **Run workflow** on `release.yml`. Duplicate tags are automatically rejected.

## 5. In-App Update Security Model (`github` Flavor)

- `UPDATER_ENABLED = true` on `github` flavor (`false` on `foss` flavor — store-managed).
- Checks **manifest-first** (`update-manifest.json` / `beta-manifest.json` / `dev-manifest.json`), with fallback to GitHub Releases API + `SHA256SUMS.txt` and HTTP ETag caching (`304 Not Modified`).
- Rate-limit aware (`HTTP 403/429` + `X-RateLimit-Remaining`/`X-RateLimit-Reset`) and offline-cached.
- **HTTPS-only** downloads; pre-download storage check (`StatFs`, +32 MB margin).
- **HTTP Range Pause/Resume**; full-file **SHA-256 verification** from byte 0 (fail-closed — rejects missing/mismatched digests!).
- **Package identity**, **signing-certificate match**, and **version rollback prevention** (`versionCode`).
- **Explicit user consent required** (`UPDATE_PACKAGES_WITHOUT_USER_ACTION` removed; `PackageInstaller.SessionParams.USER_ACTION_REQUIRED` enforced).

## 6. Recovery & Rollback Policy

- **Never delete or force-overwrite a published release tag.** If a bug ships, cut a new patch release (e.g. `v3.4.1`) with a higher `versionCode`.
- Users cannot downgrade in-place via the updater (rollback protection blocks lower `versionCode` APKs).
- Always keep an offline encrypted backup of `release.keystore` and its passwords — losing the key breaks seamless upgrades for all existing installs.
