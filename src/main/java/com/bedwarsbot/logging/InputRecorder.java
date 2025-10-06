package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.TickSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures keyboard/mouse input state for the current tick.
 * TODO: synchronize with tick timing and enrich with timestamps.
 */
public class InputRecorder {
    private final Minecraft mc = Minecraft.getMinecraft();

    public TickSnapshot.InputState captureInput() {
        GameSettings settings = mc.gameSettings;
        List<String> keys = new ArrayList<>();
        if (settings.keyBindForward.isKeyDown()) keys.add("W");
        if (settings.keyBindBack.isKeyDown()) keys.add("S");
        if (settings.keyBindLeft.isKeyDown()) keys.add("A");
        if (settings.keyBindRight.isKeyDown()) keys.add("D");
        if (settings.keyBindJump.isKeyDown()) keys.add("Space");
        if (settings.keyBindSneak.isKeyDown()) keys.add("Shift");
        if (settings.keyBindSprint.isKeyDown()) keys.add("Sprint");

        boolean left = Mouse.isButtonDown(0);
        boolean right = Mouse.isButtonDown(1);

        // Capture raw mouse deltas from MouseHelper to reflect what actually drove rotation this tick.
        double dx = mc.mouseHelper.deltaX;
        double dy = mc.mouseHelper.deltaY;
        int scroll = Mouse.getDWheel();

        TickSnapshot.InputState.Target target = resolveTarget();

        float sensitivity = settings.mouseSensitivity;
        float base = sensitivity * 0.6f + 0.2f;
        float sensFactor = base * base * base * 8.0f;
        double expectedYawDelta = Math.abs(dx * sensFactor);
        double expectedPitchDelta = Math.abs(dy * sensFactor);

        return new TickSnapshot.InputState(keys, left, right, dx, dy, scroll, target,
            expectedYawDelta, expectedPitchDelta, sensitivity);
    }

    private TickSnapshot.InputState.Target resolveTarget() {
        MovingObjectPosition mop = mc.objectMouseOver;
        if (mop == null) {
            return null;
        }

        switch (mop.typeOfHit) {
            case BLOCK: {
                BlockPos pos = mop.getBlockPos();
                return new TickSnapshot.InputState.Target(
                    "block",
                    mc.theWorld != null ? mc.theWorld.getBlockState(pos).getBlock().getRegistryName() : null,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ()
                );
            }
            case ENTITY: {
                String name = mop.entityHit != null ? mop.entityHit.getName() : null;
                Vec3 hitVec = mop.hitVec;
                return new TickSnapshot.InputState.Target(
                    "entity",
                    name,
                    hitVec == null ? 0 : hitVec.xCoord,
                    hitVec == null ? 0 : hitVec.yCoord,
                    hitVec == null ? 0 : hitVec.zCoord
                );
            }
            default:
                return null;
        }
    }
}
