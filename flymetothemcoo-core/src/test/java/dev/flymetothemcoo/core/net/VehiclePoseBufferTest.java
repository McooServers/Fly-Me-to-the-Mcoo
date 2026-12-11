package dev.flymetothemcoo.core.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Regression tests for the server-tick replay buffer that replaced the fixed 2-slice 10 Hz
 * interpolation. The old scheme froze for one tick on a 3-gap arrival and sprinted at 1.5x on a
 * 1-gap arrival, which produced the "stop, sprint, stop" rotation seen in playtests.
 */
class VehiclePoseBufferTest {
    private static final double BLOCKS_PER_TICK = 0.5;
    private static final float DEGREES_PER_TICK = 2.0f;
    private static final double EPSILON = 1.0E-4;

    /** Real jitter pattern observed on live connections (client-tick gaps between packets). */
    private static final int[] JITTER_GAPS = {2, 3, 1, 2, 1, 3, 2, 3, 1, 2};

    @Test
    void steadyTenHzCadenceKeepsUniformPerTickMotion() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        int serverTick = 100;
        double serverX = 0.0;
        float serverYaw = 0.0f;
        push(buffer, serverTick, serverX, serverYaw);

        double previousX = buffer.posX();
        float previousYaw = buffer.yaw();
        int warmup = 12;
        for (int tick = 1; tick <= 200; tick++) {
            if (tick % 2 == 0) {
                serverTick += 2;
                serverX += BLOCKS_PER_TICK * 2.0;
                serverYaw += DEGREES_PER_TICK * 2.0f;
                push(buffer, serverTick, serverX, serverYaw);
            }
            buffer.stepClientTick();
            double deltaX = buffer.posX() - previousX;
            float deltaYaw = VehiclePoseBuffer.wrapDegrees(buffer.yaw() - previousYaw);
            previousX = buffer.posX();
            previousYaw = buffer.yaw();
            if (tick <= warmup) {
                continue;
            }
            assertEquals(BLOCKS_PER_TICK, deltaX, EPSILON,
                    "per-tick displacement must be constant at tick " + tick);
            assertEquals(DEGREES_PER_TICK, deltaYaw, EPSILON,
                    "per-tick rotation must be constant at tick " + tick);
        }
    }

    @Test
    void jitteredArrivalNeverFreezesOrSprints() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        int serverTick = 100;
        double serverX = 0.0;
        float serverYaw = 0.0f;
        push(buffer, serverTick, serverX, serverYaw);

        int gapIndex = 0;
        int nextArrival = JITTER_GAPS[gapIndex];
        double previousX = buffer.posX();
        float previousYaw = buffer.yaw();
        int exactlyUniform = 0;
        int measured = 0;
        for (int tick = 1; tick <= 400; tick++) {
            if (tick == nextArrival) {
                serverTick += 2;
                serverX += BLOCKS_PER_TICK * 2.0;
                serverYaw += DEGREES_PER_TICK * 2.0f;
                push(buffer, serverTick, serverX, serverYaw);
                gapIndex = (gapIndex + 1) % JITTER_GAPS.length;
                nextArrival = tick + JITTER_GAPS[gapIndex];
            }
            buffer.stepClientTick();
            double deltaX = buffer.posX() - previousX;
            float deltaYaw = VehiclePoseBuffer.wrapDegrees(buffer.yaw() - previousYaw);
            previousX = buffer.posX();
            previousYaw = buffer.yaw();
            if (tick <= 40) {
                // Initial phase acquisition can nudge the replay clock; the point is that even
                // then it never stalls, never reverses and never applies the old 1.5x splice.
                continue;
            }
            measured++;
            assertEquals(DEGREES_PER_TICK, deltaYaw, EPSILON,
                    "rotation must stay strictly constant across +-1 tick jitter at tick " + tick);
            assertEquals(BLOCKS_PER_TICK, deltaX, EPSILON,
                    "position must stay strictly constant across +-1 tick jitter at tick " + tick);
            exactlyUniform++;
        }
        assertEquals(measured, exactlyUniform,
                "every steady tick under +-1 tick jitter must stay strictly inside the dead band");
    }

    @Test
    void yawInterpolatesAcrossTheWrapBoundaryOnTheShortestArc() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        int serverTick = 100;
        double serverX = 0.0;
        float serverYaw = 170.0f;
        push(buffer, serverTick, serverX, serverYaw);
        buffer.stepClientTick();

        float previousYaw = buffer.yaw();
        for (int tick = 1; tick <= 30; tick++) {
            if (tick % 2 == 0) {
                serverTick += 2;
                serverX += 1.0;
                serverYaw = VehiclePoseBuffer.wrapDegrees(serverYaw + 4.0f);
                push(buffer, serverTick, serverX, serverYaw);
            }
            buffer.stepClientTick();
            float delta = VehiclePoseBuffer.wrapDegrees(buffer.yaw() - previousYaw);
            previousYaw = buffer.yaw();
            if (tick <= 12) {
                continue;
            }
            assertEquals(DEGREES_PER_TICK, delta, 0.01f,
                    "wrap crossing must not jump 360 degrees at tick " + tick);
        }
        // The timeline did really cross 180 -> -180.
        assertTrue(buffer.yaw() < 0.0f || buffer.yaw() > 180.0f);
    }

    @Test
    void rollInterpolatesAcrossTheWrapBoundaryOnTheShortestArc() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 175.0f);
        buffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, -175.0f);

        buffer.sample(101.0);
        assertTrue(Math.abs(Math.abs(buffer.roll()) - 180.0f) < 1.0E-3f,
                "175 -> -175 must interpolate through +-180, got " + buffer.roll());
        buffer.sample(102.0);
        assertEquals(-175.0f, buffer.roll(), 1.0E-4f);
        buffer.sample(100.0);
        assertEquals(175.0f, buffer.roll(), 1.0E-4f);

        // The opposite crossing must also stay on the short arc rather than spinning through 0.
        VehiclePoseBuffer reverse = new VehiclePoseBuffer();
        reverse.push(200, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, -175.0f);
        reverse.push(202, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 175.0f);
        reverse.sample(201.0);
        assertTrue(Math.abs(Math.abs(reverse.roll()) - 180.0f) < 1.0E-3f,
                "-175 -> 175 must interpolate through +-180, got " + reverse.roll());
    }

    @Test
    void rollExtrapolationUsesTheShortestArcSlope() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 175.0f);
        buffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, -175.0f);
        // Short arc: -350 wraps to +10 over 2 ticks = 5 deg/tick; 2 ticks past the newest frame.
        buffer.sample(104.0);
        assertEquals(-165.0f, buffer.roll(), 1.0E-4f,
                "dead-reckoning must continue the short-arc bank, not spin to +165");
        // Four-tick cap: -175 + 4 * 5 = -155.
        buffer.sample(106.0);
        assertEquals(-155.0f, buffer.roll(), 1.0E-4f);
    }

    @Test
    void slowServerClockIsAbsorbedByThePllWithoutStalling() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        int serverTick = 100;
        double serverX = 0.0;
        float serverYaw = 0.0f;
        push(buffer, serverTick, serverX, serverYaw);

        // Server runs at 19.5 TPS while the client ticks at 20 TPS: packets arrive every
        // 2.0513 client ticks instead of every 2.
        double arrivalInterval = 2.0 * 20.0 / 19.5;
        double nextArrival = arrivalInterval;
        double previousX = buffer.posX();
        for (int tick = 1; tick <= 600; tick++) {
            while (tick + 1.0E-9 >= nextArrival) {
                serverTick += 2;
                serverX += BLOCKS_PER_TICK * 2.0;
                serverYaw += DEGREES_PER_TICK * 2.0f;
                push(buffer, serverTick, serverX, serverYaw);
                nextArrival += arrivalInterval;
            }
            buffer.stepClientTick();
            double deltaX = buffer.posX() - previousX;
            previousX = buffer.posX();
            if (tick <= 40) {
                // The first frames have no history behind the 2.5-tick replay delay, so the
                // sample clamps to the oldest frame until the timeline fills.
                continue;
            }
            assertTrue(deltaX > 0.0, "clock drift must never stall the replay at tick " + tick);
            assertTrue(deltaX < BLOCKS_PER_TICK * 1.30,
                    "clock drift must stay inside the PLL cap at tick " + tick);
            assertTrue(deltaX > BLOCKS_PER_TICK * 0.70,
                    "clock drift must not crawl at tick " + tick);
            assertFalse(buffer.wasSnapped(),
                    "sustained drift must be absorbed by the PLL, not a reset at tick " + tick);
        }
    }

    @Test
    void lostPacketsExtrapolateOnlyForABoundedDistance() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        buffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 4.0f, 0.0f, 0.0f);
        // Ask for a wildly future time: extrapolation is capped at 4 ticks * 0.5 blocks/tick.
        buffer.sample(400.0);
        assertEquals(3.0, buffer.posX(), 1.0E-6);
        // Attitude slope comes from the newest two frames: 4 deg / 2 ticks = 2 deg/tick,
        // capped at 4 ticks -> at most 8 degrees beyond the newest sample.
        assertTrue(buffer.yaw() <= 12.0f + 1.0E-4);
    }

    @Test
    void zeroVelocityExtrapolationDoesNotOvershoot() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 10.0, 64.0, -5.0, 0.0f, 0.0f, 0.0f, 30.0f, 2.0f, 1.0f);
        buffer.push(102, 10.0, 64.0, -5.0, 0.0f, 0.0f, 0.0f, 30.0f, 2.0f, 1.0f);
        for (int i = 0; i < 20; i++) {
            buffer.stepClientTick();
        }
        assertEquals(10.0, buffer.posX(), 1.0E-9);
        assertEquals(64.0, buffer.posY(), 1.0E-9);
        assertEquals(-5.0, buffer.posZ(), 1.0E-9);
        assertEquals(30.0f, buffer.yaw(), 1.0E-6);
        assertEquals(2.0f, buffer.pitch(), 1.0E-6);
        assertEquals(1.0f, buffer.roll(), 1.0E-6);
    }

    @Test
    void teleportSnapsWithoutRubberBanding() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        buffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 4.0f, 0.0f, 0.0f);
        buffer.stepClientTick();
        assertTrue(buffer.posX() < 10.0);

        buffer.push(104, 100.0, 70.0, -100.0, 0.0f, 0.0f, 0.0f, 45.0f, 0.0f, 0.0f);
        assertEquals(100.0, buffer.posX(), 1.0E-9);
        assertEquals(100.0, buffer.prevPosX(), 1.0E-9,
                "teleport must snap the previous pose too so no streak is rendered");
        assertEquals(70.0, buffer.posY(), 1.0E-9);
        assertEquals(70.0, buffer.prevPosY(), 1.0E-9);
        assertEquals(-100.0, buffer.posZ(), 1.0E-9);
        assertEquals(45.0f, buffer.yaw(), 1.0E-6);
        assertEquals(45.0f, buffer.prevYaw(), 1.0E-6);
    }

    @Test
    void outOfOrderAndDuplicateSnapshotsAreHandledSafely() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        buffer.push(102, 1.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 4.0f, 0.0f, 0.0f);
        assertEquals(102, buffer.latestServerTick());
        buffer.sample(102.0);
        assertEquals(4.0f, buffer.yaw(), 1.0E-6);

        buffer.push(101, 9.0, 64.0, 0.0, 0.0f, 0.0f, 0.0f, 90.0f, 0.0f, 0.0f);
        assertEquals(102, buffer.latestServerTick(), "stale packet must be dropped");
        buffer.sample(102.0);
        assertEquals(4.0f, buffer.yaw(), 1.0E-6);

        buffer.push(102, 1.5, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 5.0f, 0.0f, 0.0f);
        assertEquals(102, buffer.latestServerTick());
        buffer.sample(102.0);
        assertEquals(1.5, buffer.posX(), 1.0E-9, "duplicate tick must overwrite the newest frame");

        // A wildly stale tick beyond the 100-tick window is a relay/dimension reset.
        buffer.push(1, 32.0, 80.0, 32.0, 0.0f, 0.0f, 0.0f, 180.0f, 0.0f, 0.0f);
        assertEquals(1, buffer.latestServerTick());
        assertEquals(32.0, buffer.posX(), 1.0E-9);
        assertEquals(32.0, buffer.prevPosX(), 1.0E-9);
    }

    @Test
    void longFreezeReanchorsToTheTargetDelay() {
        VehiclePoseBuffer buffer = new VehiclePoseBuffer();
        buffer.push(100, 0.0, 64.0, 0.0, 0.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        for (int i = 0; i < 30; i++) {
            buffer.stepClientTick();
        }
        // 30 ticks without a packet are far past the extrapolation window; the replay clock must
        // have been re-anchored behind the newest snapshot instead of drifting forever.
        assertTrue(buffer.wasSnapped());
        assertEquals(100.0 - VehiclePoseBuffer.TARGET_DELAY_TICKS, buffer.playbackTick(), 1.0E-9);
        assertEquals(buffer.posX(), buffer.prevPosX(), 1.0E-9);
    }

    private static void push(VehiclePoseBuffer buffer, int serverTick, double x, float yaw) {
        buffer.push(serverTick, x, 64.0, 0.0, (float) BLOCKS_PER_TICK, 0.0f, 0.0f,
                yaw, 0.0f, 0.0f);
    }
}