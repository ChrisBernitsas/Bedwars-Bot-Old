package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.EntityState;
import com.bedwarsbot.logging.model.InventoryState;
import com.bedwarsbot.logging.model.TeamState;
import com.bedwarsbot.logging.model.TickSnapshot;
import com.bedwarsbot.logging.model.WorldState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds TickSnapshot instances from current Minecraft client state.
 */
public class SnapshotBuilder {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final InputRecorder inputRecorder;
    private long tickIndex = 0L;
    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private long lastTimestamp = System.currentTimeMillis();

    public SnapshotBuilder(InputRecorder inputRecorder) {
        this.inputRecorder = inputRecorder;
    }

    public TickSnapshot buildSnapshot() {
        WorldClient world = mc.theWorld;
        EntityPlayerSP player = mc.thePlayer;
        if (world == null || player == null) {
            return null;
        }

        long now = System.currentTimeMillis();
        float rawYawDelta = Float.isNaN(lastYaw) ? 0f : wrapAngleTo180(player.rotationYaw - lastYaw);
        float rawPitchDelta = Float.isNaN(lastPitch) ? 0f : (player.rotationPitch - lastPitch);
        float yawDelta = Math.abs(rawYawDelta);
        float pitchDelta = Math.abs(rawPitchDelta);
        float yawRate = computeRate(rawYawDelta, now - lastTimestamp);
        float pitchRate = computeRate(rawPitchDelta, now - lastTimestamp);

        TickSnapshot.PlayerState playerState = new TickSnapshot.PlayerState(
            player.posX,
            player.posY,
            player.posZ,
            player.rotationYaw,
            player.rotationPitch,
            yawDelta,
            pitchDelta,
            yawRate,
            pitchRate,
            player.motionX,
            player.motionY,
            player.motionZ,
            player.isSprinting(),
            player.isSneaking(),
            player.onGround,
            player.getHealth(),
            player.getMaxHealth()
        );

        InventoryState inventory = captureInventory(player);
        List<EntityState> entities = captureEntities(world, player);
        List<String> scoreboardLines = captureScoreboard(world);
        TeamState team = captureTeamState(world, player);
        WorldState worldState = captureWorldState(world, player, scoreboardLines);

        TickSnapshot.InputState inputState = inputRecorder.captureInput();

        TickSnapshot snapshot = new TickSnapshot(
            tickIndex++,
            world.getTotalWorldTime(),
            player.ticksExisted,
            now,
            playerState,
            inputState,
            inventory,
            team,
            worldState,
            entities,
            scoreboardLines
        );

        lastYaw = player.rotationYaw;
        lastPitch = player.rotationPitch;
        lastTimestamp = now;

        return snapshot;
    }

    private InventoryState captureInventory(EntityPlayerSP player) {
        List<InventoryState.ItemSlot> hotbar = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.inventory.mainInventory[i];
            hotbar.add(toItemSlot(i, stack));
        }

        List<InventoryState.ItemSlot> armor = new ArrayList<>();
        for (int i = 0; i < player.inventory.armorInventory.length; i++) {
            ItemStack stack = player.inventory.armorInventory[i];
            armor.add(toItemSlot(i, stack));
        }

        InventoryState.ItemSlot heldItem = toItemSlot(player.inventory.currentItem, player.getHeldItem());

        InventoryState.ResourceSummary resources = countResources(player);

        return new InventoryState(hotbar, armor, heldItem, player.inventory.currentItem, resources);
    }

    private InventoryState.ItemSlot toItemSlot(int slot, ItemStack stack) {
        if (stack == null) {
            return new InventoryState.ItemSlot(slot, null, null, 0, 0);
        }
        ResourceLocation name = Item.itemRegistry.getNameForObject(stack.getItem());
        String itemId = name == null ? null : name.toString();
        String displayName = stack.hasDisplayName() ? stack.getDisplayName() : stack.getItem().getItemStackDisplayName(stack);
        return new InventoryState.ItemSlot(slot, itemId, displayName, stack.stackSize, stack.getItemDamage());
    }

    private InventoryState.ResourceSummary countResources(EntityPlayerSP player) {
        int iron = 0;
        int gold = 0;
        int diamond = 0;
        int emerald = 0;

        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == null) continue;
            ResourceLocation name = Item.itemRegistry.getNameForObject(stack.getItem());
            if (name == null) continue;
            String id = name.toString();
            if ("minecraft:iron_ingot".equals(id)) {
                iron += stack.stackSize;
            } else if ("minecraft:gold_ingot".equals(id)) {
                gold += stack.stackSize;
            } else if ("minecraft:diamond".equals(id)) {
                diamond += stack.stackSize;
            } else if ("minecraft:emerald".equals(id)) {
                emerald += stack.stackSize;
            }
        }

        return new InventoryState.ResourceSummary(iron, gold, diamond, emerald);
    }

    private List<EntityState> captureEntities(WorldClient world, EntityPlayerSP localPlayer) {
        Scoreboard scoreboard = world.getScoreboard();
        List<EntityState> entities = new ArrayList<>();
        for (EntityPlayer entity : world.playerEntities) {
            if (entity == localPlayer) {
                continue;
            }
            ScorePlayerTeam team = scoreboard.getPlayersTeam(entity.getName());
            String teamName = team != null ? team.getRegisteredName() : null;
            List<String> armor = new ArrayList<>();
            for (ItemStack armorStack : entity.inventory.armorInventory) {
                armor.add(describeItem(armorStack));
            }
            String heldItem = describeItem(entity.getHeldItem());

            EntityState state = new EntityState(
                entity.getUniqueID().toString(),
                entity.getName(),
                teamName,
                entity.posX,
                entity.posY,
                entity.posZ,
                entity.motionX,
                entity.motionY,
                entity.motionZ,
                entity.rotationYaw,
                entity.rotationPitch,
                entity.getHealth(),
                armor,
                heldItem,
                !entity.isInvisible() && localPlayer.canEntityBeSeen(entity)
            );
            entities.add(state);
        }

        entities.sort(Comparator.comparing(entity -> entity.name));
        return entities;
    }

    private String describeItem(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ResourceLocation name = Item.itemRegistry.getNameForObject(stack.getItem());
        return name == null ? null : name.toString();
    }

    private List<String> captureScoreboard(WorldClient world) {
        Scoreboard scoreboard = world.getScoreboard();
        ScoreObjective objective = scoreboard.getObjectiveInDisplaySlot(1);
        if (objective == null) {
            return Collections.emptyList();
        }
        List<Score> scores = new ArrayList<>(scoreboard.getSortedScores(objective));
        scores.removeIf(score -> score.getPlayerName() == null || score.getPlayerName().startsWith("#"));
        if (scores.size() > 15) {
            scores = scores.subList(scores.size() - 15, scores.size());
        }
        List<String> lines = new ArrayList<>();
        for (int i = scores.size() - 1; i >= 0; i--) {
            Score score = scores.get(i);
            ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
            lines.add(ScorePlayerTeam.formatPlayerName(team, score.getPlayerName()));
        }
        return lines;
    }

    private TeamState captureTeamState(WorldClient world, EntityPlayerSP player) {
        Scoreboard scoreboard = world.getScoreboard();
        ScorePlayerTeam team = scoreboard.getPlayersTeam(player.getName());
        if (team == null) {
            return new TeamState(null, null, Collections.emptyList());
        }
        Set<String> teammatesRaw = new HashSet<>(team.getMembershipCollection());
        teammatesRaw.remove(player.getName());
        List<String> teammates = teammatesRaw.stream().sorted().collect(Collectors.toList());
        return new TeamState(team.getRegisteredName(), team.getColorPrefix(), teammates);
    }

    private WorldState captureWorldState(WorldClient world, EntityPlayerSP player, List<String> scoreboardLines) {
        String dimension = world.provider.getDimensionName();
        String biome = world.getBiomeGenForCoords(player.getPosition()).biomeName;
        String mapNameHint = scoreboardLines.isEmpty() ? null : scoreboardLines.get(0);
        return new WorldState(dimension, world.getTotalWorldTime(), biome, mapNameHint);
    }

    private float wrapAngleTo180(float angle) {
        while (angle <= -180.0F) {
            angle += 360.0F;
        }
        while (angle > 180.0F) {
            angle -= 360.0F;
        }
        return angle;
    }

    private float computeRate(float delta, long millis) {
        if (millis <= 0) {
            return 0f;
        }
        float seconds = millis / 1000.0f;
        return delta / seconds;
    }
}
