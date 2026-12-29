# Yoink

**Yoink** (`com.yoink.downloader`) is an open-source Android media app combining a **YouTube video experience powered by [Flow Nightly](https://github.com/Flow-Tube/Flow)** with a **YouTube Music experience built from [BitChord](https://github.com/TeamBitChord/BitChord) and [ReChord](https://github.com/dabestakoh/ReChord)**.

> **GPL-3.0 Notice & Credits:** Yoink exists thanks to the extraordinary open-source work of the upstream projects credited below. All upstream copyright notices, licenses, and attributions are preserved.

## Developer & Contact

- **Developer:** [advoxy07-afk](https://github.com/advoxy07-afk)
- **Instagram:** [@7.06.06](https://www.instagram.com/7.06.06?jplx=MXQ2MTB6cmp1ZHh4Nw==)
- **Email:** [biswafr@gmail.com](mailto:biswafr@gmail.com)

## Architecture

- **Video Foundation — [Flow Tube (Flow Nightly)](https://github.com/Flow-Tube/Flow)** (`main` commit `f6308f4c`)
  - YouTube browsing, search, channels, Shorts, subscriptions, watch history, playlists
  - Native Media3 video player with quality selector, playback speed, subtitles, chapters, PiP, background playback, SponsorBlock, and local downloading
- **Music Experience — [BitChord](https://github.com/TeamBitChord/BitChord) & [ReChord](https://github.com/dabestakoh/ReChord)** (`v1.33.0`, commit `f5a74cac`)
  - BitChord-style pure-black Music Home (`Top Picks for You`, `Recents` multi-row shelf, mood chips, floating glass mini-player, floating pill tab bar: Home / Explore / Radio / Library / Search)
  - BitChord full-screen player (edge-to-edge artwork fading seamlessly into a rotated-below-seam bilinear artwork mesh backdrop, live lyric preview strip, slim capsule scrubber, solid transport controls, hardware volume slider, bottom dock with lyrics bubble, audio output pill, and queue badge)
  - BitChord synchronized lyrics (word-by-word karaoke sweep, distance-based blur/fade, auto-centered scrolling, tap-to-seek, translation/romanization toggles, provider attribution)
  - Alternate player skins from ReChord (Vinyl, Poster, Tape Deck, Speaker, Classic)
- **Unified Playback Engine**
  - A single `Media3MusicService` / `EnhancedMusicPlayerManager` backs all music playback, notifications, lock-screen controls, audio focus, queue persistence, and video/music coordination (no duplicate playback engines).

## Credits & Upstream Attribution

- **[Flow Tube / Flow Nightly](https://github.com/Flow-Tube/Flow)** — created by **A-EDev** and Flow contributors (GPL-3.0). Provides the core YouTube application foundation, InnerTube/SABR/UMP stack, video player, downloads, Room database, settings, and lyrics providers.
- **[BitChord](https://github.com/TeamBitChord/BitChord)** — created by **TeamBitChord** and contributors (GPL-3.0). Provides the Music Home, Top Picks shelf, full-screen Now Playing layout, `FadeCurve`, `BitChordIcons`, `ArtworkMeshBackdrop`, transport vector glyphs, synchronized lyrics design, floating glass mini-player, and pill navigation bar.
- **[ReChord](https://github.com/dabestakoh/ReChord)** — created by **dabestakoh** and contributors (GPL-3.0). Provides the alternate Now Playing skins (Vinyl, Poster, Tape Deck, Speaker) and visual polish.
- Full third-party notices and licenses are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [LICENSE](LICENSE).

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for full terms.
