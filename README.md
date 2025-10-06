Bedwars Bot Project
===================

Overview
--------
Forge-based Bedwars automation project developed in collaboration with Hypixel. The goal is to build a high-skill, compliant bot that mimics legitimate player behavior while operating under a $100 total compute budget.

Current Status
--------------
- Planning documents drafted (`bedwars_bot_plan.md`, `docs/instrumented_client_spec.md`, `docs/forge_logging_implementation.md`, `docs/hypixel_compliance.md`, `docs/hypixel_testing_protocol.md`).
- Next workstream: implement the Forge logging mod and begin data collection.

Repository Layout
-----------------
```
README.md
bedwars_bot_plan.md
/docs
  instrumented_client_spec.md
  forge_logging_implementation.md
  hypixel_compliance.md
  hypixel_testing_protocol.md
```

Getting Started
---------------
1. Set up Minecraft Forge 1.8.9 modding workspace (ForgeGradle, Java 8).
2. Use `docs/forge_logging_implementation.md` to scaffold the logging mod.
3. Follow `docs/hypixel_compliance.md` and `docs/hypixel_testing_protocol.md` when running tests on Hypixel.
4. Convert captured logs into imitation-learning datasets with `python3 tools/convert_logs.py run/logs/<date>` (outputs CSVs under `data/processed/`).
5. Train the baseline behavior-cloning model (after gathering meaningful data) with `python3 experiments/bc_baseline.py --data data/processed`.

Contact
-------
For partnership coordination or account provisioning, reach out to your Hypixel liaison before scheduling live tests.
# Bedwars-Bot
