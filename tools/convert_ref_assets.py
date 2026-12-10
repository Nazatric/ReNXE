#!/usr/bin/env python3
"""Convert the NPE + dashx360 reference assets into Android resources.

Sources (the two visual/audio references the app credits):
  - riquenunes/pegasus-theme-npe  (NXE wallpaper, curved-horizon stage, UI cues)
  - ZivvoZ/dashx360               (authentic Xbox 360 dashboard sounds, guide orb)

Outputs:
  - app/src/main/res/raw/nxe_*.ogg     (WAV -> OGG Vorbis via soundfile/libsndfile)
  - app/src/main/res/drawable-nodpi/nxe_bg.png   (NPE green wallpaper + curved floor)
  - app/src/main/res/drawable-nodpi/nxe_orb.png  (dashx360 Xbox guide orb)

Run: python3 tools/convert_ref_assets.py /path/to/pegasus-theme-npe /path/to/dashx360
"""
import os
import shutil
import sys

import soundfile as sf
from PIL import Image

# (source wav relative to the audio root, output resource name without extension)
NPE = "npe"
DASH = "dashx360"

SOUNDS = [
    (NPE, "assets/audio/select.wav", "nxe_select"),
    (NPE, "assets/audio/back.wav", "nxe_back"),
    (NPE, "assets/audio/focus.wav", "nxe_focus"),
    (NPE, "assets/audio/panel-unfold.wav", "nxe_unfold"),
    (NPE, "assets/audio/channel-up.wav", "nxe_channel_up"),
    (NPE, "assets/audio/channel-down.wav", "nxe_channel_down"),
    (NPE, "assets/audio/panel-left.wav", "nxe_panel_left"),
    (NPE, "assets/audio/panel-right.wav", "nxe_panel_right"),
    (DASH, "Assets/Audio/Sounds/blade-switch-1.wav", "nxe_blade1"),
    (DASH, "Assets/Audio/Sounds/blade-switch-2.wav", "nxe_blade2"),
    (DASH, "Assets/Audio/Sounds/blade-switch-3.wav", "nxe_blade3"),
    (DASH, "Assets/Audio/Sounds/hud-open.wav", "nxe_hud_open"),
    (DASH, "Assets/Audio/Sounds/hud-close.wav", "nxe_hud_close"),
    (DASH, "Assets/Audio/Sounds/guide-hover.wav", "nxe_vk_focus"),
    (DASH, "Assets/Audio/Sounds/guide-select.wav", "nxe_vk_select"),
]


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    npe, dash = sys.argv[1], sys.argv[2]
    roots = {NPE: npe, DASH: dash}
    raw = os.path.join("app", "src", "main", "res", "raw")
    nodpi = os.path.join("app", "src", "main", "res", "drawable-nodpi")
    os.makedirs(raw, exist_ok=True)
    os.makedirs(nodpi, exist_ok=True)

    for which, rel, name in SOUNDS:
        src = os.path.join(roots[which], rel)
        dst = os.path.join(raw, name + ".ogg")
        data, rate = sf.read(src, dtype="float32", always_2d=True)
        sf.write(dst, data, rate, format="OGG", subtype="VORBIS")
        print(f"sound  {name:22s} <- {rel} ({rate} Hz)")

    # NXE background: the NPE green wallpaper under its curved-horizon floor stage.
    wallpaper = Image.open(os.path.join(npe, "assets/images/wallpapers/2.png")).convert("RGBA")
    stage = Image.open(os.path.join(npe, "assets/images/stages/0003.png")).convert("RGBA")
    stage = stage.resize(wallpaper.size, Image.LANCZOS)
    bg = Image.alpha_composite(wallpaper, stage)
    bg.save(os.path.join(nodpi, "nxe_bg.png"))
    print(f"image  nxe_bg               <- wallpapers/2.png + stages/0003.png {bg.size}")

    # Guide orb: dashx360's Xbox orb, square with transparency.
    orb_src = os.path.join(dash, "Assets/Misc/SignIn/xbox-orb.png")
    orb = Image.open(orb_src).convert("RGBA")
    orb.thumbnail((512, 512), Image.LANCZOS)
    orb.save(os.path.join(nodpi, "nxe_orb.png"))
    print(f"image  nxe_orb              <- SignIn/xbox-orb.png {orb.size}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
