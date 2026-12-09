#!/usr/bin/env python3
"""Convert joecons97/Nostalgic-Xenia-Dashboard assets into Android resources.

Source (1:1 port, MIT-style fan project assets):
  - PNG/JPG images  -> app/src/main/res/drawable-nodpi/nxe_*.png (aapt2-safe names)
  - WAV sounds      -> app/src/main/res/raw/nxe_*.ogg  (soundfile/libsndfile)
  - NXD.ttf         -> app/src/main/res/font/nxd.ttf

Run: python3 tools/convert_nxe_assets.py /path/to/Nostalgic-Xenia-Dashboard
"""
import os
import re
import shutil
import sys

from PIL import Image

# (relative source path under Assets/, output resource name without extension)
IMAGES = [
    ("Images/Backgrounds/2.png", "nxe_bg"),
    ("Images/Stages/0003.png", "nxe_stage"),
    ("Images/Tiles/Tile.png", "nxe_tile_face"),
    ("Images/Tiles/tile_alt.png", "nxe_tile_alt"),
    ("Images/Tiles/PanelShadow.png", "nxe_tile_shadow"),
    ("Images/CenterMenu/Blade_dark.png", "nxe_blade_dark"),
    ("Images/CenterMenu/Blade_grey.png", "nxe_blade_grey"),
    ("Images/Panels/BackgroundPanel.png", "nxe_panel_bg"),
    ("Images/Icons/NXE_Logo.png", "nxe_logo"),
    ("Images/Icons/SphereHighlight.png", "nxe_sphere_highlight"),
    ("Images/Icons/ico_96x_Game.png", "nxe_ico_game"),
    ("Images/Icons/ico_96x_HD.png", "nxe_ico_hd"),
    ("Images/Icons/ico_96x_PC.png", "nxe_ico_pc"),
    ("Images/Icons/icon_disc.png", "nxe_icon_disc"),
    ("Images/Icons/icon_gamelib.png", "nxe_icon_gamelib"),
    ("Images/Icons/icon_settings.png", "nxe_icon_settings"),
    ("Images/Icons/Base/Disc.png", "nxe_disc"),
    ("Images/Buttons/Legend_A.png", "nxe_legend_a"),
    ("Images/Buttons/Legend_B.png", "nxe_legend_b"),
    ("Images/Buttons/Legend_X.png", "nxe_legend_x"),
    ("Images/Buttons/Legend_Y.png", "nxe_legend_y"),
    ("Images/Buttons/Legend_Highlight.png", "nxe_legend_highlight"),
    ("Images/Buttons/DiscIcon.png", "nxe_btn_disc"),
    ("Images/Buttons/InstallIcon.png", "nxe_btn_install"),
    ("Images/Buttons/btn_32x_Play.png", "nxe_ctl_play"),
    ("Images/Buttons/btn_32x_Pause.png", "nxe_ctl_pause"),
    ("Images/Buttons/btn_32x_Stop.png", "nxe_ctl_stop"),
    ("Images/Buttons/btn_32x_Next.png", "nxe_ctl_next"),
    ("Images/Buttons/btn_32x_Last.png", "nxe_ctl_last"),
    ("Images/Buttons/btn_32x_Volume.png", "nxe_ctl_volume"),
    ("Images/Buttons/progress.png", "nxe_progress"),
    ("Images/Buttons/progress1.png", "nxe_progress1"),
    ("Images/Buttons/community_BG.png", "nxe_community_bg"),
    ("Images/Buttons/community_BG_Empty.png", "nxe_community_bg_empty"),
    ("Images/Buttons/community_BG_Transparent.png", "nxe_community_bg_trans"),
    ("Images/Buttons/community_BGP_Disabled.png", "nxe_community_bg_dis"),
    ("Images/Buttons/music_BG.png", "nxe_music_bg"),
    ("Images/Buttons/kbrd_2.png", "nxe_kbrd"),
    ("Images/Buttons/ico_32x_shuffle.png", "nxe_shuffle"),
    ("Images/Common/blacksquare.png", "nxe_blacksquare"),
    ("Images/maxresdefault.jpg", "nxe_boot"),
]

# (relative WAV source, raw resource name)
SOUNDS = [
    ("Audio/select.wav", "nxe_select"),
    ("Audio/back.wav", "nxe_back"),
    ("Audio/focus.wav", "nxe_focus"),
    ("Audio/panel-unfold.wav", "nxe_unfold"),
    ("Audio/BladeSwitch_1.wav", "nxe_blade1"),
    ("Audio/BladeSwitch_2.wav", "nxe_blade2"),
    ("Audio/BladeSwitch_3.wav", "nxe_blade3"),
    ("Audio/snd_channelup.wav", "nxe_channel_up"),
    ("Audio/snd_channeldown.wav", "nxe_channel_down"),
    ("Audio/snd_panelleft.wav", "nxe_panel_left"),
    ("Audio/snd_panelright.wav", "nxe_panel_right"),
    ("Audio/HUD_open.wav", "nxe_hud_open"),
    ("Audio/HUD_close.wav", "nxe_hud_close"),
    ("Audio/vk_Focus.wav", "nxe_vk_focus"),
    ("Audio/vk_Select.wav", "nxe_vk_select"),
]

NAME_RE = re.compile(r"^[a-z0-9_]+$")


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    src_root = os.path.abspath(sys.argv[1])
    repo = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    drawable = os.path.join(repo, "app/src/main/res/drawable-nodpi")
    raw = os.path.join(repo, "app/src/main/res/raw")
    font = os.path.join(repo, "app/src/main/res/font")
    for d in (drawable, raw, font):
        os.makedirs(d, exist_ok=True)

    for rel, name in IMAGES:
        assert NAME_RE.match(name), name
        path = os.path.join(src_root, "Assets", rel)
        with Image.open(path) as im:
            # keep alpha; re-save as PNG (or JPG for the boot photo)
            if name == "nxe_boot":
                out = os.path.join(drawable, name + ".jpg")
                im.convert("RGB").save(out, "JPEG", quality=90)
            else:
                out = os.path.join(drawable, name + ".png")
                if im.mode == "P":
                    im = im.convert("RGBA")
                im.save(out, "PNG", optimize=True)
        print("img", name, os.path.getsize(out))

    import soundfile as sf

    for rel, name in SOUNDS:
        assert NAME_RE.match(name), name
        path = os.path.join(src_root, "Assets", rel)
        data, samplerate = sf.read(path, dtype="float32")
        out = os.path.join(raw, name + ".ogg")
        sf.write(out, data, samplerate, format="OGG", subtype="VORBIS")
        print("sfx", name, os.path.getsize(out))

    ttf = os.path.join(src_root, "Assets/Resources/NXD.ttf")
    shutil.copyfile(ttf, os.path.join(font, "nxd.ttf"))
    print("font nxd", os.path.getsize(os.path.join(font, "nxd.ttf")))
    return 0


if __name__ == "__main__":
    sys.exit(main())
