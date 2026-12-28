<h1 align="center">AxeroLauncher</h1>

<p align="center">
  <img src="./docs/images/axero-logo.png" width="120" alt="AxeroLauncher logo">
</p>

<p align="center">
  <b>Minecraft Java + Rust Edition launcher for low-end 32-bit Android phones</b><br>
  A fork of <a href="https://github.com/MojoLauncher/MojoLauncher">MojoLauncher</a> with Rust Mode,
  Mojo custom controls, hotspot multiplayer, and TikTok LIVE.
</p>

[![Android CI](https://github.com/axerolauncher/AxeroLauncher/actions/workflows/android.yml/badge.svg)](https://github.com/axerolauncher/AxeroLauncher/actions)
[![License: LGPL-3.0](https://img.shields.io/badge/License-LGPL--3.0-blue.svg)](./LICENSE)

> Not an official Minecraft product. Not approved by or associated with Mojang
> or Microsoft. No Mojang game files are bundled: you need your own Microsoft
> account that owns Minecraft: Java Edition.

## Download

Get the latest APK from the
[**Releases**](https://github.com/axerolauncher/AxeroLauncher/releases/latest)
page. Builds target **32-bit ARM (`armeabi-v7a`)** low-end phones first
(e.g. Redmi A2+, Android 13 Go, PowerVR GE8320).

First Rust Mode start downloads the Minecraft game files once inside the
game screen (~2 GB free space, Wi-Fi recommended). After that, PLAY opens
the game directly.

## Screenshots

| Main UI (vertical) | Settings UI (vertical) |
|---|---|
| <img src="./docs/images/axero-main-ui.webp" width="260" alt="AxeroLauncher main UI"> | <img src="./docs/images/axero-settings-ui.webp" width="260" alt="AxeroLauncher settings UI"> |

## Features

- **Java Mode** — MojoLauncher's original flow and settings: almost every
  Minecraft Java version, Forge/Fabric via .jar installers, mods.
- **Rust Mode** — Minecraft 26.3 Rust Edition (Horizon engine) inside the
  app. PLAY downloads/prepares and launches the game directly, no separate
  app and no setup screen. Graphics API defaults to **OpenGL ES 3.2**
  (Vulkan / Auto selectable), which suits PowerVR GPUs on low-end phones.
- **Java / Rust mode switch** on a clean vertical main UI; gear button opens
  settings with **Java Settings and Rust Settings side by side** — tapping
  one switches all settings below. Mode settings are stored separately.
- **Mojo custom controls** — same editor and JSON layout format as
  MojoLauncher, so layouts import/export between the two launchers. The
  selected Mojo layout also shows as touch buttons inside the Rust game,
  with no overlay permission needed.
- **Hotspot multiplayer** — shows the phone's hotspot/local IP and join
  address (`IP:25565`), copy/share, and LAN host steps.
- **TikTok LIVE** — eligibility guide, open TikTok / LIVE Center, masked
  stream-key fields (never saved), and a background keep-alive foreground
  service. AxeroLauncher does not encode RTMP itself yet.
- **Low-end first** — performance presets (Low-End / Balanced / Smooth),
  RAM allocation that scales with device RAM, world backup to
  `Downloads/AxeroBackups`, FPS/RAM indicator, silent crash log at
  `Downloads/AxeroCrash.txt`, update check against this repo's releases.
- **English UI**, strong contrast, lightweight — made for 2 GB RAM phones.

## Device notes

- Tested target: **Redmi A2+** (Android 13 Go, Helio G36, PowerVR GE8320,
  32-bit userspace). Rust Mode is 32-bit ARM only.
- PowerVR GE8320 supports OpenGL ES 3.2; its Vulkan driver can black-screen,
  so OpenGL ES 3.2 is the Rust default.
- Android Go blocks "display over other apps", so AxeroLauncher never asks
  for overlay permission.
- Whether a given Minecraft version runs well still depends on the phone's
  GPU and RAM. Lower render distance and use the Low-End preset first.

## Building

Requirements: JDK 17+, Android SDK (compileSdk 36), Android NDK
`29.0.14206865` (see `app_mojo/build.gradle`), git submodules for
`glfw`, `sdl`, `mojoexec`.

```bash
git submodule update --init --recursive
./gradlew :app_mojo:assembleFullDebug
# APK: app_mojo/build/outputs/apk/full/debug/
```

The build downloads components (JRE, engine libraries, prepare-kit) at
build time with SHA-256 verification, so it needs network access.
`assembleNoruntimeDebug` builds a smaller APK without the bundled Java
runtime. Release builds need your own signing keystore.

See [README_AXERO.md](./README_AXERO.md) for the full AxeroLauncher notes:
custom-control import steps, Rust engine details and honest limits,
hotspot and TikTok LIVE scope.

## Credits & license

AxeroLauncher is free and open source under the
**GNU Lesser General Public License v3.0** (see [LICENSE](./LICENSE)).
Keep it free with no ads if you publish builds, and keep modified source
available under LGPL-3.0.

- [MojoLauncher](https://github.com/MojoLauncher/MojoLauncher) — the upstream
  launcher this fork is based on (LGPL-3.0), itself based on
  [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher)
  (LGPL-3.0). All upstream credits and notices are kept.
- [Hyper Launcher v3](https://github.com/ashmeet-op/Hyper_Launcher_v3) —
  Ashmeet and contributors (LGPL-3.0). Axero's Rust direct launch adapts
  its approach, and release builds bundle its unmodified 32-bit engine
  libraries at build time, SHA-256 verified.
- [Horizon](https://github.com/horizon-rust/horizon) — Ludovic Marie and
  contributors (LGPL-3.0). The Rust rewrite of Minecraft Java Edition.
- [Starling](https://github.com/starling-client/starling) — JuanLuci,
  Vasysik and contributors (PolyForm Shield 1.0.0 + Starling Additional
  Terms). Required Notice: Copyright The Starling contributors
  (https://github.com/starling-client/starling)
- Third-party components keep their own licenses.
