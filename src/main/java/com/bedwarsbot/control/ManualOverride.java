package com.bedwarsbot.control;

import com.bedwarsbot.logging.SessionManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

import java.util.Collections;

/** F8 emergency stop. The stop remains latched until an explicit reset command. */
public final class ManualOverride {
    private final BotModeController modeController;
    private final InputController inputController;
    private final SessionManager sessionManager;
    private final KeyBinding emergencyStopKey = new KeyBinding(
        "key.bedwarsbot.emergency_stop",
        Keyboard.KEY_F8,
        "key.categories.bedwarsbot"
    );

    public ManualOverride(BotModeController modeController,
                          InputController inputController,
                          SessionManager sessionManager) {
        this.modeController = modeController;
        this.inputController = inputController;
        this.sessionManager = sessionManager;
    }

    public void registerKeyBinding() {
        ClientRegistry.registerKeyBinding(emergencyStopKey);
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        while (emergencyStopKey.isPressed()) {
            activate("manual-f8");
        }
    }

    public void activate(String reason) {
        modeController.emergencyDisable(reason);
        inputController.releaseAllForEmergency();
        if (sessionManager != null) {
            sessionManager.enqueueEvent(
                "manual_override",
                "manual_takeover",
                Collections.singletonMap("reason", reason == null ? "unspecified" : reason),
                -1L,
                -1L
            );
        }
    }
}
