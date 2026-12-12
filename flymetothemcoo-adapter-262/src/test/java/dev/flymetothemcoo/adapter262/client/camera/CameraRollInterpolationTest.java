package dev.flymetothemcoo.adapter262.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import org.junit.jupiter.api.Test;

/**
 * Partial-tick interpolation contract for the camera attitude. Roll must use the shortest arc like
 * yaw, otherwise a bank crossing +-180 degrees spins through zero within a single frame.
 */
class CameraRollInterpolationTest {
    private static final float EPSILON = 1.0E-3f;

    @Test
    void rollPartialTickUsesTheShortestArc() {
        ClientProxyState state = new ClientProxyState();

        state.prevRoll = 175.0f;
        state.roll = -175.0f;
        assertEquals(180.0f, Math.abs(state.roll(0.5f)), EPSILON,
                "175 -> -175 must pass through +-180, not zero");
        assertEquals(-177.5f, state.roll(0.75f), EPSILON);
        assertEquals(-175.0f, state.roll(1.0f), EPSILON);

        state.prevRoll = -175.0f;
        state.roll = 175.0f;
        assertEquals(180.0f, Math.abs(state.roll(0.5f)), EPSILON,
                "-175 -> 175 must also stay on the short arc");
        assertEquals(177.5f, state.roll(0.75f), EPSILON);
        assertEquals(175.0f, state.roll(1.0f), EPSILON);
        state.prevYaw = state.prevRoll;
        state.yaw = state.roll;
        assertEquals(175.0f, state.yaw(1.0f), EPSILON);

        state.prevRoll = 10.0f;
        state.roll = 20.0f;
        assertEquals(15.0f, state.roll(0.5f), EPSILON);
        assertEquals(10.0f, state.roll(0.0f), EPSILON);
        assertEquals(20.0f, state.roll(1.0f), EPSILON);
    }
}
