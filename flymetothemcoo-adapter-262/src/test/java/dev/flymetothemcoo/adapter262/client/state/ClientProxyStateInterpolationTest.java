package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void velocitySmoothingKeepsUniformPerTickDeltaAtTenHzTelemetry() {
        ClientProxyState state = new ClientProxyState();
        state.posInitialized = true;
        state.vx = 0.25f;
        state.serverX = 0.0;
        state.posX = 0.0;
        double previous = state.posX;
        for (int tick = 1; tick <= 40; tick++) {
            ClientProxyStateRegistry.advancePosition(state);
            assertEquals(0.25, state.posX - previous, 1.0E-9,
                    "per-tick displacement must not sawtooth at tick " + tick);
            assertEquals(previous, state.prevPosX, 1.0E-9);
            previous = state.posX;
            if (tick % 2 == 0) {
                // Authoritative 10 Hz sample: exactly two ticks of travel.
                state.serverX += 0.5;
                state.ticksSinceTelemetry = 0;
            }
        }
    }

    @Test
    void largePositionErrorSnapsLikeATeleport() {
        ClientProxyState state = new ClientProxyState();
        state.posInitialized = true;
        state.posX = 0.0;
        state.serverX = 100.0;

        ClientProxyStateRegistry.advancePosition(state);

        assertEquals(100.0, state.posX, 1.0E-9);
        assertEquals(0.0, state.prevPosX, 1.0E-9);
    }

    @Test
    void smallPositionErrorConvergesWithoutSnapping() {
        ClientProxyState state = new ClientProxyState();
        state.posInitialized = true;
        state.posX = 0.0;
        state.serverX = 2.0;
        state.vx = 0.1f;

        ClientProxyStateRegistry.advancePosition(state);
        double first = state.posX;
        ClientProxyStateRegistry.advancePosition(state);
        double second = state.posX;

        assertTrue(first > 0.0 && first < 2.0);
        assertTrue(second > first && second < 2.0);
    }

    @Test
    void deadReckoningLeadIsBoundedWhenTelemetryIsLost() {
        ClientProxyState state = new ClientProxyState();
        state.posInitialized = true;
        state.vx = 0.2f;
        state.serverX = 0.0;
        state.ticksSinceTelemetry = 0;

        for (int tick = 0; tick < 20; tick++) {
            ClientProxyStateRegistry.advancePosition(state);
        }
        assertEquals(6, state.ticksSinceTelemetry);
        // The 4-tick lead cap plus gentle convergence keeps packet-loss prediction bounded
        // (well under two blocks for this velocity) instead of flying away.
        assertTrue(state.posX > 0.8 && state.posX < 2.0, "prediction must stay bounded: "
                + state.posX);
    }
}