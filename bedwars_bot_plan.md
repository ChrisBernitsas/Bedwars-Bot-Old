Bedwars Bot Development Plan
=============================

Objectives & Constraints
-------------------------
- Build a Hypixel-compliant Bedwars automation bot that plays at or above top human skill while keeping the total budget under $100.
- Maintain clear auditability for Hypixel collaboration: log every deployment, ensure manual override, and keep source controlled.
- Optimize for local development: favor open-source tooling, single-GPU training bursts, and minimal recurring cloud spend.
- Respect Hypixel realism guidelines: no superhuman visibility, no head snapping, only actions achievable by legitimate players.

Phase 1: Foundation & Data Capture
----------------------------------
1. Regulatory alignment: document Hypixel-approved behaviors, restricted actions, and success metrics (win rate, bed defense breaches, clutch survival).
   - Capture explicit constraints: human-like turn rates, invisibility handling limited to legitimate cues, no packet manipulation beyond standard clients.
   - Compliance checklist (maintain as a living document):
     * Movement: respect vanilla speed caps, sprint rules, knockback physics, and bridging cadence; no motion beyond what a human keyboard/mouse could produce.
     * Rotation: cap yaw/pitch acceleration to human-like limits (e.g., <240°/s with easing) and avoid instantaneous target snaps.
     * Perception: only react to information a legitimate client exposes (line of sight, particles, sound events, scoreboard); never infer invisible players without revealed cues.
     * Combat: honor attack cooldowns, click-rate ceilings, and weapon ranges; no automated block hitting or packet injection.
     * Utility: trigger traps, shop actions, and hotbar swaps through standard GUI interactions; obey cooldowns and animation delays.
     * Networking: send packets at vanilla cadence with Forge client wrappers only; forbid custom protocol shortcuts or server-exposed debug endpoints.
2. Instrumented client:
   - Forge mod hooks record incoming packets, scoreboard, entity states, inventory, and camera orientation each tick.
   - Capture player inputs with tick timestamps for precise state→action datasets.
   - Store map metadata (layouts, generator timings, shop pricing) in versioned config files.
3. Storage & tooling:
   - Serialize sessions to JSONL or Parquet; include session metadata (map, party size, skill tier).
   - Build replay/visualizer utilities for rapid data QA.

Phase 2: Imitation Learning Baseline
------------------------------------
1. Feature engineering:
   - Spatial grids for blocks/void (flattened 2.5D arrays or egocentric slices).
   - Tabular features for economy (resources, upgrades), team status, and timers.
2. Model prototype:
   - Lightweight perception stack (CNN or sparse voxel encoder) feeding a transformer/MLP policy head.
   - Predict discrete action bundles (movement, attack, utility usage) with optional continuous parameters.
3. Training loop:
   - Run behavior cloning on collected sessions using PyTorch; target one consumer GPU session (local or short-term cloud) under $20.
   - Hold out validation matches to monitor action accuracy and situational metrics (bridge success, clutch response).
4. Offline evaluation:
   - Plug the policy into a sandboxed replay runner to verify decision latency and rule compliance before live tests.

Phase 3: Targeted Improvements & Self-Play Integration
------------------------------------------------------
1. Gap analysis: review failure cases (e.g., void fighting, fireball timing) and gather focused additional data.
2. Self-play plan:
   - Stand up a minimal Bedwars simulator using recorded lobbies or a mirrored server instance for controlled scrimmages.
   - Employ offline RL or self-play fine-tuning only after the imitation baseline is stable, to refine long-horizon strategy and PvP micro.
   - Constrain self-play budget by using truncated rollouts and running on existing hardware; pause if cost/time exceed expected gains.
3. Hybrid policy: blend supervised policy with RL adjustments (e.g., advantage-weighted regression) for safe incremental upgrades.

Phase 4: Client Integration & Deployment
----------------------------------------
1. Inference module:
   - Export best checkpoint to ONNX; embed onnxruntime (lightweight) inside the Forge mod.
   - Guarantee sub-tick decision latency (<50 ms) with batching safeguards and manual fallback behaviors.
2. Safety systems:
   - Implement watchdog timers, manual override hotkeys, and action rate limiters to meet Hypixel standards.
   - Log every action and state snapshot for post-match audit.
3. Testing regimen:
   - Automated regression scenarios (rush, defense, late-game clutch) run before each release.
   - Controlled live matches with progressive complexity, collecting telemetry for validation.

Phase 5: Continuous Improvement
-------------------------------
1. Feedback loop: analyze telemetry, prioritize failure themes, queue targeted data collection or model tweaks.
2. Versioning: maintain changelog, data catalog, and model registry with reproducible training scripts.
3. Budget tracking: record compute spend per training run; cap total project cost under $100 by reusing hardware and leveraging spot/preemptible instances only when necessary.

Immediate Next Actions
----------------------
1. Flesh out Hypixel requirements document and confirm compliance expectations (see docs/hypixel_compliance.md).
2. Implement Forge logging hooks per docs/instrumented_client_spec.md and validate end-to-end tick capture.
3. Finalize the data schema and draft the imitation-learning training notebook leveraging processed datasets (see tools/convert_logs.py and data/processed/).
