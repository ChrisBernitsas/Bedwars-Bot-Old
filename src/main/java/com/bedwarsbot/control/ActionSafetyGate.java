package com.bedwarsbot.control;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The single validation boundary for proposed actions.
 *
 * Defaults deny execution until an approved profile is explicitly enabled.
 */
public final class ActionSafetyGate {
    public static final class Config {
        public final String profileId;
        public final boolean executionEnabled;
        public final long maxFrameAgeNanos;
        public final long minHotbarIntervalNanos;

        public Config(String profileId,
                      boolean executionEnabled,
                      long maxFrameAgeNanos,
                      long minHotbarIntervalNanos) {
            if (maxFrameAgeNanos < 0L) {
                throw new IllegalArgumentException("maxFrameAgeNanos must be non-negative");
            }
            if (minHotbarIntervalNanos < 0L) {
                throw new IllegalArgumentException("minHotbarIntervalNanos must be non-negative");
            }
            this.profileId = profileId == null ? "unnamed" : profileId;
            this.executionEnabled = executionEnabled;
            this.maxFrameAgeNanos = maxFrameAgeNanos;
            this.minHotbarIntervalNanos = minHotbarIntervalNanos;
        }

        public static Config denyByDefault() {
            return new Config("unapproved-default", false, 150_000_000L, 150_000_000L);
        }
    }

    public static final class Rejection {
        public final String code;
        public final String detail;

        private Rejection(String code, String detail) {
            this.code = code;
            this.detail = detail;
        }
    }

    public static final class Decision {
        public final boolean accepted;
        public final long frameSequence;
        public final String profileId;
        public final List<Rejection> rejections;

        private Decision(boolean accepted,
                         long frameSequence,
                         String profileId,
                         List<Rejection> rejections) {
            this.accepted = accepted;
            this.frameSequence = frameSequence;
            this.profileId = profileId;
            this.rejections = Collections.unmodifiableList(new ArrayList<>(rejections));
        }
    }

    private final Config config;
    private long lastAcceptedSequence = -1L;
    private long lastHotbarActionNanos = Long.MIN_VALUE;

    public ActionSafetyGate(Config config) {
        this.config = config == null ? Config.denyByDefault() : config;
    }

    public Config getConfig() {
        return config;
    }

    public synchronized Decision evaluate(BotMode mode, InputFrame frame, long nowNanos) {
        List<Rejection> rejections = new ArrayList<>();
        long sequence = frame == null ? -1L : frame.getSequence();

        if (!config.executionEnabled) {
            reject(rejections, "execution-disabled", "The active compliance profile does not permit execution.");
        }
        if (mode == null || !mode.permitsControl()) {
            reject(rejections, "mode-does-not-permit-control", String.valueOf(mode));
        }
        if (frame == null) {
            reject(rejections, "missing-frame", "No input frame was proposed.");
            return decision(sequence, rejections);
        }
        if (frame.getSequence() <= lastAcceptedSequence) {
            reject(rejections, "non-monotonic-sequence", "Frame sequence must increase.");
        }
        if (nowNanos < frame.getCreatedAtNanos()) {
            reject(rejections, "future-frame", "Frame timestamp is later than evaluation time.");
        } else if (nowNanos - frame.getCreatedAtNanos() > config.maxFrameAgeNanos) {
            reject(rejections, "stale-frame", "Frame exceeded the configured maximum age.");
        }
        if (frame.getHeldActions().contains(InputFrame.Action.FORWARD)
            && frame.getHeldActions().contains(InputFrame.Action.BACK)) {
            reject(rejections, "conflicting-forward-back", "Forward and back cannot be held together.");
        }
        if (frame.getHeldActions().contains(InputFrame.Action.LEFT)
            && frame.getHeldActions().contains(InputFrame.Action.RIGHT)) {
            reject(rejections, "conflicting-left-right", "Left and right cannot be held together.");
        }

        Integer hotbarSlot = frame.getHotbarSlot();
        if (hotbarSlot != null) {
            if (hotbarSlot < 0 || hotbarSlot > 8) {
                reject(rejections, "invalid-hotbar-slot", "Hotbar slot must be between 0 and 8.");
            } else if (lastHotbarActionNanos != Long.MIN_VALUE
                && nowNanos - lastHotbarActionNanos < config.minHotbarIntervalNanos) {
                reject(rejections, "hotbar-rate-limit", "Hotbar action was proposed too soon.");
            }
        }

        Decision decision = decision(sequence, rejections);
        if (decision.accepted) {
            lastAcceptedSequence = frame.getSequence();
            if (hotbarSlot != null) {
                lastHotbarActionNanos = nowNanos;
            }
        }
        return decision;
    }

    private Decision decision(long sequence, List<Rejection> rejections) {
        return new Decision(rejections.isEmpty(), sequence, config.profileId, rejections);
    }

    private static void reject(List<Rejection> rejections, String code, String detail) {
        rejections.add(new Rejection(code, detail));
    }
}
