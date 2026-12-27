#!/usr/bin/env python3
"""Assemble FactsRepository.kt from committed parts if present."""
from pathlib import Path
ROOT = Path(__file__).resolve().parent
parts = sorted(ROOT.glob("MCQBooks/app/src/main/java/com/mcqbooks/study/data/facts/FactsRepository.kt.part.*"))
if not parts:
    print("no FactsRepository parts; using committed file")
    raise SystemExit(0)
dest = ROOT / "MCQBooks/app/src/main/java/com/mcqbooks/study/data/facts/FactsRepository.kt"
data = "".join(p.read_text(encoding="utf-8") for p in parts)
dest.write_text(data, encoding="utf-8")
print(f"assembled FactsRepository.kt from {len(parts)} parts ({len(data)} bytes)")
if "markFactStudied" not in data or "screenOrderUnits" not in data:
    raise SystemExit("assembled FactsRepository incomplete")
