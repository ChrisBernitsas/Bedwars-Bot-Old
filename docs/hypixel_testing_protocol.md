Hypixel Testing Protocol
========================

Purpose
-------
Ensure that all on-network tests respect Hypixel partnership requirements, protect account security, and validate bot behavior under live conditions.

Test Environment
----------------
- Do not perform live autonomous testing until the exact written permission, perception rules, approved accounts/environments, and action limits are stored and audited.
- Use Hypixel-approved developer accounts only; never log automated clients on personal or production player accounts without written consent.
- Coordinate test windows with Hypixel contacts when running prolonged or high-intensity sessions.
- Keep a vanilla Forge 1.8.9 client build with the Bedwars logging mod as the only custom addition.

Pre-Test Checklist
------------------
1. Confirm compliance checklist status (see `docs/hypixel_compliance.md`); resolve any outstanding warnings.
2. Update mod build to latest validated commit; record git hash in test logbook.
3. Verify logging output path (`logs/YYYY-MM-DD/`) and free disk space.
4. Prepare manual override controls (e.g., keybind to disable automation instantly).
5. Ensure network connectivity is stable; avoid VPNs or proxies unless approved by Hypixel.

Test Execution
--------------
- Start session with `/bwlog start` immediately after joining the lobby to capture full context.
- Conduct matches under realistic play patterns (solo, doubles, fours) according to test plan scenario.
- Monitor in-game chat and staff messages; pause automation and respond manually if contacted.
- Use `/bwlog status` periodically to confirm logging is active and compliance warnings are clear.

Data Handling
-------------
- After each session, stop logging with `/bwlog stop` and ensure `.jsonl` and `.meta.json` files closed cleanly.
- Store raw logs in a secure location with timestamped folders; mirror to backup if required by Hypixel.
- Annotate a test diary with match ids, map names, teammates/opponents, and notable events (successes, failures, anomalies).

Compliance Monitoring
---------------------
- Review compliance warnings generated during the session; flag any rotation spikes, invis detection anomalies, or packet cadence issues.
- If violations occur, cease further Hypixel testing until the bug is corrected and validated offline.

Post-Test Review
----------------
1. Run log validation scripts to confirm schema integrity and tick continuity.
2. Produce summary metrics (win/loss, kill/death, bed destruction, clutch success).
3. Share findings and logs with Hypixel contacts when requested; maintain access controls on sensitive data.
4. Update backlog with issues discovered during the session and plan mitigation before next live run.

Security & Account Handling
---------------------------
- Authenticate normally through the official launcher. The bot must never request or store account passwords, session tokens, or launcher credentials.
- Rotate passwords and session tokens periodically per Hypixel guidelines.
- Disable automation and log out immediately if suspicious activity or unauthorized access is detected.

Change Management
-----------------
- Before each new deployment to Hypixel, run regression tests in offline or private environments.
- Document any code or model changes in the changelog, including corresponding log file ids from live tests.
- Seek explicit approval for high-risk experiments (e.g., new combat heuristics) prior to live trials.
