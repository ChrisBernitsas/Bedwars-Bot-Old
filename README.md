# Bedwars Bot

Bedwars Bot is a research Forge mod for an instrumented, visible Minecraft 1.8.9 client. The current milestone is the safe observation and control foundation described in [`AGENTS.md`](AGENTS.md); it is not a complete Bedwars agent.

## Current architecture

The Forge client owns client-state capture, a bounded background JSONL writer, explicit operating modes, an emergency stop, a centralized action gate, passive sparse block observations, and a minimal HUD. No ML inference, PvP automation, full navigation, simulator, rotation controller, attack/use automation, or block placement automation is implemented.

Operating modes are:

- `DISABLED`: no observation requirement and no control; releases synthetic inputs.
- `OBSERVE`: records state without proposing or executing actions.
- `SHADOW`: reserved for displaying proposals without executing them.
- `ASSIST`: may apply one externally selected, safety-approved input frame.
- `AUTONOMOUS`: may apply safety-approved frames from a future hierarchy.

Action execution is disabled in the default `unapproved-default` compliance profile. Acting modes do not generate frames on their own.

The legacy `bot/` directory contains an earlier standalone Mineflayer prototype. It does not satisfy the visible Forge-client or centralized safety-gate requirements and is not part of the supported runtime.

## Build

Minecraft 1.8.9 ForgeGradle requires a Java 8 **JDK**, not the browser-plugin JRE. On the current macOS development machine:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home ./gradlew clean test build
```

The mod jar is produced under `build/libs/`. ForgeGradle 2.1 is a legacy unsupported toolchain; upgrading it is a separate compatibility decision, not part of this sprint.

## Client commands and stop path

- `/bwlog start|stop|status`
- `/bwautolog on|off|status`
- `/bwbot status`
- `/bwbot mode disabled|observe|shadow|assist|autonomous`
- `/bwbot stop`
- `/bwbot reset`
- `/bwconnect on|off|status|server <address>`

Press **F8** for the emergency stop. It immediately selects `DISABLED`, releases every gameplay binding this sprint can own, and latches. `/bwbot reset` clears the latch but leaves the mode disabled.

## Validation status

Pure-Java tests cover mode transitions, safety rejection/acceptance, metadata serialization, and the sparse overlay. Minecraft-dependent behavior still requires the offline and approved-live checks in [`docs/section22_sprint.md`](docs/section22_sprint.md). Do not perform live autonomous testing until the exact written permission and approved limits are stored and audited.
