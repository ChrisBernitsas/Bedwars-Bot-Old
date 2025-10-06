Hypixel Bedwars Compliance Checklist
===================================

Purpose
-------
Provide an authoritative reference for behavior limits the Bedwars bot must follow to remain indistinguishable from a legitimate player and aligned with Hypixel’s guidelines.

General Principles
------------------
- Only perform actions achievable through the standard Hypixel Bedwars client without packet manipulation or custom exploits.
- Maintain human-like reaction times, turn speeds, and input cadences; never execute instantaneous or perfectly predictive movements.
- Respect Hypixel’s fair play policies, including visibility rules, combat cooldowns, and resource collection limits.
- Preserve full auditability: log every action and compliance flag for post-match review.

Movement
--------
- Uphold vanilla speed caps for walking, sprinting, sneaking, swimming, and jumping.
- Observe natural acceleration/deceleration; no instant velocity changes or bunny-hop style boosts.
- Follow legitimate bridging patterns (e.g., W-tap, shift bridging) with realistic block placement intervals.
- Respond to knockback using recorded physics; no knockback cancellation.

- Limit yaw/pitch spikes by ensuring large rotations are paired with actual mouse movement; hard-stop anything exceeding ~360° in a single tick (~7200°/s).
- Rotate using accumulated mouse deltas, not direct angle assignment.
- Incorporate minimal reaction delay (e.g., 80–150 ms) between visual cue and rotation when tracking opponents.

Perception & Awareness
----------------------
- Respond only to information visible to human players: line-of-sight entities, armor outlines, particles, scoreboard, chat events, and in-game sounds.
- Treat invisible players as unseen unless particles, footprints, hit markers, or trap alerts reveal them.
- Disallow ESP-style awareness of entity positions through blocks or beyond render distance.

Combat
------
- Honor attack cooldown timing; enforce minimum hit intervals consistent with 1.8.9 click limits.
- Restrict click rates to human-achievable ranges (e.g., ≤13 CPS) with natural jitter.
- Use standard hit registration via left-click; no automated block hitting or multi-hit macros.
- Respect weapon reach, critical timing, and block placement delays during fights.

Utility & Interactions
----------------------
- Interact with villagers, shops, and chests using standard GUI flows (open menu, select item, confirm).
- Trigger traps and consumables only after legitimate activation cues; no pre-emptive packet triggers.
- Manage inventory with realistic hotbar swaps and item drops; include slight delays for menu navigation.

Building & Block Placement
--------------------------
- Enforce block placement cooldowns and reach limits; no placing through entities or at impossible angles.
- Support legitimate bridging styles (straight, diagonal, speed-bridge) with realistic misplacement frequency for training data realism.

Networking
----------
- Send packets at vanilla cadence through Forge client APIs; do not batch or spoof server communications.
- Avoid manipulating latency, packet order, or spoofed keep-alives.
- Reject any code paths that craft custom packets beyond Hypixel’s allowed set.

Telemetry & Enforcement
-----------------------
- Mark sessions invalid if compliance guards detect violations (e.g., rotation spikes, invis detection anomalies).
- Store compliance flags alongside logs for Hypixel audit.
- Include manual override hotkey to disable automation immediately if irregular behavior is detected.

Review & Updates
----------------
- Revisit this checklist with Hypixel contacts after major client or server updates.
- Document any approved exceptions with timestamped sign-off before implementation.
