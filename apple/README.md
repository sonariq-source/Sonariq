<div align="center">

<br/>

<img src="Logo.png" alt="Sonariq app icon" width="160" />

# Sonariq for iOS

### Your music, in glass.

*The native iPhone music player — Liquid Glass design, true word-by-word synced lyrics, and a real 7-band equalizer.*

<br/>

[![Latest release](https://img.shields.io/github/v/release/sonariq-source/Sonariq?style=for-the-badge&labelColor=1a0b1e&color=ff6b6b)](https://github.com/sonariq-source/Sonariq/releases)
[![License](https://img.shields.io/github/license/sonariq-source/Sonariq?style=for-the-badge&labelColor=1a0b1e&color=c084fc)](LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/sonariq-source/Sonariq/apple-ios.yml?style=for-the-badge&labelColor=1a0b1e&color=22d3ee&label=build)](https://github.com/sonariq-source/Sonariq/actions/workflows/apple-ios.yml)
[![iOS](https://img.shields.io/badge/iOS-17%2B-000000?style=for-the-badge&labelColor=1a0b1e&logo=ios&logoColor=white)](https://github.com/sonariq-source/Sonariq/actions/workflows/apple-ios.yml)
[![Support on Ko-fi](https://img.shields.io/badge/Ko--fi-F16061?style=for-the-badge&labelColor=1a0b1e&logo=ko-fi&logoColor=white)](https://ko-fi.com/sonariqstudio)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Install**](#install-sideload) · [**Building**](#building-from-source) · [**Roadmap**](#roadmap) · [**License**](#license)

</div>

> [!NOTE]
> Requires iOS 17 or newer; the native Liquid Glass interface needs iOS 26, with a layered glass fallback on iOS 17-25. This folder is the iPhone app inside the main Sonariq repository.

---

## Download

Get **Sonariq-unsigned.ipa** from the [latest release](https://github.com/sonariq-source/Sonariq/actions/workflows/apple-ios.yml). Every push to `main` also builds a fresh IPA as a CI artifact.

---

## Features

### Playback
- **Search millions of songs** — a dedicated Search tab with filters for songs, albums, artists, and playlists. Tap anything and it plays.
- **The Sonariq streaming engine** — the same engine as the Android app, ported to iOS: proof-of-origin token minting, a multi-identity stream ladder with last-working memory and fresh-session retry, cipher handling, URL verification before playback, and downloads cached on-device so the next play is instant (and works offline).
- **Album, artist & playlist pages** — open any result and play the full track list.
- **A real Home feed** — greeting, recently played, and live shelves for quick picks, new releases, charts and moods, all in glass. Your device library is an optional shelf; Home never waits on its permission.
- **Queue** — its own tab: jump to any song, reorder, remove, or clear, with a live count badge. The next streamed track downloads ahead while you listen.
- **Background audio** with lock-screen and Control Center controls.
- **Live Activity** — now playing on the lock screen and the Dynamic Island, with artwork and progress.

### Synced lyrics
- **True word-by-word highlighting** — words light up exactly when sung, and only when the provider genuinely timed them.
- **Clean line sync** everywhere else — no estimated or faked timings, ever.
- **Two providers raced in parallel** with smart recording matching, a 12-second timeout, and a 30-day on-device cache.
- **Instrumental-break markers** so long silences read as silence.

### Sound
- **Real 7-band equalizer** — the EQ sits inside the audio engine, so the sliders shape the sound you actually hear.
- **Presets** — Flat, Bass Boost, Treble Boost, Vocal, Dance, Rock, Jazz.
- **Sample-accurate progress** and seeking, headphone-unplug pause, and call-interruption handling.

### Design
- **Liquid Glass interface** on iOS 26 and newer — dock, mini player, search field, controls, and cards rendered in true refracting glass.
- **Layered glass fallback** on iOS 17–25 — blur material with a refraction sheen, specular top edge, inner stroke, and soft shadow, same layout.
- **Monochrome chrome** — black-and-white interface floating over the current artwork, heavily blurred; colour comes from the artwork alone.
- **Glass dock** — a floating bottom dock in portrait that becomes a vertical side dock in landscape, with a pill mini player and a sliding selection highlight.
- **Three player styles** — Vinyl (the default turntable), Pop (big square cover), and Standard. Portrait shows one prominent synced lyric line with the next line dimmed, a waveform seek bar measured from the track's own audio, and a five-button transport with shuffle and repeat.
- **Custom playlist covers** — pick a photo, crop it square with pan and zoom, and it shows wherever that playlist appears.
- **Music haptics** — on devices with a haptic engine, playback pulses with the beat measured from the track's amplitude envelope.
- **App lock** — optional Face ID / Touch ID lock with device-passcode fallback, on launch and after time in the background.

---

## Install (sideload)

The IPA is unsigned, so it needs your own signature:

1. Download **Sonariq-unsigned.ipa** from the [latest release](https://github.com/sonariq-source/Sonariq/actions/workflows/apple-ios.yml).
2. Sideload it with SideStore or Feather and sign it with your Apple ID when asked.
3. Open Sonariq, allow access to your music library, and play.

> A free Apple ID signature expires every 7 days — just re-sign to keep it working.

---

## Building from source

No Mac required for day-to-day work — GitHub Actions builds and packages the IPA on every push.

To build locally you need a Mac with Xcode 16 or newer:

```bash
git clone https://github.com/sonariq-source/Sonariq.git
cd Sonariq/apple
cp Sonariq/Secrets.xcconfig.example Sonariq/Secrets.xcconfig  # then fill in keys
open Sonariq.xcodeproj
```

Run the **Sonariq** scheme on a simulator or device.

### Project layout

| Path | What lives there |
|---|---|
| `Sonariq/` | The app — SwiftUI views, the `AVAudioEngine` player, lyrics engine |
| `Sonariq/Lyrics/` | Lyrics models, LRC + TTML parsers, providers, race engine, cache |
| `Sonariq/Player/` | Playback engine, Now Playing, mini player |
| `SonariqWidget/` | Live Activity widget extension |
| `Sonariq/Secrets.xcconfig.example` | Shape of the secrets file (the real one is gitignored) |

### Secrets

API keys never live in the repo. Copy `Sonariq/Secrets.xcconfig.example` to `Sonariq/Secrets.xcconfig` (gitignored) and fill it in; CI injects the same values from repository secrets. A fresh checkout builds and runs with key-gated features simply disabled.

---

## Roadmap

- Listen Together
- CarPlay
- Home-screen widgets

---

<div align="center">

## Support Sonariq

Sonariq is free and made by an independent developer. If it soundtracks your days, consider [buying a coffee](https://ko-fi.com/sonariqstudio) — every bit goes back into new features, design polish, and keeping the servers running.

<a href="https://ko-fi.com/sonariqstudio" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/Ko--fi-F16061?style=for-the-badge&logo=ko-fi&logoColor=white" alt="Support Sonariq on Ko-fi" /></a>

</div>

---

## License

GPL-3.0 — see [LICENSE](LICENSE). Open source, like the rest of the Sonariq family.

---

<div align="center">

by Sonariq studio

</div>
