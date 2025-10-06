Bedwars Bot (Standalone)
========================

Overview
--------
Node.js bot that uses the Minecraft protocol to log in via Microsoft, auto-connect to Hypixel, queue Bedwars, and run basic routines. Action modules are stubbed and will be filled with compliant, human-like behavior (resource gather, shop buys, speed-bridging).

Important
---------
- Requires Hypixel approval/whitelisting for automated clients. Use only with the sanctioned account and test windows.
- Uses Microsoft device login via `prismarine-auth` the first time; no passwords stored in code.
- Throttles chat/inputs to human-like rates; do not remove safeguards.

Setup
-----
1. Install Node.js 18+.
2. Install deps:
   - cd bot
   - npm install
3. First run (will prompt device login):
   - npm run start:solo
   - Follow the Microsoft device-code link printed in the console.

CLI
---
- `npm run start:solo` – connect to `mc.hypixel.net`. By default does NOT auto-queue.
- `npm run start:doubles` – same, different default mode.
- Flags:
  - `--host mc.hypixel.net` (default)
  - `--mcVersion 1.8.9` (default)
  - `--mode solo|doubles` (default: solo)
  - `--autoQueue` – if set, bot will run `/play` to join a game automatically (disabled by default).
  - `--partyLeader <IGN>` – auto-accept party invites from this IGN (case-insensitive) so you can warp it to private games. (Deprecated; use `--party`.)
  - `--party <IGN>` – repeatable flag or comma-separated list of IGNs to auto-accept.

Private testing flow
--------------------
- Run on your bot account: `node src/bot.js --party <YourMainIGN>`
- On your main account: `/p <botIGN>` to invite; the bot auto-accepts.
- Warp the party into a private Bedwars game; the bot will detect in-game via chat cues and you can test routines.

Run-time logs
-------------
- The bot prints when it queues a game (only with `--autoQueue`) and when it detects pregame.
- It attempts to parse and print team assignment and map name if those strings appear in chat.
- On disconnects (e.g., KeepAlive timeouts), it auto-reconnects with an exponential backoff up to 60s.

Notes
-----
- Autopilot is conservative: basic lobby → queue → in-game hooks only. Skill modules start as no-ops; we’ll implement them incrementally and test under supervision.
- If Hypixel grants a special endpoint or test proxy, set it with `--host`.
