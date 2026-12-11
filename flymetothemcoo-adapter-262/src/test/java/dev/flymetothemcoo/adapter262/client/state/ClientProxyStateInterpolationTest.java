package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import org.junit.jupiter.api.Test;

/**
 * Verifies the client state registry mirrors the server-tick replay buffer correctly.
 *
 * <p>The old test exercised the fixed 2-slice interpolation that caused a 0 degree freeze on a
 * 3-gap packet arrival and a 1.5x sprint on a 1-gap arrival. The smooth motion itself is now
 * covered by {@code VehiclePoseBufferTest} in {@code core}; this test proves the flat fields the
 * renderer/camera/trail/audio controllers read stay in lockstep with that buffer.</p>
 */
class ClientProxyStateInterpolationTest {
    @Test
    void syncPoseMirrorsTheReplayBufferOnFirstPacket() {
        ClientProxyState state = new ClientProxyState();
        assertFalse(state.posInitialized);

        state.poseBuffer.push(100, 12.5, 64.0, -8.25, 0.5f, 0.0f, 0.0f, 90.0f, -5.0f, 12.0f);
        ClientProxyStateRegistry.syncPose(state);

        assertTrue(state.posInitialized);
        assertEquals(12.5, state.posX, 1.0E-9);
        assertEquals(64.0, state.posY, 1.0E-9);
        assertEquals(-8.25, state.posZ, 1.0E-9);
        assertEquals(12.5, state.prevPosX, 1.0E-9);
        assertEquals(90.0f, state.yaw, 1.0E-6);
        assertEquals(90.0f, state.prevYaw, 1.0E-6);
        assertEquals(-5.0f, state.pitch, 1.0E-6);
        assertEquals(12.0f, state.roll, 1.0E-6);
    }

    @Test
    void syncPoseAfterStepExposesPreviousAndCurrentForPartialTickLerp() {
        ClientProxyState state = new ClientProxyState();
        state.poseBuffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        state.poseBuffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 4.0f, 0.0f, 0.0f);
        ClientProxyStateRegistry.syncPose(state);

        // Let the replay clock enter the two-frame span.
        for (int i = 0; i < 3; i++) {
            state.poseBuffer.stepClientTick();
        }
        ClientProxyStateRegistry.syncPose(state);
        double posAtZero = state.posX(0.0f);
        double posAtOne = state.posX(1.0f);
        assertEquals(state.prevPosX, posAtZero, 1.0E-9);
        assertEquals(state.posX, posAtOne, 1.0E-9);
        assertEquals(state.prevYaw, state.yaw(0.0f), 1.0E-6);
        assertEquals(state.yaw, state.yaw(1.0f), 1.0E-6);
    }

    @Test
    void partialTickYawUsesTheShortestArcAcrossTheWrapBoundary() {
        ClientProxyState state = new ClientProxyState();
        state.prevYaw = 179.0f;
        state.yaw = -179.0f;

        float mid = state.yaw(0.5f);
        float delta = dev.flymetothemcoo.core.net.VehiclePoseBuffer.wrapDegrees(mid - 179.0f);
        assertEquals(1.0f, delta, 1.0E-4f,
                "half a tick from 179 to -179 must advance 1 degree on the short arc, not 179");
    }
}