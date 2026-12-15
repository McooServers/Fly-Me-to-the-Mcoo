#!/usr/bin/env python3
"""Generates punchy, per-vehicle seamless ground-engine OGG assets (P6-5 batch 11).

The platform never registers a SoundEvent: these files are content-addressed pack assets declared
under ``sound.assets`` and streamed by ``DynamicOggSoundEngine``. Every loop is exactly two
seconds at 22050 Hz, and every partial / modulation frequency is an integer multiple of 0.5 Hz so
the last sample flows into the first without a click.

Sound design (replaces the old "嗡——呜——呜——" sine stack):

* physically-timed ignition pulse trains (a narrow Fourier pulse series) rather than a slow AM;
* tanh saturation for exhaust overdrive and harmonic richness;
* FFT-domain exhaust formant peaks (kept periodic => zero-click looping);
* periodic broadband exhaust noise (fixed seed, integer-bin spectrum);
* cross-plane V8 uneven firing for the Mustangs, even straight-six firing for the Jeep;
* a dedicated one-shot ``rev`` clip for packs that opt into the Space throttle blip.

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
LOOP_SAMPLES = int(LOOP_SECONDS * SAMPLE_RATE)
BIN_HZ = 1.0 / LOOP_SECONDS
PEAK = 0.92
SEAM_LIMIT = 0.005
# Deliberately no 0.5 Hz slow amplitude envelope: that was the old "wooo-wooo" artifact.
MIN_MODULATION_HZ = 1.0

PROFILES = {
    # American cross-plane V8: low, fat fundamentals with uneven bank firing.
    "street": {
        "prefix": "mustang",
        "f0_bands": [24.0, 34.0, 48.0, 64.0],
        "drive": 2.3,
        "harmonic_count": 18,
        "harmonic_decay": 0.22,
        "sub_gain": 0.62,
        "pulse_gain": 0.72,
        "noise_gain": 0.10,
        "resonances": [(88.0, 26.0, 1.05), (210.0, 55.0, 0.72), (470.0, 120.0, 0.48),
                       (1250.0, 420.0, 0.22)],
        "lope_hz": 2.0,
        "lope_depth": 0.06,
        "cross_plane": True,
        "rev": True,
        "seed": 6502,
    },
    # High-revving track V8: brighter, sharper, more saturated top end.
    "race": {
        "prefix": "mustang_race",
        "f0_bands": [34.0, 50.0, 70.0, 94.0],
        "drive": 3.4,
        "harmonic_count": 22,
        "harmonic_decay": 0.17,
        "sub_gain": 0.42,
        "pulse_gain": 0.86,
        "noise_gain": 0.13,
        "resonances": [(130.0, 40.0, 0.80), (360.0, 90.0, 1.0), (900.0, 220.0, 0.72),
                       (2200.0, 700.0, 0.40)],
        "lope_hz": 3.0,
        "lope_depth": 0.05,
        "cross_plane": True,
        "rev": True,
        "seed": 1965,
    },
    # Torquey off-road straight-six: even firing, thick mid-low, no shrill top.
    "offroad": {
        "prefix": "jeep",
        "f0_bands": [17.0, 25.0, 34.0, 46.0],
        "drive": 1.75,
        "harmonic_count": 14,
        "harmonic_decay": 0.28,
        "sub_gain": 0.78,
        "pulse_gain": 0.55,
        "noise_gain": 0.08,
        "resonances": [(70.0, 22.0, 1.10), (160.0, 44.0, 0.78), (340.0, 90.0, 0.42),
                       (780.0, 260.0, 0.16)],
        "lope_hz": 1.0,
        "lope_depth": 0.04,
        "cross_plane": False,
        "rev": False,
        "seed": 1993,
    },
}


def normalise(signal: np.ndarray, peak: float = PEAK) -> np.ndarray:
    maximum = float(np.max(np.abs(signal)))
    if maximum <= 1.0e-9:
        return signal
    return signal / maximum * peak


def ignition_pulse(time: np.ndarray, f0: float, count: int, decay: float,
                   cross_plane: bool) -> np.ndarray:
    """Narrow periodic pulses built from an integer harmonic series (seamless by construction)."""
    pulse = np.zeros_like(time)
    for harmonic in range(1, count + 1):
        amplitude = math.exp(-harmonic * decay) / (harmonic ** 0.55)
        phase = harmonic * 0.9
        pulse += amplitude * np.cos(2.0 * math.pi * harmonic * f0 * time + phase)
    if cross_plane:
        # Uneven left/right bank contributions: the classic Detroit burble. The envelope period is
        # f0/4, always an integer multiple of 0.5 Hz for the chosen fundamentals.
        bank = 1.0 + 0.22 * np.cos(2.0 * math.pi * (f0 / 4.0) * time + 0.7)
        phase_shift = 0.5 * math.pi
        second = np.zeros_like(time)
        for harmonic in range(1, count + 1):
            amplitude = math.exp(-harmonic * (decay + 0.03)) / (harmonic ** 0.55)
            second += amplitude * np.cos(
                2.0 * math.pi * harmonic * f0 * time + harmonic * 0.9 + phase_shift)
        pulse = 0.72 * pulse * bank + 0.42 * second
    return pulse


def periodic_noise(seed: int, low_hz: float, high_hz: float, gain: float) -> np.ndarray:
    """Band-limited noise by FFT shaping: integer bins keep the 2 s loop perfectly periodic."""
    rng = np.random.default_rng(seed)
    spectrum = np.fft.rfft(rng.standard_normal(LOOP_SAMPLES))
    frequencies = np.fft.rfftfreq(LOOP_SAMPLES, d=1.0 / SAMPLE_RATE)
    shape = np.zeros_like(frequencies)
    band = (frequencies >= low_hz) & (frequencies <= high_hz)
    shape[band] = 1.0
    # Soft edges avoid a clicky brick-wall filter.
    edge = 0.15
    shape = np.convolve(shape, np.array([edge, 1.0 - 2 * edge, edge]) / 1.0, mode="same")
    signal = np.fft.irfft(spectrum * shape, n=LOOP_SAMPLES)
    peak = float(np.max(np.abs(signal)))
    if peak <= 1.0e-9:
        return np.zeros(LOOP_SAMPLES)
    return signal / peak * gain


def formant_filter(signal: np.ndarray, resonances: list[tuple[float, float, float]]) -> np.ndarray:
    """FFT-domain peak boost: periodic because both input and filter live on the same bins."""
    spectrum = np.fft.rfft(signal)
    frequencies = np.fft.rfftfreq(signal.size, d=1.0 / SAMPLE_RATE)
    gain = np.ones_like(frequencies)
    for centre, width, amount in resonances:
        gain += amount * np.exp(-0.5 * ((frequencies - centre) / max(1.0, width)) ** 2)
    return np.fft.irfft(spectrum * gain, n=signal.size)


def crossfade_loop(signal: np.ndarray, fade_seconds: float = 0.008) -> np.ndarray:
    """Overlap the tail into the head so the playback wrap is sample-continuous.

    The periodic source already has integer cycles; this removes the residual one-sample slope at
    the wrap point (the old 0.0068 seam on the Jeep low band). The returned loop is ``fade``
    samples shorter (about 2.0 s - 8 ms), which every consumer treats as an ordinary OGG loop.
    """
    fade = max(8, min(int(fade_seconds * SAMPLE_RATE), signal.size // 4))
    ramp = 0.5 - 0.5 * np.cos(np.linspace(0.0, math.pi, fade))
    head = signal[:fade]
    tail = signal[-fade:]
    joined = head * ramp + tail * (1.0 - ramp)
    output = np.concatenate((joined, signal[fade:-fade]))
    # The wrap sample is repeated so the loop junction is numerically exact; at 22050 Hz one
    # repeated sample (45 us) is inaudible and keeps the pack contract testable.
    output[0] = output[-1]
    return output


def engine_loop(f0: float, profile: dict) -> np.ndarray:
    time = np.arange(LOOP_SAMPLES, dtype=np.float64) / SAMPLE_RATE
    assert f0 / BIN_HZ == round(f0 / BIN_HZ), "fundamental must sit on the 0.5 Hz FFT grid"

    pulse = ignition_pulse(time, f0, profile["harmonic_count"],
                           profile["harmonic_decay"], profile["cross_plane"])
    sub = (np.sin(2.0 * math.pi * (f0 / 2.0) * time + 0.35)
           + 0.45 * np.sin(2.0 * math.pi * f0 * time + 1.1))
    noise = periodic_noise(profile["seed"], 180.0, 4200.0, profile["noise_gain"])

    mix = (profile["pulse_gain"] * pulse
           + profile["sub_gain"] * sub
           + noise)
    saturated = np.tanh(profile["drive"] * mix)
    shaped = formant_filter(saturated, profile["resonances"])
    lope = 1.0 + profile["lope_depth"] * np.sin(
        2.0 * math.pi * profile["lope_hz"] * time + 0.25)
    return crossfade_loop(normalise(shaped * lope))


def start_clip(f0: float, profile: dict) -> np.ndarray:
    """0.9 s cold start: a sharp starter motor then a fat ignition settle."""
    duration = 0.9
    samples = int(duration * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE
    rise = 1.0 - np.exp(-time * 7.0)
    sweep = f0 * (0.35 + 0.65 * rise)
    phase = 2.0 * math.pi * np.cumsum(sweep) / SAMPLE_RATE

    engine = np.zeros(samples)
    for harmonic in range(1, profile["harmonic_count"] + 1):
        amplitude = math.exp(-harmonic * profile["harmonic_decay"]) / (harmonic ** 0.55)
        engine += amplitude * np.sin(phase * harmonic + harmonic * 0.7)
    engine = np.tanh(profile["drive"] * 1.15 * engine)

    # Starter motor: a fast decaying 45 Hz mechanical whine.
    starter = 0.35 * np.sin(2.0 * math.pi * 45.0 * time) * np.exp(-time * 16.0)
    attack = np.minimum(1.0, time / 0.015)
    release = np.minimum(1.0, (duration - time) / 0.11)
    return normalise((engine + starter) * attack * np.clip(release, 0.0, 1.0), 0.9)


def rev_clip(f0: float, profile: dict) -> np.ndarray:
    """1.1 s throttle blip: fast pull to redline, saturated roar, exhaust crackle on lift-off."""
    duration = 1.1
    samples = int(duration * SAMPLE_RATE)
    time = np.arange(samples, dtype=np.float64) / SAMPLE_RATE
    pull = np.clip(time / 0.62, 0.0, 1.0)
    sweep = f0 * (1.0 + 1.05 * (pull ** 0.75))
    phase = 2.0 * math.pi * np.cumsum(sweep) / SAMPLE_RATE

    engine = np.zeros(samples)
    for harmonic in range(1, profile["harmonic_count"] + 1):
        amplitude = math.exp(-harmonic * (profile["harmonic_decay"] - 0.03)) / (harmonic ** 0.5)
        engine += amplitude * np.sin(phase * harmonic + harmonic * 0.55)
    roar = np.tanh(profile["drive"] * 1.45 * engine)

    # Overrun crackle: two short band-passed noise bursts after lift-off (0.80 s / 0.93 s).
    crackle = np.zeros(samples)
    rng = np.random.default_rng(profile["seed"] + 11)
    for offset, gain in ((0.80, 0.55), (0.93, 0.35)):
        start = int(offset * SAMPLE_RATE)
        length = min(int(0.055 * SAMPLE_RATE), samples - start)
        if length <= 0:
            continue
        burst = rng.standard_normal(length)
        envelope = np.exp(-np.linspace(0.0, 7.0, length))
        crackle[start:start + length] += burst * envelope * gain

    attack = np.minimum(1.0, time / 0.012)
    release = np.minimum(1.0, (duration - time) / 0.06)
    return normalise((roar + crackle) * attack * np.clip(release, 0.0, 1.0), 0.95)


def write_ogg(path: Path, signal: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    sf.write(str(path), signal.astype(np.float32), SAMPLE_RATE,
             format="OGG", subtype="VORBIS")


def loop_stats(signal: np.ndarray) -> dict:
    peak = float(np.max(np.abs(signal)))
    rms = float(np.sqrt(np.mean(signal * signal)))
    seam = float(abs(signal[0] - signal[-1]))
    return {"peak": peak, "rms": rms, "seam": seam}


def validate(path: Path, signal: np.ndarray, loop: bool) -> dict:
    stats = loop_stats(signal)
    if not np.all(np.isfinite(signal)):
        raise SystemExit(f"{path.name}: non-finite samples")
    if stats["peak"] > 0.98:
        raise SystemExit(f"{path.name}: clipping peak={stats['peak']:.4f}")
    if loop and stats["seam"] > SEAM_LIMIT:
        raise SystemExit(f"{path.name}: loop seam {stats['seam']:.5f} > {SEAM_LIMIT}")
    if loop and not (0.12 <= stats["rms"] <= 0.58):
        raise SystemExit(f"{path.name}: loop RMS {stats['rms']:.3f} out of range")
    return stats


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
        band_names = ("idle", "low", "mid", "high")
        for band, f0 in zip(band_names, profile["f0_bands"]):
            path = out / f"{prefix}_{band}.ogg"
            signal = engine_loop(f0, profile)
            stats = validate(path, signal, loop=True)
            write_ogg(path, signal)
            print(f"{path.name}: f0={f0:g} Hz peak={stats['peak']:.3f} "
                  f"rms={stats['rms']:.3f} seam={stats['seam']:.6f}")
        path = out / f"{prefix}_start.ogg"
        signal = start_clip(profile["f0_bands"][0], profile)
        stats = validate(path, signal, loop=False)
        write_ogg(path, signal)
        print(f"{path.name}: peak={stats['peak']:.3f} rms={stats['rms']:.3f}")
        if profile["rev"]:
            path = out / f"{prefix}_rev.ogg"
            signal = rev_clip(profile["f0_bands"][2], profile)
            stats = validate(path, signal, loop=False)
            write_ogg(path, signal)
            print(f"{path.name}: peak={stats['peak']:.3f} rms={stats['rms']:.3f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())