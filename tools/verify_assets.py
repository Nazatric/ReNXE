#!/usr/bin/env python3
"""Asset verification gate — fails (exit 1) when any shipped art is broken.

Checks (pure stdlib + Pillow):

  1. Platform logos (`drawable/logo_*.xml`): every vector is RASTERISED here
     (flatten pathData, scanline fill) and must be non-empty, span at least
     40% of its viewport on both axes, and sit centred within 15% — the
     exact regressions seen on device (PC blank, Saturn speck, X360 clipped).
     The source SVG must also exist in the art-book checkout when the
     `source:` comment names one (sources are optional in CI: only the
     rendered result is asserted).
  2. Genre logos must be pairwise DISTINCT (no repeated price-tag icon).
  3. Wallpapers (`nxe_bg`, `nxe_wall_1..9`): every file exists, is not black
     (mean luminance >= 40), and carries the reflective floor (bottom strip
     mean >= 25). OLED Pure Black is the separate toggle, not a wallpaper.
  4. The three special tiles (All Games library mark, Wallpaper, About) are
     real, non-empty images.

Usage:  python3 tools/verify_assets.py [--art-book /path/to/art-book-next-es-de]
Exit:   0 all good, 1 on the first category of failure (all failures listed).
"""
from __future__ import annotations

import glob
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"

# --------------------------------------------------------------------------
# pathData flattening (M/L/H/V/C/Q/T/A/Z, absolute + relative)
# --------------------------------------------------------------------------
NUM_RE = re.compile(r"[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?")


def _tokenize(d: str):
    out, i = [], 0
    while i < len(d):
        ch = d[i]
        if ch in "MmZzLlHhVvCcSsQqTtAa":
            out.append(ch)
            i += 1
        elif ch in " ,\t\r\n":
            i += 1
        else:
            mt = NUM_RE.match(d, i)
            if not mt:
                raise ValueError("bad path near %r" % d[i:i + 20])
            out.append(float(mt.group()))
            i = mt.end()
    return out


def _arc_to_cubics(x0, y0, rx, ry, phi_deg, large, sweep, x1, y1):
    """Endpoint arc -> cubic segments (same maths as tools/svg2vd.py)."""
    import math as _m
    if rx == 0 or ry == 0:
        return [["L", x1, y1]]
    rx, ry = abs(rx), abs(ry)
    phi = _m.radians(phi_deg)
    cosp, sinp = _m.cos(phi), _m.sin(phi)
    dx2, dy2 = (x0 - x1) / 2.0, (y0 - y1) / 2.0
    x1p = cosp * dx2 + sinp * dy2
    y1p = -sinp * dx2 + cosp * dy2
    lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if lam > 1:
        s = _m.sqrt(lam)
        rx, ry = rx * s, ry * s
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    co = _m.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cxp = co * rx * y1p / ry
    cyp = -co * ry * x1p / rx
    cx = cosp * cxp - sinp * cyp + (x0 + x1) / 2.0
    cy = sinp * cxp + cosp * cyp + (y0 + y1) / 2.0

    def ang(ux, uy, vx, vy):
        dot = ux * vx + uy * vy
        n = _m.hypot(ux, uy) * _m.hypot(vx, vy)
        a = _m.acos(max(-1.0, min(1.0, dot / n)))
        return -a if ux * vy - uy * vx < 0 else a

    th0 = ang(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dth = ang((x1p - cxp) / rx, (y1p - cyp) / ry,
              (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dth > 0:
        dth -= 2 * _m.pi
    if sweep and dth < 0:
        dth += 2 * _m.pi
    n = max(1, int(_m.ceil(abs(dth) / (_m.pi / 2))))
    step = dth / n
    t = _m.tan(step / 4) * 4 / 3
    segs = []
    th = th0
    for _ in range(n):
        th_n = th + step
        p0 = (cx + rx * _m.cos(th) * cosp - ry * _m.sin(th) * sinp,
              cy + rx * _m.sin(th) * cosp + ry * _m.cos(th) * sinp)
        p3 = (cx + rx * _m.cos(th_n) * cosp - ry * _m.sin(th_n) * sinp,
              cy + rx * _m.sin(th_n) * cosp + ry * _m.cos(th_n) * sinp)
        d0 = (-rx * _m.sin(th) * cosp - ry * _m.cos(th) * sinp,
              rx * _m.cos(th) * cosp - ry * _m.sin(th) * sinp)
        d3 = (-rx * _m.sin(th_n) * cosp - ry * _m.cos(th_n) * sinp,
              rx * _m.cos(th_n) * cosp - ry * _m.sin(th_n) * sinp)
        segs.append(["C",
                     p0[0] + t * d0[0], p0[1] + t * d0[1],
                     p3[0] - t * d3[0], p3[1] - t * d3[1],
                     p3[0], p3[1]])
        th = th_n
    return segs

def flatten(d: str):
    """pathData -> list of subpaths; each subpath is a list of (x, y) points
    (cubics sampled at 8 t values — plenty for bbox/scanline fidelity)."""
    tok = _tokenize(d)
    i, cmd = 0, None
    cx = cy = sx = sy = 0.0
    qx = qy = 0.0
    prev_c2 = (0.0, 0.0)
    last_c = last_q = False
    subs, cur = [], []

    def num():
        nonlocal i
        v = tok[i]
        i += 1
        return float(v)

    def pt(x, y):
        cur.append((x, y))

    while i < len(tok):
        if isinstance(tok[i], str):
            cmd = tok[i]
            i += 1
        elif cmd is None:
            raise ValueError("path must start with a command")
        rel = cmd.islower()
        c = cmd.upper()
        if c == "M":
            x, y = num(), num()
            if rel:
                x, y = cx + x, cy + y
            if cur:
                subs.append(cur)
            cur = [(x, y)]
            cx, sx, cy, sy = x, x, y, y
            cmd = "l" if rel else "L"
        elif c == "Z":
            if cur:
                if cur[-1] != (sx, sy):
                    cur.append((sx, sy))
                subs.append(cur)
                cur = []
            cx, cy = sx, sy
            last_c = last_q = False
        elif c in ("L", "H", "V"):
            if c == "L":
                x, y = num(), num()
                if rel:
                    x, y = cx + x, cy + y
            elif c == "H":
                x = num()
                if rel:
                    x = cx + x
                y = cy
            else:
                y = num()
                if rel:
                    y = cy + y
                x = cx
            pt(x, y)
            cx, cy = x, y
            last_c = last_q = False
        elif c == "C":
            x1, y1, x2, y2, x, y = (num() for _ in range(6))
            if rel:
                x1, y1, x2, y2, x, y = (cx + x1, cy + y1, cx + x2, cy + y2,
                                        cx + x, cy + y)
            _cubic(cur, (cx, cy), (x1, y1), (x2, y2), (x, y))
            prev_c2 = (x2, y2)
            cx, cy = x, y
            last_c, last_q = True, False
        elif c == "S":
            x2, y2, x, y = (num() for _ in range(4))
            if rel:
                x2, y2, x, y = cx + x2, cy + y2, cx + x, cy + y
            x1, y1 = (2 * cx - prev_c2[0], 2 * cy - prev_c2[1]) if last_c else (cx, cy)
            _cubic(cur, (cx, cy), (x1, y1), (x2, y2), (x, y))
            prev_c2 = (x2, y2)
            cx, cy = x, y
            last_c, last_q = True, False
        elif c == "Q":
            qx, qy, x, y = (num() for _ in range(4))
            if rel:
                qx, qy, x, y = cx + qx, cy + qy, cx + x, cy + y
            x1 = cx + 2 / 3 * (qx - cx)
            y1 = cy + 2 / 3 * (qy - cy)
            x2 = x + 2 / 3 * (qx - x)
            y2 = y + 2 / 3 * (qy - y)
            _cubic(cur, (cx, cy), (x1, y1), (x2, y2), (x, y))
            cx, cy = x, y
            last_c, last_q = False, True
        elif c == "T":
            x, y = num(), num()
            if rel:
                x, y = cx + x, cy + y
            qx, qy = (2 * cx - qx, 2 * cy - qy) if last_q else (cx, cy)
            x1 = cx + 2 / 3 * (qx - cx)
            y1 = cy + 2 / 3 * (qy - cy)
            x2 = x + 2 / 3 * (qx - x)
            y2 = y + 2 / 3 * (qy - y)
            _cubic(cur, (cx, cy), (x1, y1), (x2, y2), (x, y))
            cx, cy = x, y
            last_c, last_q = False, True
        elif c == "A":
            rx, ry, phi, large, sweep, x, y = (num() for _ in range(7))
            if rel:
                x, y = cx + x, cy + y
            for seg in _arc_to_cubics(cx, cy, rx, ry, phi,
                                      int(large), int(sweep), x, y):
                _cubic(cur, (cx, cy), (seg[1], seg[2]), (seg[3], seg[4]),
                       (seg[5], seg[6]))
                cx, cy = x, y
            cx, cy = x, y
            last_c = last_q = False
        else:
            raise ValueError("unsupported %r" % cmd)
    if cur:
        subs.append(cur)
    return subs


def _cubic(cur, p0, p1, p2, p3, n=8):
    for s in range(1, n + 1):
        t = s / n
        mt = 1 - t
        x = (mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] +
             3 * mt * t * t * p2[0] + t ** 3 * p3[0])
        y = (mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] +
             3 * mt * t * t * p2[1] + t ** 3 * p3[1])
        cur.append((x, y))


# --------------------------------------------------------------------------
# scanline rasteriser (nonzero + evenodd)
# --------------------------------------------------------------------------
def rasterize(paths, vw, vh, width=240):
    """paths: [(subpaths, fill: bool, evenodd: bool)] in viewport coords.
    Returns a 2-D list [row][col] of 0/1 ink."""
    height = max(8, int(round(width * vh / vw)))
    grid = [[0] * width for _ in range(height)]
    sx, sy = width / vw, height / vh

    for subpaths, fill, evenodd in paths:
        if not fill:
            continue
        edges = []  # (y0, y1, x0, x1, dir)
        for poly in subpaths:
            pts = [(x * sx, y * sy) for x, y in poly]
            for a, b in zip(pts, pts[1:] + [pts[0]]):
                if a[1] != b[1]:
                    edges.append((a[1], b[1], a[0], b[0],
                                  1 if b[1] > a[1] else -1))
        if not edges:
            continue
        for row in range(height):
            y = row + 0.5
            xs = []
            wind = 0
            for y0, y1, x0, x1, d in edges:
                if y0 <= y < y1 or y1 <= y < y0:
                    t = (y - y0) / (y1 - y0)
                    xs.append((x0 + (x1 - x0) * t, d))
            xs.sort()
            if evenodd:
                for j in range(0, len(xs) - 1, 2):
                    _span(grid, row, xs[j][0], xs[j + 1][0], width)
            else:
                start, winding = None, 0
                for x, d in xs:
                    winding += d
                    if winding != 0 and start is None:
                        start = x
                    elif winding == 0 and start is not None:
                        _span(grid, row, start, x, width)
                        start = None
    return grid


def _span(grid, row, a, b, width):
    lo = max(0, int(math.ceil(a - 0.5)))
    hi = min(width - 1, int(math.floor(b - 0.5)))
    for col in range(lo, hi + 1):
        grid[row][col] = 1


def ink_stats(grid):
    h, w = len(grid), len(grid[0])
    total = 0
    minx, miny, maxx, maxy = w, h, -1, -1
    for y, row in enumerate(grid):
        for x, v in enumerate(row):
            if v:
                total += 1
                minx, miny = min(minx, x), min(miny, y)
                maxx, maxy = max(maxx, x), max(maxy, y)
    return total, (minx, miny, maxx, maxy)


# --------------------------------------------------------------------------
# drawable XML -> raster
# --------------------------------------------------------------------------
def check_logo(xml_path: str) -> list[str]:
    errs = []
    try:
        root = ET.parse(xml_path).getroot()
    except Exception as e:  # noqa: BLE001 - any parse failure is a hard fail
        return [f"{xml_path}: unparseable ({e})"]
    vw = float(root.get(ANDROID + "viewportWidth") or root.get("viewportWidth") or 0)
    vh = float(root.get(ANDROID + "viewportHeight") or root.get("viewportHeight") or 0)
    if vw <= 0 or vh <= 0:
        return [f"{xml_path}: missing viewport"]
    paths = []
    for p in root.iter():
        if p.tag.split("}")[-1] != "path":
            continue
        d = p.get(ANDROID + "pathData") or p.get("pathData") or ""
        if not d:
            continue
        fill = (p.get(ANDROID + "fillColor") or p.get("fillColor") or "#00000000")
        if fill.startswith("#") and len(fill) in (9,) and fill[1:3].upper() == "00":
            if fill[3:5].upper() == "00" and fill[5:7].upper() == "00" and fill[7:9].upper() == "00":
                continue  # fully transparent fill
        evenodd = (p.get(ANDROID + "fillType") or p.get("fillType") or "") == "evenOdd"
        try:
            subs = flatten(d)
        except ValueError as e:
            errs.append(f"{xml_path}: bad pathData ({e})")
            continue
        if subs:
            paths.append((subs, True, evenodd))
    if not paths:
        errs.append(f"{xml_path}: no drawable paths")
        return errs
    grid = rasterize(paths, vw, vh, width=240)
    ink, (x0, y0, x1, y1) = ink_stats(grid)
    area = len(grid) * len(grid[0])
    if ink < area * 0.004:
        errs.append(f"{xml_path}: empty render ({ink} ink px)")
        return errs
    w = len(grid[0])
    h = len(grid)
    span_x = (x1 - x0 + 1) / w
    span_y = (y1 - y0 + 1) / h
    if span_x < 0.40 or span_y < 0.40:
        errs.append(f"{xml_path}: ink spans only {span_x:.0%}x{span_y:.0%} "
                    f"(<40% one axis)")
    cx = (x0 + x1) / 2 / w
    cy = (y0 + y1) / 2 / h
    if abs(cx - 0.5) > 0.15 or abs(cy - 0.5) > 0.15:
        errs.append(f"{xml_path}: ink off-centre (cx={cx:.2f}, cy={cy:.2f})")
    return errs


def logo_mask(xml_path: str):
    """Down-scaled boolean mask for pairwise distinctness."""
    root = ET.parse(xml_path).getroot()
    vw = float(root.get(ANDROID + "viewportWidth"))
    vh = float(root.get(ANDROID + "viewportHeight"))
    paths = []
    for p in root.iter():
        if p.tag.split("}")[-1] != "path":
            continue
        d = p.get(ANDROID + "pathData") or ""
        fill = p.get(ANDROID + "fillColor") or "#FF000000"
        if fill.upper().endswith("000000") and len(fill) == 9:
            continue
        evenodd = (p.get(ANDROID + "fillType") or "") == "evenOdd"
        subs = flatten(d)
        if subs:
            paths.append((subs, True, evenodd))
    grid = rasterize(paths, vw, vh, width=48)
    return tuple(tuple(row) for row in grid)


# --------------------------------------------------------------------------
# image checks (Pillow)
# --------------------------------------------------------------------------
def check_wallpapers() -> list[str]:
    try:
        from PIL import Image, ImageStat
    except ImportError:
        return ["Pillow required for wallpaper checks"]
    errs = []
    nodpi = os.path.join("app", "src", "main", "res", "drawable-nodpi")
    files = [os.path.join(nodpi, "nxe_bg.webp")] + [
        os.path.join(nodpi, f"nxe_wall_{i}.webp") for i in range(1, 10)
    ]
    for path in files:
        if not os.path.exists(path):
            errs.append(f"{path}: missing wallpaper")
            continue
        im = Image.open(path).convert("RGB")
        st = ImageStat.Stat(im)
        mean = sum(st.mean) / 3.0
        if mean < 40:
            errs.append(f"{path}: pitch black (mean={mean:.1f} < 40)")
        w, h = im.size
        bottom = im.crop((0, int(h * 0.85), w, h))
        bmean = sum(ImageStat.Stat(bottom).mean) / 3.0
        if bmean < 25:
            errs.append(f"{path}: no reflective floor (bottom mean={bmean:.1f} < 25)")
    return errs


def check_tile_icons() -> list[str]:
    try:
        from PIL import Image, ImageStat
    except ImportError:
        return ["Pillow required for tile-icon checks"]
    errs = []
    nodpi = os.path.join("app", "src", "main", "res", "drawable-nodpi")
    for name in ("nxe_allgames", "nxe_themes", "nxe_sys_about"):
        path = os.path.join(nodpi, name + ".webp")
        if not os.path.exists(path):
            # PNG tolerated for freshly extracted sources
            alt = os.path.join(nodpi, name + ".png")
            if os.path.exists(alt):
                path = alt
            else:
                errs.append(f"{path}: missing tile icon")
                continue
        im = Image.open(path)
        if im.size[0] < 32 or im.size[1] < 32:
            errs.append(f"{path}: too small {im.size}")
        if im.mode == "RGBA":
            alpha = im.getchannel("A")
            if ImageStat.Stat(alpha).mean[0] < 8:
                errs.append(f"{path}: fully transparent")
        else:
            mean = sum(ImageStat.Stat(im.convert("RGB")).mean) / 3.0
            if mean < 10:
                errs.append(f"{path}: black image (mean={mean:.1f})")
    return errs


def main() -> int:
    art_book = None
    if "--art-book" in sys.argv:
        art_book = sys.argv[sys.argv.index("--art-book") + 1]

    errors: list[str] = []

    logos = sorted(glob.glob(os.path.join("app", "src", "main", "res",
                                          "drawable", "logo_*.xml")))
    if len(logos) < 60:
        errors.append(f"expected >=60 logo drawables, found {len(logos)}")
    for xml in logos:
        errors.extend(check_logo(xml))
        # source provenance (optional checkout)
        if art_book:
            head = open(xml).read(200)
            m = re.search(r"source: ([^ ]+)", head)
            if m:
                rel = m.group(1)
                base = (os.path.join(art_book, "_inc", "systems")
                        if rel.startswith("logos/")
                        else os.path.join(art_book, "_inc"))
                if not os.path.exists(os.path.join(base, rel)):
                    errors.append(f"{xml}: source {rel} missing in art-book")

    # genre icons must be pairwise distinct
    genre_xmls = sorted(glob.glob(os.path.join(
        "app", "src", "main", "res", "drawable", "logo_genre*.xml")))
    if len(genre_xmls) >= 2:
        masks = []
        for g in genre_xmls:
            try:
                masks.append((g, logo_mask(g)))
            except Exception as e:  # noqa: BLE001
                errors.append(f"{g}: mask failed ({e})")
        for i in range(len(masks)):
            for j in range(i + 1, len(masks)):
                a, b = masks[i][1], masks[j][1]
                same = sum(1 for ra, rb in zip(a, b) for x, y in zip(ra, rb)
                           if x == y)
                total = sum(len(r) for r in a)
                if same / total > 0.98:
                    errors.append(
                        f"{os.path.basename(masks[i][0])} and "
                        f"{os.path.basename(masks[j][0])} are identical "
                        f"({same / total:.1%} match)")

    errors.extend(check_wallpapers())
    errors.extend(check_tile_icons())

    if errors:
        print(f"::error::asset verification FAILED with {len(errors)} problem(s)")
        for e in errors:
            print(f"  - {e}")
        return 1
    print(f"asset verification OK: {len(logos)} logos, "
          f"{len(genre_xmls)} genre icons, 10 wallpapers, 3 tile icons")
    return 0


if __name__ == "__main__":
    sys.exit(main())
