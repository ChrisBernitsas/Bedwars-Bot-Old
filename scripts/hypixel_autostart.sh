#!/usr/bin/env bash
set -euo pipefail

# Enable auto-connect to Hypixel by writing config, then launch Minecraft Launcher.
# Prereq: You have a Forge 1.8.9 profile installed and are signed in with your Hypixel-approved account.

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
CFG_DIR="$ROOT_DIR/config"
CFG_FILE="$CFG_DIR/bedwarsbot.json"

mkdir -p "$CFG_DIR"
cat > "$CFG_FILE" <<EOF
{
  "autoConnectEnabled": true,
  "serverAddress": "mc.hypixel.net",
  "autoBotEnabled": false,
  "queueMode": "solo"
}
EOF

echo "[BedwarsBot] Auto-connect enabled in $CFG_FILE"
echo "[BedwarsBot] Opening official Minecraft Launcher. Select your Forge 1.8.9 profile and press Play."

if command -v open >/dev/null 2>&1; then
  open -a "Minecraft Launcher" || true
else
  echo "Please start the Minecraft Launcher manually."
fi

