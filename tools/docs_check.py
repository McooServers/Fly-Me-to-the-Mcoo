#!/usr/bin/env python3
"""Development-doc consistency check for Fly Me to the Mcoo.

Checks (fails with non-zero exit so it can gate commits / `gradle check`):
  1. AGENTS "当前基线" version matches gradle.properties mod_version.
  2. No un-marked stale terms (Velocity / D12 / G7 / 跨服) in AGENTS/REQUIREMENTS/FEASIBILITY
     (dated historical table rows are exempt).
  3. D12 must not still read "已确认 Velocity".
  4. Each of G1..G5 has an evidence file under docs/evidence/.
  5. Table rows contain no accidental " || " concatenation.
"""
import re
import sys
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
errors = []


def read(p):
    return (ROOT / p).read_text(encoding="utf-8")


# 1) version consistency
version = None
m = re.search(r"^mod_version=(.+)$", read("gradle.properties"), re.M)
if m:
    version = m.group(1).strip()
else:
    errors.append("gradle.properties: 缺少 mod_version")

baseline = next((l for l in read("AGENTS.md").splitlines() if "当前基线" in l), "")
if version and version not in baseline:
    errors.append(f"AGENTS.md 的“当前基线”未包含当前版本 {version}")

# 2) stale terms (skip dated history rows)
ALLOW = ["作废", "取消", "不做跨服", "单一生存服", "仅保留历史", "历史", "不跨服", "已改"]
STALE = re.compile(r"Velocity|D12|G7|跨服")
for fn in ["AGENTS.md", "REQUIREMENTS.md", "FEASIBILITY.md"]:
    for i, line in enumerate(read(fn).splitlines(), 1):
        s = line.strip()
        if s.startswith("| 2026-"):
            continue
        if STALE.search(line) and not any(a in line for a in ALLOW):
            errors.append(f"{fn}:{i}: 过时词未标注作废 -> {s[:80]}")

# 3) D12 contradiction
for fn in ["AGENTS.md", "REQUIREMENTS.md", "FEASIBILITY.md", "PLAN.md"]:
    for i, line in enumerate(read(fn).splitlines(), 1):
        if "Velocity" in line and "已确认" in line and "D12" in line:
            errors.append(f"{fn}:{i}: D12 仍写“已确认 Velocity”")

# 4) gate evidence
ev = ROOT / "docs" / "evidence"
names = [p.name.lower() for p in ev.glob("*")] if ev.is_dir() else []
gate_tokens = {"G1": ["g1"], "G2": ["g2"], "G3": ["g3"],
               "G4": ["g4-g5", "g4"], "G5": ["g4-g5", "g5"]}
for gate, toks in gate_tokens.items():
    if not any(any(t in n for t in toks) for n in names):
        errors.append(f"docs/evidence 缺少 {gate} 的证据文件")

# 5) table " || " concatenation
for fn in ["PLAN.md", "REQUIREMENTS.md", "AGENTS.md", "FEASIBILITY.md"]:
    for i, line in enumerate(read(fn).splitlines(), 1):
        if " || " in line:
            errors.append(f"{fn}:{i}: 表格出现 ' || ' 拼接")

if errors:
    print("docsCheck FAILED:")
    for e in errors:
        print("  -", e)
    sys.exit(1)

print(f"docsCheck OK (version={version})")