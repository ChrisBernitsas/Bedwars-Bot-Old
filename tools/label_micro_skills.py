#!/usr/bin/env python3
"""Auto-label micro-skills (bridging, fireball jump) from processed CSV logs.

Heuristics-only, offline. Produces segment labels with start/end ticks.
"""

import argparse
from pathlib import Path
from typing import List, Dict, Any

import pandas as pd


def load_csv(path: Path) -> pd.DataFrame:
    df = pd.read_csv(path)
    # Ensure required columns exist with defaults
    req = [
        "tick",
        "pos_x","pos_y","pos_z",
        "vel_x","vel_y","vel_z",
        "yaw","pitch","yaw_delta","pitch_delta",
        "mouse_right","key_Shift","on_ground",
        "target_type","target_name",
        "scroll_delta",
    ]
    for c in req:
        if c not in df.columns:
            df[c] = 0 if c != "target_type" and c != "target_name" else ""
    return df


def detect_bridging(df: pd.DataFrame) -> List[Dict[str, Any]]:
    """Detect speed-bridging segments based on placement cadence and movement.

    Heuristics:
    - frequent right-click-at-block targets (proxy for placements)
    - relatively flat pitch (-40..0) and small yaw changes
    - mostly constant Y and forward motion on ground (or sneaking)
    - ends when placement attempts stop for a brief window or terrain changes
    """
    placements = (df["mouse_right"].astype(bool)) & (df["target_type"] == "block")
    flat_pitch = (df["pitch"] >= -40) & (df["pitch"] <= 0)
    low_yaw_delta = (df["yaw_delta"].abs() < 25)
    on_ground = df["on_ground"].astype(bool)
    sneaking = df.get("key_Shift", pd.Series([False]*len(df))).astype(bool)

    candidate = placements & flat_pitch & low_yaw_delta & (on_ground | sneaking)
    # Smooth with a rolling window to tolerate dropped ticks
    roll = candidate.rolling(window=5, min_periods=1).mean()
    active = roll > 0.4

    segments: List[Dict[str, Any]] = []
    in_seg = False
    start_tick = None
    prev_y = None
    for i, (tick, act) in enumerate(zip(df["tick"], active)):
        if act and not in_seg:
            in_seg = True
            start_tick = int(tick)
            prev_y = df.loc[i, "pos_y"]
        elif in_seg and not act:
            end_tick = int(df.loc[i, "tick"])  # end boundary non-inclusive
            # Validate segment length and terrain stability
            if end_tick - start_tick >= 8:
                seg_df = df[(df["tick"] >= start_tick) & (df["tick"] < end_tick)]
                y_var = seg_df["pos_y"].max() - seg_df["pos_y"].min()
                if y_var < 1.1:  # mostly flat
                    segments.append({"label": "bridge", "start_tick": start_tick, "end_tick": end_tick})
            in_seg = False
            start_tick = None
            prev_y = None

    # close segment at end
    if in_seg and start_tick is not None:
        end_tick = int(df.iloc[-1]["tick"]) + 1
        if end_tick - start_tick >= 8:
            seg_df = df[(df["tick"] >= start_tick) & (df["tick"] < end_tick)]
            y_var = seg_df["pos_y"].max() - seg_df["pos_y"].min()
            if y_var < 1.1:
                segments.append({"label": "bridge", "start_tick": start_tick, "end_tick": end_tick})

    return segments


def detect_fireball_jump(df: pd.DataFrame) -> List[Dict[str, Any]]:
    """Detect fireball jumps via right-click + subsequent positive vel_y spike."""
    segments: List[Dict[str, Any]] = []
    # Simple proxy: right-click any target and within next 3 ticks, vel_y increases sharply
    for i in range(len(df) - 3):
        if bool(df.iloc[i]["mouse_right"]):
            v0 = float(df.iloc[i]["vel_y"])
            v1 = float(df.iloc[i+1]["vel_y"])
            v2 = float(df.iloc[i+2]["vel_y"])
            if (v1 > v0 + 0.35) or (v2 > v0 + 0.35):
                start_tick = int(df.iloc[i]["tick"]) - 1
                end_tick = int(df.iloc[min(i+6, len(df)-1)]["tick"]) + 1
                segments.append({"label": "fireball_jump", "start_tick": start_tick, "end_tick": end_tick})
    return segments


def label_file(csv_path: Path, out_dir: Path) -> Path:
    df = load_csv(csv_path)
    bridge = detect_bridging(df)
    fbj = detect_fireball_jump(df)
    segs = bridge + fbj
    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / (csv_path.stem + "_labels.csv")
    pd.DataFrame(segs).to_csv(out_path, index=False)
    print(f"Labeled {csv_path.name}: {len(segs)} segments -> {out_path}")
    return out_path


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("inputs", nargs="+", type=Path, help="Processed CSVs or directories")
    ap.add_argument("--out", "-o", type=Path, default=Path("data/labels"))
    args = ap.parse_args()

    files: List[Path] = []
    for p in args.inputs:
        if p.is_dir():
            files.extend(sorted(p.glob("*.csv")))
        else:
            files.append(p)

    for f in files:
        label_file(f, args.out)


if __name__ == "__main__":
    main()

