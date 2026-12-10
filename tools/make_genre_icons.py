#!/usr/bin/env python3
"""Generate the14 distinct per-genre vector icons (white glyphs,48x48).

The console-logo sources (art-book / es-carbon) ship a single price-tag
`icon-genre.svg` and no per-genre set — so these clean, distinct glyphs are
authored here on the explicit instruction that every genre tile gets its own
visual (never the same icon repeated down the row). Each icon is a plain
Android vector: white fill, centred, spanning ~34-40 of the48 units.

Run: python3 tools/make_genre_icons.py
"""
import math
import os

OUT = os.path.join("app", "src", "main", "res", "drawable")

HEADER = (
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
    '    android:width="48dp" android:height="48dp"\n'
    '    android:viewportWidth="48" android:viewportHeight="48"\n'
    '    android:autoMirrored="false">\n'
    '    <!-- authored: distinct genre glyph (%s) -->\n'
)


def path(d, evenodd=False):
    rule = '\n        android:fillType="evenOdd"' if evenodd else ""
    return ('    <path android:pathData="%s"\n'
            '        android:fillColor="#FFFFFFFF"%s />\n' % (d, rule))


def poly(points):
    d = "M%.2f,%.2f" % points[0]
    for p in points[1:]:
        d += " L%.2f,%.2f" % p
    return path(d + " Z")


def disc(cx, cy, r):
    return ("M%.2f,%.2f a%.2f,%.2f 0 1,0 %.2f,0 a%.2f,%.2f 0 1,0 %.2f,0 Z"
            % (cx - r, cy, r, r, 2 * r, r, r, -2 * r))


def ring(cx, cy, r_out, r_in):
    return disc(cx, cy, r_out) + " " + disc(cx, cy, r_in)


def rect(x, y, w, h, rot=0.0, cx=None, cy=None):
    pts = [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
    if rot:
        rr = math.radians(rot)
        out = []
        for px, py in pts:
            dx, dy = px - cx, py - cy
            out.append((cx + dx * math.cos(rr) - dy * math.sin(rr),
                        cy + dx * math.sin(rr) + dy * math.cos(rr)))
        pts = out
    d = "M%.2f,%.2f" % pts[0]
    for p in pts[1:]:
        d += " L%.2f,%.2f" % p
    return d + " Z"


def star_pts(cx, cy, r_out, r_in, points, rot=0.0):
    pts = []
    for i in range(points * 2):
        r = r_out if i % 2 == 0 else r_in
        a = math.pi * i / points - math.pi / 2 + rot
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def icon(name, body):
    p = os.path.join(OUT, "logo_genre_%s.xml" % name)
    with open(p, "w") as fh:
        fh.write(HEADER % name)
        fh.write(body)
        fh.write("</vector>\n")
    print("wrote logo_genre_%s.xml" % name)


def main():
    os.makedirs(OUT, exist_ok=True)

    # action — comic impact burst
    icon("action", poly(star_pts(24, 24, 20, 8.5, 8)))

    # adventure — compass ring + needle diamond
    icon("adventure",
         path(ring(24, 24, 19, 15.5), evenodd=True) +
         poly([(24, 9.5), (28.4, 24), (24, 38.5), (19.6, 24)]))

    # platform — rising stair steps
    icon("platform",
         poly([(6, 41), (6, 33), (15, 33), (15, 25), (24, 25), (24, 17),
               (33, 17), (33, 9), (42, 9), (42, 41)]))

    # shooter — crosshair ring + four ticks + centre spark
    icon("shooter",
         path(ring(24, 24, 15, 11.5), evenodd=True) +
         path(rect(22.5, 2, 3, 7)) + path(rect(22.5, 39, 3, 7)) +
         path(rect(2, 22.5, 7, 3)) + path(rect(39, 22.5, 7, 3)) +
         poly(star_pts(24, 24, 3.6, 1.5, 4, rot=math.pi / 4)))

    # rpg — shield
    icon("rpg",
         poly([(24, 5), (41, 11.5), (41, 25), (41, 33.5), (33, 40.5),
               (24, 44), (15, 40.5), (7, 33.5), (7, 25), (7, 11.5)]))

    # fighting — crossed swords
    icon("fighting",
         path(rect(20.5, 4, 4, 32, rot=45, cx=24, cy=24)) +
         path(rect(20.5, 4, 4, 32, rot=-45, cx=24, cy=24)) +
         path(rect(13, 31, 10, 3.6, rot=45, cx=24, cy=24)) +
         path(rect(25, 31, 10, 3.6, rot=-45, cx=24, cy=24)))

    # racing — chequered flag on a pole. Pole, flag and every odd cell live in
    # ONE evenOdd path so the odd cells punch out as holes (checker pattern).
    icon("racing",
         path(rect(6.5, 5, 3.2, 38) +
              rect(9.7, 7, 32, 18) +
              "".join(rect(9.7 + c * 8, 7 + r * 6, 8, 6)
                      for r in range(3) for c in range(4) if (r + c) % 2 == 1),
              evenodd=True))

    # sports — solid ball with cross seams cut out (evenOdd)
    icon("sports",
         path(disc(24, 24, 19) + " " +
              rect(22.7, 5, 2.6, 38) + " " +
              rect(5, 22.7, 38, 2.6),
              evenodd=True))

    # strategy — chess pawn: head + collar + body + base
    icon("strategy",
         path(disc(24, 11.5, 6.5)) +
         path(rect(16.5, 19, 15, 4)) +
         poly([(19.5, 23), (28.5, 23), (33, 37), (15, 37)]) +
         path(rect(12.5, 38, 23, 5.5)))

    # simulation — gear: ring + eight teeth
    teeth = "".join(path(rect(22.2, 1.5, 3.6, 7.5, rot=i * 45, cx=24, cy=24))
                    for i in range(8))
    icon("simulation", path(ring(24, 24, 16.5, 7.5), evenodd=True) + teeth)

    # puzzle — puzzle piece with knob and socket
    icon("puzzle",
         path("M15,6 h18 a4,4 0 0 1 4,4 v7 a5.5,5.5 0 0 1 0,11 v7 "
              "a4,4 0 0 1 -4,4 h-18 a4,4 0 0 1 -4,-4 v-7 "
              "a5.5,5.5 0 0 1 0,-11 v-7 a4,4 0 0 1 4,-4 Z"))

    # horror — ghost with two eye cut-outs (evenOdd)
    icon("horror",
         path("M24,5 C13.5,5 6,13 6,23.5 V42 L11.5,36.5 L17,42 L24,36.5 "
              "L31,42 L36.5,36.5 L42,42 V23.5 C42,13 34.5,5 24,5 Z "
              "M18.6,20 a3.2,4.2 0 1,0 0.01,0 Z "
              "M29.4,20 a3.2,4.2 0 1,0 0.01,0 Z",
              evenodd=True))

    # arcade — joystick: ball + stick + flared base
    icon("arcade",
         path(disc(24, 12.5, 8.2)) +
         path(rect(22.3, 18, 3.4, 12)) +
         poly([(12.5, 43), (35.5, 43), (30.5, 30), (17.5, 30)]))

    # music — beamed eighth notes
    icon("music",
         path(rect(7.5, 12, 3.4, 26)) +
         path(rect(27.5, 8, 3.4, 26)) +
         poly([(10.9, 12), (30.9, 8), (30.9, 14.6), (10.9, 18.6)]) +
         path(disc(14.5, 39, 6.3)) +
         path(disc(34.5, 35, 6.3)))

    print("done:14 genre icons")


if __name__ == "__main__":
    main()
