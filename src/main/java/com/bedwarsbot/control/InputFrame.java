package com.bedwarsbot.control;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Immutable proposal for ordinary movement and hotbar controls.
 *
 * Combat, mouse buttons, block placement, and rotation are intentionally not
 * represented in this sprint.
 */
public final class InputFrame {
    public enum Action {
        FORWARD,
        BACK,
        LEFT,
        RIGHT,
        JUMP,
        SNEAK,
        SPRINT
    }

    private final long sequence;
    private final long createdAtNanos;
    private final Set<Action> heldActions;
    private final Integer hotbarSlot;

    public InputFrame(long sequence,
                      long createdAtNanos,
                      Set<Action> heldActions,
                      Integer hotbarSlot) {
        this.sequence = sequence;
        this.createdAtNanos = createdAtNanos;
        EnumSet<Action> copied = heldActions == null || heldActions.isEmpty()
            ? EnumSet.noneOf(Action.class)
            : EnumSet.copyOf(heldActions);
        this.heldActions = Collections.unmodifiableSet(copied);
        this.hotbarSlot = hotbarSlot;
    }

    public static InputFrame neutral(long sequence, long createdAtNanos) {
        return new InputFrame(sequence, createdAtNanos, Collections.<Action>emptySet(), null);
    }

    public long getSequence() {
        return sequence;
    }

    public long getCreatedAtNanos() {
        return createdAtNanos;
    }

    public Set<Action> getHeldActions() {
        return heldActions;
    }

    public Integer getHotbarSlot() {
        return hotbarSlot;
    }
}
