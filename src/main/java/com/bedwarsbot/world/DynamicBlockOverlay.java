package com.bedwarsbot.world;

import com.bedwarsbot.observation.BlockObservation;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Sparse, thread-safe latest-known overlay. It never owns canonical map data. */
public final class DynamicBlockOverlay {
    public static final class BlockKey {
        public final int dimensionId;
        public final int x;
        public final int y;
        public final int z;

        public BlockKey(int dimensionId, int x, int y, int z) {
            this.dimensionId = dimensionId;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof BlockKey)) {
                return false;
            }
            BlockKey that = (BlockKey) other;
            return dimensionId == that.dimensionId && x == that.x && y == that.y && z == that.z;
        }

        @Override
        public int hashCode() {
            int result = dimensionId;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    public static final class ChunkKey {
        public final int dimensionId;
        public final int x;
        public final int z;

        public ChunkKey(int dimensionId, int x, int z) {
            this.dimensionId = dimensionId;
            this.x = x;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof ChunkKey)) {
                return false;
            }
            ChunkKey that = (ChunkKey) other;
            return dimensionId == that.dimensionId && x == that.x && z == that.z;
        }

        @Override
        public int hashCode() {
            int result = dimensionId;
            result = 31 * result + x;
            result = 31 * result + z;
            return result;
        }
    }

    public static final class Entry {
        public final String block;
        public final long clientTick;
        public final long worldTick;
        public final long observedAtNanos;
        public final String source;

        private Entry(String block,
                      long clientTick,
                      long worldTick,
                      long observedAtNanos,
                      String source) {
            this.block = block;
            this.clientTick = clientTick;
            this.worldTick = worldTick;
            this.observedAtNanos = observedAtNanos;
            this.source = source;
        }
    }

    private final ConcurrentHashMap<BlockKey, Entry> blocks = new ConcurrentHashMap<>();
    private final Set<ChunkKey> loadedChunks = Collections.newSetFromMap(new ConcurrentHashMap<ChunkKey, Boolean>());

    /** Returns true when the observation materially changed overlay state. */
    public boolean apply(BlockObservation observation) {
        if (observation == null) {
            return false;
        }
        switch (observation.type) {
            case BLOCK_CHANGED:
                BlockKey blockKey = new BlockKey(
                    observation.dimensionId,
                    observation.x,
                    observation.y,
                    observation.z
                );
                Entry entry = new Entry(
                    observation.newBlock,
                    observation.clientTick,
                    observation.worldTick,
                    observation.monotonicTimeNanos,
                    observation.source
                );
                Entry previous = blocks.put(blockKey, entry);
                return previous == null || !safeEquals(previous.block, entry.block);
            case CHUNK_LOADED:
                return loadedChunks.add(new ChunkKey(
                    observation.dimensionId,
                    observation.chunkX,
                    observation.chunkZ
                ));
            case CHUNK_UNLOADED:
                return loadedChunks.remove(new ChunkKey(
                    observation.dimensionId,
                    observation.chunkX,
                    observation.chunkZ
                ));
            case WORLD_RESET:
                boolean hadState = !blocks.isEmpty() || !loadedChunks.isEmpty();
                clear();
                return hadState;
            default:
                return false;
        }
    }

    public Entry get(int dimensionId, int x, int y, int z) {
        return blocks.get(new BlockKey(dimensionId, x, y, z));
    }

    public int changedBlockCount() {
        return blocks.size();
    }

    public int loadedChunkCount() {
        return loadedChunks.size();
    }

    public Map<BlockKey, Entry> snapshotBlocks() {
        return Collections.unmodifiableMap(new ConcurrentHashMap<>(blocks));
    }

    public Set<ChunkKey> snapshotLoadedChunks() {
        return Collections.unmodifiableSet(new HashSet<>(loadedChunks));
    }

    public void clear() {
        blocks.clear();
        loadedChunks.clear();
    }

    private static boolean safeEquals(Object left, Object right) {
        return left == null ? right == null : left.equals(right);
    }
}
