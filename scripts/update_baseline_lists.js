#!/usr/bin/env node
const fs = require('fs');
const path = require('path');

const MAP_BOUNDS = {
  min: { x: -100, y: 35, z: -100 },
  max: { x: 100, y: 120, z: 100 }
};

function loadBaseline(map = 'nebuc') {
  const file = path.join('bot', 'map_baselines', `${map}.json`);
  if (!fs.existsSync(file)) {
    throw new Error(`Baseline file not found: ${file}`);
  }
  const payload = JSON.parse(fs.readFileSync(file, 'utf8'));
  return payload.blocks || {};
}

function updateLists(map = 'nebuc') {
  const blocks = loadBaseline(map);
  const scanned = [];
  const missing = [];
  const { min, max } = MAP_BOUNDS;
  for (let y = min.y; y <= max.y; y++) {
    for (let x = min.x; x <= max.x; x++) {
      for (let z = min.z; z <= max.z; z++) {
        const key = `${x},${y},${z}`;
        if (blocks[key]) scanned.push(key);
        else missing.push(key);
      }
    }
  }
  const baseDir = path.join('bot', 'map_baselines');
  fs.writeFileSync(path.join(baseDir, `${map}_scanned.txt`), scanned.join('\n') + '\n');
  fs.writeFileSync(path.join(baseDir, `${map}_not_scanned.txt`), missing.join('\n') + '\n');
  console.log(`Baseline ${map}: scanned=${scanned.length} missing=${missing.length}`);
}

try {
  const map = process.argv[2] || 'nebuc';
  updateLists(map);
} catch (err) {
  console.error(err.message || err);
  process.exit(1);
}
