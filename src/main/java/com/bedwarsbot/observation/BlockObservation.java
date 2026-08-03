package com.bedwarsbot.observation;

/** Immutable client-world observation safe to hand to a background worker. */
public final class BlockObservation {
    public enum Type {
        BLOCK_CHANGED,
        CHUNK_LOADED,
        CHUNK_UNLOADED,
        WORLD_RESET
    }

    public final Type type;
    public final long clientTick;
    public final long worldTick;
    public final long monotonicTimeNanos;
    public final int dimensionId;
    public final int chunkX;
    public final int chunkZ;
    public final Integer x;
    public final Integer y;
    public final Integer z;
    public final String newBlock;
    public final String source;

    private BlockObservation(Type type,
                             long clientTick,
                             long worldTick,
                             long monotonicTimeNanos,
                             int dimensionId,
                             int chunkX,
                             int chunkZ,
                             Integer x,
                             Integer y,
                             Integer z,
                             String newBlock,
                             String source) {
        this.type = type;
        this.clientTick = clientTick;
        this.worldTick = worldTick;
        this.monotonicTimeNanos = monotonicTimeNanos;
        this.dimensionId = dimensionId;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.x = x;
        this.y = y;
        this.z = z;
        this.newBlock = newBlock;
        this.source = source;
    }

    public static BlockObservation blockChanged(long clientTick,
                                                long worldTick,
                                                int dimensionId,
                                                int x,
                                                int y,
                                                int z,
                                                String newBlock,
                                                String source) {
        return new BlockObservation(
            Type.BLOCK_CHANGED,
            clientTick,
            worldTick,
            System.nanoTime(),
            dimensionId,
            x >> 4,
            z >> 4,
            x,
            y,
            z,
            newBlock,
            source
        );
    }

    public static BlockObservation chunk(Type type,
                                         long clientTick,
                                         long worldTick,
                                         int dimensionId,
                                         int chunkX,
                                         int chunkZ,
                                         String source) {
        if (type != Type.CHUNK_LOADED && type != Type.CHUNK_UNLOADED) {
            throw new IllegalArgumentException("Chunk observation requires a chunk type");
        }
        return new BlockObservation(
            type,
            clientTick,
            worldTick,
            System.nanoTime(),
            dimensionId,
            chunkX,
            chunkZ,
            null,
            null,
            null,
            null,
            source
        );
    }

    public static BlockObservation worldReset(int dimensionId, String source) {
        return new BlockObservation(
            Type.WORLD_RESET,
            -1L,
            -1L,
            System.nanoTime(),
            dimensionId,
            0,
            0,
            null,
            null,
            null,
            null,
            source
        );
    }
}
