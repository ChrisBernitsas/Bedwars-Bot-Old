#!/usr/bin/env python3
"""Summarize Bedwars Bot telemetry logs for quick QA."""

import argparse
import json
from collections import Counter
from pathlib import Path


def analyze(path: Path) -> None:
    total = 0
    yaw_max = 0.0
    pitch_max = 0.0
    warnings = Counter()
    entities = Counter()
    keys_pressed = Counter()

    with path.open() as fh:
        for line in fh:
            data = json.loads(line)
            total += 1

            player = data.get("player", {})
            yaw = abs(player.get("yawRate", 0.0))
            pitch = abs(player.get("pitchRate", 0.0))
            yaw_max = max(yaw_max, yaw)
            pitch_max = max(pitch_max, pitch)

            warnings.update(data.get("complianceWarnings", []))

            for entity in data.get("entities", []):
                entities.update([entity.get("team") or "unassigned"])

            input_state = data.get("input", {})
            keys_pressed.update(input_state.get("keys", []))

    print(f"file: {path.name}")
    print(f"ticks: {total}")
    print(f"max yaw rate: {yaw_max:.3f}")
    print(f"max pitch rate: {pitch_max:.3f}")
    print(f"warnings: {dict(warnings)}")
    print(f"entities seen: {dict(entities)}")
    print(f"most common keys: {keys_pressed.most_common(5)}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path, help="Path to session_*.jsonl log file")
    args = parser.parse_args()
    analyze(args.log)


if __name__ == "__main__":
    main()
