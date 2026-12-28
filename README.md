# YOINK v2.1.0

> **Download anything. Play it right here.**

**YOINK** (`com.yoink.downloader`) is a free, ad-free, open-source native Android media downloader & hub built around an on-device **yt-dlp + FFmpeg + aria2c** engine, paired with a **Media3 ExoPlayer** offline video player and a **ReChord-inspired 4-skin music player** with synchronized LRC lyrics.

---

## Why YOINK runs on-device

Unlike cloud web downloaders, YOINK executes `yt-dlp`, `FFmpeg`, and `aria2c` **locally on your Android phone** using your own network connection—avoiding cloud datacenter IP blocks, server bandwidth limits, and file-size caps.

---

## Features

- **Downloader-First Experience** — Smart format preview (`RECOMMENDED`, `BEST QUALITY`, `SMALLEST FILE`, `AUDIO ONLY`), YouTube / Shorts / Instagram / Reels support, playlists, batch queues, `youtubedl-android 0.18.1` (QuickJS, FFmpeg `7.1.1`, aria2c), 24h-debounced auto-update, and IPv4 fallback.
- **Custom Logo & Typography** — Glossy obsidian-violet **Y** adaptive launcher icon + bundled SIL OFL **Syne ExtraBold** header wordmark and **Space Grotesk** UI typography.
- **ReChord-Inspired 4-Skin Now Playing Player** — Switch seamlessly between:
  - **Default** — Full-bleed artwork fading into a 4-blob smootherstep mesh gradient, live single-line lyric preview, real `MediaExtractor` audio specs, volume slider, and output dock.
  - **Vinyl** — Spinning grooved disc with album-art center label, rotating specular sheen, inverse-kinematics pivoting tonearm, and vertical glass transport rail.
  - **Poster** — Sweeping quadratic artwork edge doubling as an interactive curved seek bar, paired with expressive multi-line synced lyrics.
  - **Tape Deck** — Dual brushed-aluminum reel-to-reel spools with circular album-art hub, winding magnetic tape layers, pinch rollers, and status LED.
- **Dark-First Design System** — Near-black (`#08090D`), AMOLED (`#000000`), Light (`#F5F6FA`), and System modes with Lavender / Indigo / Blue accents.
- **3-Tab Navigation + Persistent Mini-Player** — **Home**, **Library**, and **Settings** tabs with a floating artwork-tinted mini-player and slide-up Downloads Queue sheet.
- **Native Offline Video Player** — AndroidX Media3 ExoPlayer with auto-fade controls, ±10s seek, playback speed, aspect ratio, rotation, brightness/volume vertical gestures, external `.srt`/`.vtt` subtitles, Picture-in-Picture (PiP), and resume position.
- **Synchronized Lyrics System** — Full LRC / Enhanced LRC / plain-text parser, Room cache, sidecar `.lrc` discovery, SAF `.lrc` import, optional public **LRCLIB** API lookup, tap-to-seek, auto-scroll, font size slider, and sync offset (`±0.5s`).
- **Media Library & Playlists** — **All, Videos, Music, Reels, Playlists, Favorites, Recent** with Grid/List toggle, search, sort, multi-select, rename, delete, share, file details, and Room-persisted playlists.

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
