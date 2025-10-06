const yargs = require('yargs/yargs');
const { hideBin } = require('yargs/helpers');
const mineflayer = require('mineflayer');
const { pathfinder, Movements, goals: pathfinderGoals } = require('mineflayer-pathfinder');
const minecraftData = require('minecraft-data');
const Vec3 = require('vec3').Vec3;
const fs = require('fs');
const path = require('path');
const readline = require('readline');
let mineflayerViewer = null;
try {
  ({ mineflayer: mineflayerViewer } = require('prismarine-viewer'));
} catch (e) {
  mineflayerViewer = null;
}

const GAME_DATA_DIR = path.join(__dirname, '..', 'game_data');

function getShopData(mapName) {
  if (!mapName) return { item_shops: [], team_upgrades: [] };

  const sanitizedMap = sanitizeMapName(mapName);
  if (!sanitizedMap) return { item_shops: [], team_upgrades: [] };

  try {
    const shopsPath = path.join(__dirname, '..', 'map_baselines', sanitizedMap, 'shops.json');
    if (fs.existsSync(shopsPath)) {
      const data = JSON.parse(fs.readFileSync(shopsPath, 'utf8'));
      return data;
    }
  } catch (e) {
    console.log(`[BedwarsBot] Error loading shop data for ${mapName}:`, e.message);
  }

  return { item_shops: [], team_upgrades: [] };
}

function getShopkeeperLocations(mapName) {
  const shopData = getShopData(mapName);
  return shopData.item_shops.map(shop => shop.position);
}

const PROJECTILE_TYPES = new Set([
  'fireball',
  'small_fireball',
  'snowball',
  'ender_pearl',
  'arrow',
  'tnt',
  'primed_tnt',
  'egg',
  'silverfish',
  'experience_bottle',
  'splash_potion',
  'firework_rocket'
]);
const TEAM_LINE_REGEX = /^(?:\d+\s+)?(?:[A-Za-z]+\s+)?(?:Team\s+)?(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)\s*[:\-]?\s*(✓|✔|✗|x|[0-9]+|)(.*)$/i;
const DISPLAY_TEAMS_REGEX = /\b(?:display|show|games?)\s+teams?\s+info\b/i;

const LOG_DIR = path.join(__dirname, '..', 'logs');
const LOG_FILE = path.join(LOG_DIR, 'bedwarsbot.log');

const argv = yargs(hideBin(process.argv))
  .option('host', { type: 'string', default: 'mc.hypixel.net' })
  .option('mcVersion', { type: 'string', default: '1.8.9' })
  .option('mode', { type: 'string', choices: ['solo', 'doubles'], default: 'solo' })
  .option('autoQueue', { type: 'boolean', default: false })
  .option('viewerPort', { type: 'number', default: 3000 })
  .option('viewer', { type: 'boolean', default: false })
  .option('party', { type: 'array' })
  .option('partyLeader', { type: 'string' })
  .option('debug', { type: 'boolean', default: false })
  .help()
  .argv;

if (argv.partyLeader && !argv.party) argv.party = [argv.partyLeader];
let logStream = null;
ensureDir(LOG_DIR);

try {
  logStream = fs.createWriteStream(LOG_FILE, { flags: 'a' });
  writeLogLine('---\n');
  writeLogLine(`[BedwarsBot] Session start ${new Date().toISOString()} host=${argv.host} mode=${argv.mode} debug=${argv.debug}`);
} catch (e) {
  console.error('[BedwarsBot] Failed to open log file:', e.message || e);
}

const originalConsole = { ...console };
['log', 'info', 'warn', 'error'].forEach(method => {
  const orig = originalConsole[method].bind(console);
  console[method] = (...args) => {
    orig(...args);
    writeLogLine(formatLogArgs(args), method);
  };
});

if (argv.debug) console.log('[BedwarsBot] Debug logging enabled');
process.once('exit', () => closeLogStream('exit'));
['SIGINT', 'SIGTERM'].forEach(sig => {
  process.once(sig, () => {
    closeLogStream(sig);
    process.exit(0);
  });
});

const RATE = { chatMs: 1500, commandMs: 2000 };
let reconnectDelayMs = 5000;
let globalBotRef = null;
let commandInterface = null;

function ensureDir(dir) {
  if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
}

function delay(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

function sanitizeMapName(name) {
    if (!name || typeof name !== 'string') return null;
    const cleaned = name.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '');
    return cleaned || null;
}

function loadMapData(mapName, dataType) {
    const filePath = path.join(__dirname, '..', 'map_baselines', mapName, `${dataType}.json`);
    if (fs.existsSync(filePath)) {
        try {
            const data = fs.readFileSync(filePath, 'utf8');
            return JSON.parse(data);
        } catch (e) {
            console.log(`[BedwarsBot] Error loading map data: ${filePath}`, e.message);
            return [];
        }
    }
    return [];
}

function setPhase(bot, phase) {
  if (!bot || !bot._bw) return;
  if (bot._bw.phase === phase) return;
  bot._bw.phase = phase;
  logDebug('[BedwarsBot][Phase]', phase);
}

function formatLogArgs(args) {
  return args.map(arg => {
    if (typeof arg === 'string') return arg;
    try {
      return JSON.stringify(arg);
    } catch {
      return String(arg);
    }
  }).join(' ');
}

function writeLogLine(message, level = 'log') {
  if (!logStream) return;
  try {
    logStream.write(`${new Date().toISOString()} [${level.toUpperCase()}] ${message}\n`);
  } catch (e) {
    originalConsole.error('[BedwarsBot] Log write error:', e.message || e);
  }
}

function closeLogStream(reason) {
  if (!logStream) return;
  const stream = logStream;
  logStream = null;
  try {
    stream.end(`${new Date().toISOString()} [INFO] Session end (${reason})\n`);
  } catch (e) {
    originalConsole.error('[BedwarsBot] Log stream close error:', e.message || e);
  }
}

// ============================================
// FAST DIRECT CONTROL MOVEMENT SYSTEM
// ============================================

async function moveToTarget(bot, target, options = {}) {
    const {
        tolerance = 1.0,  // Distance considered "close enough"
        timeout = 5000,   // Timeout for pathfinding
        sprint = true,    // Whether to sprint
        label = 'target'  // Label for logging
    } = options;

    if (!bot.entity || !target) {
        console.log('[BedwarsBot][Nav] Invalid bot or target');
        return false;
    }

    const startTime = Date.now();
    const targetVec = new Vec3(target.x, target.y, target.z);

    console.log(`[BedwarsBot][Nav] Moving to ${label} at (${target.x.toFixed(1)}, ${target.y.toFixed(1)}, ${target.z.toFixed(1)})`);

    // Configure movement for maximum responsiveness
    const movements = new Movements(bot, bot._bw.mcData);
    movements.canDig = false;
    movements.allowParkour = true;
    movements.dontCreateFlow = true;
    movements.allowFreeMotion = true;
    movements.allowSprinting = sprint;
    movements.sprintCost = 0;

    // Optimized movement settings
    movements.blocksCantBreak = new Set([...Object.values(bot._bw.mcData.blocksByName).map(b => b.id)]);
    movements.blocksToAvoid = new Set([bot._bw.mcData.blocksByName.glass.id]);
    movements.canDig = false;
    movements.scafoldingBlocks = [];

    // Speed and pathfinding settings
    movements.maxDropDown = 4;
    movements.yawSpeed = 2.5;       // Faster turning
    movements.walkSpeed = 4.317;    // Maximum possible walk speed
    movements.sprintSpeed = 5.612;  // Maximum possible sprint speed
    movements.liquidCost = 999999;  // Avoid liquids completely

    // Configure pathfinder
    bot.pathfinder.setMovements(movements);
    bot.pathfinder.thinkTimeout = 150;    // Quick pathing decisions
    bot.pathfinder.searchRadius = 16;     // Reasonable search radius
    bot.pathfinder.tickTimeout = 40;      // Quick updates
    bot.pathfinder.updatePathCooldown = 50; // Frequent path updates

    return new Promise(async (resolve, reject) => {
        const timeoutId = setTimeout(() => {
            bot.pathfinder.stop();
            bot.clearControlStates();
            reject(new Error('Movement timeout'));
        }, timeout);

        try {
            const goal = new pathfinderGoals.GoalNear(target.x, target.y, target.z, tolerance);
            await bot.pathfinder.goto(goal);

            clearTimeout(timeoutId);
            const duration = ((Date.now() - startTime) / 1000).toFixed(1);
            console.log(`[BedwarsBot][Nav] Reached ${label} in ${duration}s`);
            resolve(true);
        } catch (err) {
            clearTimeout(timeoutId);
            console.log(`[BedwarsBot][Nav] Movement failed: ${err.message}`);
            const finalDist = bot.entity.position.distanceTo(targetVec);
            if (finalDist <= tolerance + 1) {
                resolve(true);
            } else {
                reject(err);
            }
        } finally {
            bot.clearControlStates();
        }
    });
}

// Movement is now handled entirely by Mineflayer's pathfinder

// Main movement function is moveToTarget
// No need for specialized movement patterns for now

function countInventory(bot, itemName) {
  try {
    const mcData = bot._bw.mcData || minecraftData(bot.version);
    const item = mcData.itemsByName[itemName];
    if (!item) return 0;
    return bot.inventory.count(item.id, item.metadata || null);
  } catch (e) {
    return 0;
  }
}

async function collectGeneratorItems(bot, generatorPos, requirements = { iron_ingot: 32, gold_ingot: 4 }) {
    if (!bot || !bot._bw) return;

    console.log('[BedwarsBot][Routine] Collecting generator items...');
    const mcData = bot._bw.mcData || minecraftData(bot.version);
    const startTime = Date.now();
    const timeout = 90000;

    const needs = () => Object.entries(requirements).some(([name, amount]) => countInventory(bot, name) < amount);

    // Move to generator with high precision
    try {
        await moveToTarget(bot, generatorPos, {
            tolerance: 0.25,
            timeout: 5000,
            sprint: true,
            jump: true,
            label: 'generator'
        });
    } catch (e) {
        console.log('[BedwarsBot][Routine] Could not reach exact generator position, staying nearby');
    }

    let lastLog = Date.now();

    while (needs() && bot._bw.gameStarted && Date.now() - startTime < timeout) {
        // Stay at generator and collect items
        await sleep(500);

        if (Date.now() - lastLog > 3000) {
            const status = Object.entries(requirements)
                .map(([k, v]) => `${k}=${countInventory(bot, k)}/${v}`)
                .join(', ');
            console.log(`[BedwarsBot][Routine] Collecting at generator: ${status}`);
            lastLog = Date.now();
        }
    }

    const finalStatus = Object.entries(requirements)
        .map(([k, v]) => `${k}=${countInventory(bot, k)}/${v}`)
        .join(', ');
    console.log(`[BedwarsBot][Routine] Collection complete: ${finalStatus}`);
}

function waitForWindow(bot, predicate, timeoutMs = 3000) {
  return new Promise((resolve, reject) => {
    let timeoutId;
    const handler = window => {
      try {
        if (!predicate(window)) return;
        cleanup();
        resolve(window);
      } catch (e) {
        cleanup();
        reject(e);
      }
    };
    const cleanup = () => {
      bot.removeListener('windowOpen', handler);
      if (timeoutId) clearTimeout(timeoutId);
    };
    bot.on('windowOpen', handler);
    timeoutId = setTimeout(() => {
      cleanup();
      reject(new Error('Window open timeout'));
    }, timeoutMs);
  });
}

async function interactWithShopkeeper(bot, shopkeeperPos) {
    if (!bot || !bot._bw) return null;

    console.log('[BedwarsBot][Routine] Moving to shopkeeper...');

    // Get shop data based on current map if no specific position provided
    if (!shopkeeperPos && bot._bw.locrawInfo && bot._bw.locrawInfo.map) {
        const shopData = getShopData(bot._bw.locrawInfo.map);
        if (shopData.item_shops.length > 0) {
            // Find closest item shop
            let minDist = Infinity;
            let closest = null;
            for (const shop of shopData.item_shops) {
                const pos = shop.position;
                const dist = bot.entity.position.distanceTo(new Vec3(pos.x, pos.y, pos.z));
                if (dist < minDist) {
                    minDist = dist;
                    closest = shop;
                }
            }
            if (closest) {
                shopkeeperPos = new Vec3(closest.position.x, closest.position.y, closest.position.z);
                // Store additional shop info for entity validation
                bot._bw.currentShop = closest;
            }
        }
    }

    if (!shopkeeperPos) {
        console.log('[BedwarsBot][Routine] No shopkeeper positions available');
        return null;
    }

    // Scan for villagers while approaching
    let targetVillager = null;
    for (let i = 0; i < 3; i++) {
        // Find entities near the expected shop position that match our criteria
        const nearbyEntities = Object.values(bot.entities || {})
            .filter(e => e && e.position && shopkeeperPos.distanceTo(e.position) <= 2)
            .map(e => ({
                entity: e,
                type: e.type,
                name: e.name,
                displayName: e.displayName,
                distance: e.position.distanceTo(shopkeeperPos)
            }));

        // Look for the villager entity and verify with armor stand markers
        const shopVillager = nearbyEntities.find(e =>
            e.type === 'mob' &&
            e.name === 'Villager' &&
            nearbyEntities.some(marker =>
                marker.type === 'object' &&
                marker.name === 'ArmorStand' &&
                marker.displayName &&
                (marker.displayName.includes('ITEM SHOP') || marker.displayName.includes('RIGHT CLICK'))
            )
        );

        if (shopVillager) {
            targetVillager = shopVillager.entity;
            console.log(`[BedwarsBot][Shop] Found item shop villager ${shopVillager.distance.toFixed(1)}m away`);
            break;
        }

        await sleep(200);
    }

    // Move to villager position (entity or static)
    const targetPos = targetVillager ? targetVillager.position : shopkeeperPos;

    // Try to reach the shopkeeper with multiple attempts if needed
    let moveAttempts = 0;
    const maxMoveAttempts = 3;

    while (moveAttempts < maxMoveAttempts) {
        moveAttempts++;
        console.log(`[BedwarsBot][Shop] Attempting to reach shopkeeper (attempt ${moveAttempts}/${maxMoveAttempts})`);

        try {
            await moveToTarget(bot, targetPos, {
                tolerance: 3.0,  // Full 3 block range
                timeout: 8000,   // Longer timeout
                sprint: true,
                jump: true,
                label: 'shopkeeper'
            });

            // If we get here, movement succeeded
            console.log('[BedwarsBot][Shop] Successfully reached shopkeeper position');
            break;

        } catch (e) {
            console.log(`[BedwarsBot][Shop] Movement attempt ${moveAttempts} failed: ${e.message}`);

            // Check if we're close enough despite path failure
            const dist = bot.entity.position.distanceTo(targetPos);
            console.log(`[BedwarsBot][Shop] Current distance to shopkeeper: ${dist.toFixed(1)} blocks`);

            if (dist <= 3.5) {
                console.log('[BedwarsBot][Shop] Close enough to interact despite path failure');
                break;
            }

            // If this wasn't the last attempt, wait a bit before trying again
            if (moveAttempts < maxMoveAttempts) {
                console.log('[BedwarsBot][Shop] Waiting before retry...');
                await sleep(500);
            } else {
                console.log('[BedwarsBot][Shop] All movement attempts failed');
                return null;
            }
        }
    }

    bot.clearControlStates();
    await sleep(300);

    // Debug entities near expected shopkeeper position
    console.log('[BedwarsBot][Debug] Scanning for entities near shopkeeper position...');
    const nearbyEntities = Object.values(bot.entities || {})
        .filter(e => e && e.position && shopkeeperPos.distanceTo(e.position) <= 2)
        .map(e => ({
            type: e.type,
            name: e.name,
            displayName: e.displayName,
            metadata: e.metadata,
            position: e.position,
            distance: shopkeeperPos.distanceTo(e.position)
        }));

    if (nearbyEntities.length > 0) {
        console.log('[BedwarsBot][Debug] Entities within 2 blocks of expected shopkeeper position:');
        nearbyEntities.forEach(e => {
            console.log(`  - Type: ${e.type}`);
            console.log(`    Name: ${e.name || 'unnamed'}`);
            console.log(`    DisplayName: ${e.displayName || 'no display name'}`);
            console.log(`    Distance: ${e.distance.toFixed(2)} blocks`);
            console.log(`    Position: (${e.position.x.toFixed(1)}, ${e.position.y.toFixed(1)}, ${e.position.z.toFixed(1)})`);
            if (e.metadata) console.log(`    Metadata: ${JSON.stringify(e.metadata)}`);
            console.log('');
        });
    } else {
        console.log('[BedwarsBot][Debug] No entities found within 2 blocks of expected shopkeeper position');
    }

    // Find villager entity if we don't have one yet
    if (!targetVillager) {
        // First try to find a villager from the nearby entities we already scanned
        const nearbyVillager = nearbyEntities.find(e =>
            e.type === 'mob' &&
            e.name === 'Villager' &&
            e.distance < 3
        );

        if (nearbyVillager) {
            targetVillager = Object.values(bot.entities || {})
                .find(e => e && e.position &&
                    e.position.x === nearbyVillager.position.x &&
                    e.position.y === nearbyVillager.position.y &&
                    e.position.z === nearbyVillager.position.z
                );
            if (targetVillager) {
                console.log(`[BedwarsBot][Shop] Using villager from nearby scan (distance: ${nearbyVillager.distance.toFixed(1)}m)`);
            }
        }

        // If still not found, do a broader entity search
        if (!targetVillager) {
            const villagers = Object.values(bot.entities || {})
                .filter(e => e && e.type === 'mob' && e.name === 'Villager')
                .map(e => ({
                    entity: e,
                    distance: e.position.distanceTo(bot.entity.position)
                }))
                .sort((a, b) => a.distance - b.distance);
            if (villagers.length > 0 && villagers[0].distance < 3) {
                targetVillager = villagers[0].entity;
                console.log(`[BedwarsBot][Shop] Found villager from entity search (distance: ${villagers[0].distance.toFixed(1)}m)`);
            }
        }
    }

    if (!targetVillager) {
        console.log('[BedwarsBot][Shop] No villager entity found for interaction');
        return null;
    }

    // Face and interact with villager - look at the head level for better interaction
    console.log(`[BedwarsBot][Shop] Looking at villager at (${targetVillager.position.x.toFixed(1)}, ${targetVillager.position.y.toFixed(1)}, ${targetVillager.position.z.toFixed(1)})`);
    await bot.lookAt(targetVillager.position.offset(0, 1.6, 0)); // Look at head level (1.6 blocks up)
    await sleep(300); // Give more time for look to complete

    const windowPromise = waitForWindow(bot, window => {
        // First check if window exists and has slots
        if (!window || !window.slots || !window.slots.length) return false;

        // Check window title
        if (window.title && window.title.toLowerCase().includes('item shop')) return true;

        // Check for common shop items
        return window.slots.some(slot =>
            slot && slot.displayName && (
                slot.displayName.toLowerCase().includes('blocks') ||
                slot.displayName.toLowerCase().includes('quick buy') ||
                slot.displayName.toLowerCase().includes('wool') ||
                slot.displayName.toLowerCase().includes('bridge egg')
            )
        );
    }, 10000); // Increased timeout to 10 seconds

    // Try to interact with the villager multiple times if needed
    let attempts = 0;
    const maxAttempts = 5; // Increased attempts

    while (attempts < maxAttempts) {
        attempts++;
        console.log(`[BedwarsBot][Shop] Attempting to interact with villager (attempt ${attempts}/${maxAttempts}, distance: ${bot.entity.position.distanceTo(targetVillager.position).toFixed(1)}m)`);

        try {
            // Look directly at villager's upper body/head for better interaction
            const lookHeight = attempts % 2 === 0 ? 1.6 : 1.4; // Alternate between head and chest
            console.log(`[BedwarsBot][Shop] Looking at height ${lookHeight}`);
            await bot.lookAt(targetVillager.position.offset(0, lookHeight, 0));
            await sleep(200); // Longer look delay

            // Enhanced interaction sequence
            await bot.lookAt(targetVillager.position.offset(0, lookHeight, 0), true); // Force head update
            await sleep(150); // Wait for look to settle

            // Start with sneak
            bot.setControlState('sneak', true);
            await sleep(100);

            // Attack sequence
            bot.attack(targetVillager);
            await sleep(200); // Longer delay after attack

            // Rapid right-click sequence
            for (let i = 0; i < 4; i++) {
                if (i % 2 === 0) {
                    bot.activateEntity(targetVillager);
                } else {
                    bot.useOn(targetVillager);
                }
                await sleep(100); // Consistent timing between clicks
            }

            // One final interaction with both methods
            bot.activateEntity(targetVillager);
            await sleep(50);
            bot.useOn(targetVillager);

            await sleep(100);
            bot.setControlState('sneak', false);

            // Wait a short time to see if the window opens
            const windowOpened = await Promise.race([
                windowPromise,
                sleep(1000).then(() => false)
            ]);

            if (windowOpened) {
                console.log('[BedwarsBot][Shop] Successfully opened shop window');
                return windowOpened;
            }

            // If window didn't open, try moving slightly closer
            if (attempts < maxAttempts) {
                // If we're too far away, try to get closer
                const dist = bot.entity.position.distanceTo(targetVillager.position);
                if (dist > 3) {
                    await moveToTarget(bot, targetVillager.position, {
                        tolerance: 2.8,
                        timeout: 3000,
                        sprint: true,
                        jump: true,
                        label: 'shopkeeper (retry)'
                    });
                }
                await sleep(200);
            }
        } catch (e) {
            console.log(`[BedwarsBot][Shop] Interaction attempt ${attempts} failed:`, e.message);
            if (attempts >= maxAttempts) throw e;
            await sleep(200);
        }
    }

    try {
        const window = await windowPromise;
        console.log('[BedwarsBot][Routine] Shop window opened!');

        // Parse and analyze shop contents
        const shopItems = parseShopWindow(bot, window);

        // Print complete shop analysis
        if (bot._bw.lastShopAnalysis) {
            console.log('\n[BedwarsBot][Shop] Complete Shop Analysis:');
            console.log('----------------------------------------');

            // Print all categories first
            console.log('\nAvailable Categories:');
            bot._bw.lastShopAnalysis.categories.forEach(cat => {
                console.log(`  - ${cat.name} (Slot ${cat.slot})`);
            });

            // Print items by category with detailed information
            console.log('\nItems by Category:');
            for (const [category, items] of bot._bw.lastShopAnalysis.categorizedItems) {
                console.log(`\n${category}:`);
                items.forEach(item => {
                    console.log(`\n  ${item.displayName}`);
                    console.log(`    Slot: ${item.slot}`);
                    if (item.cost) console.log(`    Cost: ${item.cost.amount} ${item.cost.currency}`);
                    if (item.properties.quantity) console.log(`    Quantity: ${item.properties.quantity}`);
                    if (item.properties.damage) console.log(`    Damage: ${item.properties.damage}`);
                    if (item.properties.protection) console.log(`    Protection: ${item.properties.protection}`);
                    if (item.properties.durability) console.log(`    Durability: ${item.properties.durability}`);
                    if (item.properties.effects) console.log(`    Effects: ${item.properties.effects}`);
                    if (item.lore) console.log(`    Description: ${item.lore.replace(/§[0-9a-fk-or]/g, '')}`);
                });
            }
            console.log('\n----------------------------------------');
        }

        return window;
    } catch (e) {
        console.log(`[BedwarsBot][Routine] Window open failed: ${e.message}`);
        return null;
    }
}

function parseShopWindow(bot, window) {
    if (!window || !window.slots) return;

    console.log('[BedwarsBot][Shop] Parsing shop contents...');
    console.log(`[BedwarsBot][Shop] Window Title: ${window.title || 'Unknown'}`);
    console.log(`[BedwarsBot][Shop] Total Slots: ${window.slots.length}`);

    const mcData = bot._bw.mcData || minecraftData(bot.version);
    const categories = new Map();
    const items = [];

    // First pass - identify categories and navigation items
    const navigationItems = window.slots
        .map((item, index) => {
            if (!item || !item.displayName) return null;
            const name = item.displayName.toLowerCase();
            if (name.includes('quick buy') ||
                name.includes('blocks') ||
                name.includes('melee') ||
                name.includes('armor') ||
                name.includes('tools') ||
                name.includes('ranged') ||
                name.includes('potions') ||
                name.includes('utility')) {
                return {
                    slot: index,
                    name: item.displayName,
                    type: 'category'
                };
            }
            return null;
        })
        .filter(Boolean);

    console.log('\n[BedwarsBot][Shop] Shop Categories:');
    navigationItems.forEach(nav => {
        console.log(`  - ${nav.name} (Slot ${nav.slot})`);
    });

    // Second pass - detailed item analysis
    window.slots.forEach((item, index) => {
        if (!item || !item.name) return;

        const displayName = item.displayName || item.name;
        const lore = item.lore || '';
        const loreStr = typeof lore === 'string' ? lore : JSON.stringify(lore);

        // Enhanced cost extraction
        let cost = null;
        const costs = [];
        const costRegexes = [
            /(\d+)\s*(Iron|Gold|Emerald|Diamond)(?:\s*Ingots?)?/gi,
            /Cost:\s*(\d+)\s*(Iron|Gold|Emerald|Diamond)/gi
        ];

        for (const regex of costRegexes) {
            let match;
            while ((match = regex.exec(loreStr)) !== null) {
                costs.push({
                    amount: parseInt(match[1], 10),
                    currency: match[2].toLowerCase()
                });
            }
        }

        if (costs.length > 0) {
            cost = costs[0]; // Use first cost found
        }

        // Try to extract item properties from lore
        const properties = {
            damage: loreStr.match(/Damage:\s*(\d+)/i)?.[1],
            protection: loreStr.match(/Protection:\s*(\d+)/i)?.[1],
            durability: loreStr.match(/Durability:\s*(\d+)/i)?.[1],
            effects: loreStr.match(/Effect:\s*([^"}\n]+)/i)?.[1],
            quantity: loreStr.match(/Amount:\s*(\d+)/i)?.[1] || item.count
        };

        const itemInfo = {
            slot: index,
            name: item.name,
            displayName,
            count: item.count,
            cost,
            properties,
            lore: loreStr,
            metadata: item.metadata
        };

        items.push(itemInfo);
    });

    // Group items by apparent category
    const categorizedItems = new Map();
    items.forEach(item => {
        let category = 'Other';
        const name = item.displayName.toLowerCase();

        if (name.includes('sword') || name.includes('stick')) category = 'Melee';
        else if (name.includes('bow') || name.includes('arrow')) category = 'Ranged';
        else if (name.includes('wool') || name.includes('stone') || name.includes('wood')) category = 'Blocks';
        else if (name.includes('potion')) category = 'Potions';
        else if (name.includes('pickaxe') || name.includes('axe') || name.includes('shears')) category = 'Tools';
        else if (name.includes('leather') || name.includes('chainmail') || name.includes('iron') || name.includes('diamond') && name.includes('armor')) category = 'Armor';
        else if (name.includes('tnt') || name.includes('pearl') || name.includes('egg')) category = 'Utility';

        if (!categorizedItems.has(category)) categorizedItems.set(category, []);
        categorizedItems.get(category).push(item);
    });

    // Print detailed shop analysis
    console.log('\n[BedwarsBot][Shop] Detailed Shop Analysis:');
    for (const [category, categoryItems] of categorizedItems) {
        console.log(`\n${category}:`);
        categoryItems.forEach(item => {
            const costStr = item.cost ? `${item.cost.amount} ${item.cost.currency}` : 'unknown cost';
            console.log(`  [Slot ${item.slot}] ${item.displayName}`);
            console.log(`    Cost: ${costStr}`);
            if (item.properties.quantity) console.log(`    Quantity: ${item.properties.quantity}`);
            if (item.properties.damage) console.log(`    Damage: ${item.properties.damage}`);
            if (item.properties.protection) console.log(`    Protection: ${item.properties.protection}`);
            if (item.properties.durability) console.log(`    Durability: ${item.properties.durability}`);
            if (item.properties.effects) console.log(`    Effects: ${item.properties.effects}`);
        });
    }

    // Store the analyzed shop data for future reference
    bot._bw.lastShopAnalysis = {
        categories: navigationItems,
        items: items,
        categorizedItems: categorizedItems
    };

    return items;
}

async function purchaseWool(bot, window) {
  if (!window) return;
  console.log('[BedwarsBot][Routine] Attempting to purchase wool…');

  // Function to find wool slot
  const findWoolSlot = () => window.slots.findIndex(item =>
    item && (
      (item.name && item.name.toLowerCase().includes('wool')) ||
      (item.displayName && item.displayName.toLowerCase().includes('wool'))
    )
  );

  // Function to find blocks category
  const findBlocksSlot = () => window.slots.findIndex(item =>
    item && item.displayName && item.displayName.toLowerCase().includes('blocks')
  );

  const maxAttempts = 3;
  let attempts = 0;

  while (attempts < maxAttempts) {
    attempts++;
    console.log(`[BedwarsBot][Routine] Purchase attempt ${attempts}/${maxAttempts}`);

    try {
      // First try direct wool slot
      let slot = findWoolSlot();

      // If wool not found directly, try blocks category
      if (slot === -1) {
        const blocksSlot = findBlocksSlot();
        if (blocksSlot !== -1) {
          console.log('[BedwarsBot][Routine] Opening Blocks category.');
          await bot.clickWindow(blocksSlot, 0, 0);
          await sleep(500); // Increased delay for menu transition
          slot = findWoolSlot();
        }
      }

      // If still no wool found
      if (slot === -1) {
        console.log('[BedwarsBot][Routine] Wool not found in shop UI.');
        if (attempts >= maxAttempts) {
          await bot.closeWindow(window);
          return;
        }
        await sleep(300);
        continue;
      }

      // Attempt purchase with retry handling
      console.log(`[BedwarsBot][Routine] Clicking wool in slot ${slot}`);
      await bot.clickWindow(slot, 0, 0);

      // Wait longer for transaction to complete
      await sleep(500);

      // Only close window on success or final attempt
      if (attempts >= maxAttempts) {
        await bot.closeWindow(window);
      }

      console.log('[BedwarsBot][Routine] Wool purchase attempt complete.');
      return;

    } catch (e) {
      console.log(`[BedwarsBot][Routine] Purchase attempt ${attempts} failed:`, e.message);
      if (attempts >= maxAttempts) {
        await bot.closeWindow(window);
        return;
      }
      await sleep(500); // Wait before retry
    }
  }
}

async function fastResourceRoutine(bot) {
    if (!bot || !bot._bw) return;

    try {
        console.log('[BedwarsBot][Routine] Starting FAST resource routine...');

        const mapName = bot._bw.locrawInfo.map ? sanitizeMapName(bot._bw.locrawInfo.map) : null;
        const generatorLocations = loadMapData(mapName, 'base_generators');

        let targetGenerator = null;
        if (generatorLocations.length > 0) {
            let minDist = Infinity;
            for (const loc of generatorLocations) {
                const dist = bot.entity.position.distanceTo(new Vec3(loc.x, loc.y, loc.z));
                if (dist < minDist) {
                    minDist = dist;
                    targetGenerator = new Vec3(loc.x, loc.y, loc.z);
                }
            }
        }

        if (!targetGenerator) {
            console.log('[BedwarsBot][Routine] No generator location found, staying at spawn');
            targetGenerator = bot.entity.position.clone();
        } else {
            console.log(`[BedwarsBot][Routine] Target generator: ${targetGenerator}`);
            await moveToTarget(bot, targetGenerator, {
                tolerance: 3.0,
                timeout: 8000,
                sprint: true,
                jump: true,
                label: 'generator'
            });
        }

        await collectGeneratorItems(bot, targetGenerator, { iron_ingot: 32, gold_ingot: 4 });

        const mapVillagers = loadMapData(mapName, 'villagers');
        let targetShopkeeper = null;

        if (mapVillagers.length > 0) {
            let minDist = Infinity;
            for (const loc of mapVillagers) {
                const dist = bot.entity.position.distanceTo(new Vec3(loc.x, loc.y, loc.z));
                if (dist < minDist) {
                    minDist = dist;
                    targetShopkeeper = new Vec3(loc.x, loc.y, loc.z);
                }
            }
        }

        if (!targetShopkeeper && bot._bw.locrawInfo && bot._bw.locrawInfo.map) {
            const shopkeepers = getShopkeeperLocations(bot._bw.locrawInfo.map);
            if (shopkeepers.length > 0) {
                let minDist = Infinity;
                for (const pos of shopkeepers) {
                    const dist = bot.entity.position.distanceTo(new Vec3(pos.x, pos.y, pos.z));
                    if (dist < minDist) {
                        minDist = dist;
                        targetShopkeeper = new Vec3(pos.x, pos.y, pos.z);
                    }
                }
            }
        }

        if (targetShopkeeper) {
            const window = await interactWithShopkeeper(bot, targetShopkeeper);
            if (window) {
                await purchaseWool(bot, window);
                console.log('[BedwarsBot][Routine] Purchase complete!');
            }
        }

        await initiateDiamondRun(bot);

    } catch (e) {
        console.log('[BedwarsBot][Routine] Error:', e.message || e);
        bot.clearControlStates();
    }
}

// ============================================
// END FAST MOVEMENT SYSTEM
// ============================================

function createBot() {
  console.log(`[BedwarsBot] Launching… host=${argv.host} version=${argv.mcVersion} mode=${argv.mode}`);
  const bot = mineflayer.createBot({
    host: argv.host,
    version: argv.mcVersion,
    auth: 'microsoft',
    viewDistance: 'far',
    keepAlive: true,
    keepAliveInterval: 10000,
    checkTimeoutInterval: 120000
  });

  bot.loadPlugin(pathfinder);
  globalBotRef = bot;

  const mcData = minecraftData(argv.mcVersion);

  bot._bw = {
    teamTracker: createTeamTracker(),
    sidebar: { objective: null, objectiveTitle: null, lines: new Map(), nameToTeam: new Map(), timers: new Map() },
    tab: { uuidToName: new Map(), nameToHealth: new Map() },
    playerToTeam: new Map(),
    locrawPrinted: false,
    locrawInfo: {},
    pregameSnapshotPrinted: false,
    gameStarted: false,
    lastEvent: null,
    shopkeepers: new Set(),
    lastPlayerSummary: null,
    currentGameDir: null,
    gameState: null,
    captureWinnerNextLine: false,
    winnerPrinted: false,
    playersSeen: new Set(),
    mcData: mcData,
    autoQueueScheduled: false,
    autoQueueTimer: null,
    sidebarState: {
      pregamePrinted: false,
      ingamePrinted: false,
      lastSnapshot: { pregame: null, ingame: null },
      lastLineCount: { pregame: 0, ingame: 0 }
    },
    playerSummaryInterval: null,
    initGameTimer: null,
    chatLogging: false,
    tabLogInterval: null,
    tabLogTimeout: null,
    lastPlayerSnapshotAt: 0,
    tabDebugLogged: new Set(),
    phase: 'idle',
    afkWarningAt: null,
    lastTimerWrite: 0,
    projectiles: new Map(),
    projectileLog: [],
    playerStateLog: [],
    rejoinAttemptedAt: null,
    pendingRespawnChecks: new Map(),
    afkNextStepForward: true,
    afkMoveTimeout: null,
    positionLogInterval: null
  };

  bot.once('spawn', () => {
    console.log('[BedwarsBot] Spawned. Configuring pathfinder...');

    // Configure base movement settings
    const defaultMove = new Movements(bot, mcData);

    // Basic settings for speed
    defaultMove.canDig = false;
    defaultMove.allow1by1towers = false;
    defaultMove.allowParkour = false;
    defaultMove.allowSprinting = true;
    defaultMove.dontCreateFlow = true;

    // Movement speed settings
    defaultMove.walkSpeed = 4.317; // Max possible walk speed
    defaultMove.sprintSpeed = 5.612; // Max possible sprint speed
    defaultMove.springCost = 0; // No sprint penalty
    defaultMove.backwardSpeed = 2.5;
    defaultMove.ascendSpeed = 0.5;
    defaultMove.descendSpeed = 4.0;

    // Physics tuning
    defaultMove.gravity = 0.08;
    defaultMove.friction = 0.98;
    defaultMove.stepHeight = 0.6;
    defaultMove.negligeableVelocity = 0.003;
    defaultMove.maxDropDown = 4;

    // Quick response settings
    defaultMove.tickTimeout = 40; // Faster ticks
    defaultMove.turnSpeed = 2.5; // Faster turning
    defaultMove.acceleration = 0.1; // Quick acceleration

    // Apply movement config
    bot.pathfinder.setMovements(defaultMove);
    bot.pathfinder.thinkTimeout = 100; // Much faster path calculations

    console.log('[BedwarsBot] Pathfinder configured. Ready.');

    phaseReset(bot);
    if (argv.autoQueue) maybeQueue(bot, playCmd, 1500);

    if (argv.viewer && mineflayerViewer && !bot._bw.viewerStarted) {
      try {
        mineflayerViewer(bot, { port: argv.viewerPort || 3000, firstPerson: true });
        bot._bw.viewerStarted = true;
        console.log(`[BedwarsBot] Viewer available at http://localhost:${argv.viewerPort || 3000}/`);
      } catch (e) {
        console.log('[BedwarsBot] Viewer start error:', e.message || e);
      }
    } else if (argv.viewer && !mineflayerViewer) {
      console.log('[BedwarsBot] Viewer requested but prismarine-viewer is not installed.');
    }
  });

  const say = msg => {
    if (!msg) return;
    const now = Date.now();
    if (bot._bw.lastChat && now - bot._bw.lastChat < RATE.chatMs) return;
    bot._bw.lastChat = now;
    bot.chat(msg);
  };

  const playCmd = argv.mode === 'doubles' ? '/play bedwars_eight_two' : '/play bedwars_eight_one';
  bot._bw.playCmd = playCmd;

  bot.once('login', () => {
    console.log('[BedwarsBot] Logged in. Waiting for spawn…');
    reconnectDelayMs = 5000;
  });

  bot.on('chat', (username, message) => {
    if (username === bot.username) return;
    if (/Click to play again/i.test(message)) phaseReset(bot);
    else if (isDisplayTeamsCommand(message)) printTeamSummary(bot, 'chat');
  });

  bot.on('time', () => {
    if (bot.game.dimension === 'overworld') {
      watchAFK(bot);
    }
  });

  setupScoreboardTracking(bot);
  setupSidebarTracking(bot);
  setupTabTracking(bot);
  setupEntityTracking(bot);
  setupChatProcessing(bot, say, playCmd);
  setupPartyAutoAccept(bot, say);

  bot.on('kicked', reason => console.log('[BedwarsBot] Kicked:', reason));
  bot.on('error', err => console.error('[BedwarsBot] Error:', err));
  bot.on('end', reason => {
    phaseReset(bot);
    console.log('[BedwarsBot] Disconnected:', reason);
    reconnectDelayMs = Math.min(reconnectDelayMs * 2, 60000);
    console.log(`[BedwarsBot] Reconnecting in ${Math.round(reconnectDelayMs / 1000)}s…`);
    setTimeout(createBot, reconnectDelayMs);
  });

  // Chat command handler
bot.on('chat', (username, message) => {
    if (message.toLowerCase() === 'come to me') {
        const player = bot.players[username];
        if (!player || !player.entity) {
            bot.chat(`I can't see you, ${username}!`);
            return;
        }

        console.log(`[BedwarsBot][Nav] Moving to player ${username}`);
        moveToTarget(bot, player.entity.position, {
            tolerance: 2,
            timeout: 10000,
            sprint: true,
            label: username
        }).catch(err => {
            console.log(`[BedwarsBot][Nav] Failed to reach ${username}: ${err.message}`);
            bot.chat(`Sorry ${username}, I couldn't reach you!`);
        });
    }
});

  return bot;
}

function phaseReset(bot) {
  bot._bw.gameStarted = false;
  bot._bw.pregameSnapshotPrinted = false;
  bot._bw.captureWinnerNextLine = false;
  bot._bw.winnerPrinted = false;
  bot._bw.lastPlayerSummary = null;
  bot._bw.shopkeepers.clear();
  bot._bw.playerToTeam.clear();
  bot._bw.tab.uuidToName.clear();
  bot._bw.tab.nameToHealth.clear();
  bot._bw.gameState = null;
  bot._bw.currentGameDir = null;
  bot._bw.lastEvent = null;
  bot._bw.autoQueueScheduled = false;
  bot._bw.sidebarState = {
    pregamePrinted: false,
    ingamePrinted: false,
    lastSnapshot: { pregame: null, ingame: null },
    lastLineCount: { pregame: 0, ingame: 0 }
  };
  if (bot._bw.sidebar.timers) bot._bw.sidebar.timers.clear();
  if (bot._bw.playerSummaryInterval) {
    clearInterval(bot._bw.playerSummaryInterval);
    bot._bw.playerSummaryInterval = null;
  }
  if (bot._bw.autoQueueTimer) {
    clearTimeout(bot._bw.autoQueueTimer);
    bot._bw.autoQueueTimer = null;
  }
  if (bot._bw.initGameTimer) {
    clearTimeout(bot._bw.initGameTimer);
    bot._bw.initGameTimer = null;
  }
  if (bot._bw.tabLogInterval) {
    clearInterval(bot._bw.tabLogInterval);
    bot._bw.tabLogInterval = null;
  }
  if (bot._bw.tabLogTimeout) {
    clearTimeout(bot._bw.tabLogTimeout);
    bot._bw.tabLogTimeout = null;
  }
  if (bot._bw.positionLogInterval) {
    clearInterval(bot._bw.positionLogInterval);
    bot._bw.positionLogInterval = null;
  }
  bot._bw.teamTracker = createTeamTracker();
  bot._bw.chatLogging = false;
  bot._bw.lastPlayerSnapshotAt = 0;
  if (bot._bw.tabDebugLogged && bot._bw.tabDebugLogged.clear) bot._bw.tabDebugLogged.clear();
  bot._bw.lastTimerWrite = 0;
}

function watchAFK(bot) {
    // Only run AFK prevention during active gameplay
    if (!bot.entity || !bot.entity.velocity || !bot._bw || !bot._bw.gameStarted) return;

    const vel = bot.entity.velocity;
    const speed2 = vel.x * vel.x + vel.y * vel.y + vel.z * vel.z;

    if (speed2 < 1e-6) {
        // Only move if we haven't moved for a while (5 seconds)
        const now = Date.now();
        if (!bot._bw.lastStationaryTime) {
            bot._bw.lastStationaryTime = now;
            return;
        }

        if (now - bot._bw.lastStationaryTime < 5000) return;

        // Get current position
        const pos = bot.entity.position.clone();

        // Find a safe position to move to (in a small circle around current position)
        const angle = Math.random() * 2 * Math.PI;
        const radius = 2;
        const targetX = pos.x + Math.cos(angle) * radius;
        const targetZ = pos.z + Math.sin(angle) * radius;

        console.log('[BedwarsBot][AFK] Moving to prevent AFK kick');

        // Configure movements for AFK prevention
        const movements = new Movements(bot, bot._bw.mcData);
        movements.allowSprinting = false;
        movements.allowParkour = false;
        movements.canDig = false;
        movements.dontCreateFlow = true;
        movements.strict = true;
        bot.pathfinder.setMovements(movements);

        // Create a goal with small tolerance
        const goal = new pathfinderGoals.GoalNear(targetX, pos.y, targetZ, 0.5);
        bot.pathfinder.setGoal(goal, true);
    } else {
        // Reset the stationary timer when we move
        bot._bw.lastStationaryTime = null;
    }
}

function handleAfkWarningMovement(bot) {
  if (!bot || !bot._bw || !bot.entity) return;
  const store = bot._bw;
  const moveForward = store.afkNextStepForward !== false;
  store.afkNextStepForward = !moveForward;
  const control = moveForward ? 'forward' : 'back';
  console.log(`[BedwarsBot] AFK warning detected – nudging ${moveForward ? 'forward' : 'backward'}.`);
  if (store.afkMoveTimeout) {
    clearTimeout(store.afkMoveTimeout);
    store.afkMoveTimeout = null;
  }
  if (typeof bot.clearControlStates === 'function') {
    bot.clearControlStates();
  } else {
    bot.setControlState('forward', false);
    bot.setControlState('back', false);
    bot.setControlState('left', false);
    bot.setControlState('right', false);
  }
  bot.setControlState(control, true);
  store.afkMoveTimeout = setTimeout(() => {
    bot.setControlState(control, false);
    store.afkMoveTimeout = null;
  }, 700);
}

function setupPartyAutoAccept(bot, say) {
  const whitelist = loadPartyWhitelist();
  if (Array.isArray(argv.party)) {
    argv.party.forEach(entry => {
      entry.split(',').map(s => s.trim().toLowerCase()).filter(Boolean).forEach(name => whitelist.add(name));
    });
  }
  if (argv.partyLeader) whitelist.add(argv.partyLeader.toLowerCase());
  bot._bw.partyWhitelist = whitelist;
  if (whitelist.size) console.log('[BedwarsBot] Party auto-accept:', Array.from(whitelist).join(', '));
}

function loadPartyWhitelist() {
  try {
    const file = path.join(__dirname, '..', 'config', 'party_whitelist.txt');
    if (!fs.existsSync(path.dirname(file))) fs.mkdirSync(path.dirname(file), { recursive: true });
    if (!fs.existsSync(file)) fs.writeFileSync(file, 'iB4NANA_\n');
    return new Set(fs.readFileSync(file, 'utf8').split(/\r?\n/).map(s => s.trim().toLowerCase()).filter(Boolean));
  } catch (e) {
    console.log('[BedwarsBot] Failed to load party whitelist:', e.message);
    return new Set();
  }
}

function setupChatProcessing(bot, say, playCmd) {
  bot.on('message', jsonMsg => {
    try {
      const text = jsonMsg && jsonMsg.toString ? jsonMsg.toString() : '';
      if (!text) return;

      handleInviteAndCues(bot, text);

      if (bot._bw && bot._bw.chatLogging) {
        console.log(`[BedwarsBot][Chat] ${text}`);
      }

      handleGameChatSignals(bot, text);

      if (/You are not in a game!/i.test(text)) {
        console.log('[BedwarsBot] Rejoin attempt reported no active game.');
        phaseReset(bot);
      }

      if (isDisplayTeamsCommand(text)) {
        printTeamSummary(bot, 'chat');
      }

      if (bot._bw && bot._bw.gameStarted) {
        logPlayerSummary(bot, 'chat');
      }

      if (/The game starts in\s+\d+\s+second/i.test(text) && !bot._bw.gameStarted) {
        if (!bot._bw.pregameSnapshotPrinted) {
          bot._bw.pregameSnapshotPrinted = true;
        }
      }

      if (!bot._bw.gameStarted && /Protect your bed and destroy the enemy beds\./i.test(text)) {
        markGameStarted(bot, bot._bw.teamTracker);
      }

      if (/has enabled private game modifiers/i.test(text)) {
        recordEvent(bot, 'modifier', text);
      }

      if (/You have been eliminated!/i.test(text)) {
        maybePrintEvent(bot, 'game-loss', 'GAME OVER: LOSS');
        bot._bw.winnerPrinted = false;
        bot._bw.gameStarted = false;
        finalizeGame(bot, 'loss');
      }

      if (/VICTORY!/i.test(text) || /WINNER:/i.test(text) || /has won the game/i.test(text)) {
        maybePrintEvent(bot, 'game-win', 'GAME OVER: WIN');
        bot._bw.captureWinnerNextLine = true;
        bot._bw.winnerPrinted = false;
        bot._bw.gameStarted = false;
        finalizeGame(bot, 'win');
      }

      if (!bot._bw.winnerPrinted) {
        if (/^\s*Bed Wars\s*$/i.test(text)) {
          bot._bw.captureWinnerNextLine = true;
        } else if (bot._bw.captureWinnerNextLine) {
          const m = text.match(/^\s*(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)\s*-\s*(?:\[[^\]]+\]\s*)?([A-Za-z0-9_]{3,16})/i);
          if (m) {
            const team = capitalize(m[1].toLowerCase());
            const ign = m[2];
            console.log(`[BedwarsBot] WINNER: Team ${team} – ${ign}`);
            recordEvent(bot, 'winner', `Team ${team} – ${ign}`);
            bot._bw.winnerPrinted = true;
          }
        }
      }
    } catch (e) {
      console.log('[BedwarsBot] Message error:', e.message || e);
    }
  });
}

function handleInviteAndCues(bot, text) {
  const whitelist = bot._bw.partyWhitelist || new Set();
  const invite = text.match(/([A-Za-z0-9_]{3,16}) has invited you to join their party!/);
  if (invite) {
    const ign = invite[1].toLowerCase();
    if (whitelist.has(ign)) {
      scheduleCommand(bot, `/p accept ${invite[1]}`);
      console.log(`[BedwarsBot] Accepting party invite from ${invite[1]}`);
    }
  }
  const team = text.match(/You are on the\s+([A-Za-z]+)\s+Team!?/i);
  if (team) {
    bot._bw.teamTracker.myTeam = capitalize(team[1].toLowerCase());
    recordEvent(bot, 'team-assign', `Assigned to team ${bot._bw.teamTracker.myTeam}`);
  }
  if (!bot._bw.gameStarted && /The game starts in\s+\d+\s+second/i.test(text)) {
    setPhase(bot, 'pregame');
    if (!bot._bw.pregameSnapshotPrinted) {
      const mapName = bot._bw.locrawInfo.map || 'Unknown';
      console.log(`[BedwarsBot] Pregame detected on map ${mapName}. Watching for start.`);
      bot._bw.pregameSnapshotPrinted = true;
    }
  }
  const map = text.match(/Map:\s*([A-Za-z0-9 _-]+)/i);
  if (map) {
    bot._bw.locrawInfo.map = map[1].trim();
  }
}

function handleGameChatSignals(bot, text) {
  if (!bot || !bot._bw || !bot._bw.teamTracker) return;
  const tracker = bot._bw.teamTracker;

  const afkWarning = text.match(/You will be afk-ed in\s+(\d+)\s+seconds/i);
  if (afkWarning) {
    bot._bw.afkWarningAt = Date.now();
    logDebug('[BedwarsBot][AFKWarning]', afkWarning[0]);
    handleAfkWarningMovement(bot);
  }

  if (/You were kicked for inactivity!/i.test(text) || /You were kick(?:ed)? for being AFK/i.test(text) || /A kick occurred in your connection/i.test(text)) {
    handleGameTermination(bot, 'afk', 'Detected AFK/disconnect kick');
    return;
  }

  const bedDestroy = text.match(/>\s*(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)\s+Bed was destroyed/i);
  if (bedDestroy) {
    const team = capitalize(bedDestroy[1].toLowerCase());
    setTeamBedStatus(bot, team, false, 'bed-destroyed');
    return;
  }

  if (/Your Bed was destroyed/i.test(text)) {
    const myTeam = tracker.myTeam;
    if (myTeam) setTeamBedStatus(bot, myTeam, false, 'bed-destroyed');
    return;
  }

  const respawnSelf = text.match(/You will respawn in\s+(\d+)\s+seconds/i);
  if (respawnSelf && bot.username) {
    const delay = (parseInt(respawnSelf[1], 10) + 1) * 1000;
    scheduleRespawnCheck(bot, bot.username, delay);
    return;
  }

  if (/has respawned/i.test(text)) {
    logPlayerSummary(bot, 'respawn-notice', { forceUpdate: true });
    return;
  }

  if (/FINAL KILL!/i.test(text)) {
    const finalVictim = extractFirstPlayer(text);
    if (finalVictim) registerFinalKill(bot, finalVictim);
    return;
  }

  const deathMatch = text.match(/^([A-Za-z0-9_]{3,16})\s+.*?(?:was (?:killed|thrown|shot|blown)|fell into the void|died|burned|hit the ground|perished)/i);
  if (deathMatch) {
    scheduleRespawnCheck(bot, deathMatch[1], 6500);
    return;
  }

  const teamElim = text.match(/(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)\s+Team has been eliminated/i);
  if (teamElim) {
    const team = capitalize(teamElim[1].toLowerCase());
    setTeamBedStatus(bot, team, false, 'team-eliminated');
    setTeamAliveCount(bot, team, 0, 'team-eliminated');
    return;
  }

  const bedRecovered = text.match(/(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)\s+Bed has respawned/i);
  if (bedRecovered) {
    const team = capitalize(bedRecovered[1].toLowerCase());
    setTeamBedStatus(bot, team, true, 'bed-restored');
  }
}

function scheduleCommand(bot, cmd) {
  const now = Date.now();
  if (!bot._bw.lastCommand || now - bot._bw.lastCommand > RATE.commandMs) {
    bot.chat(cmd);
    bot._bw.lastCommand = now;
  }
}

function maybeQueue(bot, cmd, delayMs = 2000) {
  if (!bot || !bot._bw || !cmd) return;
  if (bot._bw.autoQueueScheduled) return;
  bot._bw.autoQueueScheduled = true;
  bot._bw.autoQueueTimer = setTimeout(() => {
    try {
      scheduleCommand(bot, cmd);
    } catch (e) {
      console.log('[BedwarsBot] autoQueue error:', e.message || e);
    } finally {
      bot._bw.autoQueueTimer = null;
    }
  }, delayMs);
}

function setupSidebarTracking(bot) {
  const client = bot._client;
  const sidebar = bot._bw.sidebar;
  const objectiveTitles = new Map();

  client.on('scoreboard_objective', packet => {
    const title = packet.displayText || '';
    if (packet.action !== 1) objectiveTitles.set(packet.name, title);
    else objectiveTitles.delete(packet.name);
  });

  client.on('scoreboard_display_objective', packet => {
    if (packet.position === 1) {
      sidebar.objective = packet.name;
      sidebar.lines.clear();
      sidebar.objectiveTitle = objectiveTitles.get(packet.name) || null;
      sidebar.nameToTeam.clear();
      const title = stripFormatting(sidebar.objectiveTitle || '');
      if (/Bed Wars/i.test(title) || /BForeboard/i.test(packet.name)) {
        setPhase(bot, bot._bw.gameStarted ? 'ingame' : 'pregame');
      } else if (/Lobby|Hypixel|Prototype/i.test(title)) {
        setPhase(bot, 'idle');
      }
    }
  });

  client.on('scoreboard_score', packet => {
    const scoreName = packet.scoreName;
    if (scoreName === 'health' || scoreName === 'health_tab') {
      updateHealthFromScoreboard(bot, packet.itemName, packet.value);
      return;
    }
    if (!sidebar.objective || scoreName !== sidebar.objective) return;
    if (packet.action === 1) {
      sidebar.lines.delete(packet.itemName);
    } else {
      sidebar.lines.set(packet.itemName, packet.value);
    }
    const formatted = Array.from(sidebar.lines.entries())
      .map(([name, score]) => ({ raw: name, clean: formatSidebarEntry(name), score }))
      .sort((a, b) => {
        if (a.score !== b.score) return b.score - a.score;
        return a.clean.localeCompare(b.clean);
      })
      .map((entry, idx) => ({ ...entry, order: idx }));
    updateTeamStatusFromSidebar(formatted.map(item => item.clean), bot._bw.teamTracker, bot);
    if (bot._bw.gameStarted) {
      updateGameStateTeams(bot, bot._bw.teamTracker);
      logPlayerSummary(bot, 'sidebar', { forceUpdate: true });
    }
  });
}

function setupScoreboardTracking(bot) {
  const client = bot._client;
  client.on('scoreboard_team', packet => {
    const teamDisplay = packet.teamDisplayName || packet.team;
    const teamName = cleanTeamName(teamDisplay);
    processScoreboardTeamMeta(bot, packet.prefix || '', packet.suffix || '');
    if (!teamName) return;
    const tracker = bot._bw.teamTracker;
    if (packet.mode === 1) {
      tracker.members.delete(teamName);
      tracker.meta.delete(teamName);
      return;
    }
    if (packet.mode === 0 || packet.mode === 2) {
      if (!tracker.members.has(teamName)) tracker.members.set(teamName, new Set());
      tracker.meta.set(teamName, { prefix: packet.prefix || '', suffix: packet.suffix || '' });
      ensureTeamDefaults(bot, teamName);
    }
    if ((packet.mode === 0 || packet.mode === 3) && Array.isArray(packet.players)) {
      const set = tracker.members.get(teamName) || new Set();
      packet.players.forEach(p => {
        set.add(p);
        bot._bw.playerToTeam.set(p, teamName);
        bot._bw.sidebar.nameToTeam.set(p, teamName);
      });
      tracker.members.set(teamName, set);
      if (bot.username && packet.players.includes(bot.username)) tracker.myTeam = teamName;
      const meta = tracker.meta.get(teamName);
      if (meta) processScoreboardTeamMeta(bot, meta.prefix, meta.suffix);
      ensureTeamDefaults(bot, teamName);
    }
    if (packet.mode === 4 && Array.isArray(packet.players)) {
      const set = tracker.members.get(teamName) || new Set();
      packet.players.forEach(p => {
        set.delete(p);
        bot._bw.playerToTeam.delete(p);
        bot._bw.sidebar.nameToTeam.delete(p);
      });
      tracker.members.set(teamName, set);
      const meta = tracker.meta.get(teamName);
      if (meta) processScoreboardTeamMeta(bot, meta.prefix, meta.suffix);
      ensureTeamDefaults(bot, teamName);
    }
  });
}

function stripFormatting(text) {
  if (!text) return '';
  return text
    .replace(/§[0-9A-FK-ORa-fk-or]/g, '')
    .replace(/\r?\n/g, ' ')
    .replace(/[\u{0000}-\u{001F}]/gu, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function logDebug(prefix, ...args) {
  if (!argv.debug) return;
  console.log(prefix, ...args);
}

function formatSidebarEntry(raw) {
  return stripFormatting(raw || '');
}

function setupTabTracking(bot) {
  const client = bot._client;
  const toStr = comp => {
    try { return comp && comp.toString ? comp.toString() : (typeof comp === 'string' ? comp : ''); }
    catch { return ''; }
  };
  client.on('player_info', packet => {
    const action = packet.action;
    for (const item of packet.data) {
      const uuid = item.UUID || item.uuid;
      if (action === 0 || action === 3) {
        const name = item.name || bot._bw.tab.uuidToName.get(uuid);
        const displayRaw = toStr(item.displayName);
        const display = stripFormatting(displayRaw);
        if (name) bot._bw.tab.uuidToName.set(uuid, name);
        if (name && display) {
          const hp = parseHearts(display);
          if (hp != null) bot._bw.tab.nameToHealth.set(name, hp);
        }
      }
      if (action === 4) {
        const cached = bot._bw.tab.uuidToName.get(uuid);
        if (cached) bot._bw.tab.nameToHealth.delete(cached);
        bot._bw.tab.uuidToName.delete(uuid);
      }
    }
  });
}

function setupEntityTracking(bot) {
  bot.on('entitySpawn', entity => {
    const normalized = (entity.name || entity.type || '').toLowerCase();
    if (PROJECTILE_TYPES.has(normalized) && bot._bw.phase === 'ingame') {
      const pos = entity.position ? entity.position.toString() : 'unknown';
      console.log(`[BedwarsBot][Projectile] ${normalized} spawned at ${pos}`);
      const entry = {
        id: entity.id,
        type: normalized,
        displayName: entity.displayName || null,
        spawnedAt: new Date().toISOString(),
        position: toPosition(entity.position),
        raw: serializeEntity(entity)
      };
      bot._bw.projectiles.set(entity.id, entry);
      bot._bw.projectileLog.push(entry);
      recordEvent(bot, `projectile-${entity.id}`, `${normalized} spawned`, { type: normalized, position: entity.position });
      writeProjectiles(bot);
    }
    if (entity.type === 'villager') trackShopkeeper(bot, entity, true);
    if (entity.type === 'player') bot._bw.playersSeen.add(entity.username || entity.name);
  });

  bot.on('entityMoved', entity => {
    if (!bot._bw) return;
    if (bot._bw.projectiles.has(entity.id)) {
      const record = bot._bw.projectiles.get(entity.id);
      record.lastPosition = toPosition(entity.position);
    }
    if (entity.type !== 'player') return;
    if (bot._bw.gameStarted) logPlayerSummary(bot, 'move');
  });

  bot.on('entityGone', entity => {
    if (bot._bw && bot._bw.projectiles.has(entity.id)) {
      const record = bot._bw.projectiles.get(entity.id);
      record.despawnedAt = new Date().toISOString();
      record.finalPosition = toPosition(entity.position);
      bot._bw.projectiles.delete(entity.id);
      writeProjectiles(bot);
    }
    if (entity.type === 'player' && bot._bw && bot._bw.gameStarted) logPlayerSummary(bot, 'despawn');
  });
}

function trackShopkeeper(bot, entity, persistNow = false) {
  if (!bot || !bot._bw || !entity) return;
  const store = bot._bw;
  const id = entity.id;
  const name = entity.displayName || entity.name || 'Villager';
  const position = entity.position ? { x: entity.position.x, y: entity.position.y, z: entity.position.z } : null;
  const info = { name, position, raw: serializeEntity(entity) };

  let changed = false;
  if (!store.shopkeepers.has(id)) {
    store.shopkeepers.add(id);
    changed = true;
    if (position) {
      console.log(`[BedwarsBot][Shopkeeper] ${name} at (${position.x.toFixed(1)},${position.y.toFixed(1)},${position.z.toFixed(1)})`);
    } else {
      console.log(`[BedwarsBot][Shopkeeper] ${name} detected`);
    }
  }

  if (store.gameState) {
    const prev = store.gameState.shopkeepers[id];
    const prevPos = prev && prev.position;
    if (!prev || !prevPos || !position || prevPos.x !== position.x || prevPos.y !== position.y || prevPos.z !== position.z || prev.name !== info.name) {
      store.gameState.shopkeepers[id] = info;
      changed = true;
    } else if (JSON.stringify(prev.raw) !== JSON.stringify(info.raw)) {
      store.gameState.shopkeepers[id] = info;
      changed = true;
    }
  }

  if (persistNow && changed) {
    writeGameState(bot, 'shopkeeper');
    persistShopkeepers(bot);
  }
}

function persistShopkeepers(bot) {
  if (!bot || !bot._bw || !bot._bw.gameState || !bot._bw.currentGameDir) return;
  const base = {};
  const raw = {};
  Object.entries(bot._bw.gameState.shopkeepers).forEach(([id, entry]) => {
    base[id] = { name: entry.name, position: entry.position };
    raw[id] = entry.raw;
  });
  fs.writeFileSync(path.join(bot._bw.currentGameDir, 'shopkeepers.json'), JSON.stringify(base, null, 2));
  fs.writeFileSync(path.join(bot._bw.currentGameDir, 'shopkeepers_raw.json'), JSON.stringify(raw, null, 2));
}

function markGameStarted(bot, tracker) {
  if (bot._bw.gameStarted) return;
  bot._bw.gameStarted = true;
  console.log('[BedwarsBot] Game started. Tracking teams and chat.');
  if (bot._bw.debugInterval) { clearInterval(bot._bw.debugInterval); bot._bw.debugInterval = null; }
  bot._bw.chatLogging = true;
  setPhase(bot, 'ingame');
  assumeTeamsHaveBeds(bot);
  if (bot._bw.initGameTimer) {
    clearTimeout(bot._bw.initGameTimer);
    bot._bw.initGameTimer = null;
  }
  if (bot._bw.tabLogInterval) {
    clearInterval(bot._bw.tabLogInterval);
    bot._bw.tabLogInterval = null;
  }
  if (bot._bw.tabLogTimeout) {
    clearTimeout(bot._bw.tabLogTimeout);
    bot._bw.tabLogTimeout = null;
  }
  bot._bw.tabLogTimeout = setTimeout(() => {
    bot._bw.tabLogTimeout = null;
    try {
      printTabSummary(bot, 'initial');
    } catch (e) {
      console.log('[BedwarsBot] Tab summary error:', e.message || e);
    }
  bot._bw.tabLogInterval = setInterval(() => {
      try {
        printTabSummary(bot);
      } catch (e) {
        console.log('[BedwarsBot] Tab summary error:', e.message || e);
      }
    }, 10000);
  }, 1000);
  bot._bw.initGameTimer = setTimeout(() => {
    bot._bw.initGameTimer = null;
    initGameTracking(bot);
  }, 200);

  setTimeout(() => {
    fastResourceRoutine(bot);
  }, 2000);
}

function createTeamTracker() {
  return {
    members: new Map(),
    status: new Map(),
    meta: new Map(),
    myTeam: null
  };
}

function cleanTeamName(name) {
  if (!name) return null;
  const stripped = name.replace(/§[0-9A-FK-ORa-fk-or]/g, '');
  const match = stripped.match(/(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)/i);
  return match ? capitalize(match[1].toLowerCase()) : null;
}

function capitalize(s) {
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function updateTeamStatusFromSidebar(lines, tracker, bot) {
  lines.forEach(line => {
    const parsed = parseSidebarTeamLine(line);
    if (!parsed) return;
    const { team, symbol, tail } = parsed;
    if (/YOU/i.test(tail)) tracker.myTeam = team;
    const status = tracker.status.get(team) || {};
    if (symbol === '✓' || symbol === '✔') {
      status.bed = true;
      status.alive = tracker.members.get(team) ? tracker.members.get(team).size : status.alive ?? null;
    } else if (symbol === '✗' || symbol.toLowerCase() === 'x') {
      status.bed = false;
      status.alive = 0;
    } else if (/^\d+$/.test(symbol)) {
      status.bed = false;
      status.alive = parseInt(symbol, 10);
    }
    tracker.status.set(team, status);
  });
}

function ensureTeamDefaults(bot, team) {
  if (!bot || !bot._bw) return;
  const tracker = bot._bw.teamTracker;
  const members = tracker.members.get(team) || new Set();
  const status = tracker.status.get(team) || {};
  if (status.alive == null || (members.size && status.alive < members.size && status.bed !== false)) {
    status.alive = members.size;
  }
  if (status.bed == null && bot._bw.gameStarted) status.bed = true;
  tracker.status.set(team, status);
}

function handleGameTermination(bot, reason, message) {
  if (!bot || !bot._bw) return;
  if (bot._bw.phase !== 'ingame' && !bot._bw.gameStarted) return;
  if (message) console.log(`[BedwarsBot] ${message}`);
  if (bot._bw.gameState) {
    finalizeGame(bot, reason);
  } else {
    phaseReset(bot);
  }
  if (reason === 'afk' || reason === 'disconnect') {
    attemptRejoin(bot);
  }
}

function attemptRejoin(bot) {
  if (!bot || !bot._bw) return;
  const now = Date.now();
  if (bot._bw.rejoinAttemptedAt && now - bot._bw.rejoinAttemptedAt < 10000) return;
  bot._bw.rejoinAttemptedAt = now;
  console.log('[BedwarsBot] Attempting /rejoin');
  setTimeout(() => {
    try {
      scheduleCommand(bot, '/rejoin');
    } catch (e) {
      console.log('[BedwarsBot] Rejoin command error:', e.message || e);
    }
  }, 500);
}

function updateHealthFromScoreboard(bot, name, value) {
  if (!bot || !bot._bw || !name) return;
  if (bot._bw.phase !== 'ingame') return;
  const normalized = Math.max(0, value) / 2;
  const hp = Number.isFinite(normalized) ? Math.round(normalized * 10) / 10 : null;
  if (hp == null) return;
  bot._bw.tab.nameToHealth.set(name, hp);
}

function processScoreboardTeamMeta(bot, prefix = '', suffix = '') {
  if (!bot || !bot._bw) return;
  const tracker = bot._bw.teamTracker;
  if (!tracker) return;
  const info = bot._bw.locrawInfo || (bot._bw.locrawInfo = {});
  const prefixClean = stripFormatting(prefix || '');
  const suffixClean = stripFormatting(suffix || '');
  const combinedRaw = stripFormatting(`${prefix || ''}${suffix || ''}`);
  const combined = (combinedRaw || `${prefixClean} ${suffixClean}`).replace(/\s+/g, ' ').trim();
  if (!combined) return;

  if (/Starting in/i.test(combined)) {
    setPhase(bot, 'pregame');
  }

  const mapMatch = combined.match(/^Map:\s*(.+)$/i);
  if (mapMatch) {
    const mapName = mapMatch[1].trim();
    if (mapName && info.map !== mapName) {
      info.map = mapName;
    }
  }

  const modeMatch = combined.match(/^Mode:\s*(.+)$/i);
  if (modeMatch) {
    const modeName = modeMatch[1].trim();
    if (modeName && info.mode !== modeName) {
      info.mode = modeName;
    }
  }
}

function assumeTeamsHaveBeds(bot) {
  if (!bot || !bot._bw) return;
  const tracker = bot._bw.teamTracker;
  tracker.members.forEach((members, team) => {
    const status = tracker.status.get(team) || {};
    status.bed = true;
    if (members.size) {
      status.alive = members.size;
    } else if (status.alive == null) {
      status.alive = null;
    }
    tracker.status.set(team, status);
  });
  updateGameStateTeams(bot, tracker);
}

function parseSidebarTeamLine(line) {
  if (!line) return null;
  const cleaned = line.replace(/\s{2,}/g, ' ').trim();
  const match = cleaned.match(TEAM_LINE_REGEX);
  if (match) {
    return {
      team: capitalize(match[1].toLowerCase()),
      symbol: match[2],
      tail: match[3] || '',
      raw: cleaned
    };
  }
  const nameMatch = cleaned.match(/(Red|Blue|Green|Yellow|Aqua|White|Pink|Gray)/i);
  if (!nameMatch) return null;
  const team = capitalize(nameMatch[1].toLowerCase());
  const after = cleaned.slice(nameMatch.index + nameMatch[0].length);
  const symbolMatch = after.match(/(✓|✔|✗|x|[0-9]+)/i);
  if (!symbolMatch) return null;
  return {
    team,
    symbol: symbolMatch[1],
    tail: after.slice(symbolMatch.index + symbolMatch[0].length) || '',
    raw: cleaned
  };
}

function setTeamBedStatus(bot, team, hasBed, reason = 'bed-status') {
  try {
    if (!bot || !bot._bw) return;
    const tracker = bot._bw.teamTracker;
    ensureTeamDefaults(bot, team);
    const status = tracker.status.get(team) || {};
    status.bed = hasBed;
    if (!hasBed && typeof status.alive !== 'number') {
      const members = tracker.members.get(team);
      status.alive = members ? members.size : status.alive ?? null;
    }
    tracker.status.set(team, status);
    if (bot._bw.gameState) {
      recordEvent(bot, `${reason}-${team.toLowerCase()}`, `${team} bed status ${hasBed ? 'intact' : 'destroyed'}`);
      updateGameStateTeams(bot, tracker);
    }
  } catch (e) {
    console.log('[BedwarsBot] setTeamBedStatus error:', e.message || e);
  }
}

function setTeamAliveCount(bot, team, alive, reason = 'alive-update') {
  try {
    if (!bot || !bot._bw) return;
    const tracker = bot._bw.teamTracker;
    ensureTeamDefaults(bot, team);
    const status = tracker.status.get(team) || {};
    const members = tracker.members.get(team);
    const base = Math.max(0, Number.isFinite(alive) ? alive : 0);
    status.alive = members ? Math.min(base, members.size) : base;
    tracker.status.set(team, status);
    if (bot._bw.gameState) {
      recordEvent(bot, `${reason}-${team.toLowerCase()}`, `${team} alive count set to ${status.alive}`);
      updateGameStateTeams(bot, tracker);
    }
  } catch (e) {
    console.log('[BedwarsBot] setTeamAliveCount error:', e.message || e);
  }
}

function registerFinalKill(bot, ign) {
  try {
    if (!bot || !bot._bw) return;
    const tracker = bot._bw.teamTracker;
    const team = getTeamOfPlayer(ign, tracker, bot);
    if (!team) return;
    const status = tracker.status.get(team) || {};
    status.bed = false;
    tracker.status.set(team, status);
    if (typeof status.alive === 'number') {
      setTeamAliveCount(bot, team, status.alive - 1, 'final-kill');
    } else if (bot._bw.gameState) {
      recordEvent(bot, `final-kill-${ign}`, `${ign} final killed`, { team });
      updateGameStateTeams(bot, tracker);
    }
  } catch (e) {
    console.log('[BedwarsBot] registerFinalKill error:', e.message || e);
  }
}

function parseHearts(text) {
  if (!text) return null;
  const cleaned = stripFormatting(text);
  let match = cleaned.match(/(\d{1,2})\s*[❤♥]/);
  if (match) return parseInt(match[1], 10);
  match = cleaned.match(/HP[:\s]*(\d{1,2})/i);
  if (match) return parseInt(match[1], 10);
  match = cleaned.match(/^(\d{1,2})$/);
  if (match) return parseInt(match[1], 10);
  const heartCount = (cleaned.match(/[❤♥]/g) || []).length;
  if (heartCount) return heartCount * 2;
  return null;
}

function getTabHealth(name) {
  if (!globalBotRef || !globalBotRef._bw) return null;
  return globalBotRef._bw.tab.nameToHealth.get(name) ?? null;
}

function maybePrintEvent(bot, key, message) {
  if (!bot._bw) return false;
  if (bot._bw.lastEvent === key) return false;
  bot._bw.lastEvent = key;
  console.log(`[BedwarsBot] ${message}`);
  recordEvent(bot, key, message);
  writeGameState(bot, key);
  return true;
}

function logPlayerSummary(bot, reason, options = {}) {
  try {
    if (!bot || !bot._bw) return;
    const { forceLog = false, forceUpdate = false } = options;
    const now = Date.now();
    const minInterval = 800;
    if (!forceUpdate && !forceLog && bot._bw.lastPlayerSnapshotAt && now - bot._bw.lastPlayerSnapshotAt < minInterval) {
      return;
    }
    const result = collectPlayerSnapshots(bot, reason);
    const snapshot = result.text;
    const changed = snapshot !== bot._bw.lastPlayerSummary;
    if (changed || forceUpdate) {
      bot._bw.lastPlayerSummary = snapshot;
      updateGameStatePlayers(bot, result.data);
      bot._bw.lastPlayerSnapshotAt = now;
    }
    if (forceLog) console.log(snapshot);
  } catch (e) {
    console.log('[BedwarsBot] Player summary error:', e.message || e);
  }
}

function collectPlayerSnapshots(bot, reason) {
  const tracker = bot._bw.teamTracker;
  const players = Object.values(bot.entities || {}).filter(e => e.type === 'player');
  const snapshots = players.map(entity => {
    const name = entity.username || entity.displayName || entity.name || `player:${entity.id}`;
    const team = getTeamOfPlayer(name, tracker, bot) || '?';
    const hp = getTabHealth(name);
    const held = entity.heldItem ? entity.heldItem.name : 'none';
    const armor = (entity.equipment || []).slice(1).map(item => item ? item.name : '-');
    const position = entity.position ? { x: entity.position.x, y: entity.position.y, z: entity.position.z } : null;
    const self = name === bot.username;
    return {
      line: `${team} ${name}${self ? ' [self]' : ''} hp=${hp ?? '?'} held=${held} armor=${armor.join('/')}`,
      data: { name, team, hp, held, armor, position, self }
    };
  }).sort((a, b) => a.line.localeCompare(b.line));

  const header = `[BedwarsBot] Players${reason ? ` (${reason})` : ''}`;
  const snapshotText = `${header}\n - ${snapshots.map(s => s.line).join('\n - ')}`;
  return { text: snapshotText, data: snapshots.map(s => s.data) };
}

function writeProjectiles(bot) {
  if (!bot || !bot._bw || !bot._bw.currentGameDir) return;
  const dir = bot._bw.currentGameDir;
  fs.writeFileSync(path.join(dir, 'projectiles.json'), JSON.stringify(bot._bw.projectileLog, null, 2));
}

function scheduleRespawnCheck(bot, name, delayMs = 6000) {
  if (!bot || !bot._bw || !name) return;
  const key = name.toLowerCase();
  const now = Date.now();
  const pending = bot._bw.pendingRespawnChecks.get(key);
  if (pending && now - pending < 2000) return;
  bot._bw.pendingRespawnChecks.set(key, now);
  setTimeout(() => {
    if (!bot || !bot._bw) return;
    const last = bot._bw.pendingRespawnChecks.get(key);
    if (last !== now) return;
    bot._bw.pendingRespawnChecks.delete(key);
    if (bot._bw.phase === 'ingame') {
      logPlayerSummary(bot, `respawn-check:${name}`, { forceUpdate: true });
    }
  }, delayMs);
}

function extractFirstPlayer(text) {
  if (!text) return null;
  const match = text.match(/([A-Za-z0-9_]{3,16})/);
  return match ? match[1] : null;
}

function serializeEntity(entity) {
  if (!entity) return null;
  return {
    id: entity.id,
    name: entity.name,
    displayName: entity.displayName || null,
    type: entity.type || null,
    position: toPosition(entity.position),
    velocity: toPosition(entity.velocity),
    onGround: entity.onGround ?? null
  };
}

function toPosition(vec) {
  if (!vec) return null;
  if (typeof vec.x === 'number' && typeof vec.y === 'number' && typeof vec.z === 'number') {
    return { x: vec.x, y: vec.y, z: vec.z };
  }
  return null;
}

function initGameTracking(bot) {
  try {
    ensureDir(GAME_DATA_DIR);
    const dir = path.join(GAME_DATA_DIR, `Game_${Date.now()}`);
    ensureDir(dir);
    bot._bw.currentGameDir = dir;
    bot._bw.gameState = {
      startTime: new Date().toISOString(),
      map: bot._bw.locrawInfo.map || null,
      mode: bot._bw.locrawInfo.mode || null,
      server: bot._bw.locrawInfo.server || null,
      teams: {},
      players: {},
      shopkeepers: {},
      events: [],
      timers: {}
    };
    bot._bw.lastEvent = null;
    bot._bw.winnerPrinted = false;
    bot._bw.projectiles.clear();
    bot._bw.projectileLog = [];
    bot._bw.playerStateLog = [];
    writeGameState(bot, 'start');
    fs.writeFileSync(path.join(dir, 'initial_state.json'), JSON.stringify(bot._bw.gameState, null, 2));
    logPlayerSummary(bot, 'start', { forceUpdate: true });
    recordEvent(bot, 'start', 'Game tracking initiated');
  } catch (e) {
    console.log('[BedwarsBot] initGameTracking error:', e.message || e);
  }
}

function recordEvent(bot, key, message, extra = {}) {
  if (!bot._bw || !bot._bw.gameState) return;
  const entry = { time: new Date().toISOString(), key, message, ...extra };
  bot._bw.gameState.events.push(entry);
  writeGameState(bot, key);
}

function writeGameState(bot, reason) {
  try {
    if (!bot || !bot._bw || !bot._bw.gameState) return;
    bot._bw.gameState.lastUpdated = new Date().toISOString();
    bot._bw.gameState.lastReason = reason;
    if (bot._bw.currentGameDir) {
      fs.writeFileSync(path.join(bot._bw.currentGameDir, 'state.json'), JSON.stringify(bot._bw.gameState, null, 2));
    }
  } catch (e) {
    console.log('[BedwarsBot] writeGameState error:', e.message || e);
  }
}

function finalizeGame(bot, result) {
  recordEvent(bot, `game-${result}`, `Game ended with ${result}`);
  if (bot._bw && bot._bw.currentGameDir && bot._bw.gameState) {
    writeProjectiles(bot);
    persistShopkeepers(bot);
    fs.writeFileSync(path.join(bot._bw.currentGameDir, 'final_state.json'), JSON.stringify(bot._bw.gameState, null, 2));
  }
  writeGameState(bot, result);
  phaseReset(bot);
  if (argv.autoQueue) maybeQueue(bot, bot._bw.playCmd, 4000);
}

function updateGameStateTeams(bot, tracker) {
  if (!bot || !bot._bw || !bot._bw.gameState) return;
  const teams = {};
  tracker.members.forEach((members, team) => {
    const status = tracker.status.get(team) || {};
    teams[team] = {
      bed: status.bed ?? null,
      alive: status.alive ?? null,
      members: Array.from(members)
    };
  });
  teams.myTeam = tracker.myTeam || null;
  bot._bw.gameState.teams = teams;
}

function updateGameStatePlayers(bot, players) {
  if (!bot || !bot._bw || !bot._bw.gameState) return;
  const obj = {};
  players.forEach(p => {
    obj[p.name] = {
      team: p.team,
      hp: p.hp,
      held: p.held,
      armor: p.armor,
      position: p.position,
      self: p.self
    };
  });
  bot._bw.gameState.players = obj;
  recordEvent(bot, 'players', 'Player state update');
}

function getTeamOfPlayer(name, tracker, bot) {
  if (bot && bot._bw.playerToTeam.has(name)) return bot._bw.playerToTeam.get(name);
  for (const [team, members] of tracker.members.entries()) {
    if (members.has(name)) return team;
  }
  return null;
}

function isDisplayTeamsCommand(text) {
  return typeof text === 'string' && DISPLAY_TEAMS_REGEX.test(text);
}

function printTeamSummary(bot, source = 'cli') {
  try {
    if (!bot || !bot._bw) {
      console.log(`[BedwarsBot] Teams (${source}): bot not ready.`);
      return;
    }
    const tracker = bot._bw.teamTracker;
    if (!tracker || tracker.members.size === 0) {
      console.log(`[BedwarsBot] Teams (${source}): no team data yet.`);
      return;
    }
    console.log(`[BedwarsBot] Teams (${source}): ${tracker.members.size} teams tracked`);
  } catch (e) {
    console.log('[BedwarsBot] Team summary error:', e.message || e);
  }
}

function printTabSummary(bot, reason = 'tab-scan') {
  if (!bot || !bot._bw || bot._bw.phase !== 'ingame') return;
  const players = Object.values(bot.players || {});
  if (!players.length) return;
}

async function initiateDiamondRun(bot) {
    try {
        console.log('[BedwarsBot][Routine] Diamond run placeholder - implement bridging logic here');
    } catch (e) {
        console.log('[BedwarsBot][Routine] Diamond run error:', e.message || e);
    }
}

ensureCommandInterface();

function ensureCommandInterface() {
  if (commandInterface || !process.stdin) return;
  commandInterface = readline.createInterface({
    input: process.stdin,
    output: process.stdout,
    terminal: !!process.stdin.isTTY
  });
  commandInterface.on('line', handleCliCommand);
}

function handleCliCommand(line) {
  const text = (line || '').trim();
  if (!text) return;
  if (isDisplayTeamsCommand(text)) {
    if (globalBotRef) printTeamSummary(globalBotRef, 'cli');
    else console.log('[BedwarsBot] Teams: bot not connected.');
  }
}

createBot();