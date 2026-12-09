# ReNXE — New Xbox Experience for Android

A native **Kotlin + Jetpack Compose** game launcher that pairs the live native-game-port
backend of **Recompa** with the look, motion and sound language of the Xbox 360
**NXE (New Xbox Experience)** dashboard. 120 FPS, landscape-first console layout with a
responsive portrait mode, 100% touch-first controls with automatic gamepad support —
and strictly **games only**: no tools, no emulators, no GPU drivers.

## What it is

- **Live catalog, zero maintenance:** ReNXE ingests Recompa's `index.json` catalog from
  `recompa.app` / `files.recompa.app` (with offline cache), so every new native game port
  added upstream appears automatically. The ingestion layer filters out the Tools section,
  GPU drivers, port builders and embedded-emulator entries — only native game ports
  (recompilation, decompilation, source port, game collections) reach the UI.
- **NXE shell:** curved reflective horizon with dynamic cover-art sky tint (plus an
  OLED pure-black mode), a vertical channel rail (My Games / All Games / Favorites /
  Updates & Queue), an angled 3D cover-art card deck with fling physics, contextual glass
  action pills, the classic Guide blade overlay, in-blade modals, achievement-style toast
  pills and `.ogg` UI cues — all in Jetpack Compose.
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
- UI/UX reference for the NXE dashboard structure, Guide blade and motion language:
  [joecons97/Nostalgic-Xenia-Dashboard](https://github.com/joecons97/Nostalgic-Xenia-Dashboard).
  All visuals here are recreated procedurally in Compose and all sounds are original —
  no Microsoft retail dashboard binaries or assets are shipped.
