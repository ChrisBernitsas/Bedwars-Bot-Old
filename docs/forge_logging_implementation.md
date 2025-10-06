Forge Logging Implementation Plan
=================================

Goal
----
Stand up the Forge 1.8.9 mod that captures compliant Bedwars telemetry according to `docs/instrumented_client_spec.md`.

Prerequisites
-------------
- Java 8 JDK
- Gradle or ForgeGradle workspace for Minecraft 1.8.9 (Hypixel baseline)
- Existing mod template (client-side only)
- Gson/Jackson dependency for JSON serialization

Module Layout
-------------
```
src/main/java/com/example/bedwarsbot/
  BedwarsBotMod.java          // Forge entry point
  logging/
    SessionManager.java
    TickCollector.java
    InputRecorder.java
    SnapshotSerializer.java
    ComplianceMonitor.java
    model/
      TickSnapshot.java
      PlayerState.java
      EntityState.java
      InventoryState.java
      TeamState.java
      WorldState.java
```

Implementation Steps
--------------------
1. **Bootstrap Mod**
   - Register event handlers in `BedwarsBotMod` for `FMLInitializationEvent`, `ClientTickEvent`, `RenderWorldLastEvent`, and world join/leave events.
   - Add command `/bwlog` (using `ClientCommandHandler`) with subcommands `start`, `stop`, `status`.

2. **Session Manager**
   - Handle lifecycle: on `/bwlog start`, create session metadata, open log file under `logs/YYYY-MM-DD/`.
   - On world load, reset tick counter; on world unload, flush/close writer.
   - Expose `addSnapshot(TickSnapshot snapshot)` for downstream components.

3. **Input Recorder**
   - Poll `Minecraft.getMinecraft().gameSettings.keyBind*` each tick; detect state transitions with timestamps.
   - Capture mouse deltas via `Mouse.getDX()/DY()` and button states with `Mouse.isButtonDown()`.
   - Associate with current tick id; store in `TickSnapshot.input`.

4. **Tick Collector**
   - Subscribe to `ClientTickEvent`. On each END phase tick:
     ```java
     public void onClientTick(ClientTickEvent event) {
       if (mc.theWorld == null || sessionManager.inactive()) return;
       TickSnapshot snapshot = snapshotBuilder.buildCurrentTick();
       sessionManager.addSnapshot(snapshot);
     }
     ```
   - `snapshotBuilder` pulls data from player, world, scoreboard, sound handler, etc.

5. **Snapshot Builder**
   - Gather player pose, motion, rotation; compute yaw/pitch rate using previous tick values.
   - Collect inventory/hotbar via `EntityPlayerSP.inventory`.
   - Extract team/economy info from scoreboard objectives and Hypixel-specific team metadata (forge team colors).
   - Iterate `mc.theWorld.playerEntities` for teammates/enemies, building `EntityState` with armor, held item, look direction, velocity.
   - Sample block grid via nested loops around player or hashed chunk sections; optional serialization to base64.
   - Capture particles and sound events by hooking `WorldClient`/`EffectRenderer` if necessary.

6. **Compliance Monitor**
   - Track yaw/pitch rate, click frequency, and invisibility detections; log warning when thresholds exceeded.
   - `sessionManager` tags snapshot with `complianceWarnings` array if triggered.

7. **Asynchronous Serialization**
   - Implement `SnapshotSerializer` with a bounded queue (e.g., `LinkedBlockingQueue<TickSnapshot>`).
   - Background worker writes JSONL entries; include graceful shutdown via `Runtime.getRuntime().addShutdownHook`.
   - Consider gzip or LZ4 compression once stable.

8. **Metadata Writer**
   - On session close, emit `session_<timestamp>.meta.json` summarizing players, map, compliance stats, Forge version, git hash.

9. **Testing**
   - Unit-test serialization with mocked tick data to ensure schema compatibility.
   - Run in single-player world to verify tick capture frequency and file output.
   - Conduct Hypixel test with `/bwlog start` to confirm no performance or behavior anomalies.

Validation Checklist
--------------------
- [ ] `logs/YYYY-MM-DD/session_*.jsonl` written with one entry per tick (no gaps >1 tick).
- [ ] Entity states include armor, held item, look direction, velocity for all visible players.
- [ ] Compliance warnings absent (unless intentionally triggered) during standard gameplay.
- [ ] Session metadata file includes map name, team color, teammate UUIDs, mod version.
- [ ] In-game `/bwlog status` displays active session details and last tick timestamp.

Next Tasks
----------
1. Initialize ForgeGradle workspace and add mod skeleton files.
2. Implement `SessionManager` + file output pipeline.
3. Build `TickCollector` and `SnapshotBuilder` with partial fields; run smoke test.
4. Expand snapshot coverage to full spec (entities, world grid, particles).
5. Integrate compliance monitor and CLI command, then capture first real session for review.
