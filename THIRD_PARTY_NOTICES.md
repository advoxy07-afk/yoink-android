# Third-Party Notices

YOINK (`com.yoink.downloader`) is licensed under the GNU General Public License v3.0 (`LICENSE`).

## Reference & Engine Acknowledgements

- **Flow Tube** — https://github.com/Flow-Tube/Flow (GPL-3.0, © 2025–2026 A-EDev)
  Architectural & implementation inspiration for InnerTube video browsing, multi-client direct stream extraction ladder (`VISIONOS` / `ANDROID_VR` / `TVHTML5`), SponsorBlock hash-prefix skipping, chapter markers, video watch UX, and gesture controls.
- **ReChord** — https://github.com/dabestakoh/ReChord (GPL-3.0)
  Architectural & visual inspiration for the Now Playing skins (**Default**, **Vinyl**, **Poster**, **Tape Deck**), smootherstep mesh gradient backdrop, dual-pass palette extraction, stationary groove sheen & drag-to-scrub tonearm, curved poster seek arc, expressive poster typography, frame-driven `LyricClock`, YouTube Music `WEB_REMIX`/`ANDROID_MUSIC` integration, and audio enhancement architecture.
- **BitChord** — https://github.com/kushagrasinghx/BitChord (GPL-3.0) & **Mochy Music** — https://github.com/realidkroo/Mochy-Music (GPL-3.0)
  Upstream open-source foundations credited by ReChord for YouTube Music integration, Vinyl, and Poster player concepts.
- **Seal** — https://github.com/junkfood02/Seal (GPL-3.0)
  Architectural benchmark for on-device `youtubedl-android` integration, foreground service lifecycle, and Android packaging (`useLegacyPackaging = true` / `extractNativeLibs="true"`).
- **Syne** & **Space Grotesk** — Google Fonts (SIL Open Font License 1.1)
  Bundled open-source display & UI typefaces.
- **youtubedl-android** — `io.github.junkfood02.youtubedl-android:0.18.1` (GPL-3.0)
  Android wrapper bundling CPython, QuickJS (`libqjs.so`, MIT), `yt-dlp`, `FFmpeg 7.1.1`, and `aria2c`.
- **yt-dlp** — https://github.com/yt-dlp/yt-dlp (Unlicense)
- **FFmpeg** — https://ffmpeg.org/ (LGPL/GPL)
- **aria2** — https://aria2.github.io/ (GPL-2.0)
- **LRCLIB** — https://lrclib.net/
  Optional public synchronized lyrics API queried only when enabled by the user.
- **SponsorBlock** — https://sponsor.ajay.app/ (CC BY-NC-SA 4.0)
  Optional crowd-sourced sponsor segment skipping via k-anonymous SHA-256 hash-prefix API.

## Android & Kotlin Libraries

- AndroidX Media3 (`exoplayer`, `session`, `ui`, `common`) `1.5.1` (Apache-2.0)
- AndroidX Palette `1.0.0` (Apache-2.0)
- AndroidX Core, SplashScreen, Activity Compose, Lifecycle, Navigation Compose, DataStore, Room, DocumentFile (Apache-2.0)
- Jetpack Compose & Material 3 (Apache-2.0)
- Kotlin Coroutines & Kotlinx Serialization (Apache-2.0)
- Coil Compose (Apache-2.0)
- JUnit 4 (EPL-1.0)
