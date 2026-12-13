# ReNXE

A native Android Xbox 360 NXE launcher for [Recompa](https://github.com/kalasyan/recompa)'s
native-port catalog: live sync of every game port, SHA-256 verified installs with rollback,
and an authentic Xbox 360 NXE console experience — built 100% from real console assets.

- `applicationId`: `io.github.recompa.nxe` (installs cleanly beside official Recompa)
- Landscape-locked, edge-to-edge, cutout-safe console display
- Every build, test, asset check and release signature runs in GitHub Actions

---

## Phase 0 — UI repository evaluation

All five candidate UI repositories were cloned and audited head-to-head on four criteria:
authentic NXE visuals, a real *working* Guide (not a static image), Game Details quality,
and real Xbox 360 audio cues.

| Candidate | NXE visuals | Interactive Guide | Details / modals | Audio | Verdict |
|---|---|---|---|---|---|
| **OrthoDad38/NXE** | **679 recovered NXE 2.0.7371.0 assets** with a provenance manifest (9 Theme wallpapers, layered backgrounds, `Aura_Horizon`, `Blade_grey`/`Blade_dark`, `TabOn/Off`, A/B/X/Y glyphs, `BackgroundPanel`, system icons) | Guide *chrome* present (`flash_huduiskin` blade/tab/panel skins + `snd_panel*` cues) but no guide code | launcher-grade | 7 real XMA→WAV cues + dashboard music | **WINNER — primary source of truth** |
| Kaal31/benderthemes | curated `x360-nxe-dash` (31 files: `aura-horizon`, `slot-glass`, legends) + full `x360-blades-original` guide kit | **yes** — `BladesGuide.tsx` with edge polygons + slide animation | plugin panels | **707 files** (450 WAV + 257 OGG, "DHT Verified MC360 Blades") | supplement: real Guide chrome + verified sounds |
| ZivvoZ/dashx360 | `Assets/Blades/MC360` (20 chrome pieces), `StatePngs` (static screenshots — banned as menus), `xbox-orb.png` | **yes** — WPF `BladesGuideWindow` + controller input + toast model | Metro tiles | 38 WAV (blade-open/switch, guide open/close) | supplement: Guide mechanics + toast/orb reference |
| riquenunes/pegasus-theme-npe | curved reflective floor stages (`stages/0003.png`), 4 wallpapers, `convectionui.ttf` | no | **best dedicated `DetailsPage.qml`** | 8 WAV cues | supplement: floor stage + typography |
| joecons97/Nostalgic-Xenia-Dashboard | Unity project, 49 images | partial | partial | 15 | not selected (least complete) |

**Winner: `OrthoDad38/NXE`.** It is the console's own recovered asset set — nothing else is
more authentic — and it covers the shell wholesale (sky, chrome, icons, glyphs, sounds).
Where it genuinely lacks a piece, the exact supplement below is used, never a homemade one.

### Asset provenance matrix

| Repo (license) | Asset | Use in ReNXE |
|---|---|---|
| OrthoDad38/NXE (GPL-3.0) | `assets/nxe/manifest.json` → Theme0/1/2 wallpapers, `Aura_Horizon`, `Blade_grey`, `TabOn/Off`, `BackgroundPanel`, A/B/X/Y, `icon_*`, `snd_*` WAV cues | dashboard sky, Guide top bar/tabs, system icons, sound cues |
| riquenunes/pegasus-theme-npe (GPL-3.0) | `assets/images/stages/0003.png` (curved reflective floor), `assets/audio/*.wav`, `convectionui.ttf` | persistent floor over every wallpaper, UI sounds, display font |
| Kaal31/benderthemes (GPL-3.0) | `bundle/assets/x360-blades-original/guide-*` (panel, edges, button focus, separator), `x360-nxe-dash/slot-glass`, `bundle/sounds/*` | real Guide chrome/rows, cover-card glass, verified audio library |
| ZivvoZ/dashx360 (see repo) | `Assets/Misc/SignIn/xbox-orb.png`, blade-switch/guide sounds, Guide window architecture | Guide orb, blade flip mechanics, toast behavior |
| anthonycaccese/art-book-next-es-de (GPL-3.0) | `_inc/systems/logos/*.svg` (61 platform logos) | Game Store platform tiles (rasterized to white 512×256 WebP) |
| fabricecaruso/es-theme-carbon (GPL-3.0) | `art/logos/*.svg` | fallback platform logos |
| kalasyan/recompa (GPL-3.0) | `:core`, `data/`, `install/`, SAF `AssetFiles`, `ArtHosts` | the entire native-port backend |

Zero invented chrome: every texture, icon, glyph, sound and logo ships from the table above.

---

## Fork hygiene (from kalasyan/recompa)

- **Games-only at ingestion** (`CatalogRepository.parse`): only native game ports
  (`recompilation` / `decompilation` / `source_port`, collections included) enter the app —
  emulators, port builders, the Tools section and GPU drivers are dropped before the UI ever
  sees them. Live sync still applies: new ports appear with zero app updates.
- **Removed**: upstream self-updater (`AppUpdater`, `UpdateCheckWorker`, version pings),
  anonymous telemetry (`FeedbackClient`, `VoteStore`, `ReportsStore`, version stats,
  download counting), legacy layout switchers, Home launcher (`activity-alias` + prefs),
  dual-screen activity, upstream deep links.
- **Preserved**: `:core` (unmodified,29 test files), live catalog sync with ETag caching,
  SHA-256 verification, `PackageInstaller` installs with held-version rollback,
  the SAF Game Files engine (`assets/AssetFiles`), foreground download service.

## Build & signing (CI only)

There is no local Android SDK. `.github/workflows/build-apk.yml`:

1. decodes `ANDROID_KEYSTORE_BASE64` into `${{ runner.temp }}/release.jks`
   (`printf '%s' … | tr -d '\r\n' | base64 --decode`), passing the path to Gradle as
   `RELEASE_KEYSTORE` with `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` as env;
2. runs `./gradlew :core:test :app:testDebugUnitTest :app:assembleRelease` (+ debug APK);
3. verifies with `apksigner verify --print-certs` and enforces the signed
   `renxe-release-apk` artifact **under 25 MB** (wallpapers stay WebP q85 ≤1280×720);
4. always removes the decoded keystore. Secrets are never logged.

## License

GPL-3.0 (see `LICENSE`). All borrowed assets come from the GPL-3.0 repositories in the
provenance matrix; their attribution stands with this file.

---

## Milestone 2 — asset pipeline & CI integrity gate

`tools/import_assets.py` converts **only real assets** from the provenance repos into
`app/src/main/res` (total payload ≈ 1.8 MB):

| Output | Count | Source |
|---|---|---|
| `drawable-nodpi/logo_<id>.webp` | 61 | art-book SVGs rasterized by `tools/rasterize_logos.mjs` (sharp/librsvg): white 512×256, ink bbox ≥120×45, soft shadow, hard-fail otherwise |
| `drawable-nodpi/nxe_wall_1..9.webp` | 9 | OrthoDad38 Theme0/1/2 + defaultbackground, WebP q85 ≤1280×720, **curved floor** (pegasus `stages/0003.png`) composited over every one; raw mean < 20 rejected (Theme2/Wallpaper4) |
| `drawable-nodpi/nxe_*.webp` chrome | 11 | Blade_grey → silver Guide header, bender Guide edges/rows/tab/separator/slot-glass, dashx360 Xbox orb, game-library & settings tiles |
| `raw/nxe_*.ogg` | 15 | real PCM cues → Vorbis (bender DHT verified, pegasus, dashx360) |

`tools/verify_assets.py` runs in CI **before the tests** and fails the build when:
any console logo (`pc`, `wii`, `wiiu`, `saturn`, `xbox360`, `ngpc`, …) has empty ink or
bbox < 120×45; any wallpaper has mean luminance < 20 or lacks the curved-floor band
(130–180, spread ≤ 12); any banned asset exists (`nxe_boot*`, `games-blades*`,
homemade `ic_pf_*` / `ic_system_*` / `ic_store_*` / `ic_update_all` /
`ic_tile_placeholder`); or required NXE chrome is missing.

---

## Milestone 3 — NXE 3D shell, touch engine & cover art

* **Unified dashboard** (`ui/nxe/`): luminance-verified wallpaper + persistent curved
  floor full-bleed behind the cutout (foreground HUD carries `nxeCutoutPadding`),
  pegasus channel text stack, and the `TileDeck` placed by **real layout bounds**
  (`offset`/`size` — `graphicsLayer` only for alpha/rotation/clip): offset 0 anchors
  the hero at ~10–14% from the left strictly below the channel rail (positive pixel
  clearance on 16:9 **and** 20:9), `offset>0` steps right with `0.79^n` scale onto
  the floor (`zIndex = −offset`), `offset<0` slides off-screen left fading to 0 at
  −1 (`zIndex = offset − 1`), fractional focus glides by the real rendered width —
  portrait covers step by their 235.7 card width. **No `.take(100)`**: only the
  visible window composes, the full ~894-game catalog stays 894.
* **GestureArbiter** (pure JVM, `GestureArbiterTest`): taps inside touchSlop never
  move the deck; a deck claim needs `|dx| > touchSlop && |dx| > 1.5·|dy|`; channel
  switches only on `|dy| > 2.2·|dx| && |dy| > 64dp` — the tested diagonal
  (`dx=40dp, dy=35dp`) fires nothing; per-channel focus state never leaks.
* **Cover engine** (`CoverArt.kt`): one shared OkHttp — 64 total / **16 per host**,
  connect 2.5s / read 3.5s / call 4.5s, keep-alive pool — Coil memory cache **35%**
  of RAM + **250 MB** disk cache (`cover_art_cache`), `Size(600×900)` INEXACT
  RGB_565 decode, eager **1.2s HEAD probe** with persisted `CoverHosts`
  demotion/recovery (2 failures → demote, 30 min TTL), full ordered chain
  SteamGridDB → IGDB → icon → hero → screenshot with `//…`→`https://…`
  normalization (`CoverArtTest`: ≥95% of a real 466-port catalog resolves,
  defect titles resolve, engine constants enforced).
* **Boot**: no splash — spinner over the wallpaper during the first installed-apps
  scan, then a clean fade-in; channel tap/rail + pager + store breadcrumb
  `← All Platforms · [Group]` (index 0 = first real game).
* **System channel tiles** carry live state (Audio / Download Storage / OLED
  Horizon / Wallpaper / Refresh Catalog / About) — dialogs land in Milestone 4.
* Unit tests: `NxeDeckMathTest`, `GestureArbiterTest`, `DeckChannelsTest`,
  `CoverArtTest` (real published-catalog fixture).

---

## Milestone 4 — Details, downloads, toasts & System dialogs

* **Full-screen Game Details** (`details/GameDetails.kt`): full-bleed blurred cover
  (or verified sky) behind a **55–65% dark-emerald/charcoal scrim** (never pitch
  black) with radial vignette; uncropped glossy 2:3 cover + reflection + platform /
  port / version badges; large NXE-font title, `← Back`, glossy action rows ≥48dp —
  primary `Play`/`Install`/`Update` in **#FFFFFF bold on #4F8A08→#6FA815** with drop
  shadow, secondary rows **#FFFFFF title + #C8D4DE subtitle on dark frosted bars**
  (#222B35), body 15sp/22sp/#E8EEF2; held-version **rollback picker** + live
  phase (pause/resume/cancel/confirm) inside the primary button.
* **SAF Game Files wizard** (`details/DetailsFiles.kt`): 100% dark-frosted —
  `#161E26` cards, `#FFFFFF` filenames, `#8CE000` badges, `#B8C7D4` instructions.
* **Live downloads**: deck `Download` tiles with pause/resume/cancel controls,
  `Update All` guarded action, Tap-to-Install from Details, progress in-tile.
* **Achievement-style toasts** (`toast/NxeToast.kt`): bottom pills, 2.5s, dropped
  immediately when a refresh completes.
* **System channel** (`system/SystemSettings.kt`): six tiles → Audio / OLED
  Horizon / Wallpaper / Refresh Catalog run inside `guardSystemAction` (failures
  toast, never crash; `CancellationException` rethrows) with toasts; Download
  Storage and About open **opaque 0.82f scrim + solid frosted panels**.
* Unit tests: `SystemActionsTest` (six actions resolve, guard contains throws,
  cancellation propagates, storage labels total, credits attributed).

---

## Milestone 5 — real Guide, gamepad, final audit

* **Interactive Guide** (`guide/GuideOverlay.kt`): glowing Xbox Orb (72dp,
  bottom-right) **or Start** opens a real multi-blade Guide — glossy metallic top
  bar (orb + full non-truncated title + clock + Close ✕) in the OrthoDad38
  `Blade_grey` silver, symmetric translucent side-blade peeks
  (`guide-blade-overlay-edge-{left,right}`), slide transitions on tab tap /
  peek-edge tap / horizontal swipe / LB–RB, concise tabs
  `Search · Games · Downloads · Settings` (`TextOverflow.Clip`, zero ellipsis)
  with real `button-tab-focus` styling.
  - **Search**: live filter across the whole catalog with covers, platform tag
    and `imePadding()` — never clipped by the keyboard.
  - **Games**: installed titles, one-tap Play / Details.
  - **Downloads**: live progress, Pause / Resume / Cancel, Tap to Install,
    **Update All**.
  - **Settings**: UI Sounds On/Off, Wallpaper switcher, OLED Horizon, Download
    Storage, Refresh Catalog, About/Credits.
  - **100% touch isolation**: a full-screen dimmed scrim consumes every pointer
    event while the Guide is open *or animating closed* (`if (visible)` guard).
* **SoundPool cues** wired (15 real `.ogg`s) with an instant mute toggle.
* **Gamepad**: D-pad / L1 / R1 / A / B / Start through `GamepadBus`; the glyph
  prompt row appears only after a physical pad is used — **A/B/X/Y glyphs are
 100% hidden in touch mode**.
* **Cover prefetch**: `focus−4 … focus+8` decoded into the warm Coil cache so
  every swipe lands on a ready bitmap.
* **120 Hz hint**: panels ≥100 Hz surface a one-shot achievement toast.
* **Tests**: `NxeContrastTest` (WCAG ≥7:1 sampled from real row colors),
  `NxeCoverStructureTest` (structure proofs), `SystemActionsTest`,
  `NxeDeckMathTest`, `GestureArbiterTest`, `DeckChannelsTest`, `CoverArtTest`.

---

## Final audit

| Gate | Result |
|---|---|
| Winner + provenance | table above (OrthoDad38 primary; benderthemes/dashx360/pegasus/art-book supplements) |
| Asset inventory | 61 rasterized console logos · 9 luminance-verified wallpapers with curved floor · 24 chrome/webp tiles · 15 real `.ogg` cues · NXD display font |
| Unit tests | `:core:test` + `:app:testDebugUnitTest` green (deck math, gestures, channels, covers, WCAG contrast, system guards, cover structure) |
| Asset integrity gate | logo ink bbox ≥120×45, wallpaper mean ≥20 + floor band, banned assets absent |
| Signed release | `apksigner verify` ✓, artifact `renxe-release-apk` ≈ 9.3 MB (< 25 MB) |
