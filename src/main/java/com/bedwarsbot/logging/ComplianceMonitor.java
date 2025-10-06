package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.TickSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Audits tick snapshots for behavior that would violate Hypixel realism constraints.
 */
public class ComplianceMonitor {

    private static final float HARD_YAW_DELTA_DEG = 360f;        // prevent more than a full spin per tick
    private static final float HARD_PITCH_DELTA_DEG = 180f;      // prevent extreme vertical snap
    private static final double DELTA_TOLERANCE_MULTIPLIER = 2.0; // allow 2x the expected mouse-driven delta
    private static final double DELTA_TOLERANCE_OFFSET = 5.0;     // +5° forgiveness for jitter
    private static final float MIN_EXPECTED_DELTA = 1.0f;         // below this, treat hardware telemetry as missing
    private static final float MAX_MOUSE_DELTA_UNITS = 300f;      // LWJGL units deemed human plausible per tick

    public List<String> inspect(TickSnapshot snapshot) {
        if (snapshot == null) {
            return Collections.emptyList();
        }

        List<String> warnings = new ArrayList<>();

        TickSnapshot.PlayerState player = snapshot.getPlayer();
        TickSnapshot.InputState input = snapshot.getInput();
        double expectedYaw = input != null ? input.expectedYawDelta : 0.0;
        double expectedPitch = input != null ? input.expectedPitchDelta : 0.0;
        float yawDelta = player != null ? player.yawDelta : 0f;
        float pitchDelta = player != null ? player.pitchDelta : 0f;

        if (player != null) {
            if (yawDelta > HARD_YAW_DELTA_DEG) {
                warnings.add("yaw-delta-hard-limit");
            } else if (expectedYaw > MIN_EXPECTED_DELTA) {
                if (yawDelta > expectedYaw * DELTA_TOLERANCE_MULTIPLIER + DELTA_TOLERANCE_OFFSET) {
                    warnings.add("yaw-delta-unmatched");
                }
            } else {
                float impliedMouse = estimateMouseDelta(yawDelta, input);
                if (impliedMouse > MAX_MOUSE_DELTA_UNITS) {
                    warnings.add("yaw-delta-improbable");
                }
            }

            if (pitchDelta > HARD_PITCH_DELTA_DEG) {
                warnings.add("pitch-delta-hard-limit");
            } else if (expectedPitch > MIN_EXPECTED_DELTA) {
                if (pitchDelta > expectedPitch * DELTA_TOLERANCE_MULTIPLIER + DELTA_TOLERANCE_OFFSET) {
                    warnings.add("pitch-delta-unmatched");
                }
            } else {
                float impliedMouse = estimateMouseDelta(pitchDelta, input);
                if (impliedMouse > MAX_MOUSE_DELTA_UNITS) {
                    warnings.add("pitch-delta-improbable");
                }
            }
        }

        // Additional checks (CPS, invis detection) will be added as instrumentation expands.
        return warnings;
    }

    private float estimateMouseDelta(float deltaDegrees, TickSnapshot.InputState input) {
        if (input == null) {
            return 0f;
        }
        float sensitivity = input.mouseSensitivity;
        float base = sensitivity * 0.6f + 0.2f;
        float sensFactor = base * base * base * 8.0f;
        if (sensFactor <= 0f) {
            return 0f;
        }
        return Math.abs(deltaDegrees / sensFactor);
    }
}
