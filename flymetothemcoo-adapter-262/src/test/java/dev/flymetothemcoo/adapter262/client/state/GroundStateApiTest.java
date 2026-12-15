package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundConfigPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.GroundVehicleParams;
import dev.flymetothemcoo.api.GroundVehicleStatus;
import dev.flymetothemcoo.core.physics.GroundStateSnapshot;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Pure construction tests for the API 1.3 ground query bridge (P6-10). */
class GroundStateApiTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void statusOfGroundStateCarriesEveryTelemetryChannelAndFlag() {
        ClientProxyState state = groundState("instance-a");
        state.groundTelemetry.accept(new GroundStateSnapshot(
                720f, 14f, 0.5f, -12.5f, 13f, 4.25f, 1.5f, -2.5f,
                0.1f, -0.2f, 0.3f, -0.4f, true, false, true, false, true,
                0.65f, true, false, false));
        state.groundBraking = true;
        state.groundHandbraking = true;
        state.groundTurnLeft = true;
        state.groundOnGround = true;
        state.hasGroundTelemetry = true;
        state.poseBuffer.push(100, 1.5, 64.0, -2.5, 0.2f, 0.01f, -0.3f, 90f, 4f, 7f);

        Optional<GroundVehicleStatus> result =
                ClientProxyStateRegistry.groundStatusOf(state, 0.5f);
        assertTrue(result.isPresent());
        GroundVehicleStatus status = result.orElseThrow();
        assertEquals("instance-a", status.instanceId());
        assertEquals("pack:car", status.definitionId());
        assertEquals(100, status.serverTick());
        assertEquals(0.5f, status.partialTick());
        assertEquals(-12.5f, status.forwardSpeedMps(), EPSILON);
        assertEquals(45f, status.speedKmh(), EPSILON);
        assertEquals(720f, status.wheelSpinDeg(), EPSILON);
        assertEquals(14f, status.wheelSteerDeg(), EPSILON);
        assertEquals(0.5f, status.steeringWheelNorm(), EPSILON);
        assertEquals(4.25f, status.driftAngleDeg(), EPSILON);
        assertEquals(1.5f, status.bodyPitchDynDeg(), EPSILON);
        assertEquals(-2.5f, status.bodyRollDynDeg(), EPSILON);
        assertEquals(0.1f, status.suspensionFl(), EPSILON);
        assertEquals(-0.2f, status.suspensionFr(), EPSILON);
        assertEquals(0.3f, status.suspensionRl(), EPSILON);
        assertEquals(-0.4f, status.suspensionRr(), EPSILON);
        assertTrue(status.braking());
        assertFalse(status.reversing());
        assertTrue(status.handbraking());
        assertFalse(status.drifting());
        assertTrue(status.onGround());
        assertTrue(status.turnLeft());
        assertFalse(status.turnRight());
        assertFalse(status.hazard());
        assertEquals(0.65f, status.launchCharge(), 0.01f);
    }

    @Test
    void statusOfBeforeGroundTelemetryOrForAirVehiclesIsEmpty() {
        ClientProxyState ground = groundState("instance-a");
        assertTrue(ClientProxyStateRegistry.groundStatusOf(ground, 0f).isEmpty(),
                "the config alone must not fabricate a ground snapshot");

        ClientProxyState air = state(false, "instance-b");
        air.hasGroundTelemetry = true;
        assertTrue(ClientProxyStateRegistry.groundStatusOf(air, 0f).isEmpty());
        assertTrue(ClientProxyStateRegistry.groundStatusOf(null, 0f).isEmpty());
    }

    @Test
    void paramsOfGroundStateCarriesTheSyncedEnvelope() {
        ClientProxyState state = groundState("instance-a");
        state.groundConfig = new ProxyGroundConfigPayload(7, "RACE",
                28f, 8f, 0f, 0.45f, 2.6f, 1.5f, 6f, true, 1.5f, 0.38f, true);

        Optional<GroundVehicleParams> result = ClientProxyStateRegistry.groundParamsOf(state);
        assertTrue(result.isPresent());
        GroundVehicleParams params = result.orElseThrow();
        assertEquals("instance-a", params.instanceId());
        assertEquals("pack:car", params.definitionId());
        assertEquals("RACE", params.groundProfile());
        assertEquals(28f, params.maxForwardSpeed());
        assertEquals(8f, params.maxReverseSpeed());
        assertEquals(0f, params.stepHeight());
        assertEquals(0.45f, params.wheelRadius());
        assertEquals(2.6f, params.wheelbase());
        assertEquals(1.5f, params.trackWidth());
        assertEquals(6f, params.collisionSafeSpeed());
        assertTrue(params.launchControlEnabled());
        assertEquals(1.5f, params.launchChargeSeconds());
        assertEquals(0.38f, params.launchSpeedRatio());
        assertTrue(params.revSoundSupported());
    }

    @Test
    void paramsOfAirOrMissingConfigIsEmpty() {
        ClientProxyState air = state(false, "instance-b");
        air.groundConfig = new ProxyGroundConfigPayload(8, "STREET",
                28f, 8f, 0.5f, 0.45f, 2.6f, 1.5f, 6f, true, 1.5f, 0.38f, true);
        assertTrue(ClientProxyStateRegistry.groundParamsOf(air).isEmpty());

        ClientProxyState ground = groundState("instance-a");
        assertTrue(ClientProxyStateRegistry.groundParamsOf(ground).isEmpty());
        assertTrue(ClientProxyStateRegistry.groundParamsOf(null).isEmpty());
    }

    private static ClientProxyState groundState(String instanceId) {
        return state(true, instanceId);
    }

    private static ClientProxyState state(boolean ground, String instanceId) {
        ClientProxyState state = new ClientProxyState();
        state.config = new ProxyConfigPayload(7, "pack:car", "model.bbmodel",
                1.1f, 1.4f, 0f, 0.5f, 0f, 0f, 0f, 0f, 5f, 90f, 60f, 1f, 64f, 1f,
                0f, 0f, false, 1f, 0f, !ground, instanceId, false, false, List.of());
        return state;
    }
}
