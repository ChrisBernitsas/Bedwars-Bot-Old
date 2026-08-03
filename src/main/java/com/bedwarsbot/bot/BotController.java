package com.bedwarsbot.bot;

import com.bedwarsbot.control.BotMode;
import com.bedwarsbot.control.BotModeController;
import com.bedwarsbot.control.InputController;
import com.bedwarsbot.control.InputFrame;

/**
 * Thin facade over the mode and input foundation.
 * No strategy, queueing, combat, or autonomous frame generation lives here.
 */
public final class BotController {
    private final BotModeController modeController;
    private final InputController inputController;

    public BotController(BotModeController modeController, InputController inputController) {
        this.modeController = modeController;
        this.inputController = inputController;
    }

    public BotModeController.Result setMode(BotMode mode, String reason) {
        return modeController.transitionTo(mode, reason);
    }

    public BotMode getMode() {
        return modeController.getMode();
    }

    public boolean isEmergencyStopLatched() {
        return modeController.isEmergencyStopLatched();
    }

    public BotModeController.Result resetEmergencyStop(String reason) {
        inputController.releaseAllForEmergency();
        return modeController.clearEmergencyStop(reason);
    }

    public void submit(InputFrame frame) {
        inputController.submit(frame);
    }
}
