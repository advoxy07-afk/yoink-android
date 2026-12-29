# Yoink Release Signing & Backup Guide

Production Yoink release APKs **must** be signed with a persistent release keystore so Android allows seamless in-place upgrades without uninstalling or losing local data.

`app/build.gradle.kts` **fails closed** on release builds if `release.keystore` is missing. Debug signing is only permitted for non-production smoke builds when you explicitly pass `-Pyoink.allowDebugSigning=true`.

## 1. Generate a Persistent Release Keystore (Once)

Run this **locally on your trusted machine** (never commit the keystore to Git):

```bash
keytool -genkeypair -v \
  -keystore release.keystore \
  -alias yoink_release \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Record the **SHA-256 certificate fingerprint** immediately:

```bash
keytool -list -v -keystore release.keystore -alias yoink_release | grep SHA256
```

## 2. Configure GitHub Actions Secrets

In **GitHub → Settings → Secrets and variables → Actions**, add:

| Secret | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Output of `base64 -w 0 release.keystore` (Linux) or `base64 -i release.keystore \| tr -d '\n'` (macOS) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | `yoink_release` |
| `KEY_PASSWORD` | Key password |

Also create a GitHub **Environment** named `release` (recommended: require your manual approval for deployments).

## 3. Secure Backup & Recovery

- Store `release.keystore` **and** its passwords in an encrypted password manager (e.g., Bitwarden/1Password) plus one offline encrypted backup.
- **If you lose the keystore**, existing users cannot install future updates over the previous APK without uninstalling first (losing local app data).
- Never paste keystore files, passwords, or API secrets into issues, PRs, or chat.

## 4. Last.fm & API Credentials Strategy

- Distributed release APKs **never** embed private Last.fm API secrets by default (`BuildConfig.LASTFM_API_KEY` / `LASTFM_API_SECRET` are empty).
- Users configure their own Last.fm API credentials inside **Settings → Scrobbling**, where both the API key and secret are sealed with Android Keystore AES-256-GCM (`KeystoreSecretBox`).
- Private personal builds can opt in via `-Pyoink.bundleLastFmKeys=true`.
