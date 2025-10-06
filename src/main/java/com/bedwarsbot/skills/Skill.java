package com.bedwarsbot.skills;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;

/**
 * Minimal interface for micro-skills the bot may use in the future.
 * Not active by default; wired later under explicit user control.
 */
public interface Skill {
    void start();
    void stop();
    boolean isActive();
    void tick(WorldClient world, EntityPlayerSP player);
}

