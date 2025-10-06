Automatic Micro‑Skill Labeling
==============================

Goal
----
Infer labels for common micro‑skills (e.g., bridging, fireball jump) from captured logs without manual annotation. These labels can supervise either (a) short skill‑policies directly, or (b) a high‑level policy that selects skills.

Approach
--------
- Use offline heuristics on the processed CSVs to find segments:
  - Bridging: frequent right‑clicks at blocks, flat pitch (−40..0°), small yaw changes, mostly constant Y, on‑ground or sneaking.
  - Fireball jump: right‑click followed by a positive vertical velocity spike within a couple of ticks.
- Export segments as `start_tick`, `end_tick`, `label` rows alongside the source file for easy joins during training.

Usage
-----
- Convert logs if needed: `python3 tools/convert_logs.py run/logs/<date>`
- Generate labels: `python3 tools/label_micro_skills.py data/processed -o data/labels`
- Inspect outputs under `data/labels/*.csv`.

Next Steps
----------
- Add more detectors: TNT drop, pearl, ladder clutch, block‑trap, gapple usage.
- Improve precision using held‑item ids and neighbor block diffs (optional future instrumentation).
- Train either:
  - Per‑skill behavior cloning (conditioned on `label`), or
  - A hierarchical policy: high‑level selects skill; low‑level executes.

Notes
-----
Heuristics intentionally trade recall for precision; prefer fewer, cleaner segments over noisy labels. You can always re‑run on new sessions as the detectors improve.

