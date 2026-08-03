package com.bedwarsbot.hud;

import com.bedwarsbot.control.ActionSafetyGate;
import com.bedwarsbot.control.BotModeController;
import com.bedwarsbot.control.InputController;
import com.bedwarsbot.control.InputFrame;
import com.bedwarsbot.logging.SessionManager;
import com.bedwarsbot.observation.PassiveBlockEventCollector;
import com.bedwarsbot.world.DynamicBlockOverlay;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Minimal HUD backed only by immutable snapshots and atomic metrics. */
public final class DebugHud {
    private final BotModeController modeController;
    private final ActionSafetyGate safetyGate;
    private final InputController inputController;
    private final SessionManager sessionManager;
    private final PassiveBlockEventCollector blockCollector;
    private final DynamicBlockOverlay overlay;
    private final AtomicReference<HudSnapshot> latest = new AtomicReference<>();

    public DebugHud(BotModeController modeController,
                    ActionSafetyGate safetyGate,
                    InputController inputController,
                    SessionManager sessionManager,
                    PassiveBlockEventCollector blockCollector,
                    DynamicBlockOverlay overlay) {
        this.modeController = modeController;
        this.safetyGate = safetyGate;
        this.inputController = inputController;
        this.sessionManager = sessionManager;
        this.blockCollector = blockCollector;
        this.overlay = overlay;
        latest.set(capture());
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            latest.set(capture());
        }
    }

    @SubscribeEvent
    public void onRenderText(RenderGameOverlayEvent.Text event) {
        HudSnapshot snapshot = latest.get();
        if (snapshot == null) {
            return;
        }
        event.left.add("[Bedwars Bot]");
        event.left.add("Mode: " + snapshot.mode
            + (snapshot.emergencyStopLatched ? " [EMERGENCY LATCHED]" : ""));
        event.left.add("Safety: " + snapshot.safetyProfile
            + " execution=" + snapshot.actionExecutionEnabled);
        event.left.add("Logger: " + snapshot.loggerState + " queue="
            + snapshot.loggerQueueSize + "/" + snapshot.loggerQueueCapacity
            + " dropped=" + snapshot.loggerDroppedRecords);
        event.left.add("Held: " + snapshot.heldInputs + " input="
            + nanosToMicros(snapshot.inputProcessingNanos) + "us");
        event.left.add("Blocks: changed=" + snapshot.changedBlockCount
            + " chunks=" + snapshot.loadedChunkCount + " queue="
            + snapshot.observationQueueSize + "/" + snapshot.observationQueueCapacity
            + " dropped=" + snapshot.observationDroppedEvents);
        if (!snapshot.safetyWarnings.isEmpty()) {
            event.left.add("Safety warning: " + snapshot.safetyWarnings);
        }
    }

    public HudSnapshot getLatestSnapshot() {
        return latest.get();
    }

    private HudSnapshot capture() {
        SessionManager.Metrics logger = sessionManager.getMetrics();
        PassiveBlockEventCollector.Metrics observations = blockCollector.getMetrics();
        List<String> held = new ArrayList<>();
        for (InputFrame.Action action : inputController.getHeldSyntheticActions()) {
            held.add(action.name());
        }
        List<String> warnings = new ArrayList<>();
        for (ActionSafetyGate.Rejection rejection : inputController.getLastRejections()) {
            warnings.add(rejection.code);
        }
        return new HudSnapshot(
            modeController.getMode(),
            modeController.isEmergencyStopLatched(),
            safetyGate.getConfig().profileId,
            safetyGate.getConfig().executionEnabled,
            logger.writerState.name(),
            logger.queueSize,
            logger.queueCapacity,
            logger.droppedRecords,
            held,
            inputController.getLastProcessingDurationNanos(),
            warnings,
            overlay.changedBlockCount(),
            overlay.loadedChunkCount(),
            observations.queueSize,
            observations.queueCapacity,
            observations.droppedEvents,
            observations.lastProcessingDurationNanos
        );
    }

    private static long nanosToMicros(long nanos) {
        return nanos / 1_000L;
    }
}
