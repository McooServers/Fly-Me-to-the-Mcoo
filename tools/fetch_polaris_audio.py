#!/usr/bin/env python3
"""Fetches the real, MIT-licensed engine samples used by the ground packs (P6-6 batch 12).

The samples come from Polaris-Vehicle (https://github.com/Flechazo098/Polaris-Vehicle), whose
repository LICENSE is MIT (Copyright (c) 2026 Flechazo) and whose THIRD-PARTY-NOTICES file only
covers the SparkCore/Bullet/GeckoLib code runtimes - no third-party audio terms. The OGG files
are real recorded engine loops (4.8 s, 44.1 kHz mono) split by RPM band.

This script only downloads into the (git-ignored) build work directory and validates every
file's ``OggS`` header, channel count and sample rate. It never touches the game jar or a pack
ZIP; ``generate_ground_engine_audio.py`` consumes the cache and the pack builder installs the
resulting OGGs.

Usage:
    python tools/fetch_polaris_audio.py [--cache-dir build/ground-pack-work/polaris-sounds]
                                        [--force]
"""

from __future__ import annotations

import argparse
import sys
import urllib.request
from pathlib import Path

REPO = "https://raw.githubusercontent.com/Flechazo098/Polaris-Vehicle/master"
SAMPLE_DIR = "src/main/resources/assets/polaris_vehicle/sounds/vehicle/engine"

# Street Mustang: rally car low/mid/high. Track Mustang: formula car low/mid/high.
# Jurassic Jeep: SUV low/mid/high.
SAMPLES = (
    "rally_car_low.ogg", "rally_car_mid.ogg", "rally_car_high.ogg",
    "formula_car_low.ogg", "formula_car_mid.ogg", "formula_car_high.ogg",
    "suv_low.ogg", "suv_mid.ogg", "suv_high.ogg",
)

# The one-shot idle loops are useful as a fallback / seam reference.
EXTRA_SAMPLES = ("rally_car.ogg", "formula_car.ogg", "suv.ogg")

LICENSE_URL = f"{REPO}/LICENSE"
NOTICES_URL = f"{REPO}/src/main/resources/META-INF/THIRD-PARTY-NOTICES.txt"


def fetch(url: str, target: Path, force: bool) -> None:
    if target.is_file() and target.stat().st_size > 0 and not force:
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "flymetothemcoo-build"})
    with urllib.request.urlopen(request, timeout=60) as response:
        data = response.read()
    if not data:
        raise SystemExit(f"empty download: {url}")
    target.write_bytes(data)


def ogg_header_ok(path: Path) -> bool:
    with path.open("rb") as handle:
        return handle.read(4) == b"OggS"


def probe(path: Path) -> tuple[int, int, float]:
    """Returns (channels, sample_rate, duration_seconds) using soundfile when available."""
    import soundfile as sf  # local import: keeps the download path usable without it

    info = sf.info(str(path))
    return info.channels, info.samplerate, float(info.duration)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache-dir", type=Path,
                        default=Path("build/ground-pack-work/polaris-sounds"))
    parser.add_argument("--force", action="store_true",
                        help="re-download even when a cached file exists")
    args = parser.parse_args(argv)

    cache = args.cache_dir
    fetch(LICENSE_URL, cache / "LICENSE.polaris.txt", args.force)
    fetch(NOTICES_URL, cache / "THIRD-PARTY-NOTICES.polaris.txt", args.force)

    license_text = (cache / "LICENSE.polaris.txt").read_text(encoding="utf-8", errors="replace")
    if "MIT License" not in license_text or "2026 Flechazo" not in license_text:
        raise SystemExit("Polaris LICENSE is not the expected MIT grant; refusing to use audio")
    notices = (cache / "THIRD-PARTY-NOTICES.polaris.txt").read_text(
        encoding="utf-8", errors="replace").lower()
    if ".ogg" in notices or "audio" in notices.replace("audio terms", ""):
        # The notices explicitly mention code runtimes only; a future audio claim must stop us.
        if "audio" in notices and "no third-party audio" not in notices:
            raise SystemExit("Polaris THIRD-PARTY-NOTICES may carry audio terms; "
                             "audit manually before using the samples")

    for name in SAMPLES + EXTRA_SAMPLES:
        target = cache / name
        fetch(f"{REPO}/{SAMPLE_DIR}/{name}", target, args.force)
        if not ogg_header_ok(target):
            raise SystemExit(f"{target}: missing OggS header")
        try:
            channels, rate, duration = probe(target)
        except Exception as error:  # noqa: BLE001 - surface the concrete decoder failure
            raise SystemExit(f"{target}: cannot decode ({error})") from error
        if channels != 1 or rate != 44100 or duration < 0.3:
            raise SystemExit(f"{target}: unexpected format channels={channels} "
                             f"rate={rate} duration={duration:.2f}s")
        print(f"ok {name:20s} {duration:5.2f}s {rate} Hz {channels}ch "
              f"{target.stat().st_size} bytes")
    print(f"cache={cache} license=MIT (Polaris-Vehicle, Copyright (c) 2026 Flechazo)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())