#!/usr/bin/env python3
"""
SOUNDIFF AutoEq Catalog Sync & Profile Generator
------------------------------------------------
Reads `data/autoeq_headphones.json`, optionally fetches missing models from
`jaakkopasanen/AutoEq` (master `results/INDEX.md` + `* FixedBandEQ.txt`) or
imports custom AutoEq FixedBandEQ.txt files, recomputes the 3 listening context
profiles (`nightBands`, `streetBands`, `fpsBands`) matching `ContextProfileResolver.kt`,
validates all schema invariants enforced by `HeadphoneCatalogTest.kt`, and writes
identical minified UTF-8 JSON to both:
  - smart-auto-eq/data/autoeq_headphones.json
  - smart-auto-eq/android/app/src/main/assets/autoeq_headphones.json
"""

from __future__ import annotations

import argparse
import json
import math
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

AUTOEQ_INDEX_URL = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/INDEX.md"
AUTOEQ_RAW_BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"

BANDS_10_HZ = [31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0]
NIGHT_OFFSET_5 = [-3.0, 1.5, -2.0, -8.0, -11.5]
STREET_OFFSET_5 = [-7.0, -3.5, 0.5, -3.0, -4.5]
FPS_OFFSET_5 = [-6.0, -2.0, 2.0, 4.5, 1.5]
ALLOWED_TYPES = {"In-ear", "TWS", "Chụp tai"}


def round_half_db(value: float) -> float:
    clamped = max(-12.0, min(12.0, value))
    # Match Kotlin's kotlin.math.round(x * 2) / 2
    return max(-12.0, min(12.0, math.floor(clamped * 2.0 + 0.5) / 2.0))


def compute_context_profiles(bands10: list[dict[str, float]]) -> tuple[list[float], list[float], list[float]]:
    base = [
        float(bands10[1]["gainDb"]),
        float(bands10[3]["gainDb"]),
        float(bands10[5]["gainDb"]),
        float(bands10[7]["gainDb"]),
        float(bands10[9]["gainDb"]),
    ]
    night = [round_half_db(base[i] * 0.35 + NIGHT_OFFSET_5[i]) for i in range(5)]
    street = [round_half_db(base[i] * 0.35 + STREET_OFFSET_5[i]) for i in range(5)]
    fps = [round_half_db(base[i] * 1.0 + FPS_OFFSET_5[i]) for i in range(5)]
    return night, street, fps


def make_id(name: str, existing_ids: set[str]) -> str:
    slug = re.sub(r"[^a-z0-9]+", "_", name.lower()).strip("_") or "headphone"
    candidate = slug
    idx = 2
    while candidate in existing_ids:
        candidate = f"{slug}_{idx}"
        idx += 1
    existing_ids.add(candidate)
    return candidate


def parse_fixed_band_eq(text: str) -> tuple[float, list[dict[str, float]]]:
    preamp = 0.0
    freq_gains: dict[int, float] = {}
    for line in text.splitlines():
        line = line.strip()
        if line.lower().startswith("preamp:"):
            m = re.search(r"([-+]?\d+(?:\.\d+)?)\s*dB", line, re.I)
            if m:
                preamp = float(m.group(1))
        elif line.lower().startswith("filter"):
            m = re.search(r"Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([-+]?\d+(?:\.\d+)?)\s*dB", line, re.I)
            if m:
                fc = int(round(float(m.group(1))))
                gain = round(float(m.group(2)), 1)
                freq_gains[fc] = gain

    bands10: list[dict[str, float]] = []
    for target_hz in BANDS_10_HZ:
        nearest_fc = min(freq_gains.keys(), key=lambda f: abs(f - target_hz)) if freq_gains else int(target_hz)
        gain = freq_gains.get(nearest_fc, 0.0) if abs(nearest_fc - target_hz) <= max(15.0, target_hz * 0.25) else 0.0
        bands10.append({"freqHz": target_hz, "gainDb": round(gain, 1)})
    return round(preamp, 1), bands10


def infer_type(rel_path: str, name: str) -> str:
    low_path = rel_path.lower()
    low_name = name.lower()
    tws_hints = ("tws", "airpods", "buds", "freebuds", "liberty", "space a40", "p25i", "p40i", "p20i", "r50i", "a20i", "a30i", "sleep a20")
    if "over-ear" in low_path or "on-ear" in low_path:
        return "Chụp tai"
    if any(h in low_name for h in tws_hints):
        return "TWS"
    return "In-ear"


def parse_autoeq_index(index_md: str) -> list[tuple[str, str, str]]:
    pattern = re.compile(r"^- \[([^\]]+)\]\(\./([^\)]+)\)\s+by\s+(.+?)(?:\s+on\s+.*)?$", re.M)
    return [(m.group(1).strip(), m.group(2).strip(), m.group(3).strip()) for m in pattern.finditer(index_md)]


def validate_catalog(entries: list[dict[str, Any]]) -> list[str]:
    errors: list[str] = []
    seen_ids: set[str] = set()
    for idx, hp in enumerate(entries):
        hid = hp.get("id", "")
        if not isinstance(hid, str) or not hid.strip() or hid in seen_ids:
            errors.append(f"[{idx}] invalid or duplicate id={hid!r}")
        seen_ids.add(hid)
        if not str(hp.get("name", "")).strip():
            errors.append(f"[{idx}] blank name for {hid}")
        if hp.get("type") not in ALLOWED_TYPES:
            errors.append(f"[{idx}] invalid type={hp.get('type')!r} for {hid}")
        if not str(hp.get("measurementSource", "")).strip():
            errors.append(f"[{idx}] blank measurementSource for {hid}")
        bands10 = hp.get("bands10", [])
        if len(bands10) != 10:
            errors.append(f"[{idx}] expected 10 bands for {hid}, got {len(bands10)}")
        for ctx_key in ("nightBands", "streetBands", "fpsBands"):
            ctx_vals = hp.get(ctx_key)
            if not isinstance(ctx_vals, list) or len(ctx_vals) != 5:
                errors.append(f"[{idx}] invalid {ctx_key} length for {hid}")
            elif any(not isinstance(v, (int, float)) or math.isnan(v) or v < -12.0 or v > 12.0 for v in ctx_vals):
                errors.append(f"[{idx}] out-of-range {ctx_key} for {hid}: {ctx_vals}")
    return errors


def fetch_text(url: str, timeout: int = 20) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": "SOUNDIFF-CatalogSync/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read().decode("utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="Sync & validate SOUNDIFF AutoEq catalog")
    parser.add_argument("--root", default="smart-auto-eq", help="Path to smart-auto-eq root")
    parser.add_argument("--verify-only", action="store_true", help="Only validate existing JSON files")
    parser.add_argument("--sync-autoeq", action="store_true", help="Fetch missing models from jaakkopasanen/AutoEq")
    parser.add_argument("--add-fixed-band", action="append", default=[], help="Import custom FixedBandEQ.txt as name|type|source|path")
    parser.add_argument("--limit-new", type=int, default=50, help="Max new AutoEq models to fetch per run")
    args = parser.parse_args()

    root = Path(args.root).resolve()
    data_path = root / "data" / "autoeq_headphones.json"
    assets_path = root / "android" / "app" / "src" / "main" / "assets" / "autoeq_headphones.json"

    data_raw = data_path.read_text(encoding="utf-8")
    assets_raw = assets_path.read_text(encoding="utf-8")
    entries: list[dict[str, Any]] = json.loads(data_raw)

    errors = validate_catalog(entries)
    if errors:
        print("Catalog validation FAILED:", "\n".join(errors[:20]), sep="\n", file=sys.stderr)
        return 1

    if data_raw != assets_raw:
        print("WARNING: data/ and assets/ autoeq_headphones.json differ!", file=sys.stderr)
        if args.verify_only:
            return 1

    if args.verify_only:
        print(f"OK: {len(entries)} profiles valid and byte-for-byte synced.")
        return 0

    existing_ids = {hp["id"] for hp in entries}
    existing_names = {hp["name"].strip().lower() for hp in entries}
    added = 0

    if args.sync_autoeq:
        print("Fetching AutoEq INDEX.md ...")
        index_md = fetch_text(AUTOEQ_INDEX_URL)
        rows = parse_autoeq_index(index_md)
        new_rows = [r for r in rows if r[0].strip().lower() not in existing_names][: args.limit_new]
        print(f"AutoEq INDEX entries: {len(rows)} | New unique names to add: {len(new_rows)}")
        for name, rel_path, source in new_rows:
            encoded_file = urllib.parse.quote(f"{name} FixedBandEQ.txt")
            eq_url = f"{AUTOEQ_RAW_BASE}/{rel_path}/{encoded_file}"
            try:
                eq_text = fetch_text(eq_url)
                preamp, bands10 = parse_fixed_band_eq(eq_text)
                night, street, fps = compute_context_profiles(bands10)
                entries.append({
                    "id": make_id(name, existing_ids),
                    "name": name,
                    "type": infer_type(rel_path, name),
                    "measurementSource": source,
                    "preampDb": preamp,
                    "bands10": bands10,
                    "nightBands": night,
                    "streetBands": street,
                    "fpsBands": fps,
                })
                existing_names.add(name.strip().lower())
                added += 1
                print(f"  + Added {name} ({source})")
            except Exception as exc:
                print(f"  ! Skipped {name}: {exc}", file=sys.stderr)

    for spec in args.add_fixed_band:
        parts = spec.split("|", 3)
        if len(parts) != 4:
            print(f"Invalid --add-fixed-band '{spec}', expected name|type|source|path", file=sys.stderr)
            return 1
        name, hp_type, source, file_str = [p.strip() for p in parts]
        if hp_type not in ALLOWED_TYPES:
            print(f"Invalid type '{hp_type}' (allowed: {sorted(ALLOWED_TYPES)})", file=sys.stderr)
            return 1
        if name.lower() in existing_names:
            print(f"Skipping existing headphone: {name}")
            continue
        eq_text = Path(file_str).read_text(encoding="utf-8")
        preamp, bands10 = parse_fixed_band_eq(eq_text)
        night, street, fps = compute_context_profiles(bands10)
        entries.append({
            "id": make_id(name, existing_ids),
            "name": name,
            "type": hp_type,
            "measurementSource": source,
            "preampDb": preamp,
            "bands10": bands10,
            "nightBands": night,
            "streetBands": street,
            "fpsBands": fps,
        })
        existing_names.add(name.lower())
        added += 1
        print(f"  + Added from file: {name} ({hp_type})")

    post_errors = validate_catalog(entries)
    if post_errors:
        print("Post-update validation FAILED:", "\n".join(post_errors[:20]), sep="\n", file=sys.stderr)
        return 1

    minified = json.dumps(entries, ensure_ascii=False, separators=(",", ":"))
    if added > 0 or data_raw != assets_raw:
        data_path.write_text(minified, encoding="utf-8")
        assets_path.write_text(minified, encoding="utf-8")
        print(f"Wrote {len(entries)} profiles (+{added} new) to data/ and assets/.")
    else:
        print(f"No new profiles added; catalog already up to date ({len(entries)} profiles).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
