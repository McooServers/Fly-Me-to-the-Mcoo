#!/usr/bin/env python3
"""Builds the ground-pack engine OGGs from real Polaris-Vehicle recordings (P6-6 batch 12).

The previous batch synthesised its loops from sawtooth/pulse maths; the Space rev in particular
added noise bursts that sounded like a struggling engine. This generator is sample-based only:

* idle/low/mid/high loops are the real 4.8 s RPM-band recordings resampled to 22050 Hz;
* ``start`` is a smooth low-RPM spool-up (rate 0.72 -> 1.0, 0.75 s) with a cosine envelope;
* ``rev`` is a 1.05 s low -> mid -> high -> mid pull with a continuous rising pitch and equal
  power crossfades - no crackle, no noise bursts, no clipping.

Samples are fetched by ``tools/fetch_polaris_audio.py`` into a git-ignored cache. See
``CREDITS.txt`` in each pack for the MIT attribution.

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
PEAK = 0.86
LOOP_PEAK = 0.82
LOOP_MAX_RMS = 0.50
SEAM_LIMIT = 0.02
DEFAULT_SAMPLES_DIR = Path("build/ground-pack-work/polaris-sounds")

PROFILES = {
    # Street Mustang: real recorded rally-car V8 bands.
    "street": {
        "prefix": "mustang",
        "source": "rally_car",
        "rev": True,
        "idle_rate": 0.82,
    },
    # Track Mustang: the higher-revving formula-car bands.
    "race": {
        "prefix": "mustang_race",
        "source": "formula_car",
        "rev": True,
        "idle_rate": 0.85,
    },
    # Jurassic Jeep: the real SUV recordings, already very low and thick.
    "offroad": {
        "prefix": "jeep",
        "source": "suv",
        "rev": False,
        "idle_rate": 0.85,
    },
}


def load_sample(cache: Path, name: str) -> tuple[np.ndarray, int]:
    path = cache / f"{name}.ogg"
    if not path.is_file():
        raise SystemExit(f"missing sample {path}; run tools/fetch_polaris_audio.py first")
    data, rate = sf.read(str(path), dtype="float64")
    if data.ndim > 1:
        data = data.mean(axis=1)
    return data, rate


def smoothstep(value: np.ndarray) -> np.ndarray:
    clipped = np.clip(value, 0.0, 1.0)
    return clipped * clipped * (3.0 - 2.0 * clipped)


def resample_loop(signal: np.ndarray, in_rate: int, rate: float) -> np.ndarray:
    """Resamples a seamless loop at a constant rate without losing the wrap continuity."""
    ratio = (in_rate / SAMPLE_RATE) * max(0.25, rate)
    out_len = max(256, int(round(len(signal) / max(1.0e-6, rate) * SAMPLE_RATE / in_rate)))
    positions = (np.arange(out_len, dtype=np.float64) * ratio) % len(signal)
    source = np.concatenate((signal, signal[:1]))
    return np.interp(positions, np.arange(len(source)), source)


def crossfade_loop(signal: np.ndarray, fade_seconds: float = 0.010) -> np.ndarray:
    """Overlaps the tail into the head so the playback wrap is sample-continuous."""
    fade = max(8, min(int(fade_seconds * SAMPLE_RATE), signal.size // 4))
    ramp = 0.5 - 0.5 * np.cos(np.linspace(0.0, math.pi, fade))
    head = signal[:fade]
    tail = signal[-fade:]
    joined = head * ramp + tail * (1.0 - ramp)
    output = np.concatenate((joined, signal[fade:-fade]))
    output[0] = output[-1]
    return output


def normalise(signal: np.ndarray, peak: float = PEAK) -> np.ndarray:
    maximum = float(np.max(np.abs(signal)))
    if maximum <= 1.0e-9:
        return signal
    return signal / maximum * peak


def level_loop(signal: np.ndarray) -> np.ndarray:
    """Peak-normalises a loop and caps its RMS so heavily compressed recordings stay balanced."""
    output = normalise(signal, LOOP_PEAK)
    rms = float(np.sqrt(np.mean(output * output)))
    if rms > LOOP_MAX_RMS:
        output = output * (LOOP_MAX_RMS / rms)
    return output


def variable_rate(signal: np.ndarray, in_rate: int,
                  rate: np.ndarray) -> np.ndarray:
    """Plays a loop with a per-sample playback rate (pitch follows speed)."""
    step = rate * (in_rate / SAMPLE_RATE)
    positions = np.cumsum(step)
    positions -= positions[0]
    positions %= len(signal)
    source = np.concatenate((signal, signal[:1]))
    return np.interp(positions, np.arange(len(source)), source)


def start_clip(low: np.ndarray, in_rate: int) -> np.ndarray:
    """0.75 s cold start: a smooth low-RPM spool-up from the real low band, no crackle."""
    duration = 0.75
    samples = int(duration * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE
    ramp = smoothstep(time / duration)
    rate = 0.72 + 0.28 * ramp
    engine = variable_rate(low, in_rate, rate)
    attack = smoothstep(time / 0.10)
    release = smoothstep((duration - time) / 0.07)
    return normalise(engine * attack * release, 0.86)


def rev_clip(low: np.ndarray, mid: np.ndarray, high: np.ndarray,
             in_rate: int) -> np.ndarray:
    """1.05 s throttle pull: low -> mid -> high -> mid with a smooth pitch arc."""
    duration = 1.05
    samples = int(duration * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE

    pull = smoothstep(time / 0.72)
    fall = smoothstep((time - 0.72) / 0.33)
    rate = 1.0 + 0.55 * pull - 0.35 * fall

    rise = smoothstep((time - 0.04) / 0.36)
    settle = smoothstep((time - 0.86) / 0.19)
    w_low = np.clip(1.0 - rise, 0.0, 1.0)
    w_high = np.clip(rise - settle, 0.0, 1.0)
    w_mid = np.clip(1.0 - w_low - w_high, 0.0, 1.0)
    # Equal-power law keeps the crossfade loudness flat.
    w_low = np.sqrt(w_low)
    w_mid = np.sqrt(w_mid)
    w_high = np.sqrt(w_high)

    layers = (w_low * variable_rate(low, in_rate, rate * 0.94)
              + w_mid * variable_rate(mid, in_rate, rate)
              + w_high * variable_rate(high, in_rate, rate * 1.06))
    attack = smoothstep(time / 0.015)
    release = smoothstep((duration - time) / 0.08)
    return normalise(layers * attack * release, 0.86)


def write_ogg(path: Path, signal: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(path), signal.astype(np.float32), SAMPLE_RATE,
             format="OGG", subtype="VORBIS")


def stats(signal: np.ndarray) -> dict:
    peak = float(np.max(np.abs(signal)))
    rms = float(np.sqrt(np.mean(signal * signal)))
    seam = float(abs(signal[0] - signal[-1]))
    return {"peak": peak, "rms": rms, "seam": seam, "dc": float(np.mean(signal))}


def validate(path: Path, signal: np.ndarray, loop: bool) -> dict:
    values = stats(signal)
    if not np.all(np.isfinite(signal)):
        raise SystemExit(f"{path.name}: non-finite samples")
    if values["peak"] > PEAK + 1.0e-6:
        raise SystemExit(f"{path.name}: clipping peak={values['peak']:.4f}")
    if values["peak"] < 0.55:
        raise SystemExit(f"{path.name}: unexpectedly quiet peak={values['peak']:.4f}")
    if abs(values["dc"]) > 0.02:
        raise SystemExit(f"{path.name}: DC offset {values['dc']:.4f}")
    if loop and values["seam"] > SEAM_LIMIT:
        raise SystemExit(f"{path.name}: loop seam {values['seam']:.5f} > {SEAM_LIMIT}")
    if loop and not (0.08 <= values["rms"] <= 0.75):
        raise SystemExit(f"{path.name}: loop RMS {values['rms']:.3f} out of range")
    if not loop and len(signal) / SAMPLE_RATE < 0.5:
        raise SystemExit(f"{path.name}: one-shot is shorter than 0.5 s")
    with path.open("rb") as handle:
        if handle.read(4) != b"OggS":
            raise SystemExit(f"{path.name}: missing OggS header")
    info = sf.info(str(path))
    if info.samplerate != SAMPLE_RATE:
        raise SystemExit(f"{path.name}: wrote {info.samplerate} Hz, expected {SAMPLE_RATE}")
    return values


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out-dir", type=Path, required=True)
    parser.add_argument("--samples-dir", type=Path, default=DEFAULT_SAMPLES_DIR)
    parser.add_argument("--pack", choices=sorted(PROFILES), default=None,
                        help="generate one profile (default: all three)")
    args = parser.parse_args(argv)

    selected = [args.pack] if args.pack else sorted(PROFILES)
    out = args.out_dir / "sounds"
    for name in selected:
        profile = PROFILES[name]
        source = profile["source"]
        prefix = profile["prefix"]
        low, in_rate = load_sample(args.samples_dir, f"{source}_low")
        mid, _ = load_sample(args.samples_dir, f"{source}_mid")
        high, _ = load_sample(args.samples_dir, f"{source}_high")

        idle_rate = profile["idle_rate"]
        bands = {
            "idle": level_loop(resample_loop(low, in_rate, idle_rate)),
            "low": level_loop(resample_loop(low, in_rate, 1.0)),
            "mid": level_loop(resample_loop(mid, in_rate, 1.0)),
            "high": level_loop(resample_loop(high, in_rate, 1.0)),
        }
        for band, signal in bands.items():
            path = out / f"{prefix}_{band}.ogg"
            signal = crossfade_loop(signal)
            write_ogg(path, signal)
            values = validate(path, signal, loop=True)
            print(f"{path.name}: loop {len(signal) / SAMPLE_RATE:4.2f}s "
                  f"peak={values['peak']:.3f} rms={values['rms']:.3f} "
                  f"seam={values['seam']:.6f}")

        path = out / f"{prefix}_start.ogg"
        signal = start_clip(low, in_rate)
        write_ogg(path, signal)
        values = validate(path, signal, loop=False)
        print(f"{path.name}: peak={values['peak']:.3f} rms={values['rms']:.3f}")

        if profile["rev"]:
            path = out / f"{prefix}_rev.ogg"
            signal = rev_clip(low, mid, high, in_rate)
            write_ogg(path, signal)
            values = validate(path, signal, loop=False)
            print(f"{path.name}: peak={values['peak']:.3f} rms={values['rms']:.3f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())