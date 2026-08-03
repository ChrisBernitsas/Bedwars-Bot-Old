package com.bedwarsbot.logging.model;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

/**
 * Minimal tick snapshot representation. This will expand to full schema as instrumentation grows.
 */
public class TickSnapshot {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final long tickIndex;
    private final long worldTime;
    private final int playerTicksExisted;
    private final long systemTimeMillis;
    private final PlayerState player;
    private final InputState input;
    private final InventoryState inventory;
    private final TeamState team;
    private final WorldState world;
    private final java.util.List<EntityState> entities;
    private final java.util.List<String> scoreboard;
    private java.util.List<String> complianceWarnings = java.util.Collections.emptyList();

    public TickSnapshot(long tickIndex,
                        long worldTime,
                        int playerTicksExisted,
                        long systemTimeMillis,
                        PlayerState player,
                        InputState input,
                        InventoryState inventory,
                        TeamState team,
                        WorldState world,
                        java.util.List<EntityState> entities,
                        java.util.List<String> scoreboard) {
        this.tickIndex = tickIndex;
        this.worldTime = worldTime;
        this.playerTicksExisted = playerTicksExisted;
        this.systemTimeMillis = systemTimeMillis;
        this.player = player;
        this.input = input;
        this.inventory = inventory;
        this.team = team;
        this.world = world;
        if (entities == null || entities.isEmpty()) {
            this.entities = Collections.emptyList();
        } else {
            List<EntityState> visibleEntities = new ArrayList<>();
            for (EntityState entity : entities) {
                if (entity != null && entity.visible) {
                    visibleEntities.add(entity);
                }
            }
            this.entities = Collections.unmodifiableList(visibleEntities);
        }
        this.scoreboard = scoreboard;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public PlayerState getPlayer() {
        return player;
    }

    public long getTickIndex() {
        return tickIndex;
    }

    public long getWorldTime() {
        return worldTime;
    }

    public InputState getInput() {
        return input;
    }

    public InventoryState getInventory() {
        return inventory;
    }

    public java.util.List<EntityState> getEntities() {
        return entities;
    }

    public java.util.List<String> getScoreboard() {
        return scoreboard;
    }

    public void setComplianceWarnings(java.util.List<String> warnings) {
        if (warnings == null || warnings.isEmpty()) {
            this.complianceWarnings = Collections.emptyList();
        } else {
            this.complianceWarnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        }
    }

    public static class PlayerState {
        public final double x;
        public final double y;
        public final double z;
        public final float yaw;
        public final float pitch;
        public final float yawDelta;
        public final float pitchDelta;
        public final float yawRate;
        public final float pitchRate;
        public final double motionX;
        public final double motionY;
        public final double motionZ;
        public final boolean sprinting;
        public final boolean sneaking;
        public final boolean onGround;
        public final float health;
        public final float maxHealth;

        public PlayerState(double x, double y, double z,
                           float yaw, float pitch,
                           float yawDelta, float pitchDelta,
                           float yawRate, float pitchRate,
                           double motionX, double motionY, double motionZ,
                           boolean sprinting, boolean sneaking,
                           boolean onGround,
                           float health, float maxHealth) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.yawDelta = yawDelta;
            this.pitchDelta = pitchDelta;
            this.yawRate = yawRate;
            this.pitchRate = pitchRate;
            this.motionX = motionX;
            this.motionY = motionY;
            this.motionZ = motionZ;
            this.sprinting = sprinting;
            this.sneaking = sneaking;
            this.onGround = onGround;
            this.health = health;
            this.maxHealth = maxHealth;
        }
    }

    public static class InputState {
        public final List<String> keys;
        public final boolean leftMouse;
        public final boolean rightMouse;
        public final double mouseDx;
        public final double mouseDy;
        public final int scrollDelta;
        public final Target target;
        public final double expectedYawDelta;
        public final double expectedPitchDelta;
        public final float mouseSensitivity;

        public InputState(List<String> keys,
                          boolean leftMouse,
                          boolean rightMouse,
                          double mouseDx,
                          double mouseDy,
                          int scrollDelta,
                          Target target,
                          double expectedYawDelta,
                          double expectedPitchDelta,
                          float mouseSensitivity) {
            this.keys = keys;
            this.leftMouse = leftMouse;
            this.rightMouse = rightMouse;
            this.mouseDx = mouseDx;
            this.mouseDy = mouseDy;
            this.scrollDelta = scrollDelta;
            this.target = target;
            this.expectedYawDelta = expectedYawDelta;
            this.expectedPitchDelta = expectedPitchDelta;
            this.mouseSensitivity = mouseSensitivity;
        }

        public static class Target {
            public final String type;
            public final String name;
            public final double x;
            public final double y;
            public final double z;

            public Target(String type, String name, double x, double y, double z) {
                this.type = type;
                this.name = name;
                this.x = x;
                this.y = y;
                this.z = z;
            }
        }
    }
}
