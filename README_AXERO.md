# AxeroLauncher

AxeroLauncher is Stephen's fork of [MojoLauncher](https://github.com/MojoLauncher/MojoLauncher)
(a Minecraft: Java Edition launcher for Android, itself based on PojavLauncher),
rebranded with a simple, lightweight UI for low-end phones, plus a
**Rust Edition 26.3** entry point.

Not an official Minecraft product. Not approved by or associated with Mojang or
Microsoft. No Mojang game files are bundled: you need your own Microsoft
account that owns Minecraft: Java Edition.

## What changed vs MojoLauncher

- App name **AxeroLauncher**, applicationId `com.axero.launcher`
  (debug builds: `com.axero.launcher.debug`), so it installs beside
  MojoLauncher instead of replacing it.
- Flat dark-green theme (solid colors only, no gradients/animations added)
  and a simple pixel "A" launcher icon.
- **Rust Edition 26.3** button on the main menu (see below).
- Low-end defaults kept from upstream, which already targets old devices:
  - Default renderer is OpenGL ES 2 (`opengles2` in `LauncherPreferences`),
    the lightest renderer; change it in Settings > Video only if your
    phone handles a heavier one.
  - Default RAM allocation scales with device RAM (e.g. 656 MB on a
    <2 GB phone, 936 MB under ~3 GB); on 32-bit devices the settings
    slider is capped at 1024 MB. Do not raise it just because the slider
    allows it: too much RAM makes Android kill the game.
  - minSdk 21 (Android 5.0) and armeabi-v7a native libraries are kept, so
    the Java launcher side still targets 32-bit phones. Whether a given
    Minecraft version runs well depends on the phone's GPU/RAM.

## Custom controls: MojoLauncher-compatible (import your controls)

AxeroLauncher keeps MojoLauncher's custom-control system **exactly** as
upstream: same editor, same JSON layout format (`version` +
`mControlDataList`, verified by `ImportControlActivity`), same
`controlmap/<name>.json` storage folder name, same import/export intents.
No control file format, path, or identifier was changed by the rebrand.

Because the applicationId changed (`com.axero.launcher`), AxeroLauncher has
its own app storage, so controls do not appear automatically. Import them
from MojoLauncher like this:

1. In **MojoLauncher**: open Custom Controls, open your layout, and use
   Share/Export to save the layout `.json` file (e.g. to Downloads).
2. In your file manager, tap that `.json` file and choose
   **AxeroLauncher** to open it. AxeroLauncher's import screen asks for a
   layout name and imports it into its `controlmap/` folder.
   (If Android does not offer AxeroLauncher, copy the `.json` into
   AxeroLauncher's `controlmap/` folder instead, then pick it in the
   instance/profile control layout selector.)
3. Select the imported layout for your instance/profile, same as in
   MojoLauncher.

Exporting from AxeroLauncher produces the same `.json`, so layouts also go
back to MojoLauncher the same way.

## Java Mode / Rust Mode (landscape UI)

AxeroLauncher opens in **landscape** with a sidebar (Home, Controls,
Hotspot, TikTok LIVE, Backup, Settings), a top **Java Mode / Rust Mode**
switch, glass-style cards (translucent panels, no blur or heavy
animations, light on low-end phones), a big PLAY button, FPS/RAM
indicator, and a Low-End preset chip.

- **Java Mode**: MojoLauncher's original UI/flow and settings (renderer,
  RAM, instances, accounts) — PLAY and Java Settings open the Mojo flow.
- **Rust Mode**: its own settings (render distance, graphics, particles,
  performance preset, Mojo control layout), stored separately so modes
  never overwrite each other. PLAY opens Rust Mode and launches the
  embedded engine.
- Presets (tap the chip or Settings > Preset): **Low-End** (render 4,
  fast graphics, 800 MB Java RAM), **Balanced** (render 6, 1024 MB),
  **Smooth** (render 8, fancy, 1536 MB). Java renderer defaults to OpenGL 3.2 (LTW).
- FPS overlay toggle in Settings; FPS/RAM shown in the sidebar.
- Backup (sidebar) zips Java + Rust world folders to
  `Downloads/AxeroBackups/axero-worlds-<date>.zip`.
- Update check against `axerolauncher/AxeroLauncher` GitHub releases on
  open and from Settings.

## Rust Edition 26.3 — engine embedded inside Axero

"Minecraft Rust Edition" is **Horizon**: Minecraft: Java Edition 26.3
rewritten from scratch in Rust by Ludovic Marie and contributors
([horizon-rust/horizon](https://github.com/horizon-rust/horizon)). The
Android port is **Starling**
([starling-client/starling](https://github.com/starling-client/starling),
by JuanLuci and Vasysik). AxeroLauncher is **based on Starling** for its
Rust Mode and links to that project here and in-app.

**No separate app:** the engine runs inside AxeroLauncher's own process.
Release builds bundle the unmodified engine components (dex, native
libraries for arm64-v8a + armeabi-v7a, game-preparation assets) inside
the Axero APK at build time from the pinned official Starling v0.9.3
release, SHA-256 verified in CI (see `.github/workflows/android.yml`).
On first Rust launch they are extracted to Axero's internal storage and
loaded in-process (`RustEngineManager` + `AxeroComponentFactory`); the
game activity is declared in Axero's manifest under its original class
name. Builds without a bundled engine for the phone's CPU download the
same pinned release into Axero storage on first Rust play and extract it
there — it is never handed to Android's installer and never opened as a
separate app. Custom controls are MojoLauncher layouts
(`controlmap/*.json`, importable from MojoLauncher), selectable in Rust
settings and drawn over the Rust game by the controls overlay (overlay
permission required; can be turned off — the engine also has its own
touch controls).

Pinned v0.9.3 assets (2026-12-17):

| ABI | Size | SHA-256 |
| --- | --- | --- |
| arm64-v8a | 95,218,417 B | `e0c75d72345c82e03b412dd7cb60d5faee79915ddc4b6b6e08260ec544df6cb8` |
| armeabi-v7a | 55,867,308 B | `45e5f3be5c1b44854056e193f34caab0af9210ddea644e2e49a122c084afcfc8` |
| x86_64 | 66,770,840 B | `0838cbb7bebfa9ac2ea23cf5480c2e3b083958526297773cf0ff34e88cba85d2` |
| x86 | 72,185,740 B | `f8414189736a3d11454f6d8ff1af592daf474cc793d3eccbdab0068bf74a9cdd` |

License: Starling is PolyForm Shield 1.0.0 + Starling Additional Terms.
The Additional Terms allow free forks that are open-source, free with no
ads/payment gating (including any launcher that starts it), and state
they are based on Starling with a link — AxeroLauncher follows that:
keep it free, no ads, source public.
Required Notice: Copyright The Starling contributors (https://github.com/starling-client/starling)

### Honest limits

- Rust Mode needs **Android 9+** for the embedded launch
  (AppComponentFactory). The engine has **both Vulkan and OpenGL ES
  backends**; Axero's Graphics API selector (Rust Settings, beside Java
  Settings) defaults to **OpenGL ES 3.2** because the target Redmi A2+
  PowerVR GE8320 supports OpenGL ES 3.2 while its Vulkan driver can
  black-screen. Axero writes the engine's own `sunrise-graphics.txt` /
  `android-launcher.json` choice before PLAY and checks device
  Vulkan/OpenGL ES capability first, with a clear message instead of a
  black screen. Java Mode Graphics API selector offers **OpenGL 3.2
  (LTW, OpenGL ES 3, Minecraft 1.17+/26.3)** and OpenGL ES 2 (GL4ES,
  old versions); presets default Java to OpenGL 3.2 (LTW).
- Opening Axero goes **straight to the Mojo UI** (no safe-mode screen);
  the crash logger runs silently and writes `Downloads/AxeroCrash.txt`.
- The engine native libraries are bundled in the APK at
  `lib/armeabi-v7a/` (incl. `libsunrise_android.so`) so NativeActivity
  can load them, as well as in assets for in-process extraction.
- First start prepares game files on the phone (~2 GB free space,
  Wi-Fi, plugged in); sign in with your own Microsoft account that owns
  Minecraft: Java Edition. No Mojang files are bundled.
- Bundling the engine makes the APK much larger (~150 MB class). That
  is the cost of "engine inside Axero, no separate download/app".
- Not yet verified on Stephen's phone; he tests the APK.

## Hotspot multiplayer (LAN)

Main menu > **Hotspot Multiplayer**. Minecraft provides the multiplayer;
AxeroLauncher shows this phone's local/hotspot IP, builds the join address
(`IP:25565` default, copy/share buttons), and links to hotspot settings.

- Host: turn on phone hotspot, friends join that Wi-Fi, download the
  game/version first while you have internet, then Java Edition:
  Pause > Open to LAN (friends use `IP:` + the port Minecraft shows in
  chat), or run a dedicated server jar (default port 25565). Rust Edition:
  host/join LAN inside Starling on the same hotspot.
- Friends need the **same edition and version** (Java with Java,
  Rust/Starling with Rust/Starling; Bedrock cannot join Java LAN) and
  their own account that owns the game where online-mode/auth applies.
- Host phone does all the work: heat, battery drain, lag with many
  players/mods. Plug in, lower render distance, 2-4 players on low-end.
- Not verified on Stephen's phone yet; LAN discovery can be blocked by
  some hotspot settings, in which case Direct Connection with IP:port is
  the fallback.

## TikTok LIVE

Main menu > **TikTok LIVE**. Honest scope: AxeroLauncher does **not** yet
encode/send RTMP video itself. A real encoder (MediaProjection screen
capture + H.264/AAC + RTMP, e.g. an Apache-2.0 RootEncoder-style library)
is heavy on a low-end phone while Minecraft is also running, so this
version provides the routes that work today plus the background pieces:

- Eligibility: TikTok's rules vary by region; usually 18+, about 1,000
  followers, good standing, LIVE available in your region. A stream key
  (OBS/encoders, from TikTok LIVE Studio / LIVE Center) is a separate
  permission, not available to every account.
- Today: go LIVE in the TikTok app (lightest on low-end; button included),
  or TikTok LIVE Studio / OBS on a PC with Server URL + Stream Key
  (H.264/AAC, 720x1280 or 1080x1920, 30 fps, ~4,000-6,000 kbps).
- Stream-key field is password-masked, **never saved, logged, or sent**;
  validation only checks the RTMP URL/key shape. Never share your key.
- Background ("di mawawala"): **Start background keep-alive session**
  runs `AxeroStreamService`, a foreground service with a persistent
  notification (mediaProjection type), plus screen-capture permission
  check and a battery-optimization exemption shortcut. That makes Android
  far less likely to stop the session when switching apps, but it is not
  a guarantee: low-end RAM/battery can still kill game or stream,
  Minecraft may pause off-screen, and capture shows everything on screen
  (notifications too). Keep the phone plugged in. Game PiP/floating
  overlay is not implemented.
- Streaming costs data, battery, and heat; do not play copyrighted music.
- Next step for true in-app LIVE: add a maintained RTMP encoder library,
  feed it MediaProjection + mic/game audio inside the foreground service,
  cap at 720p30/~2,500 kbps for low-end, and test on Stephen's phone.

## Build

Requirements: JDK 17+ (Android Gradle Plugin 8.11), Android SDK
(compileSdk 36, build-tools), Android NDK `29.0.14206865` (see
`app_mojo/build.gradle`), git submodules for `glfw`, `sdl`, `mojoexec`.

```bash
git submodule update --init --recursive
./gradlew :app_mojo:assembleFullDebug
# APK: app_mojo/build/outputs/apk/full/debug/
```

`assembleNoruntimeDebug` builds without the bundled Java 8 runtime
(smaller APK; runtime components download on demand). The build downloads
some components (JRE, caciocavallo jars) from GitHub/JitPack, so it needs
network access. Release builds need your own signing keystore; the
upstream `googlePlayBuild`/`publicBuild` signing configs point at
MojoLauncher's keystores and passwords via environment variables, so
replace them with your own before publishing anything.

## Credits & licenses

- MojoLauncher / MJLauncher — LGPL-3.0 (see `LICENSE`), based on
  PojavLauncher (LGPL-3.0). AxeroLauncher keeps the same license and all
  upstream credits/notices; modified source must stay available under
  LGPL-3.0 when you distribute builds.
- Horizon — Ludovic Marie and contributors, LGPL-3.0 (originally MIT).
- Starling — JuanLuci, Vasysik and contributors, PolyForm Shield 1.0.0 +
  Starling Additional Terms. AxeroLauncher's Rust Mode is based on
  Starling (https://github.com/starling-client/starling) and embeds its
  unmodified engine components under the free-fork terms; it does not
  use Starling's logo/icon as its own.
  Required Notice: Copyright The Starling contributors (https://github.com/starling-client/starling)
- Third-party components keep their own licenses (see upstream README).

Keep AxeroLauncher free with no ads if you publish it: that keeps it clear
of Starling's noncompete terms for launchers that install/start it.

## Putting this fork on your GitHub (Stephen)

Muse cannot create the fork without your GitHub account, and you should
never send your password in chat. Either:

1. Sign in to GitHub in the browser Muse uses and say so, or
2. Create the fork yourself: open
   https://github.com/MojoLauncher/MojoLauncher, tap **Fork**, name it
   `AxeroLauncher`, then tell Muse your GitHub username.

Then push this local branch to your fork:

```bash
git remote add axero https://github.com/<your-username>/AxeroLauncher.git
git push axero axero-launcher
```

Pushing is done by you (or with your signed-in account), never with a
password pasted into chat.
