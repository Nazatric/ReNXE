#!/usr/bin/env python3
"""SVG -> Android VectorDrawable converter (pure stdlib).

Handles the simple single-colour system logos used by the console-logo set:
path/rect/circle/ellipse/polygon/polyline/line shapes, group transforms
(matrix/translate/scale/rotate), fill/stroke colours with opacity, and
fill-rule. Every path is flattened to absolute M/L/C segments (arcs and
quadratics are elevated), so the emitted <path> data is always valid
vector-drawable pathData.

Usage: svg2vd.py <in.svg> <out.xml> [--white] [--dp 48]
"""
import math
import re
import sys
import xml.etree.ElementTree as ET

NUM_RE = re.compile(r"[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?")
CMD_RE = re.compile(r"[MmZzLlHhVvCcSsQqTtAa]")

IDENT = (1.0, 0.0, 0.0, 1.0, 0.0, 0.0)


def mul(m, n):
    """2x3 matrix multiply: apply n first, then m (SVG order)."""
    a1, b1, c1, d1, e1, f1 = m
    a2, b2, c2, d2, e2, f2 = n
    return (
        a1 * a2 + c1 * b2,
        b1 * a2 + d1 * b2,
        a1 * c2 + c1 * d2,
        b1 * c2 + d1 * d2,
        a1 * e2 + c1 * f2 + e1,
        b1 * e2 + d1 * f2 + f1,
    )


def apply(m, x, y):
    a, b, c, d, e, f = m
    return (a * x + c * y + e, b * x + d * y + f)


def parse_transform(text):
    m = IDENT
    for name, args in re.findall(r"(\w+)\s*\(([^)]*)\)", text or ""):
        vals = [float(v) for v in NUM_RE.findall(args)]
        if name == "matrix" and len(vals) == 6:
            t = tuple(vals)
        elif name == "translate":
            t = (1, 0, 0, 1, vals[0], vals[1] if len(vals) > 1 else 0)
        elif name == "scale":
            sx = vals[0]
            sy = vals[1] if len(vals) > 1 else sx
            t = (sx, 0, 0, sy, 0, 0)
        elif name == "rotate":
            ang = math.radians(vals[0])
            rot = (math.cos(ang), math.sin(ang), -math.sin(ang), math.cos(ang), 0, 0)
            if len(vals) == 3:
                cx, cy = vals[1], vals[2]
                t = mul(mul((1, 0, 0, 1, cx, cy), rot), (1, 0, 0, 1, -cx, -cy))
            else:
                t = rot
        else:
            continue  # skew*: not used by the logo set
        m = mul(m, t)
    return m


def tokenize(d):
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
                raise ValueError("bad path data near %r" % d[i : i + 24])
            out.append(float(mt.group()))
            i = mt.end()
    return out


def arc_to_cubics(x0, y0, rx, ry, phi_deg, large, sweep, x1, y1):
    """Endpoint arc -> list of cubic segments (absolute)."""
    if rx == 0 or ry == 0:
        return [["L", x1, y1]]
    rx, ry = abs(rx), abs(ry)
    phi = math.radians(phi_deg)
    cosp, sinp = math.cos(phi), math.sin(phi)
    dx2, dy2 = (x0 - x1) / 2.0, (y0 - y1) / 2.0
    x1p = cosp * dx2 + sinp * dy2
    y1p = -sinp * dx2 + cosp * dy2
    lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if lam > 1:
        s = math.sqrt(lam)
        rx, ry = rx * s, ry * s
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    co = math.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cxp, cyp = co * rx * y1p / ry, -co * ry * x1p / rx
    cx = cosp * cxp - sinp * cyp + (x0 + x1) / 2.0
    cy = sinp * cxp + cosp * cyp + (y0 + y1) / 2.0

    def ang(ux, uy, vx, vy):
        dot = ux * vx + uy * vy
        n = math.hypot(ux, uy) * math.hypot(vx, vy)
        a = math.acos(max(-1.0, min(1.0, dot / n)))
        return -a if ux * vy - uy * vx < 0 else a

    th0 = ang(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dth = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dth > 0:
        dth -= 2 * math.pi
    if sweep and dth < 0:
        dth += 2 * math.pi
    n = max(1, int(math.ceil(abs(dth) / (math.pi / 2))))
    segs, step = [], dth / n
    t = math.tan(step / 4) * 4 / 3
    for _ in range(n):
        th1 = th0 + step
        p0 = (cx + rx * math.cos(th0) * cosp - ry * math.sin(th0) * sinp,
              cy + rx * math.cos(th0) * sinp + ry * math.sin(th0) * cosp)
        p3 = (cx + rx * math.cos(th1) * cosp - ry * math.sin(th1) * sinp,
              cy + rx * math.cos(th1) * sinp + ry * math.sin(th1) * cosp)
        d0 = (-rx * math.sin(th0) * cosp - ry * math.cos(th0) * sinp,
              -rx * math.sin(th0) * sinp + ry * math.cos(th0) * cosp)
        d3 = (-rx * math.sin(th1) * cosp - ry * math.cos(th1) * sinp,
              -rx * math.sin(th1) * sinp + ry * math.cos(th1) * cosp)
        segs.append(["C",
                     p0[0] + t * d0[0], p0[1] + t * d0[1],
                     p3[0] - t * d3[0], p3[1] - t * d3[1],
                     p3[0], p3[1]])
        th0 = th1
    return segs


def flatten_path(d):
    """SVG path data -> list of subpaths of absolute M/L/C commands."""
    tok = tokenize(d)
    i = 0
    cmd = None
    cx = cy = sx = sy = 0.0
    prev_c2x = prev_c2y = prev_qx = prev_qy = 0.0
    subs, cur = [], []
    last_was_c = last_was_q = False

    def num():
        nonlocal i
        v = tok[i]
        i += 1
        return float(v)

    while i < len(tok):
        if isinstance(tok[i], str):
            cmd = tok[i]
            i += 1
        elif cmd is None:
            raise ValueError("path data must start with a command")
        rel = cmd.islower()
        c = cmd.upper()
        if c == "M":
            x, y = num(), num()
            if rel:
                x, y = cx + x, cy + y
            if cur:
                subs.append(cur)
            cur = [["M", x, y]]
            cx, sx = x, x
            cy, sy = y, y
            cmd = "l" if rel else "L"
        elif c == "Z":
            if cur:
                cur.append(["L", sx, sy])
                subs.append(cur)
                cur = []
            cx, cy = sx, sy
            last_was_c = last_was_q = False
        elif c == "L":
            x, y = num(), num()
            if rel:
                x, y = cx + x, cy + y
            cur.append(["L", x, y])
            cx, cy = x, y
            last_was_c = last_was_q = False
        elif c == "H":
            x = num()
            if rel:
                x = cx + x
            cur.append(["L", x, cy])
            cx = x
            last_was_c = last_was_q = False
        elif c == "V":
            y = num()
            if rel:
                y = cy + y
            cur.append(["L", cx, y])
            cy = y
            last_was_c = last_was_q = False
        elif c == "C":
            x1, y1, x2, y2, x, y = (num() for _ in range(6))
            if rel:
                x1, y1, x2, y2, x, y = cx + x1, cy + y1, cx + x2, cy + y2, cx + x, cy + y
            cur.append(["C", x1, y1, x2, y2, x, y])
            prev_c2x, prev_c2y = x2, y2
            cx, cy = x, y
            last_was_c, last_was_q = True, False
        elif c == "S":
            x2, y2, x, y = (num() for _ in range(4))
            if rel:
                x2, y2, x, y = cx + x2, cy + y2, cx + x, cy + y
            x1, y1 = (2 * cx - prev_c2x, 2 * cy - prev_c2y) if last_was_c else (cx, cy)
            cur.append(["C", x1, y1, x2, y2, x, y])
            prev_c2x, prev_c2y = x2, y2
            cx, cy = x, y
            last_was_c, last_was_q = True, False
        elif c == "Q":
            qx, qy, x, y = (num() for _ in range(4))
            if rel:
                qx, qy, x, y = cx + qx, cy + qy, cx + x, cy + y
            cur.extend([["C",
                         cx + 2 / 3 * (qx - cx), cy + 2 / 3 * (qy - cy),
                         x + 2 / 3 * (qx - x), y + 2 / 3 * (qy - y),
                         x, y]])
            prev_qx, prev_qy = qx, qy
            cx, cy = x, y
            last_was_c, last_was_q = False, True
        elif c == "T":
            x, y = num(), num()
            if rel:
                x, y = cx + x, cy + y
            qx, qy = (2 * cx - prev_qx, 2 * cy - prev_qy) if last_was_q else (cx, cy)
            cur.extend([["C",
                         cx + 2 / 3 * (qx - cx), cy + 2 / 3 * (qy - cy),
                         x + 2 / 3 * (qx - x), y + 2 / 3 * (qy - y),
                         x, y]])
            prev_qx, prev_qy = qx, qy
            cx, cy = x, y
            last_was_c, last_was_q = False, True
        elif c == "A":
            rx, ry, phi, large, sweep, x, y = (num() for _ in range(7))
            if rel:
                x, y = cx + x, cy + y
            for seg in arc_to_cubics(cx, cy, rx, ry, phi, int(large), int(sweep), x, y):
                cur.append(seg)
            cx, cy = x, y
            last_was_c = last_was_q = False
        else:
            raise ValueError("unsupported command %r" % cmd)
    if cur:
        subs.append(cur)
    return subs


def shape_to_d(tag, el):
    a = el.attrib
    if tag == "path":
        return a.get("d", "")
    if tag == "rect":
        x, y = float(a.get("x", 0)), float(a.get("y", 0))
        w, h = float(a.get("width")), float(a.get("height"))
        rx = float(a.get("rx", a.get("ry", 0)))
        if rx <= 0:
            return f"M{x},{y} L{x+w},{y} L{x+w},{y+h} L{x},{y+h} Z"
        rx = min(rx, w / 2, h / 2)
        k = 0.5523 * rx
        return (f"M{x+rx},{y} L{x+w-rx},{y} C{x+w-rx+k},{y} {x+w},{y+rx-k} {x+w},{y+rx} "
                f"L{x+w},{y+h-rx} C{x+w},{y+h-rx+k} {x+w-rx+k},{y+h} {x+w-rx},{y+h} "
                f"L{x+rx},{y+h} C{x+rx-k},{y+h} {x},{y+h-rx+k} {x},{y+h-rx} "
                f"L{x},{y+rx} C{x},{y+rx-k} {x+rx-k},{y} {x+rx},{y} Z")
    if tag in ("circle", "ellipse"):
        cx, cy = float(a.get("cx", 0)), float(a.get("cy", 0))
        rx = float(a.get("r", a.get("rx", 0)))
        ry = float(a.get("ry", a.get("r", 0)))
        kx, ky = 0.5523 * rx, 0.5523 * ry
        return (f"M{cx-rx},{cy} C{cx-rx},{cy-ky} {cx-kx},{cy-ry} {cx},{cy-ry} "
                f"C{cx+kx},{cy-ry} {cx+rx},{cy-ky} {cx+rx},{cy} "
                f"C{cx+rx},{cy+ky} {cx+kx},{cy+ry} {cx},{cy+ry} "
                f"C{cx-kx},{cy+ry} {cx-rx},{cy+ky} {cx-rx},{cy} Z")
    if tag in ("polygon", "polyline", "line"):
        nums = [float(v) for v in NUM_RE.findall(a.get("points", ""))]
        if tag == "line":
            nums = [float(a.get("x1", 0)), float(a.get("y1", 0)),
                    float(a.get("x2", 0)), float(a.get("y2", 0))]
        pts = list(zip(nums[0::2], nums[1::2]))
        if not pts:
            return ""
        d = "M%s,%s" % pts[0]
        for p in pts[1:]:
            d += " L%s,%s" % p
        if tag == "polygon":
            d += " Z"
        return d
    return ""


NAMED = {
    "black": "#FF000000", "white": "#FFFFFFFF", "red": "#FFFF0000",
    "green": "#FF008000", "blue": "#FF0000FF", "yellow": "#FFFFFF00",
    "gray": "#FF808080", "grey": "#FF808080", "silver": "#FFC0C0C0",
    "orange": "#FFFFA500", "none": None,
}


def parse_color(value, force_white):
    if value is None:
        return None
    v = value.strip().lower()
    if v in NAMED:
        c = NAMED[v]
        if c is None:
            return None
        return "#FFFFFFFF" if force_white and c == "#FF000000" else c
    if v.startswith("#"):
        h = v[1:]
        if len(h) == 3:
            h = "".join(ch * 2 for ch in h)
        if len(h) == 6:
            return "#FF" + h.upper()
        if len(h) == 8:
            return "#" + h.upper()
    m = re.match(r"rgba?\(([^)]*)\)", v)
    if m:
        parts = [p.strip() for p in m.group(1).split(",")]
        r, g, b = (int(float(parts[i])) for i in range(3))
        a = int(float(parts[3]) * 255) if len(parts) > 3 else 255
        return "#%02X%02X%02X%02X" % (a, r, g, b)
    if v.startswith("url("):
        return "#FFFFFFFF" if force_white else "#FF000000"
    return "#FFFFFFFF" if force_white else "#FF000000"


def style_map(el):
    out = {}
    for key in ("fill", "fill-opacity", "fill-rule", "opacity", "stroke",
                "stroke-width", "stroke-opacity", "stroke-linecap",
                "stroke-linejoin", "style"):
        if key in el.attrib:
            out[key] = el.attrib[key]
    if "style" in out:
        for part in out["style"].split(";"):
            if ":" in part:
                k, v = part.split(":", 1)
                out[k.strip()] = v.strip()
    return out


def fmt(v):
    s = "%.3f" % v
    s = s.rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def _parse_css_rules(root):
    """.cls { fill: #fff; ... } rules from every <style> element (class-based CSS)."""
    rules = {}
    for style_el in root.iter():
        if style_el.tag.split("}")[-1] != "style":
            continue
        text = "".join(style_el.itertext())
        for sel, body in re.findall(r"\.([A-Za-z0-9_-]+)\s*\{([^}]*)\}", text):
            props = {}
            for part in body.split(";"):
                if ":" in part:
                    k, v = part.split(":", 1)
                    props[k.strip()] = v.strip()
            if props:
                rules.setdefault(sel, {}).update(props)
    return rules


def _find_by_id(root, wanted):
    for el in root.iter():
        if el.get("id") == wanted:
            return el
    return None


def convert(svg_path, out_path, force_white=True, dp=48.0, source_comment=None,
            warnings=None):
    """Convert one SVG to an Android VectorDrawable.

    Beyond the basic shape/transform pipeline this handles the real-world features
    the console-logo set actually uses:

      * CSS class fills from <style> blocks (`.st0 { fill: #FFFFFF }`), merged
        under the element's own attributes;
      * inline ``style="fill: …"`` attributes;
      * <use href="#id"> references (including x/y offsets);
      * <text> nodes are skipped and reported through [warnings] (glyph outlines
        need a font, so a text-only logo must fail loudly, not ship empty);
      * the viewport is normalised to the CONTENT bounding box (after all
        transforms), so logos authored with an offset viewBox (pc), a transform
        that lands outside the box (xbox360) or stray clipped geometry can never
        render blank or clipped again.
    """
    tree = ET.parse(svg_path)
    root = tree.getroot()

    vb = (root.get("viewBox") or "").split()
    if len(vb) == 4:
        vbx, vby, vbw, vbh = (float(v) for v in vb)
    else:
        vbx = vby = 0.0
        vbw = float(re.sub(r"[a-z%]", "", root.get("width", "24") or "24"))
        vbh = float(re.sub(r"[a-z%]", "", root.get("height", "24") or "24"))
    if vbw <= 0 or vbh <= 0:
        raise ValueError("bad viewBox")

    css = _parse_css_rules(root)
    paths = []  # {"segs": [...], "pts": [...], fill/stroke metadata}
    stats = {"text": 0, "use": 0}

    def color_of(styles, key, inherited, force_white_flag):
        raw = styles.get(key, inherited)
        return parse_color(raw, force_white_flag)

    def walk(el, m, inherited_fill, inherited_stroke, inherited_w, alpha, depth=0):
        tag = el.tag.split("}")[-1]
        if tag in ("defs", "clipPath", "mask", "symbol", "title", "desc", "style"):
            return
        sm = style_map(el)
        classes = (el.get("class") or "").split()
        if classes:
            merged = {}
            for cls in classes:
                merged.update(css.get(cls, {}))
            merged.update(sm)  # element attributes beat class CSS
            sm = merged
        m = mul(m, parse_transform(el.get("transform")))
        op = float(sm.get("opacity", 1) or 1)
        alpha *= op
        fill = color_of(sm, "fill", inherited_fill, force_white)
        stroke = color_of(sm, "stroke", inherited_stroke, force_white)
        sw = float(sm.get("stroke-width", inherited_w) or inherited_w)
        if tag == "g" or tag == "svg":
            for child in el:
                walk(child, m, fill, stroke, sw, alpha, depth)
            return
        if tag == "use" and depth < 8:
            href = (el.get("href") or
                    el.get("{http://www.w3.org/1999/xlink}href") or "")
            if href.startswith("#"):
                target = _find_by_id(root, href[1:])
                if target is not None:
                    stats["use"] += 1
                    dx = float(el.get("x", 0) or 0)
                    dy = float(el.get("y", 0) or 0)
                    um = mul(m, (1, 0, 0, 1, dx, dy))
                    walk(target, um, fill, stroke, sw, alpha, depth + 1)
            return
        if tag == "text":
            stats["text"] += 1
            return
        d = shape_to_d(tag, el)
        if not d:
            for child in el:
                walk(child, m, fill, stroke, sw, alpha, depth)
            return
        fill_alpha = alpha * float(sm.get("fill-opacity", 1) or 1)
        stroke_alpha = alpha * float(sm.get("stroke-opacity", 1) or 1)
        rule = sm.get("fill-rule", "nonzero")
        cap = sm.get("stroke-linecap", "butt")
        join = sm.get("stroke-linejoin", "miter")
        subs = flatten_path(d)
        segs, pts = [], []
        for sub in subs:
            for seg in sub:
                if seg[0] == "M":
                    x, y = apply(m, seg[1], seg[2])
                    segs.append(["M", x, y])
                    pts.append((x, y))
                elif seg[0] == "L":
                    x, y = apply(m, seg[1], seg[2])
                    segs.append(["L", x, y])
                    pts.append((x, y))
                else:
                    p1 = apply(m, seg[1], seg[2])
                    p2 = apply(m, seg[3], seg[4])
                    p3 = apply(m, seg[5], seg[6])
                    segs.append(["C", p1[0], p1[1], p2[0], p2[1], p3[0], p3[1]])
                    pts.extend((p1, p2, p3))
        if not segs:
            return
        paths.append({
            "segs": segs,
            "pts": pts,
            "fill": fill if fill is not None and fill_alpha > 0 else None,
            "fill_alpha": fill_alpha,
            "rule": rule,
            "stroke": stroke if stroke is not None and stroke_alpha > 0 else None,
            "stroke_w": sw,
            "stroke_alpha": stroke_alpha,
            "cap": cap,
            "join": join,
        })

    walk(root, IDENT, None, None, 1.0, 1.0)
    if not paths:
        raise ValueError("no drawable paths")
    if warnings is not None and stats["text"]:
        warnings.append("%s: %d <text> node(s) skipped (no font outlines)"
                        % (svg_path, stats["text"]))

    # ---- normalise the viewport to the content bbox (post-transform) ---------
    xs = [p[0] for path in paths for p in path["pts"]]
    ys = [p[1] for path in paths for p in path["pts"]]
    minx, maxx = min(xs), max(xs)
    miny, maxy = min(ys), max(ys)
    bw = max(maxx - minx, 1e-3)
    bh = max(maxy - miny, 1e-3)
    max_stroke = max([p["stroke_w"] for p in paths if p["stroke"]] or [0.0])
    pad = max(bw, bh) * 0.03 + max_stroke
    out_w = bw + 2 * pad
    out_h = bh + 2 * pad
    off_x = -minx + pad
    off_y = -miny + pad

    w_dp = dp if out_w >= out_h else round(dp * out_w / out_h, 1)
    h_dp = dp if out_h >= out_w else round(dp * out_h / out_w, 1)
    w_dp = max(w_dp, 4.0)
    h_dp = max(h_dp, 4.0)

    def fmt_seg(seg):
        if seg[0] == "M":
            return "M%s %s" % (fmt(seg[1] + off_x), fmt(seg[2] + off_y))
        if seg[0] == "L":
            return "L%s %s" % (fmt(seg[1] + off_x), fmt(seg[2] + off_y))
        vals = (seg[1] + off_x, seg[2] + off_y, seg[3] + off_x, seg[4] + off_y,
                seg[5] + off_x, seg[6] + off_y)
        return "C%s %s %s %s %s %s" % tuple(fmt(v) for v in vals)

    lines = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"']
    if source_comment:
        lines.insert(0, "<!-- %s -->" % source_comment)
    lines.append('    android:width="%sdp" android:height="%sdp"'
                 % (fmt(w_dp), fmt(h_dp)))
    lines.append('    android:viewportWidth="%s" android:viewportHeight="%s"'
                 % (fmt(out_w), fmt(out_h)))
    lines.append('    android:autoMirrored="false">')
    for p in paths:
        d_text = "".join(fmt_seg(seg) for seg in p["segs"])
        lines.append('    <path android:pathData="%s"' % d_text.replace('"', "'"))
        if p["fill"]:
            lines.append('        android:fillColor="%s"' % p["fill"])
            if p["fill_alpha"] < 0.999:
                lines.append('        android:fillAlpha="%s"' % fmt(p["fill_alpha"]))
            if p["rule"] == "evenodd":
                lines.append('        android:fillType="evenOdd"')
        else:
            lines.append('        android:fillColor="#00000000"')
        if p["stroke"]:
            lines.append('        android:strokeColor="%s"' % p["stroke"])
            lines.append('        android:strokeWidth="%s"' % fmt(p["stroke_w"]))
            if p["stroke_alpha"] < 0.999:
                lines.append('        android:strokeAlpha="%s"' % fmt(p["stroke_alpha"]))
            if p["cap"] != "butt":
                lines.append('        android:strokeLineCap="%s"' % p["cap"])
            if p["join"] != "miter":
                lines.append('        android:strokeLineJoin="%s"' % p["join"])
        lines.append("    />")
    lines.append("</vector>")
    with open(out_path, "w") as fh:
        fh.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    src, dst = sys.argv[1], sys.argv[2]
    white = "--white" in sys.argv
    warns = []
    convert(src, dst, force_white=white, warnings=warns)
    for w in warns:
        print("warn:", w, file=sys.stderr)
    print("ok", dst)
