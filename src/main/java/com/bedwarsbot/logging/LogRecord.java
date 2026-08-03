package com.bedwarsbot.logging;

/** Immutable event envelope written by the background logger. */
public final class LogRecord {
    public static final int SCHEMA_VERSION = 1;

    public final int schemaVersion;
    public final String sessionId;
    public final long sequence;
    public final long clientTick;
    public final long worldTick;
    public final long monotonicTimeNanos;
    public final String wallTimeUtc;
    public final String sourceThread;
    public final String component;
    public final String type;
    public final Object payload;

    public LogRecord(String sessionId,
                     long sequence,
                     long clientTick,
                     long worldTick,
                     long monotonicTimeNanos,
                     String wallTimeUtc,
                     String sourceThread,
                     String component,
                     String type,
                     Object payload) {
        this.schemaVersion = SCHEMA_VERSION;
        this.sessionId = sessionId;
        this.sequence = sequence;
        this.clientTick = clientTick;
        this.worldTick = worldTick;
        this.monotonicTimeNanos = monotonicTimeNanos;
        this.wallTimeUtc = wallTimeUtc;
        this.sourceThread = sourceThread;
        this.component = component;
        this.type = type;
        this.payload = payload;
    }
}
