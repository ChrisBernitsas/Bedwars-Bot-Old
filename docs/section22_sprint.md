# Section 22 foundation sprint

## Scope delivered

This sprint establishes the smallest coherent Forge-side foundation:

- Explicit `DISABLED`, `OBSERVE`, `SHADOW`, `ASSIST`, and `AUTONOMOUS` modes.
- A latched F8 manual override with an immediate synthetic-input release path.
- Immutable movement/hotbar `InputFrame` values.
- An `InputController` that uses Minecraft `KeyBinding` abstractions.
- One configurable `ActionSafetyGate` with structured decisions and fail-closed defaults.
- A minimal immutable-snapshot HUD for mode, safety, logger, inputs, timing, and block metrics.
- Schema-versioned metadata and event envelopes.
- A bounded background JSONL writer with overflow and timing metrics.
- Passive client-world block update and loaded-chunk observations in a sparse overlay.
- Deterministic tests that do not require a running Minecraft client.

The sprint does not include combat, attack/use, block placement, rotation, PvP, ML, strategic planning, full navigation, map acquisition, or a simulator.

## Safety properties

- Live action execution defaults to `false` under `unapproved-default`.
- Startup configuration may select only `OBSERVE` or `SHADOW`; acting modes require an in-client command.
- A planner must submit a fresh frame; a missing, stale, conflicting, repeated, or invalid frame fails closed and releases held synthetic movement.
- All proposals and gate decisions are sent to the structured logger when a session is active.
- The block observer never scans chunks, requests chunks, sends probes, or alters packet flow. It copies state only from naturally occurring client-world and Forge chunk callbacks.
- Invisible or occluded loaded player entities are excluded from serialized snapshots under the current conservative perception policy.

Exact rotation, clicking, placement, reach, reaction, and GUI timing values remain unresolved. No placeholder value in legacy documentation is permission to enable those actions.

## Build and automated checks

Use the Java 8 JDK explicitly:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home ./gradlew clean test build
```

Additional repository checks:

```bash
cd bot && npm test --if-present
python3 -m py_compile tools/*.py experiments/*.py
rg -n "\.pressed\s*=|rotationYaw\s*=|rotationPitch\s*=|sendPacket|addToSendQueue" src/main/java
```

## Offline Forge 1.8.9 test plan

1. Launch the generated mod in a dedicated Forge 1.8.9 profile with action execution left disabled.
2. Confirm the HUD starts in `DISABLED` (or a configured passive mode) and reports both bounded queues.
3. Enter a local single-player world. Run `/bwlog start`, move manually, load/unload chunks naturally, and place and break several blocks.
4. Confirm the HUD changed-block count updates without periodic frame stalls and no chunk is loaded because of the mod.
5. Run `/bwbot mode assist`. With the default profile, verify no movement is produced and safety rejections show `execution-disabled` only when a frame is submitted by a controlled smoke harness.
6. In a controlled development-only build/profile that explicitly enables execution, submit fresh movement-only frames and verify movement/hotbar changes use ordinary bindings. Do not test attack, use, rotation, or placement; those pathways do not exist.
7. While a movement frame is held, press F8. In the same client tick, verify all synthetic movement and gameplay mouse bindings are released, the HUD shows `DISABLED [EMERGENCY LATCHED]`, and acting-mode transitions are rejected.
8. Run `/bwbot reset`; verify the latch clears but the mode remains disabled.
9. Run `/bwlog stop`, exit normally, and inspect `logs/YYYY-MM-DD/session_*.jsonl` plus `.meta.json`. Confirm sequence monotonicity, schema version `1`, start/stop events, build identifiers, proposal/decision records, and no credentials/session tokens.
10. Stress block updates until queues are nonempty. Confirm queue sizes stay within configured capacity and dropped counters, if any, are visible and logged for review.

## Approved live validation plan

Do not begin until the exact written permission, allowed perception boundary, accounts, environments, and action limits are checked into the project or referenced by an approved ADR.

With those prerequisites met, run `OBSERVE` first and validate:

- Client-world block callbacks include remote player placements, breaks, explosions, and multi-block changes.
- Chunk load/unload events match only chunks the vanilla client naturally receives.
- F8 works while focused, in chat, in inventory/shop screens, during world transitions, and under low frame rate.
- HUD and log writing do not cause detectable main-thread stalls over a complete human-played match.
- Session files close cleanly on manual stop, disconnect, normal client exit, and crash recovery where possible.
- Conservative entity filtering matches the approved written perception rule.

Only after this evidence is reviewed should an approved non-combat movement smoke test be considered.

## Known limitations

- `IWorldAccess.markBlockForUpdate` behavior for all multiplayer block-change packet variants is compile-verified but not client-verified.
- The sparse overlay records latest observed updates; no canonical map exists yet, so a first update cannot always distinguish original geometry from a dynamic change.
- The JVM shutdown hook drains logs but deliberately does not call Minecraft world APIs off-thread. Normal world unload is responsible for listener removal.
- The HUD is text-only and always visible.
- `SHADOW` has no planner proposals yet.
- ForgeGradle 2.1 and Gradle 2.14.1 are legacy and emit an unsupported-toolchain warning.
