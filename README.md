# YOINK v2.0.0

> **Your media. Your way.**

**YOINK** (`com.yoink.downloader`) is a free, ad-free, open-source native Android media hub combining an on-device **yt-dlp + FFmpeg + aria2c** downloader with a **Media3 ExoPlayer** offline video player, background music player, **synchronized LRC lyrics**, playlists, and a redesigned Apple-inspired interface.

---

## Why YOINK runs on-device

Unlike cloud web downloaders, YOINK executes `yt-dlp`, `FFmpeg`, and `aria2c` **locally on your Android phone** using your own network connection—avoiding cloud datacenter IP blocks, server bandwidth limits, and file-size caps.

---

## Features

- **Dark-First Design System** — Near-black (`#08090D`), AMOLED (`#000000`), clean Light (`#F5F6FA`), and System modes with Lavender / Indigo / Blue accents and dynamic artwork-derived player backgrounds.
- **3-Tab Navigation + Persistent Mini-Player** — Streamlined **Home**, **Library**, and **Settings** tabs with a persistent mini-player floating above the bottom bar and a slide-up Downloads Queue sheet.
- **Smart Media Preview & Format Recommendations** — Inspects real available formats from `yt-dlp` and highlights **RECOMMENDED**, **BEST QUALITY**, **SMALLEST FILE**, and **AUDIO ONLY** without fabricating unavailable resolutions.
- **Native Offline Video Player** — Powered by **AndroidX Media3 ExoPlayer** with fullscreen playback, auto-fade controls, ±10s seek, playback speed, aspect-ratio modes, rotation toggle, brightness/volume vertical gestures, external `.srt`/`.vtt` subtitles, Picture-in-Picture (PiP), and resume position.
- **Native Music Player & Background Service** — Shared persistent `ExoPlayer` inside a `MediaSessionService` with lock-screen & Bluetooth/headset controls, audio focus, shuffle/repeat/speed, persistent queue management, and continuous background playback.
- **Synchronized Lyrics System** — Full LRC / Enhanced LRC / plain-text parser with Room cache, sidecar `.lrc` discovery, manual `.lrc` import via SAF, optional public **LRCLIB** API lookup, tap-to-seek, auto-scroll, font size slider, and sync offset (`±0.5s`).
- **Media Library & Playlists** — Organize offline content into **All, Videos, Music, Reels, Playlists, Favorites, Recent** with Grid/List toggle, search, sort, multi-select, rename, delete, share, file details, and Room-persisted playlists.
- **On-Device Engine (`youtubedl-android 0.18.1`)** — Bundles QuickJS (`libqjs.so`), FFmpeg `7.1.1`, and optional aria2c with 24h-debounced auto-updates, IPv4 fallback, foreground service, and safe validated command templates.
- **Share-to-YOINK & Clipboard Suggestions** — Works directly from Android's share sheet and checks the clipboard once on foreground resume (no background polling).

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
- Lyrics lookup uses the public [LRCLIB](https://lrclib.net/) API only when enabled; tracks without matches show a clean empty state and support manual `.lrc` import.
- Release APKs built in CI fall back to a temporary debug signing config unless repository signing secrets (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) are configured (uninstall a previous debug-signed CI build before installing a newer one if Android reports a signature mismatch).

---

## License & Relationship to Seal

YOINK is an independent open-source project licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).

It is architecturally inspired by [**Seal**](https://github.com/junkfood02/Seal) (`JunkFood02/Seal`, GPL-3.0) and uses the open-source [`youtubedl-android`](https://github.com/JunkFood02/youtubedl-android) runtime. YOINK is **not** an official Seal derivative and does not use Seal branding, logos, or identity. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full dependency attributions.

## Privacy

- Zero ads, zero subscriptions, zero trackers, zero analytics.
- Downloads, playback history, playlists, and cached lyrics stay locally on your device.
- Only download media you own or have permission to save.
