package com.bedwarsbot.observation;

import com.bedwarsbot.logging.SessionManager;
import com.bedwarsbot.world.DynamicBlockOverlay;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Passively observes naturally loaded chunks and client-world block updates.
 * It performs no scans, chunk requests, packet writes, or world access off-thread.
 */
public final class PassiveBlockEventCollector {
    public static final class Metrics {
        public final int queueSize;
        public final int queueCapacity;
        public final long droppedEvents;
        public final long processedEvents;
        public final long lastProcessingDurationNanos;

        private Metrics(int queueSize,
                        int queueCapacity,
                        long droppedEvents,
                        long processedEvents,
                        long lastProcessingDurationNanos) {
            this.queueSize = queueSize;
            this.queueCapacity = queueCapacity;
            this.droppedEvents = droppedEvents;
            this.processedEvents = processedEvents;
            this.lastProcessingDurationNanos = lastProcessingDurationNanos;
        }
    }

    private final DynamicBlockOverlay overlay;
    private final SessionManager sessionManager;
    private final ArrayBlockingQueue<BlockObservation> queue;
    private final int queueCapacity;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong droppedEvents = new AtomicLong();
    private final AtomicLong processedEvents = new AtomicLong();
    private final Thread worker;

    private volatile long lastProcessingDurationNanos;
    private volatile World observedWorld;
    private volatile WorldAccessListener worldAccessListener;

    public PassiveBlockEventCollector(DynamicBlockOverlay overlay,
                                      SessionManager sessionManager,
                                      int queueCapacity) {
        if (queueCapacity < 16) {
            throw new IllegalArgumentException("queueCapacity must be at least 16");
        }
        this.overlay = overlay;
        this.sessionManager = sessionManager;
        this.queueCapacity = queueCapacity;
        this.queue = new ArrayBlockingQueue<>(queueCapacity);
        this.worker = new Thread(this::workerLoop, "bedwarsbot-block-observer");
        this.worker.setDaemon(true);
        this.worker.start();
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        World world = event.world;
        if (world == null || !world.isRemote) {
            return;
        }
        detachWorldListener();
        observedWorld = world;
        worldAccessListener = new WorldAccessListener(world);
        world.addWorldAccess(worldAccessListener);
        submit(BlockObservation.worldReset(world.provider.getDimensionId(), "client_world_load"));
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world == observedWorld) {
            int dimension = event.world.provider.getDimensionId();
            detachWorldListener();
            submit(BlockObservation.worldReset(dimension, "client_world_unload"));
        }
    }

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (event.world == null || !event.world.isRemote) {
            return;
        }
        submit(BlockObservation.chunk(
            BlockObservation.Type.CHUNK_LOADED,
            clientTick(event.world),
            event.world.getTotalWorldTime(),
            event.world.provider.getDimensionId(),
            event.getChunk().xPosition,
            event.getChunk().zPosition,
            "forge_chunk_load"
        ));
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (event.world == null || !event.world.isRemote) {
            return;
        }
        submit(BlockObservation.chunk(
            BlockObservation.Type.CHUNK_UNLOADED,
            clientTick(event.world),
            event.world.getTotalWorldTime(),
            event.world.provider.getDimensionId(),
            event.getChunk().xPosition,
            event.getChunk().zPosition,
            "forge_chunk_unload"
        ));
    }

    public Metrics getMetrics() {
        return new Metrics(
            queue.size(),
            queueCapacity,
            droppedEvents.get(),
            processedEvents.get(),
            lastProcessingDurationNanos
        );
    }

    public void shutdown() {
        running.set(false);
        // Do not call World.removeWorldAccess from the JVM shutdown thread.
        // Normal WorldEvent.Unload handles detachment on the client thread.
        worker.interrupt();
    }

    private void submit(BlockObservation observation) {
        if (observation != null && !queue.offer(observation)) {
            droppedEvents.incrementAndGet();
        }
    }

    private void workerLoop() {
        while (running.get() || !queue.isEmpty()) {
            BlockObservation observation;
            try {
                observation = queue.poll(250L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                continue;
            }
            if (observation == null) {
                continue;
            }
            long start = System.nanoTime();
            boolean changed = overlay.apply(observation);
            processedEvents.incrementAndGet();
            lastProcessingDurationNanos = System.nanoTime() - start;
            if (changed && sessionManager != null) {
                sessionManager.enqueueEvent(
                    "passive_block_collector",
                    eventType(observation.type),
                    observation,
                    observation.clientTick,
                    observation.worldTick
                );
            }
        }
    }

    private synchronized void detachWorldListener() {
        World world = observedWorld;
        WorldAccessListener listener = worldAccessListener;
        observedWorld = null;
        worldAccessListener = null;
        if (world != null && listener != null) {
            world.removeWorldAccess(listener);
        }
    }

    private static long clientTick(World world) {
        return Minecraft.getMinecraft().thePlayer == null
            ? -1L
            : Minecraft.getMinecraft().thePlayer.ticksExisted;
    }

    private static String describe(IBlockState state) {
        if (state == null || state.getBlock() == null) {
            return "unknown";
        }
        ResourceLocation name = (ResourceLocation) Block.blockRegistry.getNameForObject(state.getBlock());
        String id = name == null ? "unknown" : name.toString();
        return id + "@" + state.getBlock().getMetaFromState(state);
    }

    private static String eventType(BlockObservation.Type type) {
        switch (type) {
            case BLOCK_CHANGED:
                return "block_changed";
            case CHUNK_LOADED:
                return "chunk_loaded";
            case CHUNK_UNLOADED:
                return "chunk_unloaded";
            case WORLD_RESET:
                return "world_overlay_reset";
            default:
                return "block_observation";
        }
    }

    private final class WorldAccessListener implements IWorldAccess {
        private final World world;

        private WorldAccessListener(World world) {
            this.world = world;
        }

        @Override
        public void markBlockForUpdate(BlockPos pos) {
            if (pos == null || world != observedWorld) {
                return;
            }
            IBlockState state = world.getBlockState(pos);
            submit(BlockObservation.blockChanged(
                clientTick(world),
                world.getTotalWorldTime(),
                world.provider.getDimensionId(),
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                describe(state),
                "client_world_mark_block_for_update"
            ));
        }

        @Override public void notifyLightSet(BlockPos pos) { }
        @Override public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) { }
        @Override public void playSound(String soundName, double x, double y, double z, float volume, float pitch) { }
        @Override public void playSoundToNearExcept(EntityPlayer except, String soundName, double x, double y, double z, float volume, float pitch) { }
        @Override public void spawnParticle(int particleID, boolean ignoreRange, double xCoord, double yCoord, double zCoord, double xOffset, double yOffset, double zOffset, int... parameters) { }
        @Override public void onEntityAdded(Entity entityIn) { }
        @Override public void onEntityRemoved(Entity entityIn) { }
        @Override public void playRecord(String recordName, BlockPos blockPosIn) { }
        @Override public void broadcastSound(int soundID, BlockPos pos, int data) { }
        @Override public void playAuxSFX(EntityPlayer player, int sfxType, BlockPos blockPosIn, int data) { }
        @Override public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) { }
    }
}
