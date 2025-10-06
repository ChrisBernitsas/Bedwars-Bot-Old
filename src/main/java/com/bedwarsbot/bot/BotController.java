package com.bedwarsbot.bot;

import com.bedwarsbot.game.HypixelGameDetector;
import com.bedwarsbot.skills.Skill;
import com.bedwarsbot.skills.SpeedBridgeSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Minimal, opt-in autopilot. Does nothing unless enabled via command.
 * Scope: auto-queue Bedwars solo and run simple in-game routines.
 */
public class BotController {
    public enum Mode { SOLO, DOUBLES }
    public enum State { DISABLED, IDLE, QUEUING, IN_GAME }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final HypixelGameDetector detector;

    private volatile boolean enabled = false;
    private volatile Mode mode = Mode.SOLO;
    private volatile State state = State.IDLE;

    // Simple skill placeholder
    private final Skill speedBridge = new SpeedBridgeSkill();
    private long lastActionMs = 0;

    public BotController(HypixelGameDetector detector) {
        this.detector = detector;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) {
            state = State.IDLE;
            speedBridge.stop();
            releaseMovement();
        }
    }

    public boolean isEnabled() { return enabled; }
    public State getState() { return state; }
    public void setMode(Mode m) { this.mode = m; }
    public Mode getMode() { return mode; }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!enabled) return;
        WorldClient world = mc.theWorld;
        EntityPlayerSP player = mc.thePlayer;
        if (world == null || player == null) {
            state = State.IDLE;
            return;
        }

        switch (detector.getPhase()) {
            case BEDWARS_INGAME:
                inGameTick(world, player);
                break;
            case BEDWARS_LOBBY:
            case LOBBY:
                queueIfNeeded();
                break;
            default:
                // Not connected
                break;
        }
    }

    private void queueIfNeeded() {
        if (state == State.QUEUING) return;
        long now = System.currentTimeMillis();
        if (now - lastActionMs < 2000) return; // rate limit chat
        String cmd = (mode == Mode.SOLO) ? "/play bedwars_eight_one" : "/play bedwars_eight_two";
        if (mc.thePlayer != null) {
            mc.thePlayer.sendChatMessage(cmd);
            state = State.QUEUING;
            lastActionMs = now;
        }
    }

    private void inGameTick(WorldClient world, EntityPlayerSP player) {
        state = State.IN_GAME;
        // Simple placeholder logic: collect resources briefly at spawn, then enable speed-bridge skill stub.
        long now = System.currentTimeMillis();
        if (now - lastActionMs < 3000) {
            // First few seconds: stand still, no actions.
            releaseMovement();
        } else {
            // Enable skill (currently a NO-OP placeholder for later legit behavior)
            if (!speedBridge.isActive()) speedBridge.start();
            speedBridge.tick(world, player);
        }
    }

    private void releaseMovement() {
        if (mc.gameSettings == null) return;
        set(mc.gameSettings.keyBindForward, false);
        set(mc.gameSettings.keyBindBack, false);
        set(mc.gameSettings.keyBindLeft, false);
        set(mc.gameSettings.keyBindRight, false);
        set(mc.gameSettings.keyBindSprint, false);
        set(mc.gameSettings.keyBindSneak, false);
    }

    private static void set(KeyBinding kb, boolean down) {
        if (kb != null) kb.pressed = down;
    }
}

