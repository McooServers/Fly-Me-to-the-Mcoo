#!/usr/bin/env python3
"""Rebuilds the three Phase-6 ground packs with the P6-4 fixes.

The user-owned source packs live in ``载具包/`` (git-ignored). This tool reads them, replaces the
model/texture payload with the freshly prepared files, patches the seat/camera/sound fields and
writes the new archives to an output directory (optionally installing them).

Usage:
    python tools/rebuild_ground_packs.py --source-dir 载具包 \
        --work-dir build/ground-pack-work --audio-dir build/ground-pack-work/audio \
        --out-dir build/ground-pack-out [--install-dir 载具包] [--run-packs-dir <dir>]
"""

from __future__ import annotations

import argparse
import json
import shutil
import zipfile
from pathlib import Path

PACKS = [
    {
        "archive": "福特野马65.zip",
        "output": "福特野马65.zip",
        "model_dir": "mustang",
        "model": "mustang_65.bbmodel",
        "prefix": "mustang",
        "seat_y": 0.25,
        "eye_height": 1.58,
        "thirds": None,
    },
    {
        "archive": "福特野马65改装.zip",
        "output": "福特野马65赛道版.zip",
        "model_dir": "mustang_race",
        "model": "mustang_65_race.bbmodel",
        "prefix": "mustang_race",
        "seat_y": 0.19,
        "eye_height": 1.52,
        "thirds": {
            "zh": "福特野马 65 赛道版",
            "en": "Ford Mustang '65 Track",
            "zh_description": "宽体套件、前铲与尾翼齐全的赛道版野马，极速 36 m/s，仅适合平地竞速。",
            "en_description": "Widebody track Mustang with splitter and wing, 36 m/s top speed, flat ground only.",
        },
    },
    {
        "archive": "侏罗纪公园吉普.zip",
        "output": "侏罗纪公园吉普.zip",
        "model_dir": "jeep",
        "model": "jurassic_park_jeep.bbmodel",
        "prefix": "jeep",
        "seat_y": 0.72,
        "eye_height": 1.88,
        "thirds": None,
    },
]


def sound_section(prefix: str) -> dict:
    bands = []
    for name, centre, width, pitch_min, pitch_max, volume in (
            ("idle", 0.18, 0.30, 0.92, 1.02, 0.42),
            ("low", 0.45, 0.30, 0.98, 1.08, 0.46),
            ("mid", 0.70, 0.28, 1.02, 1.14, 0.50),
            ("high", 0.92, 0.24, 1.06, 1.18, 0.52)):
        bands.append({
            "center": centre,
            "width": width,
            "exterior": f"{prefix}_{name}",
            "pitch_min": pitch_min,
            "pitch_max": pitch_max,
            "volume": volume,
        })
    return {
        "volume": 0.55,
        "pitch": 1.0,
        "loop_profile": {
            "start_key": f"{prefix}_start",
            "bands": bands,
            "max_distance": 96.0,
            "interior_mix": 0.75,
            "exterior_mix": 1.0,
        },
        "assets": [
            {"key": f"{prefix}_{name}", "file": f"sounds/{prefix}_{name}.ogg"}
            for name in ("start", "idle", "low", "mid", "high")
        ],
    }


def read_zip(path: Path) -> dict[str, bytes]:
    with zipfile.ZipFile(path) as archive:
        return {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}


def write_zip(path: Path, entries: dict[str, bytes]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for name, data in entries.items():
            archive.writestr(name, data)


def patch_definition(definition: dict, pack: dict) -> None:
    definition["passengerPositions"][0][0]["y"] = pack["seat_y"]
    camera = definition.setdefault("camera", {}).setdefault("first_person", {})
    # seat_y already lifts the rider (and therefore the camera) by the requested amount. Adding
    # the same delta a second time here would put the eyes above the roof, so the extra offset
    # stays zero and eye_height is raised to the hitbox ceiling instead.
    camera["y"] = 0.0
    camera["eye_height"] = pack["eye_height"]
    definition["sound"] = sound_section(pack["prefix"])
    if pack["thirds"]:
        display = definition.setdefault("display", {})
        display["name"] = f"{pack['thirds']['en']} / {pack['thirds']['zh']}"
        display["description"] = pack["thirds"]["zh_description"]


def patch_lang(entries: dict[str, bytes], pack: dict) -> None:
    if not pack["thirds"]:
        return
    for name, key in (("lang/zh_cn.json", "zh"), ("lang/en_us.json", "en")):
        data = json.loads(entries[name].decode("utf-8"))
        for field, value in list(data.items()):
            if field.endswith(".name"):
                data[field] = pack["thirds"][key]
            elif field.endswith(".description"):
                data[field] = pack["thirds"][f"{key}_description"]
        entries[name] = json.dumps(data, ensure_ascii=False, indent=2).encode("utf-8")


def patch_manifest(entries: dict[str, bytes], pack: dict) -> None:
    manifest = json.loads(entries["manifest.json"].decode("utf-8"))
    if pack["thirds"]:
        manifest["name"] = f"{pack['thirds']['en']} / {pack['thirds']['zh']}"
        manifest["description"] = pack["thirds"]["zh_description"]
        manifest["credits"] = (f"{pack['thirds']['en']} / {pack['thirds']['zh']} "
                               "source model: ford-mustang-65-69-modified.bbmodel")
    entries["manifest.json"] = json.dumps(manifest, ensure_ascii=False, indent=2).encode("utf-8")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--work-dir", type=Path, required=True)
    parser.add_argument("--audio-dir", type=Path, required=True)
    parser.add_argument("--out-dir", type=Path, required=True)
    parser.add_argument("--install-dir", type=Path, default=None)
    parser.add_argument("--run-packs-dir", type=Path, default=None)
    args = parser.parse_args(argv)

    for pack in PACKS:
        source = args.source_dir / pack["archive"]
        if not source.is_file():
            raise SystemExit(f"missing source pack: {source}")
        entries = read_zip(source)
        model_dir = args.work_dir / pack["model_dir"]
        model_name = next(name for name in entries if name.startswith("models/"))
        entries[model_name] = (model_dir / pack["model"]).read_bytes()
        for texture in (model_dir / "textures").glob("*.png"):
            entries[f"textures/{texture.name}"] = texture.read_bytes()
        for ogg in (args.audio_dir / "sounds").glob(f"{pack['prefix']}_*.ogg"):
            entries[f"sounds/{ogg.name}"] = ogg.read_bytes()

        definition = json.loads(entries["vehicle.jsonc"].decode("utf-8"))
        patch_definition(definition, pack)
        entries["vehicle.jsonc"] = json.dumps(definition, ensure_ascii=False,
                                                indent=2).encode("utf-8")
        patch_lang(entries, pack)
        patch_manifest(entries, pack)

        output = args.out_dir / pack["output"]
        write_zip(output, entries)
        print(f"built {pack['output']} ({output.stat().st_size} bytes, {len(entries)} entries)")
        if args.install_dir is not None:
            args.install_dir.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(output, args.install_dir / pack["output"])
        if args.run_packs_dir is not None:
            args.run_packs_dir.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(output, args.run_packs_dir / pack["output"])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())