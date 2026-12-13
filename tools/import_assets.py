#!/usr/bin/env python3
"""
Import REAL assets from the Phase-0 winning repositories into app/src/main/res.

Nothing here invents pixels: every wallpaper, chrome texture, icon and sound is
converted from the provenance repos documented in README.md —

  OrthoDad38/NXE          wallpapers (Theme0/1/2 + defaultbackground), Blade_grey
  riquenunes/pegasus-npe  curved reflective floor stage 0003.png, UI sound cues
  Kaal31/benderthemes     Guide chrome (edges, rows, tab focus, separator),
                          slot glass, game-library/settings icons, verified sounds
  ZivvoZ/dashx360         Xbox orb, blade/guide sound cues
  art-book-next-es-de     61 console logos (rasterized by rasterize_logos.mjs)

Usage:
  python3 tools/import_assets.py [--refs /tmp/refs] [--res app/src/main/res]
"""
import argparse
import json
import os
import shutil
import subprocess
import sys

from PIL import Image, ImageStat

Image.MAX_IMAGE_PIXELS = None  # some console PNGs are huge; we never decode them raw

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# The nine bright NXE skies: every Theme wallpaper with raw mean luminance >= 20,
# plus the dashboard's default background. Theme2/Wallpaper4 (19.8) is rejected.
WALLPAPER_SOURCES = [
    "Theme0/Wallpaper1.jpg", "Theme0/Wallpaper2.jpg", "Theme0/Wallpaper3.jpg",
    "Theme0/Wallpaper4.jpg", "Theme1/Wallpaper1.jpg",
    "Theme2/Wallpaper1.jpg", "Theme2/Wallpaper2.jpg", "Theme2/Wallpaper3.jpg",
    "defaultbackground.jpg",
]
MIN_WALL_LUMA = 20          # spec: reject blank/pitch-black wallpapers
FLOOR_BAND = (130, 180)     # the composited curved floor's bottom-band luminance

# Real sound cues -> res/raw/<name>.ogg (Android SoundPool format).
SOUND_MAP = {
    "nxe_hud_open": "benderthemes/bundle/sounds/DHT Verified MC360 Blades 1.7.2/guide_open.wav",
    "nxe_hud_close": "benderthemes/bundle/sounds/DHT Verified MC360 Blades 1.7.2/guide_close.wav",
    "nxe_select": "benderthemes/bundle/sounds/DHT Verified MC360 Blades 1.7.2/select.wav",
    "nxe_blade_switch": "dashx360/Assets/Audio/Sounds/blade-switch-2.wav",
    "nxe_menu_open": "dashx360/Assets/Audio/Sounds/blades-menu-open.wav",
    "nxe_guide_select": "dashx360/Assets/Audio/Sounds/guide-select.wav",
    "nxe_guide_back": "dashx360/Assets/Audio/Sounds/guide-back.wav",
    "nxe_confirm": "dashx360/Assets/Audio/Sounds/blades-select.wav",
    "nxe_back": "pegasus_npe/assets/audio/back.wav",
    "nxe_focus": "pegasus_npe/assets/audio/focus.wav",
    "nxe_channel_up": "pegasus_npe/assets/audio/channel-up.wav",
    "nxe_channel_down": "pegasus_npe/assets/audio/channel-down.wav",
    "nxe_panel_left": "pegasus_npe/assets/audio/panel-left.wav",
    "nxe_panel_right": "pegasus_npe/assets/audio/panel-right.wav",
    "nxe_panel_unfold": "pegasus_npe/assets/audio/panel-unfold.wav",
}

# Real chrome/tile bitmaps -> res/drawable-nodpi/<dst>.
CHROME_MAP = [
    # (repo-relative source, destination webp, mode)
    ("benderthemes/bundle/assets/x360-blades-original/guide-blade-overlay-edge-left.png",
     "nxe_guide_edge_l.webp", "copy"),
    ("benderthemes/bundle/assets/x360-blades-original/guide-blade-overlay-edge-right.png",
     "nxe_guide_edge_r.webp", "copy"),
    ("benderthemes/bundle/assets/x360-blades-original/guide-panel1.png",
     "nxe_row.webp", "copy"),
    ("benderthemes/bundle/assets/x360-blades-original/guide-panel1-focus.png",
     "nxe_row_focus.webp", "copy"),
    ("benderthemes/bundle/assets/x360-blades-original/button-tab-focus.png",
     "nxe_tab_focus.webp", "copy"),
    ("benderthemes/bundle/assets/x360-blades-original/guide-button-seperator.png",
     "nxe_divider.webp", "copy"),
    ("benderthemes/bundle/assets/x360-nxe-dash/slot-glass.png",
     "nxe_slot_glass.webp", "copy"),
    ("benderthemes/bundle/assets/x360-nxe-dash/icon-gamelib.png",
     "nxe_allgames.webp", "copy"),
    ("benderthemes/bundle/assets/x360-nxe-dash/icon-settings.png",
     "nxe_system.webp", "copy"),
    ("dashx360/Assets/Misc/SignIn/xbox-orb.png",
     "nxe_orb.webp", "orb"),
    # Real NXE media glyphs for the download row (OrthoDad38 recovered HUD skin).
    ("orthodad38_nxe/$flash_dash.xex/13538816/ico_32x_Play.png",
     "ic_ctl_play.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13538816/ico_32x_pause.png",
     "ic_ctl_pause.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13538816/ico_32x_stop.png",
     "ic_ctl_stop.webp", "copy"),
    # System channel glyphs (real console dashboard icons).
    ("orthodad38_nxe/$flash_dash.xex/13457280/ico_32x_sound.png",
     "nxe_sys_audio.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13538816/ico_32x_MU.png",
     "nxe_sys_storage.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13457280/ico_32x_aspect.png",
     "nxe_sys_display.webp", "copy"),
    ("benderthemes/bundle/assets/x360-nxe/themes.png",
     "nxe_themes.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13538816/ico_32x_check.png",
     "nxe_sys_refresh.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/13457280/ico_32x_info.png",
     "nxe_sys_about.webp", "copy"),
    ("orthodad38_nxe/mediasite/ico_32x_ActiveDownloads.png",
     "nxe_update.webp", "copy"),
    ("orthodad38_nxe/$flash_dash.xex/9238400/icon_disc.png",
     "nxe_fallback_disc.webp", "copy"),
    ("benderthemes/bundle/assets/x360-nxe-dash/slot-blankgreen.jpg",
     "nxe_fallback_tile.webp", "copy"),
]


def die(msg: str) -> None:
    print(f"ERROR: {msg}", file=sys.stderr)
    sys.exit(1)


def manifest_lookup(ortho: str) -> dict:
    """source name -> file name from OrthoDad38's assets/nxe/manifest.json."""
    with open(os.path.join(ortho, "assets/nxe/manifest.json"), encoding="utf-8") as fh:
        manifest = json.load(fh)
    return {v.get("source", ""): v["file"] for v in manifest["assets"].values()}


def rasterize_logos(refs: str, out_dir: str) -> None:
    artbook = os.path.join(refs, "artbook/_inc/systems/logos")
    carbon = os.path.join(refs, "es_carbon/art/logos")
    for d in (artbook, carbon):
        if not os.path.isdir(d):
            die(f"missing logo repo dir: {d}")
    node = shutil.which("node")
    if not node:
        die("node is required for SVG rasterization (sharp/librsvg)")
    script = os.path.join(REPO, "tools/rasterize_logos.mjs")
    subprocess.run([node, script, artbook, carbon, out_dir], check=True)
    count = len([f for f in os.listdir(out_dir) if f.startswith("logo_")])
    print(f"console logos: {count} webp in {out_dir}")


def wallpapers(refs: str, out_dir: str) -> None:
    ortho = os.path.join(refs, "orthodad38_nxe")
    npe = os.path.join(refs, "pegasus_npe")
    by_source = manifest_lookup(ortho)

    floor_path = os.path.join(npe, "assets/images/stages/0003.png")
    if not os.path.exists(floor_path):
        die(f"missing curved floor stage: {floor_path}")
    floor_src = Image.open(floor_path).convert("RGBA")

    os.makedirs(out_dir, exist_ok=True)
    kept = []
    for source in WALLPAPER_SOURCES:
        # Theme wallpapers match by their manifest source; defaultbackground too.
        fname = by_source.get(source) or next(
            (f for s, f in by_source.items() if s.endswith(source)), None)
        if not fname:
            die(f"wallpaper not in OrthoDad38 manifest: {source}")
        path = os.path.join(ortho, "assets/nxe", fname)
        wall = Image.open(path).convert("RGB")
        luma = ImageStat.Stat(wall.convert("L")).mean[0]
        if luma < MIN_WALL_LUMA:
            die(f"wallpaper {source} mean luminance {luma:.1f} < {MIN_WALL_LUMA}")
        if wall.size != (1280, 720):
            wall = wall.resize((1280, 720), Image.LANCZOS)
        # Persistent curved NXE floor over EVERY wallpaper (pegasus stage 0003).
        floor = floor_src.resize(wall.size, Image.LANCZOS)
        composed = Image.alpha_composite(wall.convert("RGBA"), floor)
        # The floor must actually be there: bottom band luminance proof.
        band = composed.convert("L").crop((0, int(0.78 * composed.height),
                                           composed.width, composed.height))
        band_mean = ImageStat.Stat(band).mean[0]
        if not (FLOOR_BAND[0] <= band_mean <= FLOOR_BAND[1]):
            die(f"{source}: floor band {band_mean:.1f} outside {FLOOR_BAND}")
        kept.append((source, composed, luma, band_mean))

    if len(kept) < 8:
        die(f"only {len(kept)} wallpapers passed the gate (need >= 8)")
    for i, (source, composed, luma, band_mean) in enumerate(kept, start=1):
        dst = os.path.join(out_dir, f"nxe_wall_{i}.webp")
        composed.convert("RGB").save(dst, "WEBP", quality=85, method=6)
        print(f"wallpaper {i}: {source} mean={luma:.1f} floor-band={band_mean:.1f}")
    print(f"wallpapers: {len(kept)} webp (q85, <=1280x720, curved floor composited)")


def chrome(refs: str, out_dir: str) -> None:
    ortho = os.path.join(refs, "orthodad38_nxe")
    by_source = manifest_lookup(ortho)
    blade = by_source.get("$flash_huduiskin.xex/318976/Blade_grey.png")
    if not blade:
        die("Blade_grey not in OrthoDad38 manifest")

    os.makedirs(out_dir, exist_ok=True)
    # Glossy silver Guide top bar: the blade's clean middle band, stretched wide.
    grey = Image.open(os.path.join(ortho, "assets/nxe", blade)).convert("RGBA")
    w, h = grey.size
    header = grey.crop((0, int(h * 0.14), w, int(h * 0.86))).resize((1024, 128), Image.LANCZOS)
    header.save(os.path.join(out_dir, "nxe_header_silver.webp"), "WEBP", quality=90, method=6)
    print(f"chrome: nxe_header_silver.webp from Blade_grey {grey.size}")

    def resolve(rel: str) -> str:
        """`orthodad38_nxe/<source>` entries map through the asset manifest."""
        if rel.startswith("orthodad38_nxe/"):
            source = rel.split("/", 1)[1]
            fname = by_source.get(source)
            if not fname:
                die(f"chrome not in OrthoDad38 manifest: {source}")
            return os.path.join(ortho, "assets/nxe", fname)
        return os.path.join(refs, rel)

    for rel, dst, mode in CHROME_MAP:
        path = resolve(rel)
        if not os.path.exists(path):
            die(f"missing chrome source: {path}")
        im = Image.open(path)
        if mode == "orb":
            im = im.convert("RGBA")
            bbox = im.getbbox()
            if bbox:
                im = im.crop(bbox)
            height = 256
            width = max(1, round(im.width * height / im.height))
            im = im.resize((width, height), Image.LANCZOS)
        else:
            im = im.convert("RGBA")
        im.save(os.path.join(out_dir, dst), "WEBP", quality=90, method=6)
        print(f"chrome: {dst} from {rel} {im.size}")


def sounds(refs: str, out_dir: str) -> None:
    try:
        import soundfile as sf
    except ImportError:
        die("soundfile is required: pip install --break-system-packages soundfile")
    os.makedirs(out_dir, exist_ok=True)
    for name, rel in SOUND_MAP.items():
        path = os.path.join(refs, rel)
        if not os.path.exists(path):
            die(f"missing sound source: {path}")
        data, rate = sf.read(path, dtype="float32", always_2d=False)
        dst = os.path.join(out_dir, f"{name}.ogg")
        sf.write(dst, data, rate, format="OGG", subtype="VORBIS")
        dur = len(data) / rate if getattr(data, "ndim", 1) == 1 else data.shape[0] / rate
        print(f"sound: {name}.ogg {dur:.2f}s @{rate}Hz from {os.path.basename(rel)}")
    print(f"sounds: {len(SOUND_MAP)} real ogg cues")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--refs", default="/tmp/refs", help="cloned reference repos root")
    ap.add_argument("--res", default=os.path.join(REPO, "app/src/main/res"),
                    help="Android res directory")
    args = ap.parse_args()

    nodpi = os.path.join(args.res, "drawable-nodpi")
    raw = os.path.join(args.res, "raw")
    for required in ("orthodad38_nxe", "pegasus_npe", "benderthemes", "dashx360",
                     "artbook", "es_carbon"):
        if not os.path.isdir(os.path.join(args.refs, required)):
            die(f"missing reference repo: {args.refs}/{required} (clone Phase-0 repos first)")

    rasterize_logos(args.refs, nodpi)
    wallpapers(args.refs, nodpi)
    chrome(args.refs, nodpi)
    sounds(args.refs, raw)

    # The real NXE display font (joecons97/Nostalgic-Xenia-Dashboard, MIT-ish
    # open-source grant in its README) -> res/font/nxd.ttf.
    font_src = os.path.join(args.refs, "xenia/Assets/Resources/NXD.ttf")
    if not os.path.exists(font_src):
        die(f"missing NXD font: {font_src}")
    font_dir = os.path.join(args.res, "font")
    os.makedirs(font_dir, exist_ok=True)
    shutil.copyfile(font_src, os.path.join(font_dir, "nxd.ttf"))
    print("font: nxd.ttf from Nostalgic-Xenia-Dashboard")
    print("import_assets: done")


if __name__ == "__main__":
    main()
