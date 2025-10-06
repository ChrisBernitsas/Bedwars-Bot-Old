package com.bedwarsbot.logging.model;

import java.util.Collections;
import java.util.List;

/**
 * Captures the state of another player entity in the world.
 */
public class EntityState {
    public final String uuid;
    public final String name;
    public final String team;
    public final double x;
    public final double y;
    public final double z;
    public final double motionX;
    public final double motionY;
    public final double motionZ;
    public final float yaw;
    public final float pitch;
    public final float health;
    public final List<String> armor;
    public final String heldItem;
    public final boolean visible;

    public EntityState(String uuid,
                       String name,
                       String team,
                       double x,
                       double y,
                       double z,
                       double motionX,
                       double motionY,
                       double motionZ,
                       float yaw,
                       float pitch,
                       float health,
                       List<String> armor,
                       String heldItem,
                       boolean visible) {
        this.uuid = uuid;
        this.name = name;
        this.team = team;
        this.x = x;
        this.y = y;
        this.z = z;
        this.motionX = motionX;
        this.motionY = motionY;
        this.motionZ = motionZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.health = health;
        this.armor = armor == null ? Collections.emptyList() : armor;
        this.heldItem = heldItem;
        this.visible = visible;
    }
}
