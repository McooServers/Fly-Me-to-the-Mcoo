package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlAxesPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ControlSpaceshipAxesPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.server.VehicleControlBuffer.Result;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.FlightSimulatorConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsSolverRegistry;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

class VehicleControlBufferTest {
    private static final int LEGACY = PackSyncManager.negotiatedFeatures(true,
            VehicleProtocol.CAPABILITY_HAS_FLIGHT_SIM);
    private static final int ADVANCED = PackSyncManager.negotiatedFeatures(true,
            VehicleProtocol.CAPABILITY_CONTROL_AXES);
    private static final int ROTOR = PackSyncManager.negotiatedFeatures(true,
            VehicleProtocol.CAPABILITY_CONTROL_AXES | VehicleProtocol.CAPABILITY_ROTOR_AXES);
    private static final VehicleDefinition PLANE = definition(VehicleType.AIR, "AIRPLANE", true);
    private final UUID pilot = UUID.randomUUID();
    private final VehicleInstance instance = new VehicleInstance(UUID.randomUUID(), PLANE.id(),
            pilot, 100, 100, "minecraft:overworld", 0, 100, 0, 0, 0, InstanceState.ACTIVE);
    private final UUID target = instance.instanceId();
    private final VehicleControlBuffer buffer = new VehicleControlBuffer(instance, PLANE);
    private final VehicleInput roll = VehicleInput.axes(0, 0, 0, 0, 1, false);

    private static VehicleDefinition definition(VehicleType type, String profile, boolean supported) {
        return new VehicleDefinition("sample:airframe", type, "test", "", "",
                VehicleProperties.biplaneDefaults().withOverrides(Map.of("wind", 0f)),
                false, 100f, 0f, 0, List.of(), List.of(), 100f, 0f, 256, 1, 0, null,
                false, null, null, List.of(), null, "", "", List.of(), "", "", Map.of(),
                profile, null, new FlightSimulatorConfig(supported), null, List.of(), Map.of(), 0f);
    }

    @Test
    void helicopterPayloadSharesTheSequenceAndRequiresNegotiationAndValidAxes() {
        var helicopter = new VehicleControlBuffer(instance, definition(VehicleType.AIR, "HELICOPTER", true));
        var payload = new dev.flymetothemcoo.adapter262.VehicleNetworking.ControlRotorAxesPayload(
                new ControlAxesPayload(1, target, 0.2f, 0, 0.3f, -0.4f, false), 0.7f);
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var codec = dev.flymetothemcoo.adapter262.VehicleNetworking.ControlRotorAxesPayload.CODEC;
            codec.encode(bytes, payload);
            var command = codec.decode(bytes).toInput();
            assertFalse(bytes.isReadable());
            assertEquals(0.7f, command.lateral());
            assertEquals(Result.UNSUPPORTED, buffer.submit(pilot, true, ROTOR, target, command));
            assertEquals(Result.UNSUPPORTED, helicopter.submit(pilot, true, ADVANCED, target, command));
            assertEquals(Result.INVALID_AXES, helicopter.submit(pilot, true, ROTOR, target,
                    VehicleInput.rotor(1, 0, 0, 0, 0, Float.NaN)));
            assertEquals(Result.ACCEPTED, helicopter.submit(pilot, true, ROTOR, target, command));
            assertEquals(command, helicopter.next(ROTOR));
            assertEquals(Result.STALE, helicopter.submit(pilot, true, ROTOR, target, roll));
            assertTrue(helicopter.next(ADVANCED).isIdle());
        } finally {
            bytes.release();
        }
    }

    @Test
    void spaceshipChannelRequiresTheProfileAndNegotiatedCapability() {
        int features = PackSyncManager.negotiatedFeatures(true,
                VehicleProtocol.CAPABILITY_CONTROL_AXES | VehicleProtocol.CAPABILITY_SPACESHIP_AXES);
        var ship = new VehicleControlBuffer(instance, definition(VehicleType.AIR, "SPACESHIP", true));
        var payload = new ControlSpaceshipAxesPayload(
                new ControlAxesPayload(1, target, .2f, 0, .3f, -.4f, false), -.8f, .7f, true);
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ControlSpaceshipAxesPayload.CODEC.encode(bytes, payload);
            var command = ControlSpaceshipAxesPayload.CODEC.decode(bytes).toInput();
            assertFalse(bytes.isReadable());
            assertEquals(-.8f, command.longitudinal());
            assertEquals(.7f, command.lateral());
            assertTrue(command.bodyAxes());
            assertEquals(Result.UNSUPPORTED, buffer.submit(pilot, true, features, target, command));
            assertEquals(Result.UNSUPPORTED, ship.submit(pilot, true, ADVANCED, target, command));
            assertEquals(Result.INVALID_AXES, ship.submit(pilot, true, features, target,
                    VehicleInput.spaceship(1, 0, 0, 0, 0, 0, Float.NaN, true)));
            assertEquals(Result.ACCEPTED, ship.submit(pilot, true, features, target, command));
            assertEquals(command, ship.next(features));
            assertTrue(ship.next(ADVANCED).isIdle());
            assertEquals(Result.ACCEPTED, ship.submit(pilot, true, LEGACY, null, new VehicleInput(2, 0, 0, 1, false)));
        } finally {
            bytes.release();
        }
    }

    @Test
    void disablingFlightSimulatorKeepsNativeSpaceshipAxes() {
        int features = PackSyncManager.negotiatedFeatures(true, VehicleProtocol.CAPABILITY_CONTROL_AXES
                | VehicleProtocol.CAPABILITY_BODY_AXES | VehicleProtocol.CAPABILITY_SPACESHIP_AXES);
        var ship = new VehicleControlBuffer(instance, definition(VehicleType.AIR, "SPACESHIP", false));
        var nativeFrame = VehicleInput.spaceship(1, 1, 0, 0, 0, 0, .75f, false);
        assertEquals(Result.UNSUPPORTED, ship.submit(pilot, true, ADVANCED, target, nativeFrame));
        assertEquals(Result.UNSUPPORTED, ship.submit(pilot, true, features, target,
                VehicleInput.spaceship(1, 1, 0, 1, 1, 0, .75f, true)));
        assertEquals(Result.ACCEPTED, ship.submit(pilot, true, features, target, nativeFrame));
        assertEquals(nativeFrame, ship.next(features));

        var legacy = new VehicleInput(2, 1, 0, 0, false);
        assertEquals(Result.ACCEPTED, ship.submit(pilot, true, LEGACY, null, legacy));
        assertEquals(legacy, ship.next(LEGACY));
    }

    @Test
    void advertisedLimitsMatchTheSimpleSolverAndDistinguishAbsentTaxiSpeed() {
        var limits = VehicleRuntime.flightLimits(5, target, PLANE);
        assertEquals(55f, limits.maxSpeed());
        assertEquals(256, limits.maxAltitude());
        assertEquals(75f, limits.maxPitch());
        assertEquals(Math.abs(PLANE.iaProperties().get(VehicleStat.ROLL_FACTOR)),
                limits.maxRoll());
        assertEquals(PLANE.collisionSafeSpeed(), limits.collisionSafeSpeed());
        assertTrue(Float.isNaN(limits.stallSpeed()));
        assertTrue(Float.isNaN(limits.groundTaxiSpeed()));
        var heli = VehicleRuntime.flightLimits(6, target, definition(VehicleType.AIR, "HELICOPTER", false));
        assertEquals(45f, heli.maxPitch());
        assertTrue(heli.maxRoll() >= 46f && heli.maxRoll() <= 48f);
        var ground = VehicleRuntime.flightLimits(7, target, definition(VehicleType.GROUND, "", false));
        assertTrue(Float.isNaN(ground.maxSpeed()));
        assertTrue(Double.isNaN(ground.maxAltitude()));
        assertTrue(Float.isNaN(ground.maxRoll()));
    }

    @Test
    void legacyClientsKeepTheirWireFormatAndCannotInjectAdvancedFrames() {
        assertEquals(0, LEGACY & VehicleProtocol.FEATURE_CONTROL_AXES);
        assertEquals(LEGACY | VehicleProtocol.FEATURE_CONTROL_AXES, ADVANCED);
        assertEquals(0, PackSyncManager.negotiatedFeatures(false, VehicleProtocol.CAPABILITY_CONTROL_AXES));
        assertEquals(Result.NO_SESSION, buffer.submit(pilot, true, 0, target, roll));
        assertEquals(Result.UNSUPPORTED, buffer.submit(pilot, true, LEGACY, target, roll));
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ControlPayload control = new ControlPayload(0, 1f, -0.75f, 0.25f, true);
            ControlPayload.CODEC.encode(bytes, control);
            assertEquals(0, bytes.readVarInt());
            assertEquals(1f, bytes.readFloat());
            assertEquals(-0.75f, bytes.readFloat());
            assertEquals(0.25f, bytes.readFloat());
            assertTrue(bytes.readBoolean());
            assertFalse(bytes.isReadable());
            assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, LEGACY, null, control.toInput()));
            assertEquals(new VehicleInput(0, 1f, -0.75f, 0.25f, true), buffer.next(LEGACY));
        } finally {
            bytes.release();
        }
    }

    @Test
    void packetToSolverPreservesEachAxisWithSimulatorToggleOff() {
        assertEquals("flymetothemcoo:v4/control_axes", ControlAxesPayload.TYPE.id().toString());
        assertFalse(instance.toggles().flightSimulator());
        for (int i = 0; i < 3; i++) {
            var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                var axes = new ControlAxesPayload(i, target, 0.25f, i == 0 ? 1 : 0,
                        i == 1 ? -1 : 0, i == 2 ? 1 : 0, false);
                ControlAxesPayload.CODEC.encode(bytes, axes);
                assertEquals(34, bytes.readableBytes()); // 1 byte seq, UUID, 4 floats, boolean
                var received = ControlAxesPayload.CODEC.decode(bytes);
                assertFalse(bytes.isReadable());
                assertEquals(axes, received);
                assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED,
                        received.instanceId(), received.toInput()));
                var solver = VehiclePhysicsSolverRegistry.defaults().create(PLANE, instance);
                // The solver starts grounded until its first terrain probe. Measure airborne deltas.
                solver.step(VehiclePhysicsInput.idle(0));
                assertFalse(solver.onGround());
                float initialPitch = solver.pitch();
                solver.step(new VehiclePhysicsInput(buffer.next(ADVANCED), true, false, 0, false));
                assertEquals(i == 0 ? 5f : 0f, solver.yaw(), 1e-5f);
                assertEquals(i == 1 ? -4f : 0f, solver.pitch() - initialPitch, 1e-5f);
                assertEquals(i == 2 ? 4.5f : 0f, solver.roll(), 1e-5f);
            } finally {
                bytes.release();
            }
        }
        assertFalse(instance.toggles().flightSimulator());
    }

    @Test
    void requiresOwnerSeatCurrentInstanceAndAllowedProfile() {
        assertEquals(Result.NOT_PILOT, buffer.submit(UUID.randomUUID(), true, ADVANCED, target, roll));
        assertEquals(Result.NOT_PILOT, buffer.submit(pilot, false, ADVANCED, target, roll));
        assertEquals(Result.WRONG_INSTANCE, buffer.submit(pilot, true, ADVANCED, UUID.randomUUID(), roll));
        for (var unsupported : List.of(definition(VehicleType.AIR, "AIRSHIP", true),
                definition(VehicleType.AIR, "AIRPLANE", false),
                definition(VehicleType.GROUND, "AIRPLANE", true))) {
            var blocked = new VehicleControlBuffer(instance, unsupported);
            assertEquals(Result.UNSUPPORTED, blocked.submit(pilot, true, ADVANCED, target, roll));
            assertEquals(Result.ACCEPTED, blocked.submit(pilot, true, LEGACY, null, VehicleInput.idle(0)));
        }
        instance.setState(InstanceState.STORED);
        assertEquals(Result.NOT_PILOT, buffer.submit(pilot, true, ADVANCED, target, roll));
        assertFalse(buffer.next(ADVANCED).advanced());
    }

    @Test
    void invalidFramesCannotAdvanceSequenceOrRefreshTheTimeout() {
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, target, roll));
        assertEquals(roll, buffer.next(ADVANCED));
        for (float bad : new float[]{1.01f, -2f, Float.NaN, Float.POSITIVE_INFINITY}) {
            for (VehicleInput invalid : List.of(VehicleInput.axes(1, bad, 0, 0, 0, false),
                    VehicleInput.axes(1, 0, bad, 0, 0, false), VehicleInput.axes(1, 0, 0, bad, 0, false),
                    VehicleInput.axes(1, 0, 0, 0, bad, false), new VehicleInput(1, 0, bad, 0, false))) {
                assertEquals(Result.INVALID_AXES, buffer.submit(pilot, true, ADVANCED, target, invalid));
            }
            assertEquals(roll, buffer.next(ADVANCED));
        }
        assertEquals(VehicleInput.idle(0), buffer.next(ADVANCED));
        assertEquals(Result.STALE, buffer.submit(pilot, true, ADVANCED, null, VehicleInput.idle(0)));
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, null, VehicleInput.idle(1)));
    }

    @Test
    void channelSwitchDowngradeAndDismountReleaseAxes() {
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, target, roll));
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, null, VehicleInput.idle(1)));
        assertFalse(buffer.next(ADVANCED).advanced());
        assertEquals(Result.STALE, buffer.submit(pilot, true, ADVANCED, target, roll));
        VehicleInput newer = VehicleInput.axes(2, 1, 1, 0, 0, false);
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, target, newer));
        assertEquals(VehicleInput.idle(2), buffer.next(LEGACY));
        assertEquals(Result.STALE, buffer.submit(pilot, true, ADVANCED, target, newer));
        assertFalse(buffer.next(0).advanced());
        assertEquals(Result.ACCEPTED, buffer.submit(pilot, true, ADVANCED, target, roll));
        buffer.reset();
        assertFalse(buffer.next(ADVANCED).advanced());
    }
}
