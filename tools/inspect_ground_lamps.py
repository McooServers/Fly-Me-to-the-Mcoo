#!/usr/bin/env python3
"""Read-only lamp-geometry inspector for prepared ground .bbmodel files.

The prepared models have no meaningful element names, so a lamp anchor can only be derived from
geometry plus the authored texture colours. This tool walks the merged Blockbench graph exactly
like ``BBModelRenderer`` (translate(origin) -> rotate -> translate(-origin)), evaluates every cube
face's UV rectangle against the exported PNG, and reports the front/rear clusters whose colour is
amber, red or white-ish. It never writes to the input files.

Usage:
    python tools/inspect_ground_lamps.py <prepared.bbmodel> <textures-dir>
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path

from PIL import Image

DEG = math.pi / 180.0


def mat_identity():
    return [[1.0, 0.0, 0.0, 0.0], [0.0, 1.0, 0.0, 0.0],
            [0.0, 0.0, 1.0, 0.0], [0.0, 0.0, 0.0, 1.0]]


def mat_mul(a, b):
    return [[sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)] for r in range(4)]


def mat_translate(x, y, z):
    m = mat_identity()
    m[0][3], m[1][3], m[2][3] = x, y, z
    return m


def mat_rotate(rot):
    rx, ry, rz = (float(v) * DEG for v in (list(rot) + [0, 0, 0])[:3])
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = [[1, 0, 0, 0], [0, cx, -sx, 0], [0, sx, cx, 0], [0, 0, 0, 1]]
    my = [[cy, 0, sy, 0], [0, 1, 0, 0], [-sy, 0, cy, 0], [0, 0, 0, 1]]
    mz = [[cz, -sz, 0, 0], [sz, cz, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
    return mat_mul(mz, mat_mul(my, mx))


def transform(m, p):
    values = [p[0], p[1], p[2], 1.0]
    return tuple(sum(m[r][c] * values[c] for c in range(4)) for r in range(3))


def index_groups(model):
    return {g["uuid"]: g for g in model.get("groups", []) if isinstance(g, dict) and "uuid" in g}


def merge_node(node, groups):
    merged = {}
    definition = groups.get(node.get("uuid"))
    if definition:
        for key, value in definition.items():
            if key != "children":
                merged[key] = value
    for key, value in node.items():
        if key != "children":
            merged[key] = value
    merged["children"] = [merge_node(c, groups) if isinstance(c, dict) else c
                          for c in node.get("children", [])]
    return merged


def face_colour(image, uvs):
    """Average opaque pixel colour of a face UV region.

    Blockbench 4.x cube faces carry a flat ``[u1, v1, u2, v2]`` rectangle; Bedrock 5.0 mesh
    faces carry one UV pair per vertex (``{vertexId: [u, v]}``). Both are reduced to the
    bounding rectangle so the same texture-pixel scan applies to every packed model.
    """
    if isinstance(uvs, dict):
        points = [pair for pair in uvs.values()
                  if isinstance(pair, list) and len(pair) >= 2
                  and pair[0] is not None and pair[1] is not None]
        if len(points) < 3:
            return None, 0
        xs = [float(pair[0]) for pair in points]
        ys = [float(pair[1]) for pair in points]
        u1, u2, v1, v2 = min(xs), max(xs), min(ys), max(ys)
    elif isinstance(uvs, list) and len(uvs) >= 4:
        u1, v1, u2, v2 = (float(v) for v in uvs[:4])
    else:
        return None, 0
    width, height = image.size
    x0, x1 = sorted((int(round(u1)), int(round(u2))))
    y0, y1 = sorted((int(round(v1)), int(round(v2))))
    x0 = max(0, min(width - 1, x0))
    x1 = max(0, min(width - 1, x1))
    y0 = max(0, min(height - 1, y0))
    y1 = max(0, min(height - 1, y1))
    total = [0.0, 0.0, 0.0]
    count = 0
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            pixel = image.getpixel((x, y))
            if len(pixel) >= 4 and pixel[3] < 32:
                continue
            total[0] += pixel[0]
            total[1] += pixel[1]
            total[2] += pixel[2]
            count += 1
    if not count:
        return None, 0
    return tuple(round(c / count, 1) for c in total), count


def classify(rgb):
    if rgb is None:
        return None
    r, g, b = rgb
    if r < 60 and g < 60 and b < 60:
        return None
    if r > 190 and g > 100 and b < 110 and r - b > 70:
        return "amber"
    if r > 140 and r > g * 1.6 and r > b * 1.6:
        return "red"
    if r > 175 and g > 175 and b > 175 and max(r, g, b) - min(r, g, b) < 40:
        return "white"
    if g > 140 and g > r * 1.5 and g > b * 1.4:
        return "green"
    if r > 180 and g > 150 and b < 170 and r - b > 60:
        return "yellow"
    return None


def cube_vertices(element):
    origin = [float(v) / 16.0 for v in (element.get("origin") or [0, 0, 0])[:3]]
    local = mat_mul(mat_translate(*origin), mat_rotate(element.get("rotation") or [0, 0, 0]))
    if element.get("vertices"):
        # Bedrock 5.0 mesh: vertices are local to the element origin.
        points = []
        for raw in element["vertices"].values():
            if isinstance(raw, list) and len(raw) >= 3:
                points.append(transform(local, (float(raw[0]) / 16.0, float(raw[1]) / 16.0,
                                                float(raw[2]) / 16.0)))
        return points
    start = [float(v) / 16.0 for v in (element.get("from") or [0, 0, 0])[:3]]
    end = [float(v) / 16.0 for v in (element.get("to") or [0, 0, 0])[:3]]
    points = []
    for x in (start[0], end[0]):
        for y in (start[1], end[1]):
            for z in (start[2], end[2]):
                points.append(transform(local, (x - origin[0], y - origin[1], z - origin[2])))
    return points


FACE_AXIS = {
    "north": (0, 0, -1), "south": (0, 0, 1),
    "east": (1, 0, 0), "west": (-1, 0, 0),
    "up": (0, 1, 0), "down": (0, -1, 0),
}


def main():
    if len(sys.argv) != 3:
        raise SystemExit("usage: inspect_ground_lamps.py <prepared.bbmodel> <textures-dir>")
    model_path = Path(sys.argv[1])
    texture_dir = Path(sys.argv[2])
    model = json.loads(model_path.read_text(encoding="utf-8-sig"))
    groups = index_groups(model)
    tree = [merge_node(n, groups) if isinstance(n, dict) else n
            for n in model.get("outliner", [])]
    elements = {e["uuid"]: e for e in model.get("elements", []) if isinstance(e, dict)}
    textures = model.get("textures", [])
    images = {}
    for index, texture in enumerate(textures):
        path = texture_dir / str(texture.get("name", ""))
        if path.is_file():
            images[index] = Image.open(path).convert("RGBA")

    hits = []

    def walk(nodes, parent, bone_name):
        for node in nodes:
            if isinstance(node, str):
                element = elements.get(node)
                if not element:
                    continue
                kind = element.get("type")
                if kind not in ("cube", "mesh") and not element.get("vertices"):
                    continue
                points = cube_vertices(element)
                if not points:
                    continue
                world = [transform(parent, p) for p in points]
                centre = [sum(p[i] for p in world) / len(world) for i in range(3)]
                for face_name, face in (element.get("faces") or {}).items():
                    texture_index = face.get("texture")
                    image = images.get(texture_index)
                    if image is None:
                        continue
                    rgb, count = face_colour(image, face.get("uv"))
                    kind = classify(rgb)
                    if kind:
                        axis = FACE_AXIS.get(str(face_name).lower(), (0, 0, 0))
                        hits.append({
                            "bone": bone_name, "face": face_name, "kind": kind,
                            "world_center": [round(v, 4) for v in centre],
                            "size": [round(max(p[i] for p in world) - min(p[i] for p in world), 4)
                                     for i in range(3)],
                            "rgb": rgb, "px": count, "axis": axis,
                        })
                continue
            if isinstance(node, dict):
                origin = [float(v) / 16.0 for v in (node.get("origin") or [0, 0, 0])[:3]]
                local = mat_mul(parent, mat_mul(mat_translate(*origin),
                                                mat_rotate(node.get("rotation") or [0, 0, 0])))
                child = mat_mul(local, mat_translate(-origin[0], -origin[1], -origin[2]))
                walk(node.get("children", []), child, str(node.get("name", "")))

    walk(tree, mat_identity(), "")
    # Lamp candidates: near the nose (+Z) or the tail (-Z) and facing outward.
    for hit in hits:
        z = hit["world_center"][2]
        if abs(z) < 1.0:
            continue
        print(f"{hit['kind']:5s} z={z:+.3f} y={hit['world_center'][1]:.3f} "
              f"x={hit['world_center'][0]:+.3f} size={hit['size']} "
              f"bone={hit['bone']} face={hit['face']} axis={hit['axis']} rgb={hit['rgb']} "
              f"px={hit['px']}")


if __name__ == "__main__":
    main()