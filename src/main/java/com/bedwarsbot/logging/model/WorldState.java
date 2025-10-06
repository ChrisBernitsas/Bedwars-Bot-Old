package com.bedwarsbot.logging.model;

/**
 * Captures coarse world-level data for the current tick.
 */
public class WorldState {
    public final String dimension;
    public final long worldTime;
    public final String biome;
    public final String mapNameHint;

    public WorldState(String dimension, long worldTime, String biome, String mapNameHint) {
        this.dimension = dimension;
        this.worldTime = worldTime;
        this.biome = biome;
        this.mapNameHint = mapNameHint;
    }
}
