#!/usr/bin/env python3
"""Generates ReNXE's original, procedurally synthesized UI sounds as Ogg Vorbis.

Every file is synthesized from scratch (sine partials with shaped envelopes) — no sample
is taken from any existing dashboard. The roles follow the Xbox 360 NXE feel (focus tick,
select, back, blade switch, guide open/close) but the tones are ReNXE's own.

Usage:  python3 tools/gen_ui_sounds.py
Output: app/src/main/res/raw/ui_*.ogg
"""

from __future__ import annotations

import pathlib

import numpy as np
import soundfile as sf

SR = 44_100
OUT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
PEAK = 0.62


def _time(seconds: float) -> np.ndarray:
    return np.arange(int(SR * seconds)) / SR


def _decay(t: np.ndarray, tau: float) -> np.ndarray:
    return np.exp(-t / tau)


def _attack(t: np.ndarray, seconds: float) -> np.ndarray:
    return np.clip(t / max(seconds, 1e-6), 0.0, 1.0)


def _tone(
    seconds: float,
    freq_start: float,
    freq_end: float | None = None,
    tau: float = 0.05,
    attack: float = 0.004,
    amp: float = 0.5,
    partials: tuple[float, ...] = (1.0, 0.35),
) -> np.ndarray:
    """A sine (optionally gliding) with harmonic partials and an exponential envelope."""
    t = _time(seconds)
    freq = freq_start if freq_end is None else np.linspace(freq_start, freq_end, t.size)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    wave = np.zeros_like(t)
    for index, weight in enumerate(partials, start=1):
        wave += weight * np.sin(phase * index)
    wave /= sum(partials)
    return amp * _attack(t, attack) * _decay(t, tau) * wave


def _chord(seconds: float, freqs: tuple[float, ...], tau: float, attack: float = 0.012, amp: float = 0.4) -> np.ndarray:
    t = _time(seconds)
    wave = np.zeros_like(t)
    for freq in freqs:
        wave += np.sin(2 * np.pi * freq * t)
    wave /= len(freqs)
    return amp * _attack(t, attack) * _decay(t, tau) * wave


def _normalize(wave: np.ndarray) -> np.ndarray:
    peak = float(np.max(np.abs(wave))) or 1.0
    softened = np.tanh(wave / peak * 1.4) / np.tanh(1.4)
    return (PEAK * softened).astype(np.float32)


SOUNDS: dict[str, np.ndarray] = {
    # Moving focus: a short, soft high tick.
    "ui_focus": _tone(0.05, 1040, tau=0.014, attack=0.002, amp=0.5, partials=(1.0, 0.25)),
    # Confirm: a two-step rising blip.
    "ui_select": np.concatenate(
        [
            _tone(0.05, 680, tau=0.02, attack=0.002, amp=0.5),
            _tone(0.09, 1020, tau=0.03, attack=0.002, amp=0.5),
        ]
    ),
    # Back: a two-step falling blip.
    "ui_back": np.concatenate(
        [
            _tone(0.05, 880, tau=0.02, attack=0.002, amp=0.45),
            _tone(0.09, 560, tau=0.035, attack=0.003, amp=0.45),
        ]
    ),
    # Channel switch: a quick mid glide, distinct from select.
    "ui_channel": _tone(0.11, 480, freq_end=820, tau=0.05, attack=0.004, amp=0.45, partials=(1.0, 0.3, 0.12)),
    # Blade open: an unfolding rise.
    "ui_blade_open": _tone(0.2, 240, freq_end=760, tau=0.12, attack=0.02, amp=0.5, partials=(1.0, 0.4, 0.15)),
    # Blade close: the same fold, reversed.
    "ui_blade_close": _tone(0.17, 760, freq_end=250, tau=0.1, attack=0.006, amp=0.45, partials=(1.0, 0.4, 0.15)),
    # Guide open: a warm rising chord.
    "ui_guide_open": _chord(0.26, (392.0, 523.3, 659.3), tau=0.11, attack=0.015, amp=0.42),
    # Guide close: the chord settles down.
    "ui_guide_close": _chord(0.2, (330.0, 392.0, 493.9), tau=0.09, attack=0.01, amp=0.38),
}


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for name, wave in SOUNDS.items():
        path = OUT / f"{name}.ogg"
        sf.write(path, _normalize(wave), SR, format="OGG", subtype="VORBIS")
        print(f"{path.name}: {path.stat().st_size} bytes")


if __name__ == "__main__":
    main()
