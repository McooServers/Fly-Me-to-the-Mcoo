package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.actuator.ActuatorConfig;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.actuator.DoorAnimator;
import dev.flymetothemcoo.core.actuator.DoorConfig;
import dev.flymetothemcoo.core.actuator.DoorHitbox;
import dev.flymetothemcoo.core.actuator.LandingGearConfig;
import dev.flymetothemcoo.core.actuator.LightsConfig;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * N-09 regression suite for the 1,216-line client proxy state hub: config registration, pose
 * interpolation, ground signal bits, actuator progress and removal cleanup.
 */
class ClientProxyStateRegistryTest {
    private static final float EPSILON = 1.0E-4f;
    private static final String INSTANCE_A = "00000000-0000-0000-0000-00000000000a";
    private static final String INSTANCE_B = "00000000-0000-0000-0000-00000000000b";

    @AfterEach
    void cleanRegistry() {
        ClientProxyStateRegistry.clearLevel();
    }

    @Test
    void configRegistrationParsesTheInstanceAndBuildsActuatorState() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(state, config(7, INSTANCE_A, false));
        assertEquals(INSTANCE_A, state.config.instanceId());
        assertEquals("pack:test", state.config.definitionId());
        assertNotNull(state.controlId);
        assertEquals(INSTANCE_A, state.controlId.toString());
        assertFalse(state.config.airplane());
        assertTrue(state.actuatorConfig.doorCount() >= 0);

        ClientProxyState invalid = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(invalid, config(8, "not-a-uuid", false));
        assertNull(invalid.controlId, "a malformed instance id must not throw or stamp a UUID");
        assertFalse(invalid.hasLiveTelemetry());
    }

    @Test
    void telemetryUpdatesPoseFlagsAndPartialTickInterpolation() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(state, config(7, INSTANCE_A, true));
        int flags = ActuatorFlags.setDoorOpen(ActuatorFlags.DEFAULT_FLAGS, 1, true);
        flags = ActuatorFlags.setLightsOn(flags, true);
        flags = ActuatorFlags.setGearDeployed(flags, true);

        ClientProxyStateRegistry.applyTelemetry(state,
                telemetry(7, 100, 0.0, 64.0, 0.0, 0f, 0f, 0f, flags));
        ClientProxyStateRegistry.applyTelemetry(state,
                telemetry(7, 102, 2.0, 64.0, -4.0, 90f, 10f, -20f, flags));

        assertTrue(state.hasTelemetry);
        assertEquals(0.5f, state.enginePower, EPSILON);
        assertEquals(1.0f, state.engineTarget, EPSILON);
        assertEquals(0.3f, state.targetPressingZ, EPSILON);
        assertTrue(state.lowFuelAlert);
        assertFalse(state.lowHealthAlert);
        assertTrue(state.isDoorOpen(1));
        assertTrue(state.lightsOn());
        assertTrue(state.gearDeployed());

        // The replay buffer starts one tick behind the two 10 Hz samples; step until it enters
        // the 100 -> 102 span, then verify each interpolated channel reaches both endpoints.
        for (int i = 0; i < 3; i++) {
            state.poseBuffer.stepClientTick();
        }
        ClientProxyStateRegistry.syncPose(state);
        assertTrue(state.posInitialized);
        assertEquals(state.prevPosX, state.posX(0f), 1.0E-9);
        assertEquals(state.posX, state.posX(1f), 1.0E-9);
        assertEquals(state.prevYaw, state.yaw(0f), 1.0E-4);
        assertEquals(state.yaw, state.yaw(1f), 1.0E-4);
        assertEquals(state.prevPitch, state.pitch(0f), 1.0E-4);
        assertEquals(state.pitch, state.pitch(1f), 1.0E-4);
        assertEquals(state.prevRoll, state.roll(0f), 1.0E-4);
        assertEquals(state.roll, state.roll(1f), 1.0E-4);
        assertEquals((state.prevPosX + state.posX) * 0.5, state.posX(0.5f), 1.0E-9);
    }

    @Test
    void groundTelemetryCarriesTurnSignalsHazardAndLaunchCharge() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(state, config(7, INSTANCE_A, false));
        int flags = ProxyGroundTelemetryPayload.FLAG_BRAKING
                | ProxyGroundTelemetryPayload.FLAG_REVERSING
                | ProxyGroundTelemetryPayload.FLAG_HANDBRAKING
                | ProxyGroundTelemetryPayload.FLAG_ON_GROUND
                | ProxyGroundTelemetryPayload.FLAG_TURN_LEFT
                | ProxyGroundTelemetryPayload.FLAG_TURN_RIGHT
                | ProxyGroundTelemetryPayload.FLAG_HAZARD
                | ProxyGroundTelemetryPayload.encodeLaunchCharge(0.65f);

        ClientProxyStateRegistry.applyGroundTelemetry(state, new ProxyGroundTelemetryPayload(
                7, 720f, 14f, 0.5f, -12.5f, 4.25f, 1.5f, -2.5f,
                0.1f, -0.2f, 0.3f, -0.4f, flags));

        assertTrue(state.hasGroundTelemetry);
        assertTrue(state.hasLiveGroundTelemetry());
        assertTrue(state.groundBraking);
        assertTrue(state.groundReversing);
        assertTrue(state.groundHandbraking);
        assertTrue(state.groundOnGround);
        assertTrue(state.groundTurnLeft);
        assertTrue(state.groundTurnRight);
        assertTrue(state.groundHazard, "durability below 20% must surface as the hazard bit");
        assertEquals(0.65f, state.groundTelemetry.launchCharge(0f), 0.01f);
        assertEquals(720f, state.groundTelemetry.wheelSpinDeg(0f), EPSILON);
    }

    @Test
    void firstActuatorSampleSnapsAndLaterChangesAnimateDoorAndGear() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(state, config(7, INSTANCE_A, false));
        DoorConfig door = new DoorConfig("left", "door_l", 10, 3f,
                DoorHitbox.DEFAULT, DoorHitbox.DEFAULT, false, false, "", "");
        state.actuatorConfig = new ActuatorConfig(List.of(door), LightsConfig.disabled(),
                new LandingGearConfig(true, true, "landing_gear", "gear_hatch", 10));
        int openDoor = ActuatorFlags.setDoorOpen(ActuatorFlags.DEFAULT_FLAGS, 0, true);
        int closedGear = ActuatorFlags.setGearDeployed(openDoor, false);
        state.actuatorFlags = closedGear;

        ClientProxyStateRegistry.snapActuatorProgress(state);
        assertTrue(state.actuatorInitialized);
        assertEquals(1f, state.doorProgress[0], EPSILON);
        assertEquals(1f, state.gearAnimation.gear, EPSILON, "retracted gear starts settled");
        assertFalse(state.gearMoving);

        // Closing the door must emit exactly one sound event and animate progress toward zero.
        int closedDoor = ActuatorFlags.setDoorOpen(closedGear, 0, false);
        ClientProxyStateRegistry.applyTelemetry(state,
                telemetry(7, 200, 0.0, 64.0, 0.0, 0f, 0f, 0f, closedDoor));
        assertEquals(DoorAnimator.CLOSING, state.doorSoundEvents[0]);
        assertEquals(1f, state.prevDoorProgress[0], EPSILON);
        ClientProxyStateRegistry.tickActuatorProgress(state);
        assertEquals(0.9f, state.doorProgress[0], EPSILON);
    }

    @Test
    void gearTransitionMovesThroughTheTwoStageAnimation() {
        ClientProxyState state = new ClientProxyState();
        ClientProxyStateRegistry.applyConfig(state, config(7, INSTANCE_A, false));
        state.actuatorConfig = new ActuatorConfig(List.of(), LightsConfig.disabled(),
                new LandingGearConfig(true, true, "landing_gear", "gear_hatch", 10));
        state.actuatorFlags = ActuatorFlags.setGearDeployed(ActuatorFlags.DEFAULT_FLAGS, false);
        state.gearAnimation.snap(true);

        ClientProxyStateRegistry.tickActuatorProgress(state);
        assertTrue(state.gearAnimation.gear > 0f && state.gearAnimation.gear < 1f);
        assertTrue(state.gearMoving);
        for (int i = 0; i < 20; i++) {
            ClientProxyStateRegistry.tickActuatorProgress(state);
        }
        assertEquals(1f, state.gearAnimation.gear, EPSILON);
        assertEquals(1f, state.gearAnimation.hatch, EPSILON);
        assertFalse(state.gearMoving);
    }

    @Test
    void removeAndClearDropRuntimeAndModelBindingsWithoutResidue() {
        ClientProxyStateRegistry.clearLevel();
        ClientProxyStateRegistry.onConfig(null, config(1, INSTANCE_A, true));
        ClientProxyStateRegistry.onConfig(null, config(2, INSTANCE_B, false));
        assertEquals(2, ClientProxyStateRegistry.stateSnapshot().size());
        assertEquals(2, ClientProxyStateRegistry.boundModelCount());

        ClientProxyStateRegistry.remove(1);
        assertEquals(1, ClientProxyStateRegistry.stateSnapshot().size());
        assertFalse(ClientProxyStateRegistry.stateSnapshot().containsKey(1));
        assertEquals(1, ClientProxyStateRegistry.boundModelCount());

        ClientProxyStateRegistry.remove(999);
        ClientProxyStateRegistry.clearLevel();
        assertTrue(ClientProxyStateRegistry.stateSnapshot().isEmpty());
        assertTrue(ClientProxyStateRegistry.modelBindingsSnapshot().isEmpty());
    }

    @Test
    void unknownEntityIdsAreSafelyIgnored() {
        ClientProxyStateRegistry.clearLevel();
        ClientProxyStateRegistry.onGroundTelemetry(new ProxyGroundTelemetryPayload(
                404, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
                ProxyGroundTelemetryPayload.FLAG_ON_GROUND));
        assertTrue(ClientProxyStateRegistry.stateSnapshot().isEmpty(),
                "an unregistered ground frame must not fabricate a state");

        assertNull(ClientProxyStateRegistry.get(null));
        assertFalse(ClientProxyStateRegistry.isManagedProxy(null));
        assertEquals(0, ClientProxyStateRegistry.boundModelCount());
    }

    private static ProxyConfigPayload config(int entityId, String instanceId, boolean airplane) {
        return new ProxyConfigPayload(entityId, "pack:test", "model.bbmodel",
                1.1f, 1.4f, 0f, 0.5f, 0f, 0f, 0f, 0f, 5f, 90f, 60f, 1f, 64f, 1f,
                0f, 0f, false, 1f, 0f, airplane, instanceId, false, false, List.of());
    }

    private static ProxyTelemetryPayload telemetry(int entityId, int serverTick,
                                                   double x, double y, double z,
                                                   float yaw, float pitch, float roll,
                                                   int actuatorFlags) {
        return new ProxyTelemetryPayload(entityId, serverTick, x, y, z, yaw, pitch, roll,
                0.5f, 1.0f, 0.1f, 0.2f, 0.3f, 0.4f, -0.1f, 0.2f,
                true, false, true, false, false, actuatorFlags);
    }
}
