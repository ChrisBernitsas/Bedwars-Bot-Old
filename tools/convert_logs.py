#!/usr/bin/env python3
"""Convert Bedwars Bot JSONL logs into flattened CSV rows for imitation learning."""

import argparse
import csv
import json
from pathlib import Path
from typing import Iterable, Dict, Any, List

KEYS = ["W", "A", "S", "D", "Space", "Shift", "Sprint"]
WARNING_FLAGS = {
    "yaw-delta-unmatched": "warn_yaw_unmatched",
    "pitch-delta-unmatched": "warn_pitch_unmatched",
    "yaw-delta-hard-limit": "warn_yaw_hard",
    "pitch-delta-hard-limit": "warn_pitch_hard",
    "yaw-delta-improbable": "warn_yaw_improbable",
    "pitch-delta-improbable": "warn_pitch_improbable",
}


def iter_rows(jsonl_path: Path) -> Iterable[Dict[str, Any]]:
    with jsonl_path.open() as fh:
        for line in fh:
            data = json.loads(line)
            player = data.get("player", {})
            input_state = data.get("input", {})
            inventory = data.get("inventory", {})
            resources = inventory.get("resources", {})
            target = input_state.get("target") or {}
            warnings = data.get("complianceWarnings", [])

            row = {
                "source_path": str(jsonl_path),
                "tick": data.get("tickIndex"),
                "time_ms": data.get("systemTimeMillis"),
                "pos_x": player.get("x"),
                "pos_y": player.get("y"),
                "pos_z": player.get("z"),
                "vel_x": player.get("motionX"),
                "vel_y": player.get("motionY"),
                "vel_z": player.get("motionZ"),
                "yaw": player.get("yaw"),
                "pitch": player.get("pitch"),
                "yaw_delta": player.get("yawDelta"),
                "pitch_delta": player.get("pitchDelta"),
                "on_ground": player.get("onGround"),
                "sprinting": player.get("sprinting"),
                "sneaking": player.get("sneaking"),
                "health": player.get("health"),
                "max_health": player.get("maxHealth"),
                "iron": resources.get("iron"),
                "gold": resources.get("gold"),
                "diamond": resources.get("diamond"),
                "emerald": resources.get("emerald"),
                "mouse_left": bool(input_state.get("leftMouse")),
                "mouse_right": bool(input_state.get("rightMouse")),
                "scroll_delta": input_state.get("scrollDelta", 0),
                "target_type": target.get("type"),
                "target_name": target.get("name"),
            }

            pressed = set(input_state.get("keys", []))
            for key in KEYS:
                row[f"key_{key}"] = key in pressed

            for flag, column in WARNING_FLAGS.items():
                row[column] = flag in warnings

            yield row


def write_csv(rows: Iterable[Dict[str, Any]], out_path: Path) -> None:
    rows = list(rows)
    if not rows:
        print(f"No rows to write for {out_path}")
        return
    fieldnames: List[str] = list(rows[0].keys())
    with out_path.open("w", newline="") as fh:
        writer = csv.DictWriter(fh, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(rows)
    print(f"Wrote {len(rows)} rows -> {out_path}")


def convert_file(jsonl_path: Path, output_dir: Path) -> Path:
    output_dir.mkdir(parents=True, exist_ok=True)
    out_name = jsonl_path.stem + ".csv"
    out_path = output_dir / out_name
    rows = list(iter_rows(jsonl_path))
    write_csv(rows, out_path)
    return out_path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("inputs", nargs="+", type=Path, help="JSONL log files or directories containing them")
    parser.add_argument("--output", "-o", type=Path, default=Path("data/processed"), help="Destination directory for CSV outputs")
    args = parser.parse_args()

    jsonl_files: List[Path] = []
    for path in args.inputs:
        if path.is_dir():
            jsonl_files.extend(sorted(path.rglob("session_*.jsonl")))
        elif path.suffix == ".jsonl":
            jsonl_files.append(path)
        else:
            print(f"Skipping unsupported path: {path}")

    if not jsonl_files:
        print("No JSONL files found.")
        return

    for jsonl in jsonl_files:
        convert_file(jsonl, args.output)


if __name__ == "__main__":
    main()
