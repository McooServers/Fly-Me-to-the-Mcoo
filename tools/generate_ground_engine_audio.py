#!/usr/bin/env python3
"""Generates seamless ground-vehicle engine loops (Ogg Vorbis) for the P6 ground packs.

Dependency-light: NumPy + soundfile (libsndfile). The platform never registers a SoundEvent;
these files are pack assets declared under ``sound.assets`` and streamed by the existing
content-addressed OGG engine.

Every loop is exactly two seconds and every partial is an integer number of cycles inside that
window (base frequencies are multiples of 0.5 Hz), so the last sample flows into the first with no
click and no pulse. Four bands (idle / low / mid / high) plus a short cold-start sweep are written
for each pack.

Usage:
    python tools/generate_ground_engine_audio.py --out-dir <dir> [--pack street|race|offroad]
"""

from __future__ import annotations

import argparse
import math
from pathlib import Path

import numpy as np
import soundfile as sf

SAMPLE_RATE = 22050
LOOP_SECONDS = 2.0
PEAK = 0.42

PROFILES = {
    # Warm, settled V8 burble: low fundamentals, strong even harmonics, gentle beating.
    "street": {
        "prefix": "mustang",
        "fundamentals": [48.0, 66.0, 88.0, 116.0],
        "harmonics": [1.0, 0.55, 0.30, 0.16, 0.09, 0.05],
        "beat_depth": 0.10,
        "beat_hz": 1.0,
    },
    # Higher-revving race tune: brighter partials, faster beat, more top end.
    "race": {
        "prefix": "mustang_race",
        "fundamentals": [58.0, 82.0, 112.0, 148.0],
        "harmonics": [1.0, 0.62, 0.40, 0.22, 0.13, 0.08],
        "beat_depth": 0.13,
        "beat_hz": 2.0,
    },
    # Heavy off-road six: very low fundamentals, thick low-order harmonics, slow lope.
    "offroad": {
        "prefix": "jeep",
        "fundamentals": [34.0, 46.0, 60.0, 78.0],
        "harmonics": [1.0, 0.70, 0.34, 0.18, 0.10, 0.06],
        "beat_depth": 0.16,
        "beat_hz": 0.5,
    },
}


def engine_loop(fundamental: float, harmonics: list[float], beat_depth: float,
                beat_hz: float) -> np.ndarray:
    samples = int(LOOP_SECONDS * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE
    signal = np.zeros(samples, dtype=np.float64)
    for index, amplitude in enumerate(harmonics):
        partial = fundamental * (index + 1)
        if partial >= SAMPLE_RATE * 0.45:
            break
        # A tiny per-partial phase offset avoids an artificial "all in phase" click at t=0.
        phase = index * 0.35
        signal += amplitude * np.sin(2.0 * math.pi * partial * time + phase)
    # Slow amplitude beating gives the engine a mechanical lope without any pulse train.
    signal *= 1.0 + beat_depth * np.sin(2.0 * math.pi * beat_hz * time)
    # Second, quieter beat one octave apart keeps the tail from sounding like a test tone.
    signal *= 1.0 + beat_depth * 0.4 * np.sin(2.0 * math.pi * (beat_hz * 2.0) * time + 1.1)
    return normalise(signal)


def start_sweep(fundamental: float, harmonics: list[float]) -> np.ndarray:
    """Short cold-start: fundamental rises from 45% to 100% and settles, no loop seam needed."""
    duration = 0.9
    samples = int(duration * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE
    rise = 1.0 - np.exp(-time * 5.0)
    sweep = fundamental * (0.45 + 0.55 * rise)
    phase = 2.0 * math.pi * np.cumsum(sweep) / SAMPLE_RATE
    signal = np.zeros(samples, dtype=np.float64)
    for index, amplitude in enumerate(harmonics):
        signal += amplitude * np.sin(phase * (index + 1) + index * 0.2)
    attack = np.minimum(1.0, time / 0.04)
    release = np.minimum(1.0, (duration - time) / 0.25)
    return normalise(signal * attack * np.clip(release, 0.0, 1.0))


def normalise(signal: np.ndarray) -> np.ndarray:
    peak = float(np.max(np.abs(signal)))
    if peak <= 1.0e-9:
        return signal
    return signal / peak * PEAK


def write_ogg(path: Path, signal: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(path), signal.astype(np.float32), SAMPLE_RATE,
             format="OGG", subtype="VORBIS")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out-dir", type=Path, required=True)
    parser.add_argument("--pack", choices=sorted(PROFILES), default=None,
                        help="generate one profile (default: all three)")
    args = parser.parse_args(argv)

    selected = [args.pack] if args.pack else sorted(PROFILES)
    for name in selected:
        profile = PROFILES[name]
        prefix = profile["prefix"]
        out = args.out_dir / "sounds"
        names = ["idle", "low", "mid", "high"]
        for band, fundamental in zip(names, profile["fundamentals"]):
            write_ogg(out / f"{prefix}_{band}.ogg",
                      engine_loop(fundamental, profile["harmonics"],
                                  profile["beat_depth"], profile["beat_hz"]))
        write_ogg(out / f"{prefix}_start.ogg",
                  start_sweep(profile["fundamentals"][0], profile["harmonics"]))
        print(f"generated {name}: {prefix}_idle/low/mid/high/start.ogg")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())