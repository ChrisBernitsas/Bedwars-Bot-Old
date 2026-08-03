package com.bedwarsbot.control;

import org.junit.Test;

import java.util.EnumSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ActionSafetyGateTest {
    @Test
    public void defaultProfileRejectsExecution() {
        ActionSafetyGate gate = new ActionSafetyGate(ActionSafetyGate.Config.denyByDefault());
        InputFrame frame = InputFrame.neutral(1L, 100L);

        ActionSafetyGate.Decision decision = gate.evaluate(BotMode.ASSIST, frame, 100L);

        assertFalse(decision.accepted);
        assertEquals("execution-disabled", decision.rejections.get(0).code);
    }

    @Test
    public void approvedProfileAcceptsFreshNonConflictingFrame() {
        ActionSafetyGate gate = new ActionSafetyGate(new ActionSafetyGate.Config(
            "test-profile", true, 100L, 25L
        ));
        InputFrame frame = new InputFrame(
            1L,
            100L,
            EnumSet.of(InputFrame.Action.FORWARD, InputFrame.Action.SPRINT),
            2
        );

        ActionSafetyGate.Decision decision = gate.evaluate(BotMode.ASSIST, frame, 125L);

        assertTrue(decision.accepted);
        assertTrue(decision.rejections.isEmpty());
    }

    @Test
    public void rejectsConflictsStalenessAndInvalidHotbar() {
        ActionSafetyGate gate = new ActionSafetyGate(new ActionSafetyGate.Config(
            "test-profile", true, 10L, 0L
        ));
        InputFrame frame = new InputFrame(
            1L,
            100L,
            EnumSet.of(InputFrame.Action.FORWARD, InputFrame.Action.BACK),
            9
        );

        ActionSafetyGate.Decision decision = gate.evaluate(BotMode.AUTONOMOUS, frame, 200L);

        assertFalse(decision.accepted);
        assertEquals(3, decision.rejections.size());
    }
}
