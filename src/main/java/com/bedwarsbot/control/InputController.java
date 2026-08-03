package com.bedwarsbot.control;

import com.bedwarsbot.logging.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Applies approved movement and hotbar frames through Minecraft key bindings.
 * It does not implement attack, use, placement, or rotation.
 */
public final class InputController implements BotModeController.Listener {
    private final Minecraft minecraft = Minecraft.getMinecraft();
    private final BotModeController modeController;
    private final ActionSafetyGate safetyGate;
    private final SessionManager sessionManager;
    private final AtomicReference<InputFrame> proposedFrame = new AtomicReference<>();
    private final Object heldLock = new Object();
    private final EnumSet<InputFrame.Action> heldSyntheticActions = EnumSet.noneOf(InputFrame.Action.class);

    private volatile List<ActionSafetyGate.Rejection> lastRejections = Collections.emptyList();
    private volatile long lastProcessingDurationNanos;

    public InputController(BotModeController modeController,
                           ActionSafetyGate safetyGate,
                           SessionManager sessionManager) {
        this.modeController = modeController;
        this.safetyGate = safetyGate;
        this.sessionManager = sessionManager;
        this.modeController.addListener(this);
    }

    public void submit(InputFrame frame) {
        if (frame != null) {
            proposedFrame.set(frame);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        long start = System.nanoTime();
        try {
            BotMode mode = modeController.getMode();
            if (!mode.permitsControl()) {
                proposedFrame.set(null);
                releaseAllSynthetic();
                return;
            }

            // A planner must refresh its proposal. Missing frames fail closed.
            InputFrame frame = proposedFrame.getAndSet(null);
            logProposal(frame);
            ActionSafetyGate.Decision decision = safetyGate.evaluate(mode, frame, System.nanoTime());
            lastRejections = decision.rejections;
            if (!decision.accepted) {
                releaseAllSynthetic();
                logDecision(decision, frame);
                return;
            }
            apply(frame);
            logDecision(decision, frame);
        } finally {
            lastProcessingDurationNanos = System.nanoTime() - start;
        }
    }

    @Override
    public void onTransition(BotModeController.Transition transition) {
        if (transition.current == BotMode.DISABLED) {
            proposedFrame.set(null);
            releaseAllForEmergency();
        } else if (!transition.current.permitsControl()) {
            proposedFrame.set(null);
            releaseAllSynthetic();
        }
        if (sessionManager != null) {
            sessionManager.enqueueEvent("mode_controller", "mode_transition", transition, -1L, worldTick());
        }
    }

    public void releaseAllSynthetic() {
        GameSettings settings = minecraft.gameSettings;
        synchronized (heldLock) {
            if (settings != null) {
                for (InputFrame.Action action : EnumSet.copyOf(heldSyntheticActions)) {
                    setBinding(bindingFor(settings, action), false);
                }
            }
            heldSyntheticActions.clear();
        }
    }

    /** Emergency path: release every gameplay key/button this sprint could own. */
    public void releaseAllForEmergency() {
        GameSettings settings = minecraft.gameSettings;
        releaseAllSynthetic();
        if (settings == null) {
            return;
        }
        setBinding(settings.keyBindForward, false);
        setBinding(settings.keyBindBack, false);
        setBinding(settings.keyBindLeft, false);
        setBinding(settings.keyBindRight, false);
        setBinding(settings.keyBindJump, false);
        setBinding(settings.keyBindSneak, false);
        setBinding(settings.keyBindSprint, false);
        setBinding(settings.keyBindAttack, false);
        setBinding(settings.keyBindUseItem, false);
        setBinding(settings.keyBindPickBlock, false);
    }

    public Set<InputFrame.Action> getHeldSyntheticActions() {
        synchronized (heldLock) {
            return Collections.unmodifiableSet(EnumSet.copyOf(heldSyntheticActions));
        }
    }

    public List<ActionSafetyGate.Rejection> getLastRejections() {
        return Collections.unmodifiableList(new ArrayList<>(lastRejections));
    }

    public long getLastProcessingDurationNanos() {
        return lastProcessingDurationNanos;
    }

    private void apply(InputFrame frame) {
        GameSettings settings = minecraft.gameSettings;
        if (settings == null) {
            releaseAllSynthetic();
            return;
        }
        synchronized (heldLock) {
            for (InputFrame.Action action : InputFrame.Action.values()) {
                boolean desired = frame.getHeldActions().contains(action);
                boolean currentlyHeld = heldSyntheticActions.contains(action);
                if (desired != currentlyHeld) {
                    setBinding(bindingFor(settings, action), desired);
                    if (desired) {
                        heldSyntheticActions.add(action);
                    } else {
                        heldSyntheticActions.remove(action);
                    }
                }
            }
        }

        Integer hotbarSlot = frame.getHotbarSlot();
        if (hotbarSlot != null && hotbarSlot >= 0 && hotbarSlot < settings.keyBindsHotbar.length) {
            KeyBinding.onTick(settings.keyBindsHotbar[hotbarSlot].getKeyCode());
        }
    }

    private static KeyBinding bindingFor(GameSettings settings, InputFrame.Action action) {
        switch (action) {
            case FORWARD:
                return settings.keyBindForward;
            case BACK:
                return settings.keyBindBack;
            case LEFT:
                return settings.keyBindLeft;
            case RIGHT:
                return settings.keyBindRight;
            case JUMP:
                return settings.keyBindJump;
            case SNEAK:
                return settings.keyBindSneak;
            case SPRINT:
                return settings.keyBindSprint;
            default:
                throw new IllegalArgumentException("Unknown input action: " + action);
        }
    }

    private static void setBinding(KeyBinding binding, boolean pressed) {
        if (binding != null) {
            KeyBinding.setKeyBindState(binding.getKeyCode(), pressed);
        }
    }

    private void logDecision(ActionSafetyGate.Decision decision, InputFrame frame) {
        if (sessionManager == null) {
            return;
        }
        long clientTick = minecraft.thePlayer == null ? -1L : minecraft.thePlayer.ticksExisted;
        sessionManager.enqueueEvent(
            "action_safety_gate",
            decision.accepted ? "action_accepted" : "action_rejected",
            decision,
            clientTick,
            worldTick()
        );
    }

    private void logProposal(InputFrame frame) {
        if (sessionManager == null || frame == null) {
            return;
        }
        long clientTick = minecraft.thePlayer == null ? -1L : minecraft.thePlayer.ticksExisted;
        sessionManager.enqueueEvent(
            "input_controller",
            "action_proposed",
            frame,
            clientTick,
            worldTick()
        );
    }

    private long worldTick() {
        return minecraft.theWorld == null ? -1L : minecraft.theWorld.getTotalWorldTime();
    }
}
