package com.bedwarsbot.control;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BotModeControllerTest {
    @Test
    public void emergencyStopLatchesDisabledUntilExplicitReset() {
        BotModeController controller = new BotModeController();
        assertTrue(controller.transitionTo(BotMode.OBSERVE, "test").accepted);
        assertTrue(controller.transitionTo(BotMode.ASSIST, "test").accepted);

        controller.emergencyDisable("manual override");

        assertEquals(BotMode.DISABLED, controller.getMode());
        assertTrue(controller.isEmergencyStopLatched());
        assertFalse(controller.transitionTo(BotMode.ASSIST, "test").accepted);

        controller.clearEmergencyStop("operator reset");
        assertEquals(BotMode.DISABLED, controller.getMode());
        assertTrue(controller.transitionTo(BotMode.OBSERVE, "test").accepted);
    }
}
