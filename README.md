# ReNXE — New Xbox Experience for Android

A native **Kotlin + Jetpack Compose** game launcher that pairs the live native-game-port
backend of **Recompa** with a faithful **1:1 port of the Nostalgic Xenia Dashboard** —
the real NXE textures, font and sounds, the reference scene's layout math, and its
motion language. 120 FPS, fullscreen immersive (status + navigation bars hidden,
cutout-safe), landscape-first console layout with a responsive portrait mode, 100%
touch-first controls with automatic gamepad support — and strictly **games only**: no
tools, no emulators, no GPU drivers.

## What it is

- **Live catalog, zero maintenance:** ReNXE ingests Recompa's `index.json` catalog from
  `recompa.app` / `files.recompa.app` (with offline cache), so every new native game port
  added upstream appears automatically. The ingestion layer filters out the Tools section,
  GPU drivers, port builders and embedded-emulator entries — only native game ports
  (recompilation, decompilation, source port, game collections) reach the UI.
- **Authentic NXE shell:** the reference project's green sky + reflective floor
  (`nxe_bg`), the pegasus-theme-npe channel stack (focus at the bottom of the text
  stack, `0.39` scale / `0.2` opacity two-segment path) and joecons97's tile deck
  (`464.3×353.6` tiles, `0.79^step` scale, compound overlap `1 − 0.88^step`,
  `145×(1−scale)` drop) — every constant lifted from `SampleScene.unity`'s serialized
  values. Channels: My Games, Game Store (NXE platform/genre folders inside the
  channel — no chips), Favorites, Downloads & Updates (live progress, Update All,
  pause/resume/cancel), System.
- **Game Details:** a glossy NXE panel (title scale-Y unfold like the reference
  `NXEModal`) with the cover's gloss + floor reflection, Play / Download / Update with
  the progress **inside the button**, achievement-style toasts, Versions & Rollback with
  the different-signing-key flow, Pin to Favorites, and the SAF Game Files wizard in the
  same theme.
- **Guide:** the Xbox orb (bottom right), a right-edge swipe, or gamepad Start opens the
  reference Guide — side-by-side `542×315` blade pages peeking `±40px` with `0.96^d`
  y-scale, `EaseOutBack` pop-in from `0.8` with the `scaleX 0.5 → 1` unfold, live clock,
  `HUD_open/close` cues, and four tabs: Quick Search, My Games, Active Downloads,
  Settings.
- **Sound and gamepad:** all fifteen UI cues are the **real** NXE sounds
  (`Assets/Audio/*.wav` → `res/raw/nxe_*.ogg`, played through a SoundPool) — channel
  flips, tile glides, BladeSwitch guide moves, HUD open/close, virtual-keyboard ticks.
  Controller glyph prompts plus DPAD navigation switch in automatically the moment a
  physical gamepad sends input — touch users never see a glyph.
- **Recompa-grade installs:** foreground-service downloads with progress notifications,
  SHA-256 and signing-certificate verification before `PackageInstaller`, one-tap and
  batch updates, version rollback, and the Game Files setup wizard through the Storage
  Access Framework (no intrusive permissions).

## Building

All builds run on GitHub Actions (`.github/workflows/build-apk.yml`): push to `main`
(or run the workflow manually) and download the `renxe-debug-apk` / `renxe-release-apk`
artifacts from the run. Locally you need JDK 17 + the Android SDK:

```sh
./gradlew :core:test :app:assembleDebug
```

Release builds are signed in CI from the repository secrets `ANDROID_KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (the keystore is decoded into the
runner's temp directory, never into the repository).

## Install

1. Open the latest green **Build APK** run on the Actions tab.
2. Download `renxe-release-apk` (signed) or `renxe-debug-apk`.
3. Install the `.apk` on your device (sideload; `REQUEST_INSTALL_PACKAGES` prompts once).

ReNXE uses `applicationId` `io.github.recompa.nxe`, so it installs **alongside** the
official Recompa app without replacing it, and the upstream self-updater and anonymous
version telemetry are disabled so an official Recompa APK can never be pushed over this
app from inside it.

## Credits & license

Licensed under **GPL-3.0** (see [`LICENSE`](LICENSE)).

- Backend, catalog pipeline, download/install/wizard engine: forked from
  [kalasyan/recompa](https://github.com/kalasyan/recompa) (GPL-3.0).
- **Textures, font (`NXD.ttf`) and sounds are ported 1:1** from
  [joecons97/Nostalgic-Xenia-Dashboard](https://github.com/joecons97/Nostalgic-Xenia-Dashboard)
  (converted with `tools/convert_nxe_assets.py`). That repository ships **no license
  file**; its assets are used here as a non-commercial fan-project reference, and all
  original Xbox 360 dashboard rights remain with Microsoft.
- Channel-stack math, `vpx` scaling rule and NXE composition:
  [riquenunes/pegasus-theme-npe](https://github.com/riquenunes/pegasus-theme-npe).
- Guide chrome, achievement-style toast pill and audio-timing references:
  [ZivvoZ/dashx360](https://github.com/ZivvoZ/dashx360).
