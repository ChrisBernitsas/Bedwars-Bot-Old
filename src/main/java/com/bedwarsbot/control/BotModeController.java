package com.bedwarsbot.control;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe mode state machine with a latched emergency stop.
 */
public final class BotModeController {
    public interface Listener {
        void onTransition(Transition transition);
    }

    public static final class Transition {
        public final BotMode previous;
        public final BotMode current;
        public final String reason;
        public final long monotonicTimeNanos;
        public final boolean emergency;

        private Transition(BotMode previous,
                           BotMode current,
                           String reason,
                           long monotonicTimeNanos,
                           boolean emergency) {
            this.previous = previous;
            this.current = current;
            this.reason = reason;
            this.monotonicTimeNanos = monotonicTimeNanos;
            this.emergency = emergency;
        }
    }

    public static final class Result {
        public final boolean accepted;
        public final BotMode mode;
        public final String reason;

        private Result(boolean accepted, BotMode mode, String reason) {
            this.accepted = accepted;
            this.mode = mode;
            this.reason = reason;
        }
    }

    private final AtomicReference<BotMode> mode = new AtomicReference<>(BotMode.DISABLED);
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean emergencyStopLatched;

    public BotMode getMode() {
        return mode.get();
    }

    public boolean isEmergencyStopLatched() {
        return emergencyStopLatched;
    }

    public void addListener(Listener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public synchronized Result transitionTo(BotMode next, String reason) {
        Objects.requireNonNull(next, "next");
        String safeReason = normalizeReason(reason);
        if (emergencyStopLatched && next != BotMode.DISABLED) {
            return new Result(false, mode.get(), "emergency-stop-latched");
        }
        BotMode previous = mode.getAndSet(next);
        if (previous != next) {
            notifyListeners(new Transition(previous, next, safeReason, System.nanoTime(), false));
        }
        return new Result(true, next, safeReason);
    }

    public synchronized void emergencyDisable(String reason) {
        emergencyStopLatched = true;
        BotMode previous = mode.getAndSet(BotMode.DISABLED);
        notifyListeners(new Transition(
            previous,
            BotMode.DISABLED,
            normalizeReason(reason),
            System.nanoTime(),
            true
        ));
    }

    /**
     * Clearing the latch never enables control; the mode remains DISABLED until
     * a separate explicit transition is requested.
     */
    public synchronized Result clearEmergencyStop(String reason) {
        emergencyStopLatched = false;
        return new Result(true, mode.get(), normalizeReason(reason));
    }

    private void notifyListeners(Transition transition) {
        for (Listener listener : listeners) {
            listener.onTransition(transition);
        }
    }

    private static String normalizeReason(String reason) {
        return reason == null || reason.trim().isEmpty() ? "unspecified" : reason.trim();
    }
}
