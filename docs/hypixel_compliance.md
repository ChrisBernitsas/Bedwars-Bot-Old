Hypixel Bedwars Compliance Checklist
===================================

Purpose
-------
Record conservative engineering constraints until the exact written Hypixel permission is stored and audited. This file is not the permission itself, and its example values are not approved deployment limits.

General Principles
------------------
- Only perform actions achievable through the standard Hypixel Bedwars client without packet manipulation or custom exploits.
- Maintain only explicitly approved reaction times, turn speeds, and input cadences; never execute instantaneous or perfectly predictive movements.
- Respect Hypixel’s fair play policies, including visibility rules, combat cooldowns, and resource collection limits.
- Preserve full auditability: log every action and compliance flag for post-match review.

Movement
--------
- Uphold vanilla speed caps for walking, sprinting, sneaking, swimming, and jumping.
- Observe natural acceleration/deceleration; no instant velocity changes or bunny-hop style boosts.
- Follow legitimate bridging patterns (e.g., W-tap, shift bridging) with realistic block placement intervals.
- Respond to knockback using recorded physics; no knockback cancellation.

- Route every future rotation through `ActionSafetyGate`; approved limits remain unresolved. The legacy `~360°` per-tick value was provisional and must not be enabled as a production limit.
- Rotate using accumulated mouse deltas, not direct angle assignment.
- Enforce the approved reaction-delay policy once it is supplied. The legacy `80–150 ms` example is unverified.

Perception & Awareness
----------------------
- Respond only to information visible to human players: line-of-sight entities, armor outlines, particles, scoreboard, chat events, and in-game sounds.
- Treat invisible players as unseen unless particles, footprints, hit markers, or trap alerts reveal them.
- Disallow ESP-style awareness of entity positions through blocks or beyond render distance.

Combat
------
- Honor attack cooldown timing; enforce minimum hit intervals consistent with 1.8.9 click limits.
- Restrict click rates to the approved range once supplied. The legacy `≤13 CPS` example is unverified.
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
- Use the F8 manual override to disable automation, release synthetic inputs, and latch the stop until explicit reset.

Current implementation status
-----------------------------
- Action execution is disabled by default.
- Movement/hotbar frames are the only represented action types and pass through `ActionSafetyGate`.
- Combat, attack/use, placement, and rotation automation are not implemented.
- Passive block observation does not request chunks or modify packet flow.
- Live autonomous testing remains blocked on the exact written permission and approved limits.

Review & Updates
----------------
- Revisit this checklist with Hypixel contacts after major client or server updates.
- Document any approved exceptions with timestamped sign-off before implementation.
