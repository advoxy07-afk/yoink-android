# YOINK

> **SEE IT. YOINK IT.**

**YOINK** (`com.yoink.downloader`) is a free, ad-free, open-source native Android media downloader built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, **Room**, **DataStore**, and an on-device **yt-dlp + FFmpeg + aria2c** engine powered by `youtubedl-android`.

---

## Why YOINK runs on-device

Unlike cloud web downloaders (Vercel/Render), YOINK executes `yt-dlp`, `FFmpeg`, and `aria2c` **locally on your Android phone** using your own network connection—avoiding cloud datacenter IP blocks, server bandwidth limits, and file-size caps.

---

## Features

- **Distinctive Design System** — Deep Charcoal (`#0E0F12`) + Electric Lime (`#B8FF2C`) + Cool Grey (`#8E939E`), clean Light theme, optional Android 12+ Dynamic Color, custom adaptive **Y** launcher icon, and Android 12+ splash screen.
- **Smart Media Preview & Format Recommendations** — Inspects real available formats from `yt-dlp` and highlights **RECOMMENDED** (best balance), **BEST QUALITY**, **SMALLEST FILE**, and **AUDIO ONLY**—never inventing unavailable resolutions.
- **Real On-Device Downloader** — Supports YouTube, YouTube Shorts, Instagram, Reels, and other `yt-dlp`-compatible public sites (subject to platform access controls and copyright).
- **Audio Extraction** — M4A (original), MP3 (192 kbps), OPUS, and WAV with metadata & cover artwork embedding.
- **Playlist & Batch Downloaders** — Multi-item playlist selector + multi-line batch URL queue with isolated per-link validation.
- **Download Manager & Queue** — Active / Queue / Done / Failed tabs, configurable concurrency (1–3), auto-retry, Wi-Fi-only guard, live notifications with Cancel action, foreground `specialUse` service, and restart recovery.
- **Searchable Library** — Room-persisted history with search, Video/Audio/Favorites filters, Open/Share via `FileProvider`, and duplicate detection.
- **Engine Health Monitor** — Live `yt-dlp` version, FFmpeg & aria2c readiness, free storage readout (`StatFs`), cache cleanup, and one-tap **Update yt-dlp** (nightly/stable).
- **Safe Custom Templates** — Pre-seeded download profiles and validated command templates (`CommandValidator` blocks `--exec` and shell metacharacters).
- **Share-to-YOINK & Clipboard Suggestions** — Works straight from Android's share sheet and checks clipboard once on foreground resume (zero background polling).

---

## Download APK

Install the latest compiled APK directly from [**GitHub Releases**](https://github.com/advoxy07-afk/yoink-android/releases/latest):

- **`app-arm64-v8a-release.apk`** — Best for almost all modern Android phones
- **`app-armeabi-v7a-release.apk`** — Older 32-bit Android devices
- **`app-universal-release.apk`** — Works everywhere

---

## Build from source

### Prerequisites
- JDK 21
- Android SDK (`compileSdk 35`, `minSdk 26` / Android 8.0+)
- Gradle 8.9+

```bash
git clone https://github.com/advoxy07-afk/yoink-android.git
cd yoink-android
gradle testDebugUnitTest
gradle assembleDebug
# Debug APKs: app/build/outputs/apk/debug/*.apk
```

---

## Known Limitations

- Does **not** bypass DRM, paywalls, private accounts, or login walls.
- YouTube or Instagram may still restrict certain links, age-gated videos, or rate-limit heavy requests.
- `aria2c` acceleration is optional and can be toggled in Settings.
- Release APKs built in CI fall back to the debug signing config unless repository signing secrets (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) are configured.

---

## License & Relationship to Seal

YOINK is an independent open-source project licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).

It is architecturally inspired by [**Seal**](https://github.com/junkfood02/Seal) (`JunkFood02/Seal`, GPL-3.0) and uses the open-source [`youtubedl-android`](https://github.com/JunkFood02/youtubedl-android) runtime. YOINK is **not** an official Seal derivative and does not use Seal branding, logos, or identity. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full dependency attributions.

## Privacy

- Zero ads, zero subscriptions, zero trackers, zero analytics.
- All downloads, profiles, templates, and history stay strictly on your device.
- Only download media you own or have permission to save.
