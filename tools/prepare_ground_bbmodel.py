#!/usr/bin/env python3
"""Prepare a Blockbench ground-vehicle model for the Fly Me to the Mcoo platform.

The tool is intentionally dependency-free (Python 3 standard library only) and never writes to
its input file. It can:

* read both legacy 4.x embedded outliners and Blockbench 5.0 split ``groups``/``outliner`` files;
* optionally downgrade a 5.0 model to a 4.10 embedded outliner;
* export embedded base64 PNG textures to ``<out-dir>/textures`` and strip the huge data URIs;
* remove driver/racer bone subtrees, their elements, animator tracks and orphaned textures while
  remapping every remaining face texture index;
* remove empty groups and optional shadow faces;
* bake a 180-degree nose correction or emit the recommended ``model.yaw_offset``;
* centre the wheel contact plane on ``y=0`` and the horizontal wheel footprint on ``x=z=0``;
* bind four wheels, a steering wheel and doors/hood/trunk to the platform's real-time variables;
* write ``report.json`` plus a ``vehicle.fragment.json`` snippet with suggested pack fields.

Usage:
    python tools/prepare_ground_bbmodel.py <input.bbmodel> --out-dir <dir> [options]

The input file is treated as read-only. The default output is ``<stem>.prepared.bbmodel``; when
``--downgrade-410`` is used it is ``<stem>.prepared-410.bbmodel``.
"""

from __future__ import annotations

import argparse
import base64
import copy
import hashlib
import json
import math
import re
import sys
import uuid
from pathlib import Path
from typing import Any, Iterable

DEFAULT_DRIVER_GROUPS = "racer,racer2,driver"
PLATFORM_MAX_ELEMENTS = 512
PLATFORM_MAX_FACES = 3000
PLATFORM_MAX_BONES = 256
PLATFORM_MAX_TEXTURE_DIMENSION = 4096
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
DEG_TO_RAD = math.pi / 180.0


# ---------------------------------------------------------------------------
# Generic JSON / matrix helpers
# ---------------------------------------------------------------------------


def read_json(path: Path) -> dict[str, Any]:
    with path.open("r", encoding="utf-8-sig") as handle:
        data = json.load(handle)
    if not isinstance(data, dict):
        raise ValueError("bbmodel root must be a JSON object")
    return data


def write_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(data, handle, ensure_ascii=False, indent=2)
        handle.write("\n")


def write_json_compact(path: Path, data: Any) -> None:
    """Blockbench files stay minified so removing embedded PNGs actually shrinks the archive."""
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(data, handle, ensure_ascii=False, separators=(",", ":"))
        handle.write("\n")


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def parse_version(value: str) -> tuple[int, int]:
    parts = str(value).strip().split(".")
    if len(parts) < 2:
        raise ValueError(f"invalid format_version: {value!r}")
    try:
        return int(parts[0]), int(parts[1])
    except ValueError as error:
        raise ValueError(f"invalid format_version: {value!r}") from error


def mat_identity() -> list[list[float]]:
    return [[1.0, 0.0, 0.0, 0.0], [0.0, 1.0, 0.0, 0.0],
            [0.0, 0.0, 1.0, 0.0], [0.0, 0.0, 0.0, 1.0]]


def mat_mul(left: list[list[float]], right: list[list[float]]) -> list[list[float]]:
    result = [[0.0] * 4 for _ in range(4)]
    for row in range(4):
        for column in range(4):
            result[row][column] = sum(left[row][k] * right[k][column] for k in range(4))
    return result


def mat_translate(x: float, y: float, z: float) -> list[list[float]]:
    matrix = mat_identity()
    matrix[0][3] = x
    matrix[1][3] = y
    matrix[2][3] = z
    return matrix


def mat_rotate_deg(rotation: Iterable[float]) -> list[list[float]]:
    """Blockbench/JOML convention: R = Rz * Ry * Rx with XYZ Euler input."""
    values = list(rotation) + [0.0, 0.0, 0.0]
    rx, ry, rz = (float(values[0]) * DEG_TO_RAD, float(values[1]) * DEG_TO_RAD,
                  float(values[2]) * DEG_TO_RAD)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    rot_x = [[1.0, 0.0, 0.0, 0.0], [0.0, cx, -sx, 0.0], [0.0, sx, cx, 0.0], [0.0, 0.0, 0.0, 1.0]]
    rot_y = [[cy, 0.0, sy, 0.0], [0.0, 1.0, 0.0, 0.0], [-sy, 0.0, cy, 0.0], [0.0, 0.0, 0.0, 1.0]]
    rot_z = [[cz, -sz, 0.0, 0.0], [sz, cz, 0.0, 0.0], [0.0, 0.0, 1.0, 0.0], [0.0, 0.0, 0.0, 1.0]]
    return mat_mul(rot_z, mat_mul(rot_y, rot_x))


def as_xyz(point: Iterable[float]) -> tuple[float, float, float]:
    values = [float(value) for value in list(point)[:3]]
    while len(values) < 3:
        values.append(0.0)
    return values[0], values[1], values[2]


def transform_point(matrix: list[list[float]], point: Iterable[float]) -> tuple[float, float, float]:
    x, y, z = as_xyz(point)
    values = [x, y, z, 1.0]
    return tuple(sum(matrix[row][column] * values[column] for column in range(4))
                 for row in range(3))  # type: ignore[return-value]


def vector_add(left: Iterable[float], right: Iterable[float]) -> list[float]:
    return [a + b for a, b in zip(left, right)]


def rotate_y180_point(point: Iterable[float]) -> list[float]:
    x, y, z = as_xyz(point)
    return [-x, y, -z]


def rotate_y180_euler(rotation: Iterable[float]) -> list[float]:
    # Conjugating Rz(z)Ry(y)Rx(x) by Ry(180) negates the X and Z angles.
    x, y, z = as_xyz(rotation)
    return [-x, y, -z]


def format_number(value: float) -> str:
    if not math.isfinite(value):
        return "0"
    if abs(value - round(value)) < 1e-9:
        return str(int(round(value)))
    return f"{value:.6f}".rstrip("0").rstrip(".")


def try_float(value: Any) -> float | None:
    if isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        return float(value)
    if isinstance(value, str):
        try:
            return float(value.strip())
        except ValueError:
            return None
    return None


# ---------------------------------------------------------------------------
# Blockbench tree normalisation
# ---------------------------------------------------------------------------


def index_groups(model: dict[str, Any]) -> dict[str, dict[str, Any]]:
    groups: dict[str, dict[str, Any]] = {}
    for group in model.get("groups", []) or []:
        if isinstance(group, dict) and isinstance(group.get("uuid"), str):
            groups[group["uuid"]] = group
    return groups


def merge_bone_node(node: dict[str, Any], groups: dict[str, dict[str, Any]]) -> dict[str, Any]:
    """Merge a 5.0 group definition into an outliner node without touching the source file."""
    node_uuid = node.get("uuid") if isinstance(node.get("uuid"), str) else None
    definition = groups.get(node_uuid) if node_uuid else None
    merged: dict[str, Any] = {}
    if definition:
        for key, value in definition.items():
            if key != "children":
                merged[key] = copy.deepcopy(value)
    for key, value in node.items():
        if key != "children":
            merged[key] = copy.deepcopy(value)

    children = node.get("children")
    if not isinstance(children, list) and definition and isinstance(definition.get("children"), list):
        children = definition.get("children")
    merged["children"] = []
    if isinstance(children, list):
        for child in children:
            if isinstance(child, dict):
                merged["children"].append(merge_bone_node(child, groups))
            else:
                merged["children"].append(child)
    return merged


def normalise_outliner(model: dict[str, Any]) -> list[dict[str, Any]]:
    groups = index_groups(model)
    return [merge_bone_node(node, groups) if isinstance(node, dict) else node
            for node in model.get("outliner", []) or []]


def walk_bones(nodes: Iterable[Any]) -> Iterable[dict[str, Any]]:
    for node in nodes:
        if isinstance(node, dict):
            yield node
            yield from walk_bones(node.get("children", []))


def element_index(elements: Iterable[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    return {element["uuid"]: element for element in elements
            if isinstance(element, dict) and isinstance(element.get("uuid"), str)}


# ---------------------------------------------------------------------------
# Bounds / wheel positions
# ---------------------------------------------------------------------------


def element_vertices(element: dict[str, Any]) -> list[tuple[float, float, float]]:
    origin = [float(value) / 16.0 for value in (element.get("origin") or [0, 0, 0])[:3]]
    rotation = element.get("rotation") or [0, 0, 0]
    local = mat_mul(mat_translate(*origin), mat_rotate_deg(rotation))
    vertices: list[tuple[float, float, float]] = []
    if element.get("type") == "cube":
        start = [float(value) / 16.0 for value in (element.get("from") or [0, 0, 0])[:3]]
        end = [float(value) / 16.0 for value in (element.get("to") or [0, 0, 0])[:3]]
        for x in (start[0], end[0]):
            for y in (start[1], end[1]):
                for z in (start[2], end[2]):
                    vertices.append(transform_point(local, (x - origin[0], y - origin[1], z - origin[2])))
    elif element.get("type") == "mesh":
        for raw in (element.get("vertices") or {}).values():
            if isinstance(raw, list) and len(raw) >= 3:
                vertices.append(transform_point(local, [float(raw[0]) / 16.0,
                                                        float(raw[1]) / 16.0,
                                                        float(raw[2]) / 16.0]))
    return vertices


def compute_world_bbox(tree: list[Any], elements_by_uuid: dict[str, dict[str, Any]]) -> dict[str, list[float]]:
    minimum = [math.inf, math.inf, math.inf]
    maximum = [-math.inf, -math.inf, -math.inf]

    def include(point: tuple[float, float, float]) -> None:
        for index in range(3):
            minimum[index] = min(minimum[index], point[index])
            maximum[index] = max(maximum[index], point[index])

    def walk(nodes: Iterable[Any], parent: list[list[float]]) -> None:
        for node in nodes:
            if isinstance(node, str):
                element = elements_by_uuid.get(node)
                if element is None:
                    continue
                origin = [float(value) / 16.0 for value in (element.get("origin") or [0, 0, 0])[:3]]
                local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                                mat_rotate_deg(element.get("rotation") or [0, 0, 0])))
                if element.get("type") == "cube":
                    raw_origin = [float(value) for value in (element.get("origin") or [0, 0, 0])[:3]]
                    start = [float(value) for value in (element.get("from") or [0, 0, 0])[:3]]
                    end = [float(value) for value in (element.get("to") or [0, 0, 0])[:3]]
                    for x in (start[0], end[0]):
                        for y in (start[1], end[1]):
                            for z in (start[2], end[2]):
                                include(transform_point(local, (
                                    (x - raw_origin[0]) / 16.0,
                                    (y - raw_origin[1]) / 16.0,
                                    (z - raw_origin[2]) / 16.0)))
                else:
                    for raw in (element.get("vertices") or {}).values():
                        if isinstance(raw, list) and len(raw) >= 3:
                            include(transform_point(local, [float(raw[0]) / 16.0,
                                                            float(raw[1]) / 16.0,
                                                            float(raw[2]) / 16.0]))
            elif isinstance(node, dict):
                origin = [float(value) / 16.0 for value in (node.get("origin") or [0, 0, 0])[:3]]
                local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                                mat_rotate_deg(node.get("rotation") or [0, 0, 0])))
                child_matrix = mat_mul(local, mat_translate(-origin[0], -origin[1], -origin[2]))
                walk(node.get("children", []), child_matrix)

    walk(tree, mat_identity())
    if not math.isfinite(minimum[0]):
        return {"min": [0.0, 0.0, 0.0], "max": [0.0, 0.0, 0.0],
                "size": [0.0, 0.0, 0.0], "center": [0.0, 0.0, 0.0]}
    size = [maximum[index] - minimum[index] for index in range(3)]
    center = [(maximum[index] + minimum[index]) * 0.5 for index in range(3)]
    return {"min": round_list(minimum), "max": round_list(maximum),
            "size": round_list(size), "center": round_list(center)}


def round_list(values: Iterable[float]) -> list[float]:
    return [round(float(value), 4) for value in values]


def bone_world_origins(tree: list[Any]) -> dict[str, list[float]]:
    origins: dict[str, list[float]] = {}

    def walk(nodes: Iterable[Any], parent: list[list[float]]) -> None:
        for node in nodes:
            if not isinstance(node, dict):
                continue
            origin = [float(value) / 16.0 for value in (node.get("origin") or [0, 0, 0])[:3]]
            local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                            mat_rotate_deg(node.get("rotation") or [0, 0, 0])))
            origins[node.get("uuid", node.get("name", ""))] = list(transform_point(local, (0, 0, 0)))
            child_matrix = mat_mul(local, mat_translate(-origin[0], -origin[1], -origin[2]))
            walk(node.get("children", []), child_matrix)

    walk(tree, mat_identity())
    return origins


def describe_bones(tree: list[Any]) -> list[dict[str, Any]]:
    """World-space bone origins in block units, used to author ``lights`` anchors precisely.

    ``VehicleLightRenderer.onBone`` runs with the pose origin at the bone origin and treats
    ``blendableComponents[].pos`` (without a matching ``center``) as a bone-local block offset.
    Reporting each bone's world origin therefore explains exactly why a lamp anchor is
    ``worldLamp - boneOrigin``; the model scale applied by ``ProxyModelRenderer`` is deliberately
    absent because the scale happens before the BBModel renderer walks the bone graph.
    """
    rows: list[dict[str, Any]] = []

    def walk(nodes: Iterable[Any], parent: list[list[float]], parent_name: str | None) -> None:
        for node in nodes:
            if not isinstance(node, dict):
                continue
            origin_px = [float(value) for value in (node.get("origin") or [0, 0, 0])[:3]]
            origin = [value / 16.0 for value in origin_px]
            local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                            mat_rotate_deg(node.get("rotation") or [0, 0, 0])))
            world = transform_point(local, (0, 0, 0))
            rows.append({
                "name": node.get("name"),
                "uuid": node.get("uuid"),
                "parent": parent_name,
                "origin_px": round_list(origin_px),
                "world": round_list(world),
                "rotation": round_list(node.get("rotation") or [0, 0, 0]),
            })
            child_matrix = mat_mul(local, mat_translate(-origin[0], -origin[1], -origin[2]))
            walk(node.get("children", []), child_matrix, str(node.get("name", "")))

    walk(tree, mat_identity(), None)
    return rows


# ---------------------------------------------------------------------------
# Transformations
# ---------------------------------------------------------------------------


def rotate_model_y180(model: dict[str, Any], tree: list[Any], warnings: list[str]) -> None:
    for node in walk_bones(tree):
        node["origin"] = rotate_y180_point(node.get("origin") or [0, 0, 0])
        if "rotation" in node or node.get("rotation"):
            node["rotation"] = rotate_y180_euler(node.get("rotation") or [0, 0, 0])

    for element in model.get("elements", []):
        if not isinstance(element, dict):
            continue
        element["origin"] = rotate_y180_point(element.get("origin") or [0, 0, 0])
        if element.get("rotation"):
            element["rotation"] = rotate_y180_euler(element["rotation"])
        if element.get("type") == "cube":
            first = rotate_y180_point(element.get("from") or [0, 0, 0])
            second = rotate_y180_point(element.get("to") or [0, 0, 0])
            element["from"] = [min(first[index], second[index]) for index in range(3)]
            element["to"] = [max(first[index], second[index]) for index in range(3)]
            # A 180-degree yaw bake moves the -Z face to +Z and the +X face to -X: keep every
            # texture attached to the geometric side it was authored for.
            faces = element.get("faces")
            if isinstance(faces, dict):
                swap = {"north": "south", "south": "north", "east": "west", "west": "east"}
                element["faces"] = {swap.get(str(key).lower(), key): value
                                    for key, value in faces.items()}
        elif element.get("type") == "mesh":
            vertices = element.get("vertices") or {}
            if isinstance(vertices, dict):
                element["vertices"] = {
                    key: rotate_y180_point(value) if isinstance(value, list) else value
                    for key, value in vertices.items()
                }

    for animation in model.get("animations", []) or []:
        for animator in (animation.get("animators") or {}).values():
            for keyframe in animator.get("keyframes", []) or []:
                channel = str(keyframe.get("channel", "")).lower()
                if channel not in ("position", "rotation"):
                    continue
                for point in keyframe.get("data_points", []) or []:
                    if not isinstance(point, dict):
                        continue
                    for axis in ("x", "y", "z"):
                        if axis not in point:
                            continue
                        value = point[axis]
                        number = try_float(value)
                        if number is None:
                            warnings.append(
                                f"animation expression left untouched during yaw bake: "
                                f"{animation.get('name')}/{animator.get('name')}/{axis}={value!r}")
                            continue
                        if channel == "position":
                            point[axis] = format_number(-number if axis in ("x", "z") else number)
                        else:
                            point[axis] = format_number(-number if axis in ("x", "z") else number)


def ground_center_model(model: dict[str, Any], tree: list[Any]) -> dict[str, Any]:
    elements_by_uuid = element_index(model.get("elements", []))
    before = compute_world_bbox(tree, elements_by_uuid)
    if before["size"] == [0.0, 0.0, 0.0]:
        return before
    delta = [-before["center"][0], -before["min"][1], -before["center"][2]]
    delta_units = [value * 16.0 for value in delta]

    for node in walk_bones(tree):
        node["origin"] = [float(a) + b for a, b in zip(node.get("origin") or [0, 0, 0], delta_units)]
    for element in model.get("elements", []):
        if not isinstance(element, dict):
            continue
        element["origin"] = [float(a) + b for a, b in zip(element.get("origin") or [0, 0, 0], delta_units)]
        if element.get("type") == "cube":
            element["from"] = [float(a) + b for a, b in zip(element.get("from") or [0, 0, 0], delta_units)]
            element["to"] = [float(a) + b for a, b in zip(element.get("to") or [0, 0, 0], delta_units)]
        # Mesh vertices are local to their origin, so moving the origin is sufficient.
    return before


# ---------------------------------------------------------------------------
# Removal passes
# ---------------------------------------------------------------------------


def collect_subtree(node: dict[str, Any], elements_by_uuid: dict[str, dict[str, Any]],
                    removed_bones: list[str], removed_elements: set[str],
                    removed_names: set[str]) -> None:
    name = str(node.get("name", ""))
    removed_bones.append(name)
    if name:
        removed_names.add(name.lower())
    for child in node.get("children", []) or []:
        if isinstance(child, dict):
            collect_subtree(child, elements_by_uuid, removed_bones, removed_elements, removed_names)
        elif isinstance(child, str):
            removed_elements.add(child)
            element = elements_by_uuid.get(child)
            if element and element.get("name"):
                removed_names.add(str(element["name"]).lower())


def matches_any_group(name: str, patterns: set[str]) -> bool:
    lowered = name.strip().lower()
    if lowered in patterns:
        return True
    # The stock driver roots in community car packs are racer/racer2/driverN.
    return bool(re.fullmatch(r"(racer|driver)\d*", lowered)) and any(
        pattern in ("racer", "driver") or pattern.startswith("racer") for pattern in patterns)


def strip_driver(model: dict[str, Any], tree: list[Any], group_names: set[str]) -> dict[str, Any]:
    elements = model.get("elements", [])
    elements_by_uuid = element_index(elements)
    removed_bones: list[str] = []
    removed_elements: set[str] = set()
    removed_names: set[str] = set()

    def prune(nodes: Iterable[Any]) -> list[Any]:
        kept: list[Any] = []
        for node in nodes:
            if isinstance(node, dict) and matches_any_group(str(node.get("name", "")), group_names):
                collect_subtree(node, elements_by_uuid, removed_bones, removed_elements, removed_names)
                continue
            if isinstance(node, dict):
                node["children"] = prune(node.get("children", []))
            kept.append(node)
        return kept

    tree[:] = prune(tree)
    if removed_elements:
        model["elements"] = [element for element in elements
                             if not (isinstance(element, dict)
                                     and element.get("uuid") in removed_elements)]
        elements = model["elements"]
        elements_by_uuid = element_index(elements)
    removed_animator_tracks = 0
    for animation in model.get("animations", []) or []:
        animators = animation.get("animators") or {}
        for key in list(animators.keys()):
            animator = animators[key]
            if key in removed_elements or key.lower() in removed_names:
                animators.pop(key, None)
                removed_animator_tracks += 1
                continue
            if str(animator.get("name", "")).lower() in removed_names:
                animators.pop(key, None)
                removed_animator_tracks += 1
    return {
        "groups": sorted(set(removed_bones)),
        "elements": len(removed_elements),
        "animator_tracks": removed_animator_tracks,
    }


def prune_empty_groups(tree: list[Any], elements_by_uuid: dict[str, dict[str, Any]]) -> list[str]:
    removed: list[str] = []

    def prune(nodes: Iterable[Any]) -> list[Any]:
        kept: list[Any] = []
        for node in nodes:
            if not isinstance(node, dict):
                kept.append(node)
                continue
            node["children"] = prune(node.get("children", []))
            has_element = any(isinstance(child, str) and child in elements_by_uuid
                              for child in node.get("children", []))
            has_bone = any(isinstance(child, dict) for child in node.get("children", []))
            if not has_element and not has_bone:
                removed.append(str(node.get("name", "")))
                continue
            kept.append(node)
        return kept

    tree[:] = prune(tree)
    return removed


def strip_shadow_faces(model: dict[str, Any], tree: list[Any], patterns: set[str],
                       elements_by_uuid: dict[str, dict[str, Any]]) -> dict[str, Any]:
    if not patterns:
        return {"faces": 0, "elements": 0, "textures": []}
    removed_faces = 0
    removed_elements: set[str] = set()
    removed_textures: set[str] = set()
    textures = model.get("textures", [])
    for element in model.get("elements", []):
        if not isinstance(element, dict):
            continue
        faces = element.get("faces")
        if not isinstance(faces, dict):
            continue
        for face_key in list(faces.keys()):
            face = faces[face_key]
            if not isinstance(face, dict):
                continue
            texture_index = face.get("texture")
            if not isinstance(texture_index, int):
                continue
            if not (0 <= texture_index < len(textures)):
                continue
            texture_name = str(textures[texture_index].get("name", "")).lower()
            if any(pattern in texture_name for pattern in patterns):
                removed_faces += 1
                removed_textures.add(str(textures[texture_index].get("name", "")))
                if element.get("type") == "cube":
                    # BBCube requires all six face objects; a null texture makes the face
                    # degenerate and the renderer drops it.
                    face["texture"] = None
                else:
                    faces.pop(face_key, None)
        if not faces or all(not isinstance(face, dict) or face.get("texture") is None
                            for face in faces.values()):
            removed_elements.add(element.get("uuid"))

    def remove_nodes(nodes: Iterable[Any]) -> list[Any]:
        kept: list[Any] = []
        for node in nodes:
            if isinstance(node, str):
                if node not in removed_elements:
                    kept.append(node)
                continue
            if isinstance(node, dict):
                node["children"] = remove_nodes(node.get("children", []))
            kept.append(node)
        return kept

    tree[:] = remove_nodes(tree)
    if removed_elements:
        model["elements"] = [element for element in model.get("elements", [])
                             if element.get("uuid") not in removed_elements]
    return {"faces": removed_faces, "elements": len(removed_elements),
            "textures": sorted(removed_textures)}


GLASS_GROUP_PATTERNS = ("glass", "windshield", "windscreen", "window")


def hide_glass_panes(model: dict[str, Any], tree: list[Any],
                     elements_by_uuid: dict[str, dict[str, Any]]) -> dict[str, Any]:
    """Removes zero-thickness glass fillers inside glass/windshield groups.

    A first-person cockpit is unusable when an opaque pane sits between the eyes and the road,
    and two coplanar glass/frame quads z-fight under Sodium/Iris. The frame, pillars, wipers and
    any real trim stay; only a flat filler (all vertices share one plane, <= 2 faces, i.e. a
    double-sided sheet) is hidden. This is geometry-driven, so it never names a vehicle id.
    """
    removed: list[str] = []
    removed_elements: set[str] = set()
    for node in walk_bones(tree):
        token = normal_name(node.get("name", ""))
        if not any(pattern in token for pattern in GLASS_GROUP_PATTERNS):
            continue
        for element in descendant_elements(node, elements_by_uuid):
            faces = element.get("faces")
            if not isinstance(faces, dict) or len(faces) > 2:
                continue
            points = element_vertices(element)
            if len(points) < 3:
                continue
            if not is_flat_quad(points):
                continue
            removed_elements.add(str(element.get("uuid")))
            removed.append(str(element.get("name", element.get("uuid"))))

    if removed_elements:
        def remove_nodes(nodes: Iterable[Any]) -> list[Any]:
            kept: list[Any] = []
            for node in nodes:
                if isinstance(node, str):
                    if node not in removed_elements:
                        kept.append(node)
                    continue
                if isinstance(node, dict):
                    node["children"] = remove_nodes(node.get("children", []))
                kept.append(node)
            return kept

        tree[:] = remove_nodes(tree)
        model["elements"] = [element for element in model.get("elements", [])
                             if str(element.get("uuid")) not in removed_elements]
    return {"elements": len(removed_elements), "names": sorted(removed)}


def is_flat_quad(points: list[tuple[float, float, float]]) -> bool:
    """True when every vertex of the element lies on one plane (a glass sheet)."""
    if len(points) < 3:
        return False
    origin = points[0]
    normal = None
    for first in range(1, len(points)):
        for second in range(first + 1, len(points)):
            ax = points[first][0] - origin[0]
            ay = points[first][1] - origin[1]
            az = points[first][2] - origin[2]
            bx = points[second][0] - origin[0]
            by = points[second][1] - origin[1]
            bz = points[second][2] - origin[2]
            nx = ay * bz - az * by
            ny = az * bx - ax * bz
            nz = ax * by - ay * bx
            length = math.sqrt(nx * nx + ny * ny + nz * nz)
            if length > 1.0e-6:
                normal = (nx / length, ny / length, nz / length)
                break
        if normal:
            break
    if normal is None:
        return False
    return all(abs((point[0] - origin[0]) * normal[0]
                   + (point[1] - origin[1]) * normal[1]
                   + (point[2] - origin[2]) * normal[2]) <= 1.0e-4
               for point in points)


# ---------------------------------------------------------------------------
# Textures
# ---------------------------------------------------------------------------


def decode_data_uri(source: Any) -> bytes | None:
    if not isinstance(source, str) or not source.startswith("data:image/"):
        return None
    header, separator, payload = source.partition(",")
    if not separator or ";base64" not in header:
        return None
    return base64.b64decode(payload, validate=True)


def png_dimensions(data: bytes) -> tuple[int, int]:
    if len(data) < 24 or not data.startswith(PNG_SIGNATURE) or data[12:16] != b"IHDR":
        raise ValueError("not a PNG/IHDR payload")
    return int.from_bytes(data[16:20], "big"), int.from_bytes(data[20:24], "big")


def sanitize_texture_name(raw: str, index: int, used: set[str]) -> str:
    base = Path(str(raw)).name.lower()
    base = re.sub(r"[^a-z0-9_.-]+", "_", base).strip("._-")
    if not base:
        base = f"texture_{index}"
    if not base.endswith(".png"):
        base += ".png"
    candidate = base
    suffix = 1
    while candidate in used:
        stem = base[:-4]
        candidate = f"{stem}_{suffix}.png"
        suffix += 1
    used.add(candidate)
    return candidate


def export_textures(model: dict[str, Any], out_dir: Path) -> dict[str, Any]:
    textures = model.get("textures", [])
    used_indices: set[int] = set()
    for element in model.get("elements", []):
        faces = element.get("faces")
        if not isinstance(faces, dict):
            continue
        for face in faces.values():
            if isinstance(face, dict) and isinstance(face.get("texture"), int):
                used_indices.add(face["texture"])
    # Preserve a texture referenced only by an animation? None exist in the bbmodel schema;
    # keeping index order deterministic is more important than retaining dead entries.
    kept_old_indices = sorted(index for index in used_indices
                              if 0 <= index < len(textures))
    old_to_new = {old: new for new, old in enumerate(kept_old_indices)}
    exported: list[dict[str, Any]] = []
    texture_files: list[dict[str, str]] = []
    removed: list[str] = []
    used_names: set[str] = set()
    texture_dir = out_dir / "textures"
    texture_dir.mkdir(parents=True, exist_ok=True)
    for old_index, texture in enumerate(textures):
        if old_index not in old_to_new:
            removed.append(str(texture.get("name", "")))
            continue
        new_texture = copy.deepcopy(texture)
        embedded = decode_data_uri(texture.get("source"))
        if embedded is None and isinstance(texture.get("layers"), list):
            for layer in texture["layers"]:
                if isinstance(layer, dict):
                    embedded = decode_data_uri(layer.get("data_url"))
                    if embedded is not None:
                        break
        name = sanitize_texture_name(str(texture.get("name", f"texture_{old_index}")),
                                     old_index, used_names)
        if embedded is not None:
            width, height = png_dimensions(embedded)
            if width <= 0 or height <= 0 or width > PLATFORM_MAX_TEXTURE_DIMENSION \
                    or height > PLATFORM_MAX_TEXTURE_DIMENSION:
                raise ValueError(f"texture {name} dimensions out of range: {width}x{height}")
            (texture_dir / name).write_bytes(embedded)
            exported.append({"name": name, "width": width, "height": height})
        new_texture["name"] = name
        new_texture.pop("source", None)
        if isinstance(new_texture.get("layers"), list):
            for layer in new_texture["layers"]:
                if isinstance(layer, dict):
                    layer.pop("data_url", None)
        texture_files.append({"name": name, "file": name})
        texture["__p6_new_index"] = old_to_new[old_index]
        texture["__p6_new_name"] = name

    for element in model.get("elements", []):
        faces = element.get("faces")
        if not isinstance(faces, dict):
            continue
        for face in faces.values():
            if not isinstance(face, dict):
                continue
            index = face.get("texture")
            if isinstance(index, int):
                face["texture"] = old_to_new.get(index, index)

    new_textures: list[dict[str, Any]] = []
    for old_index in kept_old_indices:
        texture = textures[old_index]
        new_texture = copy.deepcopy(texture)
        new_texture["name"] = texture["__p6_new_name"]
        new_texture.pop("source", None)
        new_texture.pop("__p6_new_index", None)
        new_texture.pop("__p6_new_name", None)
        if isinstance(new_texture.get("layers"), list):
            for layer in new_texture["layers"]:
                if isinstance(layer, dict):
                    layer.pop("data_url", None)
        new_textures.append(new_texture)
    model["textures"] = new_textures
    for texture in textures:
        texture.pop("__p6_new_index", None)
        texture.pop("__p6_new_name", None)
    return {"files": exported, "model_textures": texture_files, "removed": removed}


# ---------------------------------------------------------------------------
# Ground-variable bindings
# ---------------------------------------------------------------------------


def normal_name(name: Any) -> str:
    return re.sub(r"[^a-z0-9]+", "", str(name).lower())


def is_road_wheel(name: Any) -> bool:
    token = normal_name(name)
    return ("wheel" in token and any(part in token for part in ("front", "back", "rear"))
            and not token.endswith("steer"))


def is_front_wheel(name: Any) -> bool:
    return "front" in normal_name(name)


def wheel_side(name: Any, origin: Iterable[float]) -> str:
    """Classify a wheel by the platform frame, not by the author's bone label.

    ``GroundPhysicsConfig`` documents local ``+X`` as the wheel row labelled "right" and orders
    ``wheel_positions`` as FL/FR/RL/RR. A ``--rotate-y-180`` bake mirrors every bone, so a model's
    historical ``left_*`` bone can end up on the platform's right row. Geometry is therefore the
    only trustworthy signal; the name is a fallback for a wheel sitting exactly on the axis.
    """
    x = float(list(origin)[0])
    if abs(x) > 1.0e-6:
        return "left" if x < 0 else "right"
    token = normal_name(name)
    if "left" in token:
        return "left"
    if "right" in token:
        return "right"
    return "left"


def find_steering_group(tree: list[Any]) -> dict[str, Any] | None:
    for node in walk_bones(tree):
        token = normal_name(node.get("name", ""))
        if token in ("wheel5", "wheel9") or "steering" in token:
            return node
    return None


def replace_child_node(nodes: list[Any], target_uuid: str,
                       replacement: dict[str, Any]) -> bool:
    """Replaces one direct child dict by UUID and reports whether it was found."""
    for index, child in enumerate(nodes):
        if isinstance(child, dict):
            if str(child.get("uuid")) == target_uuid:
                nodes[index] = replacement
                return True
            if replace_child_node(child.get("children", []), target_uuid, replacement):
                return True
    return False


def wrap_steering_pivot(tree: list[Any], pivot: dict[str, Any],
                        column_rotation: Iterable[float] | None = None,
                        pivot_rotation: Iterable[float] | None = None) -> dict[str, Any]:
    """Splits a tilted steering pivot into a static column and a local-spin child.

    A steering wheel authored with a static tilt (Mustang ``wheel5``/``wheel9`` +20 deg X,
    Jeep ``jeep-steering-wheel-head`` -60 deg X) cannot receive a disc-plane spin directly: the
    renderer composes ``Rz * Ry * Rx`` in the parent frame, so animating a tilted bone tips the
    disc forward/back instead of spinning it in its own plane.

    The column carries the authored pose and the alignment rotation that maps the fitted disc
    normal onto a coordinate axis. The original pivot keeps the inverse alignment as its static
    rotation and receives only the local axis spin, giving exactly
    ``Rcolumn * Rspin * Rstatic`` with a fixed world disc normal for every steering value.
    """
    pivot_uuid = str(pivot.get("uuid", pivot.get("name", "")))
    column_name = f"{pivot.get('name', 'steering')}_column"
    column = {
        "name": column_name,
        "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"p6-ground-steer-column:{pivot_uuid}")),
        "origin": list(pivot.get("origin") or [0, 0, 0]),
        "rotation": list(column_rotation or pivot.get("rotation") or [0, 0, 0]),
        "visibility": bool(pivot.get("visibility", True)),
        "export": True,
        "color": 0,
        "children": [pivot],
    }
    pivot["rotation"] = list(pivot_rotation or [0.0, 0.0, 0.0])
    if not replace_child_node(tree, pivot_uuid, column):
        # Defensive fallback: a pivot that is itself a root node.
        for index, node in enumerate(tree):
            if isinstance(node, dict) and str(node.get("uuid")) == pivot_uuid:
                tree[index] = column
                break
    return column


def descendant_elements(node: dict[str, Any],
                        elements_by_uuid: dict[str, dict[str, Any]]) -> list[dict[str, Any]]:
    result: list[dict[str, Any]] = []

    def walk(children: Iterable[Any]) -> None:
        for child in children:
            if isinstance(child, str):
                element = elements_by_uuid.get(child)
                if element:
                    result.append(element)
            elif isinstance(child, dict):
                walk(child.get("children", []))

    walk(node.get("children", []))
    return result


def pick_rotation_axis_from_points(points: list[tuple[float, float, float]]) -> str:
    """Fallback axis: the smallest AABB extent, used only when the vertices are degenerate."""
    if not points:
        return "y"
    ranges = []
    for axis in range(3):
        values = [point[axis] for point in points]
        ranges.append(max(values) - min(values))
    return ("x", "y", "z")[ranges.index(min(ranges))]


def _jacobi_eigenvectors(covariance: list[list[float]]) -> tuple[list[float], list[list[float]]]:
    """Eigenvalues/eigenvectors of a symmetric 3x3 matrix (standard-library Jacobi sweep)."""
    matrix = [list(row) for row in covariance]
    vectors = mat_identity()[:3]
    for _ in range(32):
        pair = (0, 1)
        largest = abs(matrix[0][1])
        for row, column in ((0, 2), (1, 2)):
            if abs(matrix[row][column]) > largest:
                largest = abs(matrix[row][column])
                pair = (row, column)
        if largest < 1.0e-12:
            break
        row, column = pair
        angle = 0.5 * math.atan2(2.0 * matrix[row][column],
                                 matrix[column][column] - matrix[row][row])
        cosine, sine = math.cos(angle), math.sin(angle)
        for index in range(3):
            left = matrix[index][row]
            right = matrix[index][column]
            matrix[index][row] = cosine * left - sine * right
            matrix[index][column] = sine * left + cosine * right
        for index in range(3):
            left = matrix[row][index]
            right = matrix[column][index]
            matrix[row][index] = cosine * left - sine * right
            matrix[column][index] = sine * left + cosine * right
        for index in range(3):
            left = vectors[index][row]
            right = vectors[index][column]
            vectors[index][row] = cosine * left - sine * right
            vectors[index][column] = sine * left + cosine * right
    return ([matrix[0][0], matrix[1][1], matrix[2][2]],
            [[vectors[0][0], vectors[1][0], vectors[2][0]],
             [vectors[0][1], vectors[1][1], vectors[2][1]],
             [vectors[0][2], vectors[1][2], vectors[2][2]]])


def disc_normal(points: list[tuple[float, float, float]]) -> tuple[list[float], str] | None:
    """Fits the steering disc plane and returns its normal plus the closest positive axis.

    The smallest AABB extent is not the disc normal when a bone is tilted or when the authored
    cubes carry their own rotation (the Mustang's 10 Y-90-degree spokes). PCA of the real vertex
    cloud finds the thin axis regardless of those authored rotations, so the local spin axis
    always matches the geometric disc normal. The normal is sign-normalised toward its dominant
    positive coordinate axis, keeping the alignment rotation small and the animation sign stable.
    """
    if len(points) < 6:
        return None
    mean = [sum(point[axis] for point in points) / len(points) for axis in range(3)]
    covariance = [[0.0] * 3 for _ in range(3)]
    for point in points:
        delta = [point[axis] - mean[axis] for axis in range(3)]
        for row in range(3):
            for column in range(3):
                covariance[row][column] += delta[row] * delta[column]
    for row in range(3):
        for column in range(3):
            covariance[row][column] /= len(points)
    eigenvalues, eigenvectors = _jacobi_eigenvectors(covariance)
    # A genuine disc is thin in one direction and wide in the other two. A near-isotropic
    # cloud (sphere/line) has no meaningful plane, so the caller falls back to the old heuristic.
    smallest = min(range(3), key=lambda index: eigenvalues[index])
    others = sorted(eigenvalues[index] for index in range(3) if index != smallest)
    if eigenvalues[smallest] > others[0] * 0.35 or others[0] <= 1.0e-10:
        return None
    normal = eigenvectors[smallest]
    length = math.sqrt(sum(value * value for value in normal))
    if length <= 1.0e-9:
        return None
    normal = [value / length for value in normal]
    axis = max(range(3), key=lambda index: abs(normal[index]))
    if normal[axis] < 0.0:
        normal = [-value for value in normal]
    return normal, ("x", "y", "z")[axis]


def rotation_between(source: Iterable[float], target: Iterable[float]) -> list[list[float]]:
    """Minimal rotation matrix that maps unit vector ``source`` onto unit vector ``target``."""
    a = list(source) + [0.0, 0.0, 0.0]
    b = list(target) + [0.0, 0.0, 0.0]
    a = [float(value) for value in a[:3]]
    b = [float(value) for value in b[:3]]
    cross = [a[1] * b[2] - a[2] * b[1],
             a[2] * b[0] - a[0] * b[2],
             a[0] * b[1] - a[1] * b[0]]
    dot = sum(a[index] * b[index] for index in range(3))
    sine = math.sqrt(sum(value * value for value in cross))
    if sine < 1.0e-9:
        if dot >= 0.0:
            return mat_identity()
        # Opposite vectors: rotate 180 degrees around any axis perpendicular to ``a``.
        helper = [1.0, 0.0, 0.0] if abs(a[0]) < 0.9 else [0.0, 1.0, 0.0]
        axis = [a[1] * helper[2] - a[2] * helper[1],
                a[2] * helper[0] - a[0] * helper[2],
                a[0] * helper[1] - a[1] * helper[0]]
        length = math.sqrt(sum(value * value for value in axis))
        axis = [value / length for value in axis]
        return [[2.0 * axis[0] * axis[0] - 1.0, 2.0 * axis[0] * axis[1],
                 2.0 * axis[0] * axis[2], 0.0],
                [2.0 * axis[1] * axis[0], 2.0 * axis[1] * axis[1] - 1.0,
                 2.0 * axis[1] * axis[2], 0.0],
                [2.0 * axis[2] * axis[0], 2.0 * axis[2] * axis[1],
                 2.0 * axis[2] * axis[2] - 1.0, 0.0],
                [0.0, 0.0, 0.0, 1.0]]
    axis = [value / sine for value in cross]
    angle = math.atan2(sine, dot)
    cosine, sine_angle = math.cos(angle), math.sin(angle)
    one_minus = 1.0 - cosine
    x, y, z = axis
    return [[cosine + x * x * one_minus, x * y * one_minus - z * sine_angle,
             x * z * one_minus + y * sine_angle, 0.0],
            [y * x * one_minus + z * sine_angle, cosine + y * y * one_minus,
             y * z * one_minus - x * sine_angle, 0.0],
            [z * x * one_minus - y * sine_angle, z * y * one_minus + x * sine_angle,
             cosine + z * z * one_minus, 0.0],
            [0.0, 0.0, 0.0, 1.0]]


def mat_to_euler(matrix: list[list[float]]) -> list[float]:
    """Inverse of :func:`mat_rotate_deg` (R = Rz * Ry * Rx) in degrees."""
    sy = max(-1.0, min(1.0, -matrix[2][0]))
    ry = math.asin(sy)
    if abs(math.cos(ry)) > 1.0e-6:
        rx = math.atan2(matrix[2][1], matrix[2][2])
        rz = math.atan2(matrix[1][0], matrix[0][0])
    else:
        rx = math.atan2(-matrix[1][2], matrix[1][1])
        rz = 0.0
    return [round(math.degrees(value), 6) for value in (rx, ry, rz)]


def inverse_rigid(matrix: list[list[float]]) -> list[list[float]]:
    """Inverse of a rotation+translation matrix (these bones never carry scale)."""
    inverse = mat_identity()
    for row in range(3):
        for column in range(3):
            inverse[row][column] = matrix[column][row]
        inverse[row][3] = -sum(inverse[row][k] * matrix[k][3] for k in range(3))
    return inverse


def bone_transform(tree: list[Any], bone_uuid: str) -> list[list[float]] | None:
    """World matrix, including the bone's own origin and rotation, for one outliner bone."""
    def walk(nodes: Iterable[Any], parent: list[list[float]]) -> list[list[float]] | None:
        for node in nodes:
            if not isinstance(node, dict):
                continue
            origin = [float(value) / 16.0 for value in (node.get("origin") or [0, 0, 0])[:3]]
            local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                            mat_rotate_deg(node.get("rotation") or [0, 0, 0])))
            if str(node.get("uuid")) == str(bone_uuid):
                return local
            found = walk(node.get("children", []),
                         mat_mul(local, mat_translate(-origin[0], -origin[1], -origin[2])))
            if found is not None:
                return found
        return None

    return walk(tree, mat_identity())


def bone_local_vertices(tree: list[Any], bone: dict[str, Any],
                        elements_by_uuid: dict[str, dict[str, Any]]) -> list[tuple[float, float, float]]:
    """Descendant vertices expressed in the bone's children (post-pivot) local frame.

    ``element_vertices`` already contains each element's own ``origin`` and ``rotation``, exactly
    like the runtime ``BBObject`` transform. Only the intermediate bones between the pivot and the
    element still need their ``T(origin) R T(-origin)`` chains. The old implementation inverted the
    pivot's world matrix but fed it element vertices without the parent chain, rotating the point
    cloud a second time and producing a fake disc normal (the root cause of the 90-degree flip).
    """
    points: list[tuple[float, float, float]] = []

    def walk(children: Iterable[Any], parent: list[list[float]]) -> None:
        for child in children:
            if isinstance(child, str):
                element = elements_by_uuid.get(child)
                if element is None:
                    continue
                for vertex in element_vertices(element):
                    points.append(transform_point(parent, vertex))
            elif isinstance(child, dict):
                origin = [float(value) / 16.0
                          for value in (child.get("origin") or [0, 0, 0])[:3]]
                local = mat_mul(mat_mul(mat_translate(*origin),
                                        mat_rotate_deg(child.get("rotation") or [0, 0, 0])),
                                mat_translate(-origin[0], -origin[1], -origin[2]))
                walk(child.get("children", []), mat_mul(parent, local))

    origin = [float(value) / 16.0 for value in (bone.get("origin") or [0, 0, 0])[:3]]
    walk(bone.get("children", []), mat_translate(-origin[0], -origin[1], -origin[2]))
    return points


def steering_sign(tree: list[Any], bone: dict[str, Any],
                  normal: list[float]) -> float:
    """+1 when a positive rotation moves the disc top toward platform +X (driver's left).

    A right-handed positive spin about the world disc normal moves the top toward +X when the
    normal points away from the driver (negative world Z, the Jeep's tilted disc). When the disc
    faces +Z (the Mustang's near-vertical wheel), the same positive spin moves the top toward -X,
    so the animator angle must be negated. This is derived from the actual world normal, never
    guessed per vehicle id.
    """
    transform = bone_transform(tree, str(bone.get("uuid")))
    if transform is None:
        return 1.0
    world_z = (transform[2][0] * normal[0] + transform[2][1] * normal[1]
               + transform[2][2] * normal[2])
    return 1.0 if world_z < 0.0 else -1.0


def steering_binding(tree: list[Any], group: dict[str, Any],
                     elements_by_uuid: dict[str, dict[str, Any]]) -> dict[str, Any]:
    """Finds the bone that actually spins the steering disc and the geometric sign.

    A community model may keep the disc on a tilted child bone (Jurassic Jeep: the group has a
    -60 degree ``head``) or tilt the group itself (Mustang: ``wheel5`` is rotated 20 degrees).
    Rotating a group whose local Y is not the disc normal tips the wheel sideways instead of
    spinning it, so the deepest tilted bone with the most vertices is used as the pivot.

    The spin axis is the **fitted disc normal**, not an AABB extent: the Mustang's ten 90-degree
    Y-rotated cubes and the Jeep's tilted tube both defeat the old smallest-span heuristic and
    made it pick an in-plane axis (the visible 90-degree side-flip). The fitted normal is aligned
    onto its nearest positive coordinate axis; the inverse alignment rotation goes to the outer
    column and the alignment becomes the pivot's static rotation, so
    ``Rcolumn * Rspin * Rstatic`` keeps the world disc normal fixed for every steering value while
    the rest pose is unchanged.
    """
    candidates = [node for node in walk_bones(group.get("children", []))
                  if isinstance(node, dict)]
    candidates.append(group)
    best = None
    best_score = -1.0
    for node in candidates:
        points = bone_local_vertices(tree, node, elements_by_uuid)
        if not points:
            continue
        rotation = node.get("rotation") or [0, 0, 0]
        tilted = 1.0 if any(abs(float(value)) > 1.0e-6 for value in rotation[:3]) else 0.0
        score = float(len(points)) + tilted * 10000.0
        if score > best_score:
            best_score = score
            best = node
    if best is None:
        best = group
    points = bone_local_vertices(tree, best, elements_by_uuid)
    fitted = disc_normal(points)
    if fitted is None:
        axis = pick_rotation_axis_from_points(points)
        normal = [0.0, 0.0, 0.0]
        normal[("x", "y", "z").index(axis)] = 1.0
        alignment = mat_identity()
    else:
        normal, axis = fitted
        target = [0.0, 0.0, 0.0]
        target[("x", "y", "z").index(axis)] = 1.0
        alignment = rotation_between(normal, target)
    static = mat_rotate_deg(best.get("rotation") or [0, 0, 0])
    column_rotation = mat_to_euler(mat_mul(static, inverse_rigid(alignment)))
    pivot_rotation = mat_to_euler(alignment)
    return {
        "bone": best,
        "axis": axis,
        "sign": steering_sign(tree, best, normal),
        "normal": [round(value, 6) for value in normal],
        "column_rotation": column_rotation,
        "pivot_rotation": pivot_rotation,
        "vertices": len(points),
    }


def rotation_profile(animations: list[dict[str, Any]], node: dict[str, Any]) -> tuple[str, float] | None:
    node_uuid = node.get("uuid")
    node_name = str(node.get("name", "")).lower()
    for animation in animations:
        animators = animation.get("animators") or {}
        animator = animators.get(node_uuid)
        if animator is None:
            for candidate in animators.values():
                if str(candidate.get("name", "")).lower() == node_name:
                    animator = candidate
                    break
        if animator is None:
            continue
        axis_values: dict[str, list[float]] = {"x": [], "y": [], "z": []}
        for keyframe in animator.get("keyframes", []) or []:
            if str(keyframe.get("channel", "")).lower() != "rotation":
                continue
            for point in keyframe.get("data_points", []) or []:
                if not isinstance(point, dict):
                    continue
                for axis in ("x", "y", "z"):
                    value = try_float(point.get(axis))
                    if value is not None:
                        axis_values[axis].append(value)
        best_axis = None
        best_score = -1.0
        for axis in ("x", "y", "z"):
            values = axis_values[axis]
            if not values:
                continue
            score = max(values) - min(values) if len(values) >= 2 else abs(values[0])
            if score > best_score:
                best_score = score
                best_axis = axis
        if best_axis and best_score > 0.01:
            values = axis_values[best_axis]
            first = values[0]
            representative = values[0] if len(values) == 1 else max(
                values, key=lambda value: abs(value - first))
            return best_axis, representative - first if len(values) >= 2 else representative
    return None


def make_animator(name: str, channel: str, values: dict[str, str]) -> dict[str, Any]:
    return {
        "name": name,
        "type": "bone",
        "keyframes": [{
            "channel": channel,
            "data_points": [{"x": values.get("x", "0"), "y": values.get("y", "0"),
                             "z": values.get("z", "0")}],
            "time": 0,
            "interpolation": "linear",
        }],
    }


def bind_ground_vars(model: dict[str, Any], tree: list[Any]) -> dict[str, Any]:
    elements_by_uuid = element_index(model.get("elements", []))
    wheels = [node for node in walk_bones(tree) if is_road_wheel(node.get("name", ""))]
    front_wheels = [node for node in wheels if is_front_wheel(node.get("name", ""))]
    rear_wheels = [node for node in wheels if not is_front_wheel(node.get("name", ""))]
    report: dict[str, Any] = {
        "wheels": [str(node.get("name", "")) for node in wheels],
        "front_wheels": [str(node.get("name", "")) for node in front_wheels],
        "rear_wheels": [str(node.get("name", "")) for node in rear_wheels],
        "steering_group": None,
        "doors": [],
        "hood": None,
        "trunk": None,
        "skipped": [],
    }
    if len(wheels) != 4:
        report["skipped"].append(f"expected 4 wheel groups, found {len(wheels)}; ground_drive not generated")
        return report

    # Wrap each front wheel in a dedicated steering parent to avoid Y/X gimbal coupling.
    steer_parents: dict[str, dict[str, Any]] = {}

    def wrap(node: dict[str, Any]) -> dict[str, Any]:
        node["children"] = [wrap(child) if isinstance(child, dict) else child
                            for child in node.get("children", [])]
        if is_road_wheel(node.get("name", "")) and is_front_wheel(node.get("name", "")) \
                and not normal_name(node.get("name", "")).endswith("steer"):
            wheel_uuid = str(node.get("uuid", node.get("name", "")))
            steer = {
                "name": f"{node.get('name', 'wheel')}_steer",
                "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"p6-ground-steer:{wheel_uuid}")),
                "origin": list(node.get("origin") or [0, 0, 0]),
                "rotation": [0, 0, 0],
                "visibility": True,
                "export": True,
                "color": 0,
                "children": [node],
            }
            steer_parents[wheel_uuid] = steer
            return steer
        return node

    tree[:] = [wrap(node) if isinstance(node, dict) else node for node in tree]
    # Re-index wheels because front wheel nodes are now nested one level deeper.
    report["wheels"] = [str(node.get("name", "")) for node in walk_bones(tree)
                        if is_road_wheel(node.get("name", ""))]
    report["front_wheels"] = [str(node.get("name", "")) for node in walk_bones(tree)
                              if is_road_wheel(node.get("name", "")) and is_front_wheel(node.get("name", ""))]

    # wheel_spin is positive for forward motion. A model whose nose points -Z needs a negative
    # local-X rotation; after a baked 180-degree correction the same positive command maps to +X.
    world_origins = bone_world_origins(tree)
    front_z_values = [world_origins.get(str(node.get("uuid")), [0.0, 0.0, 0.0])[2]
                      for node in walk_bones(tree)
                      if is_road_wheel(node.get("name", "")) and is_front_wheel(node.get("name", ""))]
    rear_z_values = [world_origins.get(str(node.get("uuid")), [0.0, 0.0, 0.0])[2]
                     for node in walk_bones(tree)
                     if is_road_wheel(node.get("name", "")) and not is_front_wheel(node.get("name", ""))]
    faces_positive_z = (not front_z_values or not rear_z_values
                        or sum(front_z_values) / len(front_z_values)
                        > sum(rear_z_values) / len(rear_z_values))
    spin_expression = "variable.wheel_spin" if faces_positive_z else "-variable.wheel_spin"

    animators: dict[str, dict[str, Any]] = {}
    for wheel in [node for node in walk_bones(tree) if is_road_wheel(node.get("name", ""))]:
        animators[str(wheel.get("uuid"))] = make_animator(
            str(wheel.get("name", "wheel")), "rotation", {"x": spin_expression})

    for wheel_uuid, steer in steer_parents.items():
        animators[str(steer.get("uuid"))] = make_animator(
            str(steer.get("name")), "rotation", {"y": "variable.wheel_steer * 28"})

    steering = find_steering_group(tree)
    if steering is not None:
        binding = steering_binding(tree, steering, elements_by_uuid)
        pivot = binding["bone"]
        axis = binding["axis"]
        angle = 90.0 * float(binding["sign"])
        # Two-layer rig: the column keeps the authored pose plus the inverse alignment rotation,
        # while the original pivot keeps the alignment as a static rotation and only receives the
        # local axis spin. A single tilted bone would compose Rz * Rx in the parent frame and tip
        # the disc sideways at steering input instead of spinning it in its own plane.
        column = wrap_steering_pivot(tree, pivot, binding["column_rotation"],
                                     binding["pivot_rotation"])
        report["steering_group"] = str(steering.get("name", ""))
        report["steering_column"] = str(column.get("name", ""))
        report["steering_bone"] = str(pivot.get("name", ""))
        report["steering_axis"] = axis
        report["steering_normal"] = binding["normal"]
        report["steering_column_rotation"] = binding["column_rotation"]
        report["steering_pivot_rotation"] = binding["pivot_rotation"]
        report["steering_angle"] = angle
        animators[str(pivot.get("uuid"))] = make_animator(
            str(pivot.get("name", "steering")), "rotation",
            {axis: f"variable.steering_wheel * {format_number(angle)}"})

    door_nodes: list[dict[str, Any]] = []
    for node in walk_bones(tree):
        token = normal_name(node.get("name", ""))
        if "door" in token:
            door_nodes.append(node)
        elif "hood" in token and report["hood"] is None:
            report["hood"] = str(node.get("name", ""))
        elif "trunk" in token and report["trunk"] is None:
            report["trunk"] = str(node.get("name", ""))

    def bind_moving_part(node: dict[str, Any], variable: str) -> None:
        profile = rotation_profile(model.get("animations", []), node)
        if profile is None:
            return
        axis, angle = profile
        if abs(angle) < 0.01:
            return
        report["doors"].append(f"{node.get('name')}->{variable}")
        animators[str(node.get("uuid"))] = make_animator(
            str(node.get("name", "part")), "rotation",
            {axis: f"{variable} * {format_number(angle)}"})

    for index, door in enumerate(door_nodes):
        token = normal_name(door.get("name", ""))
        side = "left" if "left" in token else ("right" if "right" in token else "left")
        bind_moving_part(door, "variable.door_l" if side == "left" else "variable.door_r")
    for node in walk_bones(tree):
        token = normal_name(node.get("name", ""))
        if "hood" in token:
            bind_moving_part(node, "variable.hood")
        elif "trunk" in token:
            bind_moving_part(node, "variable.trunk")

    # Source "running"/"driving" body tracks are periodic bounce loops authored for a moving
    # vehicle. Replaying them while parked or inside the GUI preview makes the whole body shake
    # up and down every frame, so they are deliberately NOT copied into ground_drive. Stationary
    # ground vehicles now render perfectly still; motion comes from wheels/steering/suspension.

    # Remove the old constant wheel-spin tracks from every authored animation.
    wheel_uuids = {str(node.get("uuid")) for node in walk_bones(tree)
                   if is_road_wheel(node.get("name", ""))}
    for animation in model.get("animations", []):
        animators_old = animation.get("animators") or {}
        for wheel_uuid in wheel_uuids:
            animator = animators_old.get(wheel_uuid)
            if animator is None:
                continue
            animator["keyframes"] = [
                keyframe for keyframe in animator.get("keyframes", [])
                if str(keyframe.get("channel", "")).lower() != "rotation"
            ]

    source_animations = model.get("animations", [])
    length = 1.0
    for animator in animators.values():
        for keyframe in animator.get("keyframes", []):
            length = max(length, float(keyframe.get("time", 0.0)))
    ground_drive = {
        "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, "flymetothemcoo:ground_drive:"
                               + str(model.get("name", "")))),
        "name": "ground_drive",
        "loop": "loop",
        "length": round(length, 2),
        "snapping": 24,
        "animators": animators,
    }
    source_animations.insert(0, ground_drive)
    model["animations"] = source_animations
    report["ground_drive"] = True
    report["wheel_spin_expression"] = spin_expression
    return report


# ---------------------------------------------------------------------------
# Export
# ---------------------------------------------------------------------------


def bone_export_metadata(node: dict[str, Any]) -> dict[str, Any]:
    return {
        "name": node.get("name"),
        "uuid": node.get("uuid"),
        "origin": list(node.get("origin") or [0, 0, 0]),
        "rotation": list(node.get("rotation") or [0, 0, 0]),
        "visibility": bool(node.get("visibility", True)),
        "export": bool(node.get("export", True)),
        "color": int(node.get("color", 0) or 0),
        "isOpen": True,
        "children": [],
    }


def build_groups(tree: list[Any]) -> list[dict[str, Any]]:
    return [bone_export_metadata(node) for node in walk_bones(tree)]


def build_outliner_50(nodes: Iterable[Any]) -> list[Any]:
    result: list[Any] = []
    for node in nodes:
        if isinstance(node, str):
            result.append(node)
        elif isinstance(node, dict):
            result.append({
                "uuid": node.get("uuid"),
                "isOpen": True,
                "children": build_outliner_50(node.get("children", [])),
            })
    return result


def build_outliner_embedded(nodes: Iterable[Any]) -> list[Any]:
    result: list[Any] = []
    for node in nodes:
        if isinstance(node, str):
            result.append(node)
        elif isinstance(node, dict):
            embedded = bone_export_metadata(node)
            embedded["children"] = build_outliner_embedded(node.get("children", []))
            result.append(embedded)
    return result


def export_model(model: dict[str, Any], tree: list[Any], downgrade_410: bool) -> dict[str, Any]:
    output = copy.deepcopy(model)
    version = parse_version(output.get("meta", {}).get("format_version", "4.10"))
    if version >= (5, 0) and not downgrade_410:
        output["groups"] = build_groups(tree)
        output["outliner"] = build_outliner_50(tree)
    else:
        output.pop("groups", None)
        output["outliner"] = build_outliner_embedded(tree)
        if downgrade_410:
            output.setdefault("meta", {})["format_version"] = "4.10"
    return output


# ---------------------------------------------------------------------------
# Report and CLI
# ---------------------------------------------------------------------------


def build_vehicle_fragment(model_file: str, texture_files: list[dict[str, str]],
                           bbox: dict[str, list[float]],
                           wheel_positions: dict[str, list[float]],
                           recommended_yaw_offset: float) -> dict[str, Any]:
    return {
        "model": {
            "file": model_file,
            "textures": texture_files,
            "yaw_offset": recommended_yaw_offset,
        },
        "hitbox": {
            "width": round(max(0.75, bbox["size"][0]), 3),
            "height": round(max(0.75, bbox["size"][1]), 3),
        },
        "wheel_positions": wheel_positions,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Prepare a Blockbench ground-vehicle model for Fly Me to the Mcoo.")
    parser.add_argument("input", type=Path, help="source .bbmodel (never modified)")
    parser.add_argument("--out-dir", type=Path, required=True, help="output directory")
    parser.add_argument("--downgrade-410", action="store_true",
                        help="merge 5.0 groups into an embedded 4.10 outliner")
    parser.add_argument("--strip-groups", default=DEFAULT_DRIVER_GROUPS,
                        help="comma-separated driver root names to remove (default: %(default)s)")
    parser.add_argument("--strip-textures", default="",
                        help="comma-separated texture-name substrings to remove (e.g. shadow)")
    parser.add_argument("--rotate-y-180", action="store_true",
                        help="bake a 180-degree nose correction into geometry and animations")
    parser.add_argument("--ground-center", action="store_true",
                        help="set minY=0 and horizontal centreX/centreZ=0")
    parser.add_argument("--bind-ground-vars", action="store_true",
                        help="wrap front wheels and generate the ground_drive variable animation")
    parser.add_argument("--hide-glass-panes", action="store_true",
                        help="remove flat double-sided fillers inside glass/windshield groups "
                             "(keeps pillars, frames and wipers; clears the first-person view)")
    parser.add_argument("--output-name", default="",
                        help="override the output .bbmodel file name")
    args = parser.parse_args(argv)

    input_path: Path = args.input
    if not input_path.is_file():
        parser.error(f"input not found: {input_path}")
    source_sha = sha256_file(input_path)
    model = read_json(input_path)
    original_format = str(model.get("meta", {}).get("format_version", ""))
    original_version = parse_version(original_format)
    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)

    tree = normalise_outliner(model)
    elements_by_uuid = element_index(model.get("elements", []))
    warnings: list[str] = []
    removed_groups: list[str] = []
    removed_elements = 0
    removed_textures: list[str] = []
    stripped_animators = 0

    group_patterns = {part.strip().lower() for part in args.strip_groups.split(",") if part.strip()}
    if group_patterns:
        stripped = strip_driver(model, tree, group_patterns)
        removed_groups.extend(stripped["groups"])
        removed_elements += stripped["elements"]
        stripped_animators += stripped["animator_tracks"]

    removed_empty = prune_empty_groups(tree, element_index(model.get("elements", [])))
    removed_groups.extend(removed_empty)

    shadow_patterns = {part.strip().lower() for part in args.strip_textures.split(",") if part.strip()}
    shadow_result = strip_shadow_faces(model, tree, shadow_patterns, element_index(model.get("elements", [])))
    removed_elements += shadow_result["elements"]
    removed_textures.extend(shadow_result["textures"])
    removed_groups.extend(prune_empty_groups(tree, element_index(model.get("elements", []))))

    glass_result: dict[str, Any] = {"elements": 0, "names": []}
    if args.hide_glass_panes:
        glass_result = hide_glass_panes(model, tree, element_index(model.get("elements", [])))
        removed_elements += glass_result["elements"]
        removed_groups.extend(prune_empty_groups(tree, element_index(model.get("elements", []))))

    if args.rotate_y_180:
        rotate_model_y180(model, tree, warnings)
    before_center = None
    if args.ground_center:
        before_center = ground_center_model(model, tree)
        # Empty groups may have appeared due to geometry removal; keep the tree tidy.
        removed_groups.extend(prune_empty_groups(tree, element_index(model.get("elements", []))))

    bind_report: dict[str, Any] = {}
    if args.bind_ground_vars:
        bind_report = bind_ground_vars(model, tree)
        removed_groups.extend(prune_empty_groups(tree, element_index(model.get("elements", []))))

    texture_result = export_textures(model, out_dir)
    removed_textures.extend(texture_result["removed"])

    output = export_model(model, tree, args.downgrade_410)
    default_name = input_path.stem + (".prepared-410.bbmodel" if args.downgrade_410
                                      else ".prepared.bbmodel")
    output_name = args.output_name.strip() or default_name
    if "/" in output_name or "\\" in output_name or ".." in output_name:
        parser.error("--output-name must be a flat .bbmodel file name")
    if not output_name.lower().endswith(".bbmodel"):
        output_name += ".bbmodel"
    output_path = out_dir / output_name
    if output_path.resolve() == input_path.resolve():
        parser.error("refusing to overwrite the input .bbmodel")
    write_json_compact(output_path, output)

    elements_by_uuid = element_index(model.get("elements", []))
    bbox = compute_world_bbox(tree, elements_by_uuid)
    wheel_positions: dict[str, list[float]] = {}
    wheel_centers: dict[str, list[float]] = {}
    origins = bone_world_origins(tree)
    for node in walk_bones(tree):
        if not is_road_wheel(node.get("name", "")):
            continue
        side = wheel_side(node.get("name", ""), node.get("origin") or [0, 0, 0])
        front = is_front_wheel(node.get("name", ""))
        key = ("front_" if front else "rear_") + side
        position = [round(value, 4) for value in origins.get(str(node.get("uuid")), [0, 0, 0])]
        wheel_positions[key] = position
        wheel_centers[str(node.get("name", ""))] = position
    front_values = [wheel_positions[key] for key in wheel_positions if key.startswith("front_")]
    rear_values = [wheel_positions[key] for key in wheel_positions if key.startswith("rear_")]
    front_center = [round(sum(value[index] for value in front_values) / len(front_values), 4)
                    for index in range(3)] if front_values else [0, 0, 0]
    rear_center = [round(sum(value[index] for value in rear_values) / len(rear_values), 4)
                   for index in range(3)] if rear_values else [0, 0, 0]

    faces = sum(len(element.get("faces", {})) for element in model.get("elements", [])
                if isinstance(element, dict) and isinstance(element.get("faces"), dict))
    bones = sum(1 for _ in walk_bones(tree))
    output_sha = sha256_file(output_path)
    input_unchanged = sha256_file(input_path) == source_sha
    if not input_unchanged:
        raise RuntimeError("input file changed during processing; aborting")

    texture_files = texture_result["model_textures"]
    # Unbaked geometry: recommend the equivalent runtime yaw when the nose points at -Z.
    recommended_yaw_offset = 180.0 if (not args.rotate_y_180
                                       and front_center[2] < rear_center[2]) else 0.0
    vehicle_fragment = build_vehicle_fragment(output_name, texture_files, bbox, wheel_positions,
                                              recommended_yaw_offset)
    report = {
        "input": str(input_path),
        "input_sha256": source_sha,
        "input_unchanged": input_unchanged,
        "output": str(output_path),
        "output_sha256": output_sha,
        "output_size_bytes": output_path.stat().st_size,
        "format": {
            "input": original_format,
            "output": output.get("meta", {}).get("format_version"),
            "downgraded_410": bool(args.downgrade_410 and original_version >= (5, 0)),
        },
        "removed": {
            "groups": sorted(set(removed_groups)),
            "elements": removed_elements,
            "textures": sorted(set(removed_textures)),
            "animator_tracks": stripped_animators,
            "shadow_faces": shadow_result["faces"],
        },
        "counts": {
            "elements": len(model.get("elements", [])),
            "faces": faces,
            "bones": bones,
            "animations": len(model.get("animations", []) or []),
            "textures": len(model.get("textures", [])),
        },
        "safety": {
            "max_elements": PLATFORM_MAX_ELEMENTS,
            "max_faces": PLATFORM_MAX_FACES,
            "max_bones": PLATFORM_MAX_BONES,
            "elements_ok": len(model.get("elements", [])) <= PLATFORM_MAX_ELEMENTS,
            "faces_ok": faces <= PLATFORM_MAX_FACES,
            "bones_ok": bones <= PLATFORM_MAX_BONES,
        },
        "world_bbox": bbox,
        "bone_origins": describe_bones(tree),
        "center_before_ground_center": before_center,
        "wheel_centers": wheel_centers,
        "front_wheel_center": front_center,
        "rear_wheel_center": rear_center,
        "recommended_yaw_offset": recommended_yaw_offset,
        "suggested": vehicle_fragment,
        "bind_ground_vars": bind_report,
        "hidden_glass_panes": glass_result,
        "exported_textures": texture_result["files"],
        "warnings": warnings,
    }
    write_json(out_dir / "report.json", report)
    write_json(out_dir / "vehicle.fragment.json", vehicle_fragment)

    print(f"Prepared {input_path} -> {output_path}")
    print(f"  format: {original_format} -> {output.get('meta', {}).get('format_version')}")
    print(f"  elements={len(model.get('elements', []))} faces={faces} bones={bones} "
          f"textures={len(model.get('textures', []))}")
    print(f"  world bbox min={bbox['min']} max={bbox['max']} size={bbox['size']}")
    print(f"  front wheel center={front_center} rear wheel center={rear_center}")
    if recommended_yaw_offset:
        print(f"  nose points -Z: recommended model.yaw_offset={recommended_yaw_offset:g}"
              " (or rerun with --rotate-y-180)")
    print(f"  report: {out_dir / 'report.json'}")
    if not all(report["safety"][key] for key in ("elements_ok", "faces_ok", "bones_ok")):
        print("WARNING: output exceeds a platform model safety limit", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
