package com.bedwarsbot.hud;

import com.bedwarsbot.control.BotMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable values consumed by the render event. */
public final class HudSnapshot {
    public final BotMode mode;
    public final boolean emergencyStopLatched;
    public final String safetyProfile;
    public final boolean actionExecutionEnabled;
    public final String loggerState;
    public final int loggerQueueSize;
    public final int loggerQueueCapacity;
    public final long loggerDroppedRecords;
    public final List<String> heldInputs;
    public final long inputProcessingNanos;
    public final List<String> safetyWarnings;
    public final int changedBlockCount;
    public final int loadedChunkCount;
    public final int observationQueueSize;
    public final int observationQueueCapacity;
    public final long observationDroppedEvents;
    public final long observationProcessingNanos;

    public HudSnapshot(BotMode mode,
                       boolean emergencyStopLatched,
                       String safetyProfile,
                       boolean actionExecutionEnabled,
                       String loggerState,
                       int loggerQueueSize,
                       int loggerQueueCapacity,
                       long loggerDroppedRecords,
                       List<String> heldInputs,
                       long inputProcessingNanos,
                       List<String> safetyWarnings,
                       int changedBlockCount,
                       int loadedChunkCount,
                       int observationQueueSize,
                       int observationQueueCapacity,
                       long observationDroppedEvents,
                       long observationProcessingNanos) {
        this.mode = mode;
        this.emergencyStopLatched = emergencyStopLatched;
        this.safetyProfile = safetyProfile;
        this.actionExecutionEnabled = actionExecutionEnabled;
        this.loggerState = loggerState;
        this.loggerQueueSize = loggerQueueSize;
        this.loggerQueueCapacity = loggerQueueCapacity;
        this.loggerDroppedRecords = loggerDroppedRecords;
        this.heldInputs = immutable(heldInputs);
        this.inputProcessingNanos = inputProcessingNanos;
        this.safetyWarnings = immutable(safetyWarnings);
        this.changedBlockCount = changedBlockCount;
        this.loadedChunkCount = loadedChunkCount;
        this.observationQueueSize = observationQueueSize;
        this.observationQueueCapacity = observationQueueCapacity;
        this.observationDroppedEvents = observationDroppedEvents;
        this.observationProcessingNanos = observationProcessingNanos;
    }

    private static List<String> immutable(List<String> values) {
        return values == null
            ? Collections.<String>emptyList()
            : Collections.unmodifiableList(new ArrayList<>(values));
    }
}
