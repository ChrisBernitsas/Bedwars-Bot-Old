Data Pipeline Overview
======================

Purpose
-------
Convert raw Bedwars telemetry logs (JSONL) into structured datasets suitable for imitation-learning experiments.

Target Formats
--------------
- **Intermediate**: newline-delimited JSON (existing `logs/YYYY-MM-DD/session_*.jsonl`).
- **Processed**: flattened CSV files stored under `data/processed/`, one row per tick containing state features and action labels.
- **Future**: optional Parquet/NPZ shards once feature schema stabilizes.

Feature Schema (per tick)
-------------------------
- `tick` – tick index within session.
- `time_ms` – system timestamp (UTC epoch ms).
- Player state
  - `pos_x`, `pos_y`, `pos_z`
  - `vel_x`, `vel_y`, `vel_z`
  - `yaw`, `pitch`, `yaw_delta`, `pitch_delta`
  - `on_ground`, `sprinting`, `sneaking`, `health`, `max_health`
- Economy/resource
  - `iron`, `gold`, `diamond`, `emerald`
- Input/action labels
  - `key_W`, `key_A`, `key_S`, `key_D`, `key_Space`, `key_Shift`, `key_Sprint`
  - `mouse_left`, `mouse_right`
  - `scroll_delta`
  - `target_type` (block/entity/none)
  - `target_name`
- Compliance metadata
  - `warn_yaw_unmatched`, `warn_pitch_unmatched`, `warn_yaw_hard`, `warn_pitch_hard`

Implementation Steps
--------------------
1. Iterate over JSONL entries, parse into Python dicts.
2. Extract required fields with sane defaults when missing.
3. Encode key presses into boolean columns.
4. Emit CSV rows; optionally batch multiple sessions into a single file when desired.
5. Record provenance (source log path, capture date) in file header/metadata file.
6. Feed processed CSVs into baseline training scripts (see `experiments/bc_baseline.py`) once meaningful gameplay data is available.

Next Extensions
---------------
- Add teammate/enemy context features (counts, distances) for richer input vectors.
- Incorporate inventory hotbar embeddings (one-hot items or learned IDs).
- Emit tensors/Parquet shards for direct ingestion by PyTorch/JAX data loaders.
- Generate train/val splits and action taxonomy stats.
- Capture additional action labels (e.g., hotbar slot selection, item use) for richer policy heads.
