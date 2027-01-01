<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/readme/logo-dark.png">
  <img src="docs/readme/logo-light.png" alt="DELOS" width="420">
</picture>

**Game streaming for Android handhelds**, with a console-like interface you can drive entirely with a gamepad.

[![Latest release](https://img.shields.io/github/v/release/DELOS-STREAM/DELOS-android?display_name=tag&sort=semver&color=4fd2ee&labelColor=151b2b&label=release)](https://github.com/DELOS-STREAM/DELOS-android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/DELOS-STREAM/DELOS-android/total?color=4fd2ee&labelColor=151b2b&label=downloads)](https://github.com/DELOS-STREAM/DELOS-android/releases)
[![License: GPL v3](https://img.shields.io/github/license/DELOS-STREAM/DELOS-android?color=fbbd44&labelColor=151b2b)](LICENSE)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-4fd2ee?logo=android&logoColor=white&labelColor=151b2b)](docs/BUILDING.md)
[![Stars](https://img.shields.io/github/stars/DELOS-STREAM/DELOS-android?style=flat&color=fbbd44&labelColor=151b2b)](https://github.com/DELOS-STREAM/DELOS-android/stargazers)
[![Open issues](https://img.shields.io/github/issues/DELOS-STREAM/DELOS-android?color=e8639a&labelColor=151b2b)](https://github.com/DELOS-STREAM/DELOS-android/issues)
[![Last commit](https://img.shields.io/github/last-commit/DELOS-STREAM/DELOS-android?color=4fd2ee&labelColor=151b2b)](https://github.com/DELOS-STREAM/DELOS-android/commits/main)

[![Discord](https://img.shields.io/badge/Discord-join-5865f2?logo=discord&logoColor=white&labelColor=151b2b)](https://discord.gg/XabhKyw4w6)
[![Support on Ko-fi](https://img.shields.io/badge/Ko--fi-support-ff5e5b?logo=kofi&logoColor=white&labelColor=151b2b)](https://ko-fi.com/meiton)
[![Website](https://img.shields.io/badge/website-delos--stream.com-fbbd44?logo=googlechrome&logoColor=white&labelColor=151b2b)](https://delos-stream.com)
[![Add to Obtainium](https://img.shields.io/badge/Obtainium-add-6438b5?labelColor=151b2b)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/DELOS-STREAM/DELOS-android)

<img src="docs/readme/dashboard.webp" alt="The DELOS library on a handheld" width="820">

</div>

An Android game streaming client built for gaming handhelds. It streams from a PC, built and tested with [Vibepollo](https://github.com/Nonary/Vibepollo) ([Apollo](https://github.com/ClassicOldSong/Apollo) and [Sunshine](https://github.com/LizardByte/Sunshine) use the same protocol and are expected to work; they are not tested yet), from a PlayStation 5 through Remote Play, at home or over the internet, and from an XBOX console or the Game Pass cloud.

> DELOS is developed by the small DELOS team and tested on a few devices ([docs/NOT_VERIFIED.md](docs/NOT_VERIFIED.md)). Reports from other devices are welcome.

## ✨ What is DELOS for Android?

DELOS streams games from your PC, your PlayStation 5 or your XBOX to an Android handheld. It is built for the handheld first: a console-like interface native to Android that works with the D-pad, sticks and A/B/X/Y, instead of a phone app stretched onto a bigger screen. It started as a fork of [Artemis](https://github.com/ClassicOldSong/moonlight-android), which is a fork of [Moonlight](https://github.com/moonlight-stream/moonlight-android), and has since gone its own way.

## 🔌 Works with

| | Area&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | Details |
|---|---|---|
| 🖥️ | **Hosts** | [Vibepollo](https://github.com/Nonary/Vibepollo) (recommended, and the host DELOS is tested with, on Windows). [Apollo](https://github.com/ClassicOldSong/Apollo), [Sunshine](https://github.com/LizardByte/Sunshine) and hosts on Linux use the same protocol and are expected to work, but are not tested yet: reports are welcome. |
| 🎮 | **PlayStation** | A PlayStation 5 through Remote Play on the home network and over the internet, tested with one PS5. A PS4 is not tested. |
| 🎮 | **XBOX** | An XBOX console of your Microsoft account, tested with one XBOX Series X, and games from the cloud with a Game Pass subscription. |
| 📱 | **Devices** | Android 10 or newer, made for gaming handhelds; phones, tablets and Android TV / Google TV work too. Developed and tested on one 1080p handheld (AYN Odin 2 Portal Max, Android 13) and one Google TV (TCL, Android 14) with a Windows host. |
| 🍎 | **Other systems** | [DELOS for Apple](https://github.com/DELOS-STREAM/DELOS-apple) (iPhone, iPad, Mac, Apple TV) and [DELOS for Linux](https://github.com/DELOS-STREAM/DELOS-linux) (Steam Deck and Linux desktops) share the version number and most features. |

## 🎮 Highlights

| | Area&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; | What you get |
|---|---|---|
| 🎮 | **PlayStation Remote Play** | Your PS5 next to your PCs: pair once with the console's PIN, then play in the same stream screen with HEVC up to 1080p at 60 fps, HDR, DELOS Pearl, DELOS Tide and the stream menu. Settings of its own, rest mode wake-up, and a return straight into the stream within five minutes after a switch to another app. Play over the internet through PSN, with a lower bitrate on mobile data. |
| 🎮 | **XBOX and Game Pass** | Sign in with a code on Microsoft's page, then play from your console or, with a Game Pass subscription, straight from the cloud, in the same stream screen with DELOS Pearl, DELOS Tide and the stream menu. The library shows the games you can play, what you played last and the hours your plan has left. XBOX sends H.264 video without HDR and stereo sound. The microphone in an XBOX stream is not verified in a real session yet. |
| 📚 | **Library** | A console-like shelf for games, Desktop and programs; every screen works with the controller, touch works too. |
| 🖼️ | **Artwork and facts** | Covers, wide covers, backgrounds, logos and animated heroes from SteamGridDB with your own key; genres, themes, HowLongToBeat time and native-HDR badges; filter by genre, theme, HDR and length. Genres, themes and HDR facts come through a small DELOS metadata service; a build without it does not show them. |
| 🔍 | **DELOS Pearl (beta)** | Our own upscaler, guided by Nacre 1.2, a small neural network trained by the DELOS team: it keeps edges, text and fine detail sharp while calming compression blocks and noise. Sharpen only and supersampling are there too, with every codec including PyroWave. |
| 🎞️ | **DELOS Tide (beta)** | Frame generation: 2×, 3× or 4× extra frames between the game's pictures, in PC and PlayStation streams. Best on Snapdragon (Adreno) graphics, whose driver supplies the motion; other graphics chips work the motion out themselves (not verified on such a device yet). Fast camera turns can warp. |
| 🌅 | **Ambient mode** | The black bars around the picture show a soft background made from the game, blurred or glowing, and Remove letterboxing cuts off the bars a game draws inside its own picture, such as in cutscenes. Not verified in a stream on a device yet. |
| 🌊 | **PyroWave** | Native decoder for the open, low-latency PyroWave codec when your host (Vibepollo) encodes it. |
| 📶 | **Link test** | Measures the real link to the PC and recommends a bitrate for your codec (Vibepollo). |
| 🎚️ | **Per-app settings** | Every app can override stream, display and controller settings; small chips show the estimated GPU, latency and network cost of each value. |
| 🕹️ | **Handheld feel** | Rumble feel presets for small motors (chosen by feel on one handheld), gyro with smoothing, motion sensors for the PC and short haptic taps in the menus. A wired DualSense plays haptics and adaptive triggers in PC and PlayStation streams. A wired Razer Kishi V3 Pro or Pro XL rumbles, and the Pro XL plays PS5 and PC DualSense haptics as detailed vibration (not verified with the XL on Android yet). |
| 👆 | **DELOS Geranos (beta)** | Touch controls over the stream: the stick appears under your left thumb, a swipe on the right turns the camera, with three layouts and your own size and opacity. They leave while a controller is connected. |
| 🔊 | **Sound** | Stereo, 5.1 and 7.1 surround, or Auto, which picks what your device can play; low-latency audio for TV boxes. |
| 📐 | **Every screen** | Layouts for handhelds, phones, 4:3 tablets and TVs; a Camera cutout setting for phones with a notch or camera hole; a row of recently played games on the Android TV home screen. Until you pick a resolution, tablets, TVs and monitors stream at 1080p and phones and handhelds at 720p, in the screen's own shape. |
| 🔄 | **Variable refresh rate** | Auto, on or off for displays that report adaptive refresh (Android 16). Not yet tested on real VRR hardware. |
| 🖥️ | **Dual screen** | A companion for dual-screen handhelds. Not yet tested on a real one. |
| 🎨 | **Look** | A dark or light theme that follows your device (Auto), eight palettes, sixteen avatars and profiles, animated backgrounds, interface sounds. |
| 🌍 | **Languages** | Ten languages. The translations were not audited by a native speaker of each language yet; corrections are welcome. |

<div align="center">
<sub>More on the <a href="https://delos-stream.com">website</a>.</sub>
</div>

## ❓ Quick answers

- **Is it free?** Yes, open source under GPL-3.0, with no DELOS account. PlayStation pairing requires a PlayStation Network account, XBOX play a Microsoft account, and games from the cloud a Game Pass subscription.
- **Does it replace Moonlight?** It is a separate app with its own application ID, so it installs next to Artemis and Moonlight.
- **Where is the PC part?** DELOS is only the client. Install Vibepollo, Apollo or Sunshine on the PC. A PlayStation 5 needs nothing installed: enable Remote Play on the console and sign in to PlayStation Network once while pairing. An XBOX needs nothing installed either: sign in to your Microsoft account.
- **What about my data?** It stays on your device. The [privacy page](https://delos-stream.com/privacy.html) lists what the app keeps and which services it contacts.

## 📥 Get DELOS

Download the APK for your device from the [releases page](https://github.com/DELOS-STREAM/DELOS-android/releases): `arm64-v8a` for almost every handheld and phone, `armeabi-v7a` only for old 32-bit devices. `SHA256SUMS.txt` on the same page lists the checksums. To get updates, add the repository to [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/DELOS-STREAM/DELOS-android). DELOS also checks for a new release itself when it opens and every 15 minutes while it is open, never during a stream (it contacts only api.github.com, can be switched off in Settings → About) and, when you agree, download, verify and install it; [docs/UPDATES.md](docs/UPDATES.md) records a real signed update and the remaining verification limits.

## 🤝 Community and contributing

The goal is to maintain DELOS for the long term, build a community around it and keep improving it from your feedback. Join the [Discord server](https://discord.gg/XabhKyw4w6) for help, ideas and release news. Found a problem or have an idea? Open an [issue](https://github.com/DELOS-STREAM/DELOS-android/issues/new/choose) or post in the Discord help forums. Code contributions are welcome too: see [CONTRIBUTING.md](CONTRIBUTING.md); building from source is described in [docs/BUILDING.md](docs/BUILDING.md) and the rest of the documentation starts at [docs/README.md](docs/README.md). Security problems are reported privately: [SECURITY.md](SECURITY.md). DELOS keeps a small diagnostic log on your device and uploads it, cleaned, only when you report a problem; details in [docs/DIAGNOSTICS.md](docs/DIAGNOSTICS.md).

## 📜 License and credits

DELOS is made by the DELOS team, led by [@Meitoncz](https://github.com/Meitoncz), with [@waspsoton](https://github.com/waspsoton) on Linux, and licensed under the [GNU General Public License v3.0](LICENSE), like Moonlight and Artemis. It stands on the work of many people, above all the Moonlight authors, ClassicOldSong (Artemis and Apollo) and Nonary (Vibepollo); the full list is in [docs/CREDITS.md](docs/CREDITS.md).

## ™️ PlayStation notice

The PlayStation Remote Play support in DELOS is an unofficial, community-made feature. DELOS is not affiliated with, endorsed, sponsored or approved by Sony Interactive Entertainment Inc. or any of its affiliates.

"PlayStation", "PS5", "PS4", "DualSense", "DUALSHOCK" and "Remote Play" are registered trademarks or trademarks of Sony Interactive Entertainment Inc. DELOS uses these names only to say what it works with.

The feature is an independent implementation written from a protocol description. It contains no Sony source code and no Sony SDK. Details are in [docs/THIRD_PARTY.md](docs/THIRD_PARTY.md).

## ™️ XBOX notice

XBOX support in DELOS is an unofficial, community-made feature. DELOS is not affiliated with or endorsed by Microsoft. "XBOX" and "Game Pass" are trademarks of the Microsoft group of companies; DELOS uses these names only to say what it works with.
