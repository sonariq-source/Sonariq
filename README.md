<div align="center">

<img src="Banner.png" alt="Sonariq banner" width="100%" />

<br/>

<img src="Logo.png" alt="Sonariq app icon" width="180" />

# Sonariq

### Your music, in perfect sync.

*The music player that feels alive — liquid glass, synced lyrics, and sound that moves with you.*

<br/>

[![Latest release](https://img.shields.io/github/v/release/sonariq-source/Sonariq?style=for-the-badge&labelColor=0d1511&color=1db954)](https://github.com/sonariq-source/Sonariq/releases)
[![License](https://img.shields.io/github/license/sonariq-source/Sonariq?style=for-the-badge&labelColor=0d1511&color=35e887)](https://github.com/sonariq-source/Sonariq/blob/sonariq/LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/sonariq-source/Sonariq/build.yml?branch=sonariq&style=for-the-badge&labelColor=0d1511&color=32d979&label=build)](https://github.com/sonariq-source/Sonariq/actions)
[![Downloads](https://img.shields.io/github/downloads/sonariq-source/Sonariq/total?style=for-the-badge&labelColor=0d1511&color=8ef5bd)](https://github.com/sonariq-source/Sonariq/releases)
[![Support on Ko-fi](https://img.shields.io/badge/Ko--fi-F16061?style=for-the-badge&labelColor=1a0b1e&logo=ko-fi&logoColor=white)](https://ko-fi.com/sonariqstudio)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Sonariq TV**](#sonariq-tv) · [**Support**](#support) · [**Contributing**](#contributing) · [**Legal**](#disclaimer--legal-notice)

</div>

> [!IMPORTANT]
> Sonariq is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

## Download

Every Sonariq app ships on one release page. Pick your platform:

| Platform | What it is | Get it |
|---|---|---|
| **Sonariq (Phone)** | The full Android app — player, synced lyrics, downloads, Listen Together and smart autoplay. | [Latest release](https://github.com/sonariq-source/Sonariq/releases/latest) |
| **Sonariq TV** | The same music engine on the big screen, with a remote-friendly 10-foot interface. | [Latest release](https://github.com/sonariq-source/Sonariq/releases/latest) |
| **Sonariq (Windows)** | The full desktop app: setup installer, MSI, and a portable zip. Each package carries its own runtime — nothing else to install first. | [Latest release](https://github.com/sonariq-source/Sonariq/releases/latest) |
| **Sonariq for iPhone** | The native iPhone app — Liquid Glass interface, vinyl and Pop player styles, word-by-word synced lyrics, a 7-band equalizer, app lock, music haptics, and Live Activity. Source lives in the [`apple/`](apple/) folder of this repo; every push touching it builds an unsigned IPA in Actions. | [`apple/`](apple/) |

Notes:

- Sideloading the Android APKs requires enabling "Install unknown apps" for the app you download them with.
- Prefer the cutting edge? Every push builds debug APKs automatically — find them under [Actions](https://github.com/sonariq-source/Sonariq/actions).
- For the Linux desktop app and building the packages yourself, see [the desktop guide](soundline/desktop.md).

---

## Features

*Everything a music lover needs — wrapped in liquid glass.*

### Playback

- **Mood & time-of-day** — a home section with time-aware stations.
- **Phone-to-TV handoff** — fling playback from the phone app to Sonariq TV via a Listen Together party.
- **Shared party queues** — party members add and remove songs in Listen Together.
- **Party voting** — members vote on what plays next; the queue follows the votes.
- **Party recap** — after the party: top tracks and who added what.
- **Taste match** — a compatibility score with friends from real listening overlap.
- **Collaborative playlists** — build playlists together through a Listen Together party.
- **Friend activity feed** — see what friends are playing, from the party server.
- **Concert alerts** — upcoming shows by your top artists.
- **Search, browse and play** anything in the catalogue.
- **Hi-Res lossless audio** — FLAC/ALAC from a configured module source, with the standard streaming source as fallback.
- **Gapless playback with true crossfade**, adjustable 0–12s.
- **Automix [Beta]** — transitions chosen per pair from real on-device analysis (tempo and beat grid, key, energy, loudness, vocal activity): beat-matched blends on phrase boundaries for compatible songs, harmonic awareness that keeps clashing keys apart, a long ambient blend for calm pairs, filter rides and vocal-aware fades when a pair does not blend, and a plain equal-power crossfade or a natural ending when a pair has not been analysed yet. The player stats line names the prepared transition with both songs' tempo and key.
- **Offline downloads** — save tracks with embedded metadata.
- **Local music library** integration.
- **Background playback** via a proper foreground media session.
- **Sonariq Radio** — an endless station from any song, artist or playlist; the queue refills itself so the music never stops.
- **Playlist folders** — organise playlists into folders, with smart rules that auto-fill (for example, "5-star rock added this month").
- **Queue 2.0** — save multiple named queues, browse queue history, swipe to reorder.
- **Gestures** — swipe the artwork for next/previous, double-tap the sides to seek ±10s.
- **Liquid glass, tinted by the music** — real refracting liquid glass across the whole app. The navigation bar, mini player and top bar bend and saturate the page behind them through a true lens glass; cards and sheets wear the same glass material; every surface takes its tint from the playing track's artwork and shifts colour as songs change. Track and page changes travel on a fluid spring slide instead of cutting, and the glass renders on every device — the refracting glass where the platform supports it, the lit material alone where it does not.
- **Vinyl turntable** — in landscape, Now Playing can be a real turntable (Player style in Settings): a spinning record with a working tonearm and a tap cue lever that lifts and swings the needle on and off the record.
- **Redesigned portrait player** — a large square artwork card, the current synced lyric line under the artist, a waveform seek bar, centred transport and a utility row — everything one tap away, nothing behind a menu dive.
- **New-release radar** — a feed of fresh drops from artists you follow.
- **Playlist cover maker** — generate custom canvas-rendered artwork for your playlists.
- **Monthly recap** — a shareable story of your month in music.
- **Auto-downloads** — liked songs and chosen playlists download themselves; schedule overnight downloads.
- **Storage manager** — real disk numbers for downloads, cache and artwork, with one-tap cache clear.
- **Import/export playlists** — m3u files in and out.
- **Library cleanup** — duplicate finder plus automatic metadata fixing for missing tags.
- **Backup & restore** — one file saves your library, playlists, settings and history.
- **Private session** — pause scrobbling and history when you don't want it counted.
- **Data saver** — streaming quality cap plus WiFi-only mode.
- **Performance mode** — Settings adapts effects, image caches and background work to the device automatically, with Full and Lite overrides.

### Synced lyrics

- **Word-synced lyrics** — real per-word and per-syllable timings, never estimated or interpolated. TTML timings are hunted first for every track; if a song only has line timings at first, Sonariq keeps looking in the background and upgrades it the moment real word timings are found.
- **Depth and motion** — every line stays completely sharp; distance is carried by dimming and a slight settle-back, with readable floors so no line disappears. The playing line blooms as it settles in, and every sung word lands with a soft pop and glow.
- **Fully automatic** — every provider is raced in parallel; the best sync wins with zero setup.
- **Smart timing** — cross-checks providers so the first line never jumps the gun on instrumental intros.
- **Better-matched sync** — lyrics are checked against the track they play on, and lines that sit uniformly off are measured and corrected automatically.
- **Lyrics accuracy improvements** — stricter recording matching and verification, so the words shown belong to the song playing.
- **Lyrics sync improvements** — one simple "Lyrics ms" adjustment (0 by default, remembered per output) on top of the automatic measured correction, so words land closer to when they are heard.
- **Lyrics improvements** — placeholder cards some sources return instead of lyrics are never shown as lyrics, and a song no source has lyrics for can get word-synced lyrics built from the track's own audio while the search for the real thing continues.
- **Clean UI** — no provider badges, no sync estimates. Just the words.
- **Lyrics appearance menu** — right on the lyrics screen: text size, highlight intensity, background (artwork, dimmed or solid), word highlighting, auto-scroll and reduced motion, all saved.
- **Tap a word to seek** — on word-synced lines, tapping a single word jumps the song to that word; tapping a line still seeks to the line.
- **Translations & romanisation**, in-lyrics search and copy.
- **Lyrics translation overlay** — automatic translated subtitle lines in Now Playing (an explicit romanise tap wins over the overlay).
- **Lock-screen lyrics** — the current line shows right on your lock screen.
- **Instant lyrics** — your whole queue, home shelves and playlist pages are prefetched before you press play, and your liked songs and favourites are warmed up in the background; lookups surface the best match within seconds, so lyrics are simply there when the song starts.
- **AI word sync** — if no timed source has a song, Sonariq can measure the word timings from the track's own audio, so every song can word sync.
- **Reference-style presentation** — the sung word lights up and holds on the beat, lines fade with distance from the active one, auto-scroll glides smoothly, tap any line to seek, and animated dots count down the instrumental breaks.

### Smart autoplay & AI radio

- **Vibe autoplay engine** — detects the vibe of what you're playing (listener tags, on-device tempo/key/energy analysis, and your listening behaviour) and keeps the music flowing in that mood forever. The queue refills when 3 songs remain, skips teach it your taste, and a vibe badge on Now Playing shows what it's feeling.
- **Smart Autoplay** — learns your song-to-song transitions and predicts what plays next. Discovery picks are scored against the playing song's measured energy, tempo, key and vocals plus your listening history, so poor fits are held back while better matches exist.
- **Popular first** — autoplay also draws on your country's popular songs, local and international hits alike: charting songs that fit the vibe are lifted, and when the local pool runs out it falls back to the global charts, then to radio as before.
- **Fresh every session** — replaying a song starts a new discovery session: what autoplay recommended last time is demoted, never handed back as the same sequence, and nothing is banned for good — favourites return, just not on repeat.
- **No repeats within a session** — autoplay remembers everything it has played, skipped, queued and suggested this session and never serves it again while alternatives exist. Every finished song triggers a fresh batch, and only when the catalogue genuinely runs out does it relax — unplayed suggestions first, then skips, then a rotation starting from the session's oldest plays. On by default; the "Don't repeat songs in current session" switch in Settings turns it off.
- **AI DJ** — let AI choose a DJ-style transition for each pair of songs, from the same on-device analysis Automix uses (Settings → AI DJ).
- **AI mood stations** — pick Chill, Party, Focus or Workout; Sonariq builds a ~25-track station from your taste.
- **Autoplay mix control** — sliders for where autoplay pulls from: your library, downloads and new discoveries.
- **Safe vs Adventurous** — choose how far autoplay may stray from what you know.
- **Seed anything** — start autoplay from an artist, genre, mood or era, not just the current song.
- **Autoplay preview** — see upcoming autoplay picks in the queue; remove or reorder them before they play.
- **Never autoplay this** — ban a song or an artist from autoplay, managed from Settings.
- **Discovery mode** — lean autoplay into songs you have never played.
- **Downloads-only autoplay** — pick only from music on this device; kicks in automatically when offline.
- **Activity autoplay** — uses motion and step sensors to shape the session while driving, walking or running.
- **Wind down** — calms the music as bedtime approaches, then hands off to the sleep timer.
- **Workout session** — shapes the session around your workout: warm-up, climb, plateau, cool-down.
- **Energy curve** — Steady, Build, Peak & Coast or Wind Down presets for the session's energy arc.

### Personalisation

- **Monochrome by design** — the whole interface is black and white: ink, light and glass. Only the artwork keeps its colours, which makes every cover the colour in the room.
- **Live themes** — animated backgrounds behind Home and Now Playing (Smoke, Sakura, Aurora, Rain, Neon, Starry), rendered in monochrome so they move in brightness rather than colour. Off by default; pick one in Settings.
- **Liquid glass** — the bars and floating controls refract the page behind them through real lens glass where the platform supports it; cards and sheets wear the same glass material, tinted by the playing song's artwork, with a proper on/off toggle in Appearance. Off, they rest as flat panels.
- **Your logo everywhere** — the white Sonariq waveform mark replaces every leftover placeholder.

### Widgets & sharing

- **Share songs** — story cards, text share and Sonariq links. Tap "Share with lyrics" to pick your favourite lines (up to 5) and share the 1080×1920 lyrics card — the same theme as the lyrics screen, everywhere. Copy link gives a Sonariq link that opens the song straight in the app.
- **Sonariq links** — every song and party invite gets its own Sonariq link. With the app installed it opens straight into the song or party; without it, a page offers the download.
- **Now-playing + lyrics widget** — artwork, controls and a live lyric-line peek on your home screen.
- **Sonariq codes** — save any song as a scannable code card; anyone with Sonariq can scan the card (or pick its image) and land on the song.
- **Shareable Replay cards** — beautiful 1080×1350 stats cards rendered from your real listening, ready to share.
- **Annual Wrapped** — a year-in-review story with shareable cards.

### Design

- **New green-gradient waveform logo** — on the launcher, in-app and in notifications.
- **Floating pill navigation** — Home, Library, Search and Settings live in one glass pill that floats over the page with air on every side — no docked bar. A tinted capsule glides between the tabs on a spring, stretching as it travels, and the page crossfades as it follows.
- **Redesigned Library** — soft, large-radius cards instead of rectangles; a search-led header; your smart playlists as the hero band at the top of the page; and wider, calmer spacing throughout. Every section, sort and destination works exactly as before.
- **Living Sound design identity** — Sonariq's own visual language: the six-bar soundline from the logo runs through the interface as header glyphs and section eyebrows; glass comes in four material tiers (navigation, panel, playback, sheet) with a lit top edge; and hero artwork carries an "echo" — an offset, light-washed copy of itself layered behind the artwork for depth without blur.
- **Monochrome Liquid Glass design system** — black-and-white surfaces and translucent glass panels with fine light borders throughout; colour comes from the artwork alone.
- **Recomposed layout** — an asymmetric Home led by a full-bleed spotlight with a glass caption panel, mixed-scale shelves and wide discovery bands; a card-based Library with category chips and spine-accented feature collections; eyebrow-and-title headers on every screen; and one clean sans type hierarchy, set large and tight at display sizes.
- **Settings in categories** — seven categories on an index page, each opening its own page, on phone and desktop alike; search still finds every setting across all of them. Every group on a page is always open — no drop-downs anywhere in Settings.
- **Redesigned Now Playing** — portrait leads with a large square artwork card, title, favourite star and menu, and the current lyric line under the artist, over a clean black stage; landscape offers the vinyl turntable or the ambient layout.
- **Player view** — a waveform seek bar whose bars are a stable fingerprint of each track, big transport, a volume row and a bottom utility row.
- **Lyrics view** — fills the screen with the playing line sharp and the lines around it softly blurred by distance, in portrait and landscape alike. In landscape, the name and a compact control cluster sit under the artwork card, leaving the right column to the full lyrics sheet alone — every line already on show before the lyrics view is opened — and opening the lyrics hides the name and cluster too, just the card and the words. The lyrics view is a pure reading view in both orientations: every control floating over the words stands down after a few seconds, and a tap on the lyrics brings it back.
- **Mini-player progress** — a slim progress line along the mini player card's bottom edge follows the song.
- **Animated album canvas** — motion artwork on the now-playing screen.

### In-app updates

- **Automatic update checks** every time the app opens — toggleable in Settings.
- **Manual check** and current-version display.
- **Update card** with version and changelog — download and install without leaving the app.

### Smart downloads

- **Smart Downloads 2.0** — time/daypart pattern prediction learns when you listen.
- **True offline mode** — a single Settings toggle for downloads-only playback.
- **Automatic daily downloads** of your favourites — Wi-Fi and charging aware.
- **Offline lyrics prefetch** so lyrics work without a connection.
- Storage estimates and 25/50/100 track limits.

### Sound & stats

- **DJ mix mode** — tempo- and energy-aware crossfade transitions.
- **7-band EQ** with user presets and tone trims.
- **Per-device EQ profiles** — your EQ follows the output: one setting for earbuds, another for the speaker.
- **Mono audio mix** — downmix to mono for single-ear listening.
- **Admin Control Center** — a one-time owner claim turns on a private control center for your installation: real listening totals and analytics from your own device, autoplay and lyrics-cache management with measured timing quality, system health and storage, announcements, feature switches and a full audit log of every administrative action.
- **EQ preset sharing** — send your sound to friends as a Sonariq link.
- **Playback speed control** (0.5×–2.0×) and **skip silence**.
- **Sleep timer** — fixed presets or "stop after this track", with gradual fade-out over the last 60 seconds.
- **Sleep sounds** — bundled ambient loops (a fireplace, a soft piano) that play alongside the sleep timer and stop when it does; synthesised for the app, never streamed.
- **AI Fix** — describe a problem and Sonariq checks the device (recorded crashes, failed downloads, free storage, the current track's lyrics state) and suggests safe repairs, each confirmed before it runs.
- **Weekly Replay** — your listening stats, milestones and smart playlists.
- **Stats 2.0** — listening streaks, genre breakdown, top tracks and artists, all shareable as cards.
- **Stats for nerds** — codec, bit depth, sample rate on the now-playing screen.

### Connectivity

- **Sign in with your account** for personalized content.
- **Streaming integration** — link your streaming account to play your playlists and Liked Songs.
- **Rich presence** — share the live track, artist, album and progress with connected services.
- **Scrobbling** — send your listening history to the scrobbling services you connect.
- **Cast to TV** — audio casting plus synced lyrics on a custom receiver.
- **Pluggable sources** — add, edit, test and health-check module sources.

## Your accounts & privacy

Sonariq can optionally connect to Spotify and Discord, and both connections are built to need as little trust as possible:

- Connections happen only on the services' official sign-in pages, through their official sign-in flows. You never type a password into Sonariq.
- Sonariq never asks for a Discord user token, a Spotify password, or a session cookie such as `sp_dc`. Those credentials are the account itself, so if any screen, message, or person asks for one in Sonariq's name, it is not from Sonariq.
- Access tokens stay encrypted on your own device, and nothing about your listening is uploaded by these connections. You can disconnect at any time in Settings → Connections, which removes the stored tokens.
- Spotify, when connected, lets you browse your playlists and import them into Sonariq.
- Discord Rich Presence runs in the desktop app, where it shows your current song to your Discord friends while it is connected. On Android the Discord link only identifies your account: Discord does not offer apps a way to set a presence from a phone, so nothing is published from there.

---

## Sonariq TV

*A separate app for the big screen — same music engine, 10-foot UI.*

Sonariq TV (`com.sonariq.tv`) plays music **on the TV itself** with a remote-friendly interface: big search, D-pad navigation, and full-screen lyrics that follow the song. It also has **Listen Together on TV** (host and join parties from the couch) and **ambient mode 2.0** — a fullscreen now-playing screensaver with live lyrics when idle.

> [!NOTE]
> Sonariq TV ships on the same [Releases](https://github.com/sonariq-source/Sonariq/releases) page as the phone app — one release carries both APKs, and each app's in-app updater automatically picks the right one.

---

## Support

Sonariq is free and made by Sonariq studio. If it soundtracks your days, consider [buying a coffee](https://ko-fi.com/sonariqstudio) — every bit goes back into new features, design polish, and keeping the servers running.

<div align="center">

<a href="https://ko-fi.com/sonariqstudio" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/Ko--fi-F16061?style=for-the-badge&logo=ko-fi&logoColor=white" alt="Support Sonariq on Ko-fi" /></a>

</div>

---

## Contributing

We welcome contributions to Sonariq. Please review the [Contributing Guide](CONTRIBUTING.md) and [Code of Conduct](CODE_OF_CONDUCT.md) before submitting a Pull Request.

[**Contributing Guide**](CONTRIBUTING.md) · [**Code of Conduct**](CODE_OF_CONDUCT.md) · [**Maintainers**](MAINTAINERS.md) · [**Additional Docs**](soundline/README.md)

---

## Disclaimer & Legal Notice

Sonariq is an independent, community-driven third-party audio player and client. It is **not** associated with Google LLC, YouTube, or any of their parent companies.

* **No Media Hosting:** Sonariq does not host, upload, or store copyrighted music files. It operates strictly as an interface to scan local device storage or stream media directly from public, public-facing, or user-authenticated APIs.
* **Fair Use & API Usage:** This software is created solely for personal research, educational, and fair-use purposes. The user is entirely responsible for ensuring their usage aligns with their local copyright laws and the terms of the services they use.
* **No Ad-Blocking Guarantee:** While Sonariq focuses on providing a clean listening environment, it does not guarantee permanent bypasses or modifications to commercial third-party platform conditions.
* **Copyleft:** Sonariq is free software under the GPLv3. The license does not let anyone forbid others from selling or redistributing copies, but any distribution must come with the Corresponding Source under the same license.

---

## Forks and unofficial builds

Sonariq is open source under the GPL-3.0 licence, and forking is permitted under that licence. Forks, modified builds, and third-party distributions are independent projects, however: the Sonariq team is not responsible for them, and we do not provide support, updates, or assistance for forked or unofficial copies of Sonariq. For the official app, always use the releases published in this repository.

## License

This project is licensed under the **GNU General Public License v3.0 (GPLv3)**. See the [LICENSE](LICENSE) file for details.

---

## Lyrics Providers

Sonariq's synced lyrics come from independent third-party providers, asked in the order below — the order and the set can be changed in Settings. Word-synced providers return a timing for every word; line-synced providers return whole lines.

| Provider | Sync | What it brings |
| --- | --- | --- |
| [lrc.red](https://lrc.red) | Word | Apple Music timings matched by recording, syllable by syllable |
| BiniLyrics | Word | Apple Music timings, matched on the recording itself |
| BetterLyrics | Word | Apple Music timings, word by word |
| BetterLyrics Portato | Word | QQ Music karaoke timings through BetterLyrics |
| [PaxSenix](https://lyrics.paxsenix.org) | Word | Apple Music timings through the keyless provider |
| [PaxSenix: Spotify](https://lyrics.paxsenix.org) | Line | Spotify lyrics through PaxSenix; API key required |
| [PaxSenix: Musixmatch](https://lyrics.paxsenix.org) | Word | Musixmatch timings through PaxSenix; API key required |
| LyricsPlus | Word | Syllable-by-syllable timings, on community mirrors |
| [Unison](https://unison.boidu.dev) | Word | Lyrics contributed by listeners |
| [YouTube captions](https://www.youtube.com) | Word | Timed captions matched to the exact playing video |
| [YouTube Music](https://music.youtube.com) | Line | Plain lyrics from the playing video's Lyrics tab |
| [KuGou](https://www.kugou.com) | Word | KRC word timings with whole-line fallback, strong outside the English catalogue |
| [LRCLIB](https://lrclib.net) | Line | Whole lines only, and always up |
| [Musixmatch](https://www.musixmatch.com) | Word | Rich-sync word timings with whole-line fallback |
| [Genius](https://genius.com) | Plain | Plain-text fallback with a massive web catalogue |
