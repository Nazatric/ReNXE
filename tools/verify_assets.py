#!/usr/bin/env python3
"""
CI asset integrity gate — fails the build when shipped assets are wrong.

Enforced (Milestone 2 spec):
  * every console logo (pc, wii, wiiu, saturn, xbox360, ngpc, ...) is a non-empty
    512x256 white WebP whose ink bounding box is at least 120x45;
  * every wallpaper has mean luminance >= 20 (no accidental black wallpaper) and
    carries the persistent curved floor (bottom band 130-180, spread <= 12);
  * no banned asset exists anywhere in res/ (nxe_boot*, games-blades*,
    homemade ic_pf_*, ic_system_*, ic_store_*, ic_update_all, ic_tile_placeholder);
  * the NXE chrome the UI needs is present.

Runs in GitHub Actions before the tests:  python3 tools/verify_assets.py
"""
import glob
import os
import sys

from PIL import Image, ImageStat

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(REPO, "app/src/main/res")
NODPI = os.path.join(RES, "drawable-nodpi")

LOGO_SIZE = (512, 256)
MIN_INK_W = 120
MIN_INK_H = 45
MIN_INK_PIXELS = 1500
INK_ALPHA = 16
MIN_WALL_LUMA = 20
FLOOR_BAND = (130, 180)
FLOOR_SPREAD = 12

# The spec names these explicitly; they must exist and pass.
REQUIRED_LOGOS = ["pc", "wii", "wiiu", "saturn", "xbox360", "ngpc"]
REQUIRED_CHROME = [
    "nxe_header_silver.webp", "nxe_orb.webp", "nxe_allgames.webp",
    "nxe_guide_edge_l.webp", "nxe_guide_edge_r.webp",
    "nxe_row.webp", "nxe_row_focus.webp", "nxe_tab_focus.webp",
]

BANNED_EXACT = {"ic_update_all", "ic_tile_placeholder"}
BANNED_PREFIX = ("ic_pf_", "ic_system_", "ic_store_", "nxe_boot")
BANNED_SUBSTR = ("games-blades", "nxe_blades_frame")

errors = []


def err(msg: str) -> None:
    errors.append(msg)
    print(f"FAIL: {msg}")


def check_logo(path: str) -> None:
    name = os.path.basename(path)
    im = Image.open(path).convert("RGBA")
    if im.size != LOGO_SIZE:
        err(f"{name}: size {im.size} != {LOGO_SIZE}")
        return
    alpha = im.getchannel("A")
    bbox = alpha.point(lambda a: 255 if a > INK_ALPHA else 0).getbbox()
    if bbox is None:
        err(f"{name}: empty (zero ink pixels)")
        return
    w, h = bbox[2] - bbox[0], bbox[3] - bbox[1]
    if w < MIN_INK_W or h < MIN_INK_H:
        err(f"{name}: ink bbox {w}x{h} below {MIN_INK_W}x{MIN_INK_H}")
        return
    # White core: visible pixels must be pure white (we never ship tinted logos).
    pixels = list(im.getdata())
    visible = [p for p in pixels if p[3] > 200]
    if len(visible) < MIN_INK_PIXELS:
        err(f"{name}: only {len(visible)} solid pixels (< {MIN_INK_PIXELS})")
        return
    white = sum(1 for p in visible if p[0] >= 230 and p[1] >= 230 and p[2] >= 230)
    if white / len(visible) < 0.9:
        err(f"{name}: core not white ({white}/{len(visible)})")


def check_wallpapers() -> int:
    paths = sorted(glob.glob(os.path.join(NODPI, "nxe_wall_*.webp")))
    if not paths:
        err("no nxe_wall_*.webp wallpapers shipped")
        return 0
    bands = []
    for path in paths:
        name = os.path.basename(path)
        im = Image.open(path).convert("RGB")
        luma = ImageStat.Stat(im.convert("L")).mean[0]
        if luma < MIN_WALL_LUMA:
            err(f"{name}: mean luminance {luma:.1f} < {MIN_WALL_LUMA}")
        band = im.convert("L").crop((0, int(0.78 * im.height), im.width, im.height))
        bands.append((name, ImageStat.Stat(band).mean[0]))
    for name, band in bands:
        if not (FLOOR_BAND[0] <= band <= FLOOR_BAND[1]):
            err(f"{name}: floor band {band:.1f} outside {FLOOR_BAND}")
    if bands:
        spread = max(b for _, b in bands) - min(b for _, b in bands)
        if spread > FLOOR_SPREAD:
            err(f"floor band spread {spread:.1f} > {FLOOR_SPREAD} (floor missing on some walls)")
    return len(paths)


def check_banned() -> int:
    count = 0
    for root, _dirs, files in os.walk(RES):
        for fname in files:
            stem = os.path.splitext(fname)[0]
            low = fname.lower()
            if (stem in BANNED_EXACT or low.startswith(BANNED_PREFIX)
                    or any(s in low for s in BANNED_SUBSTR)):
                err(f"banned asset shipped: {os.path.relpath(os.path.join(root, fname), REPO)}")
            count += 1
    return count


def main() -> int:
    if not os.path.isdir(NODPI):
        print(f"FAIL: missing {NODPI}", file=sys.stderr)
        return 1

    logos = sorted(glob.glob(os.path.join(NODPI, "logo_*.webp")))
    for logo_id in REQUIRED_LOGOS:
        if not os.path.exists(os.path.join(NODPI, f"logo_{logo_id}.webp")):
            err(f"required console logo missing: logo_{logo_id}.webp")
    if len(logos) < 60:
        err(f"only {len(logos)} console logos shipped (need >= 60)")
    for path in logos:
        check_logo(path)

    walls = check_wallpapers()

    for chrome in REQUIRED_CHROME:
        if not os.path.exists(os.path.join(NODPI, chrome)):
            err(f"required NXE chrome missing: {chrome}")

    total = check_banned()

    if errors:
        print(f"\nasset verification FAILED with {len(errors)} error(s)", file=sys.stderr)
        return 1
    print(f"asset verification OK: {len(logos)} rasterized logos, "
          f"{walls} wallpapers (curved floor verified), "
          f"{len(REQUIRED_CHROME)} chrome pieces, {total} res files, zero banned assets")
    return 0


if __name__ == "__main__":
    sys.exit(main())
