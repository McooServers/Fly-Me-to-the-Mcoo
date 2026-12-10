package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import org.junit.jupiter.api.Test;

/**
 * Verifies the production 10 Hz telemetry interpolation advances in two exactly equal slices, so
 * per-tick angular velocity stays constant (the previous 0.55f exponential lerp produced a
 * 2.2:1 speed sawtooth).
 */
class ClientProxyStateInterpolationTest {
    @Test
    void yawAdvancesInTwoEqualSlicesWithoutSawtooth() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 0f, 0f, 0f);
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 40f, 0f, 0f);

        state.prevYaw = state.yaw;
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        float first = state.yaw;
        state.prevYaw = state.yaw;
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        float second = state.yaw;

        assertEquals(20f, first, 0.001f);
        assertEquals(40f, second, 0.001f);
        assertEquals(second - first, first, 0.001f);
        assertEquals(0, state.interpStepsRemaining);
    }

    @Test
    void yawTakesShortestArcAcrossTheWrapBoundary() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 350f, 0f, 0f);
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 10f, 0f, 0f);

        state.prevYaw = state.yaw;
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        assertEquals(0f, state.yaw, 0.001f);
        state.prevYaw = state.yaw;
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        assertEquals(10f, state.yaw, 0.001f);
    }

    @Test
    void pitchAndRollUseTheSameTwoSlices() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 0f, -20f, 10f);
        ClientProxyStateRegistry.beginAttitudeInterpolation(state, 0f, 20f, -10f);

        state.prevPitch = state.pitch;
        state.prevRoll = state.roll;
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        assertEquals(0f, state.pitch, 0.001f);
        assertEquals(0f, state.roll, 0.001f);
        ClientProxyStateRegistry.advanceAttitudeInterpolation(state);
        assertEquals(20f, state.pitch, 0.001f);
        assertEquals(-10f, state.roll, 0.001f);
    }
}