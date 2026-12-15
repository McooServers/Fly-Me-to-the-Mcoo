#!/usr/bin/env python3
"""Verifies that a prepared ground model is the exact -180-degree yaw bake of its source.

For every element that survives the cleaning passes, each world-space vertex must satisfy

    prepared = (-source.x + dx, source.y + dy, -source.z + dz)

with ``dx = source_bbox.center.x``, ``dy = -source_bbox.min.y`` and ``dz = source_bbox.center.z``
(the values produced by ``--rotate-y-180`` followed by ``--ground-center``). Elements removed by
the requested cleaning passes (driver/shadow/glass) are skipped. The tolerance is 1e-4 blocks.

Usage:
    python tools/verify_ground_bbmodel_math.py --source <src.bbmodel> --prepared <out.bbmodel> \
        [--strip-groups racer2] [--strip-textures shadow] [--hide-glass-panes] \
        [--rotate-y-180] [--ground-center]
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import math
import sys
from pathlib import Path
from typing import Any, Iterable

PREPARE_TOOL = Path(__file__).with_name("prepare_ground_bbmodel.py")


def load_prepare_tool():
    spec = importlib.util.spec_from_file_location("prepare_ground_bbmodel", PREPARE_TOOL)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def world_vertices(tree: list[Any], elements: dict[str, dict[str, Any]],
                   prep) -> dict[str, list[list[float]]]:
    result: dict[str, list[list[float]]] = {}

    def walk(nodes: Iterable[Any], parent: list[list[float]]) -> None:
        for node in nodes:
            if isinstance(node, str):
                element = elements.get(node)
                if element is None:
                    continue
                origin = [float(value) / 16.0 for value in (element.get("origin") or [0, 0, 0])[:3]]
                local = prep.mat_mul(parent, prep.mat_mul(
                    prep.mat_translate(*origin),
                    prep.mat_rotate_deg(element.get("rotation") or [0, 0, 0])))
                points: list[list[float]] = []
                if element.get("type") == "cube":
                    start = [float(value) / 16.0 for value in (element.get("from") or [0, 0, 0])[:3]]
                    end = [float(value) / 16.0 for value in (element.get("to") or [0, 0, 0])[:3]]
                    for x in (start[0], end[0]):
                        for y in (start[1], end[1]):
                            for z in (start[2], end[2]):
                                points.append(list(prep.transform_point(
                                    local, (x - origin[0], y - origin[1], z - origin[2]))))
                else:
                    for raw in (element.get("vertices") or {}).values():
                        if isinstance(raw, list) and len(raw) >= 3:
                            points.append(list(prep.transform_point(local, [float(raw[0]) / 16.0,
                                                                           float(raw[1]) / 16.0,
                                                                           float(raw[2]) / 16.0])))
                result[str(element.get("uuid"))] = points
            elif isinstance(node, dict):
                origin = [float(value) / 16.0 for value in (node.get("origin") or [0, 0, 0])[:3]]
                local = prep.mat_mul(parent, prep.mat_mul(
                    prep.mat_translate(*origin),
                    prep.mat_rotate_deg(node.get("rotation") or [0, 0, 0])))
                walk(node.get("children", []), prep.mat_mul(
                    local, prep.mat_translate(-origin[0], -origin[1], -origin[2])))

    walk(tree, prep.mat_identity())
    return result


def round_points(points: Iterable[Iterable[float]]) -> list[tuple[float, float, float]]:
    return sorted((round(point[0], 6), round(point[1], 6), round(point[2], 6))
                  for point in points)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--prepared", type=Path, required=True)
    parser.add_argument("--strip-groups", default="")
    parser.add_argument("--strip-textures", default="")
    parser.add_argument("--hide-glass-panes", action="store_true")
    parser.add_argument("--rotate-y-180", action="store_true")
    parser.add_argument("--ground-center", action="store_true")
    args = parser.parse_args(argv)

    prep = load_prepare_tool()
    source = prep.read_json(args.source)
    tree = prep.normalise_outliner(source)

    groups = {name.strip().lower() for name in args.strip_groups.split(",") if name.strip()}
    if groups:
        prep.strip_driver(source, tree, groups)
        prep.prune_empty_groups(tree, prep.element_index(source["elements"]))
    patterns = {name.strip().lower() for name in args.strip_textures.split(",") if name.strip()}
    if patterns:
        prep.strip_shadow_faces(source, tree, patterns,
                                prep.element_index(source["elements"]))
        prep.prune_empty_groups(tree, prep.element_index(source["elements"]))
    if args.hide_glass_panes:
        prep.hide_glass_panes(source, tree, prep.element_index(source["elements"]))

    elements = prep.element_index(source["elements"])
    source_bbox = prep.compute_world_bbox(tree, elements)
    delta = [
        source_bbox["center"][0],
        -source_bbox["min"][1],
        source_bbox["center"][2],
    ]
    if not args.rotate_y_180:
        delta = [0.0, -source_bbox["min"][1], 0.0]

    prepared = prep.read_json(args.prepared)
    prepared_tree = prep.normalise_outliner(prepared)
    prepared_elements = prep.element_index(prepared["elements"])
    prepared_vertices = world_vertices(prepared_tree, prepared_elements, prep)

    source_vertices = world_vertices(tree, prep.element_index(source["elements"]), prep)
    checked_elements = 0
    checked_vertices = 0
    max_error = 0.0
    missing: list[str] = []
    for uuid, points in source_vertices.items():
        generated = prepared_vertices.get(uuid)
        if generated is None:
            missing.append(uuid)
            continue
        expected = [((-point[0] + delta[0]) if args.rotate_y_180 else point[0] + delta[0],
                     point[1] + delta[1],
                     (-point[2] + delta[2]) if args.rotate_y_180 else point[2] + delta[2])
                    for point in points]
        expected_sorted = round_points(expected)
        generated_sorted = round_points(generated)
        if len(expected_sorted) != len(generated_sorted):
            print(f"vertex count mismatch for {uuid}: {len(expected_sorted)} vs "
                  f"{len(generated_sorted)}", file=sys.stderr)
            return 2
        for left, right in zip(expected_sorted, generated_sorted):
            error = max(abs(left[index] - right[index]) for index in range(3))
            max_error = max(max_error, error)
        checked_elements += 1
        checked_vertices += len(expected_sorted)

    ok = max_error < 1.0e-4
    print(f"checked elements={checked_elements} vertices={checked_vertices} "
          f"removed={len(missing)} max_error={max_error:.9f} "
          f"delta={[round(value, 6) for value in delta]} ok={str(ok).lower()}")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())