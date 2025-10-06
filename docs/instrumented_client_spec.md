Instrumented Forge Client Spec
==============================

Purpose
-------
Create a Forge mod extension that records Bedwars match telemetry while preserving Hypixel-approved, human-like behavior constraints. Output should feed the imitation-learning dataset and downstream QA tooling.

High-Level Architecture
-----------------------
1. Event Collector: subscribes to Forge/Minecraft events each tick (`ClientTickEvent`, `RenderWorldLastEvent`, `PlayerInteractEvent`) and captures relevant raw data.
2. State Snapshot Builder: normalizes raw data into structured snapshots (world, entities, inventories, scoreboard, status effects).
3. Input Recorder: intercepts local player inputs (keyboard/mouse) with timestamps synchronized to game ticks.
4. Session Manager: maintains session metadata (player, party, map, start/end times) and orchestrates file writing/rotation.
5. Writer Pipeline: buffers snapshots and inputs, flushes to append-only JSONL/Parquet with compression and integrity checks.

Data Capture Checklist
----------------------
- **Tick index**: monotonically increasing counter per world load.
- **Timestamp**: wall-clock UTC and in-game tick duration (ms).
- **Player pose**: position (x,y,z), velocity vector, yaw/pitch, sneaking/sprinting states.
- **Inputs**: pressed keys, mouse buttons, scroll events, target block/entity raycast result, raw mouse deltas (deltaX/deltaY), expected yaw/pitch delta based on sensitivity.
- **Inventory & hotbar**: item ids, counts, durability, selected slot, armor contents.
- **Economy**: resource counts (iron/gold/emerald/diamond), forge tier, team upgrades, trap states.
- **World context**: nearby block IDs within configurable radius (e.g., 20×20×10), void markers, bed status, team islands, generators.
- **Entities**: teammates/enemies with UUID, position, velocity, health, armor set, held item, look direction, invisibility status (only if visible via particles/effects).
- **Scoreboard & timers**: objective values, phase timers (bed destruction, dragon), kill counts.
- **Particle/sound cues**: record invisibility particles, footsteps, fireball launches when client receives them.
- **Network events**: packet ids for significant server messages (shop opens, trap triggers) without modifying packet flow.

Compliance Guards
-----------------
- Throttle rotation capture and playback to enforce `≤240°/s` yaw/pitch acceleration.
- Ignore entities/players flagged invisible unless particles or hit markers occur.
- Record—but never alter—incoming/outgoing packets; use Forge hooks without raw socket access.
- Validate that input recorder logs only legitimate key/mouse events; forbid synthetic automation shortcuts at the logging layer.

File Structure
--------------
```
logs/
  YYYY-MM-DD/
    session_<timestamp>_<map>_<uuid>.jsonl
    session_<timestamp>_<map>_<uuid>.meta.json
```
- `.jsonl`: newline-delimited JSON snapshots with schema keys from the data checklist.
- `.meta.json`: session summary (player UUID, teammate UUIDs, map rotation, client version, mod git hash, compliance flags).
- Optional Parquet export for training pipelines once schema validated.

Tick Snapshot Schema (JSON) Example
-----------------------------------
```json
{
  "tick": 1234,
  "time_utc": "2024-05-01T12:34:56.789Z",
  "player": {
    "pos": [12.5, 65.0, -48.2],
    "rot": {"yaw": 135.2, "pitch": -10.5, "yaw_rate": 90.1, "pitch_rate": 32.4},
    "motion": [0.12, -0.08, 0.40],
    "states": {"sprinting": true, "sneaking": false, "on_ground": true}
  },
  "input": {
    "keys": ["W", "Space"],
    "mouse_buttons": ["LMB"],
    "mouse_delta": [185, -98],
    "expected_yaw_delta": 147.2,
    "expected_pitch_delta": 78.0,
    "sensitivity": 0.5,
    "scroll": 0,
    "target": {"type": "block", "id": "minecraft:wool", "pos": [13, 65, -47]}
  },
  "inventory": {
    "hotbar": ["iron_sword", "wool", "fireball", null, null, null, null, null, null],
    "counts": {"iron_ingot": 24, "gold_ingot": 6, "diamond": 1, "emerald": 0},
    "armor": ["iron_boots", "chainmail_leggings", "iron_chestplate", "iron_helmet"]
  },
  "team": {
    "color": "Blue",
    "bed_status": "intact",
    "upgrades": {"sharpness": true, "protection": 2, "haste": 1, "forge": 2},
    "traps": ["alarm"]
  },
  "world": {
    "map": "Sorcery",
    "phase_timer": {"emerald": 145, "diamond": 35, "bed_break": 320},
    "blocks": "base64://...",
    "generators": [{"type": "diamond", "pos": [32, 65, 32], "cooldown": 9.2}]
  },
  "entities": [
    {
      "uuid": "enemy-uuid-1",
      "team": "Red",
      "pos": [45.1, 65.0, -10.0],
      "velocity": [0.05, 0.0, -0.18],
      "health": 20,
      "armor": ["iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"],
      "held_item": "stone_sword",
      "look": {"yaw": 90.0, "pitch": 5.0},
      "visible": true
    },
    {
      "uuid": "teammate-uuid-1",
      "team": "Blue",
      "pos": [5.7, 64.0, -25.6],
      "velocity": [-0.1, 0.0, 0.0],
      "health": 16,
      "armor": ["leather_helmet", "leather_chestplate", "leather_leggings", "leather_boots"],
      "held_item": "fireball",
      "look": {"yaw": 180.0, "pitch": 0.0},
      "visible": true
    }
  ],
  "events": [{"type": "sound", "id": "fireball.launch", "pos": [10, 65, -30]}]
}
```

Implementation Tasks
--------------------
1. Scaffold Forge mod module with lifecycle hooks to start/stop session manager on world join/leave.
2. Implement input recorder using `KeyBinding` polling and `MouseHelper` deltas synchronized to `ClientTickEvent`.
3. Build state snapshot builder aggregating data from `Minecraft.getMinecraft()` world/player references.
4. Serialize snapshots asynchronously (executor queue) to avoid frame drops; ensure graceful shutdown flush.
5. Add compliance assertions (e.g., rotation rate monitor) to log warnings and mark sessions invalid if breached.
6. Create unit/integration tests using replayed tick data or mock world states to validate schema integrity.
7. Provide command (`/bwlog status`) to inspect logging in-game and surface any compliance warnings.

Validation Plan
---------------
- Dry-run in offline world to confirm logs contain every tick with stable timing.
- Run controlled Hypixel match, verify no false detection or banned behavior, and review output for accuracy.
- Compare human POV playback with logged data via visualizer to ensure realism constraints (turn rates, invisibility handling) hold.

Dependencies & Tooling
----------------------
- Minecraft Forge 1.8.9 modding environment (matching Hypixel baseline).
- Gson/Jackson for JSON serialization (or Apache Avro/Parquet once schema stabilized).
- Optional: LZ4/Zstandard compression for log files.
- QA utility: simple Java/Python script to read logs and produce summary statistics.
