package dev.flymetothemcoo.adapter262.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.core.VehicleDefinition;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * N-09 regression suite for the 434-line client input sender: sequence monotonicity, per-profile
 * channel selection, provider fallback, mouse-flight routing and dismount/vehicle-switch resets.
 */
class VehicleInputSenderTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void sequenceAlwaysAdvancesEvenWhenChannelsChange() {
        VehicleInputSender.RoutingState state = new VehicleInputSender.RoutingState();
        for (int i = 0; i < 10; i++) {
            assertEquals(i, state.nextSequence());
            assertEquals(i + 1, state.sequence());
        }
    }

    @Test
    void dismountAndVehicleSwitchResetTheTransientRoutingState() {
        VehicleInputSender.RoutingState state = new VehicleInputSender.RoutingState();
        assertTrue(state.vehicleChanged(7));
        assertFalse(state.vehicleChanged(7));
        state.markWheelSteeringSent(true);
        assertFalse(state.needsWheelSteeringSync(true));

        state.resetTransient();
        assertEquals(0, state.lastProxyId());
        assertNull(state.sentWheelSteering());
        assertTrue(state.needsWheelSteeringSync(true));
        assertTrue(state.vehicleChanged(7), "remounting the same proxy must re-sync providers");

        state.markWheelSteeringSent(false);
        assertTrue(state.needsWheelSteeringSync(true));
        state.markWheelSteeringSent(true);
        assertFalse(state.needsWheelSteeringSync(true));
    }

    @Test
    void channelCapabilitiesFollowTheAirProfileAndNegotiatedAxes() {
        ProxyFlightParamsPayload airplane = params("AIRPLANE");
        FlightControlCapabilities air = VehicleInputSender.capabilities(
                "air", airplane, true, true, true, true);
        assertTrue(air.independentAxes());
        assertEquals(180f, air.pitchLimit(), EPSILON);
        assertEquals(180f, air.rollLimit(), EPSILON);
        assertTrue(air.continuousRoll());

        FlightControlCapabilities helicopter = VehicleInputSender.capabilities(
                "heli", params("HELICOPTER"), true, false, true, true);
        assertTrue(helicopter.independentAxes());
        assertEquals(180f, helicopter.pitchLimit(), EPSILON);
        assertEquals(180f, helicopter.rollLimit(), EPSILON);
        assertTrue(helicopter.continuousRoll());

        FlightControlCapabilities spaceship = VehicleInputSender.capabilities(
                "ship", params("SPACESHIP"), true, true, true, true);
        assertTrue(spaceship.independentAxes());
        assertEquals(180f, spaceship.pitchLimit(), EPSILON);
        assertEquals(180f, spaceship.rollLimit(), EPSILON);
        assertTrue(spaceship.continuousRoll());

        FlightControlCapabilities spaceshipWithoutChannel = VehicleInputSender.capabilities(
                "ship", params("SPACESHIP"), true, true, true, false);
        assertFalse(spaceshipWithoutChannel.independentAxes(),
                "spaceship body axes must stay on the legacy channel until negotiated");
        assertEquals(0f, spaceshipWithoutChannel.yawRate(), EPSILON);
    }

    @Test
    void groundAndAirStateClassificationDrivesTheSenderBranch() {
        ClientProxyState ground = new ClientProxyState();
        ground.config = config(true, false, true);
        assertTrue(VehicleInputSender.isGroundVehicle(ground));

        ClientProxyState air = new ClientProxyState();
        air.config = config(false, true, true);
        assertFalse(VehicleInputSender.isGroundVehicle(air));
        assertTrue(VehicleInputSender.isSpaceship(params("SPACESHIP")));
        assertFalse(VehicleInputSender.isSpaceship(params("AIRPLANE")));
    }

    @Test
    void providerFallbackRequiresLiveTelemetryAnAirframeAndSimulatorSupport() {
        ClientProxyState state = new ClientProxyState();
        assertFalse(VehicleInputSender.supportsProvider(null));
        assertFalse(VehicleInputSender.supportsProvider(state));

        state.config = config(false, true, true);
        assertFalse(VehicleInputSender.supportsProvider(state), "telemetry must be live");
        state.controlId = UUID.randomUUID();
        state.hasTelemetry = true;
        assertTrue(VehicleInputSender.supportsProvider(state));

        state.config = config(true, true, false);
        assertFalse(VehicleInputSender.supportsProvider(state),
                "a pack without flight-simulator support must stay on native input");
        state.config = config(true, true, true);
        assertFalse(VehicleInputSender.supportsProvider(state), "ground vehicles never use it");
    }

    @Test
    void mouseFlightIsOnlyUsedForNativeAirplaneAxes() {
        assertTrue(VehicleInputSender.useMouseFlightForInput(false, false, false));
        assertFalse(VehicleInputSender.useMouseFlightForInput(true, false, false));
        assertFalse(VehicleInputSender.useMouseFlightForInput(false, true, false));
        assertFalse(VehicleInputSender.useMouseFlightForInput(false, false, true));
    }

    private static ProxyFlightParamsPayload params(String profile) {
        return new ProxyFlightParamsPayload(7, profile, 1f, 3.5f, 3.5f, 1f, 1f, 1f, 1f);
    }

    private static ProxyConfigPayload config(boolean ground, boolean airplane,
                                             boolean simulatorSupported) {
        return new ProxyConfigPayload(7, "pack:test", "model.bbmodel",
                1.1f, 1.4f, 0f, 0.5f, 0f, 0f, 0f, 0f, 5f, 90f, 60f, 1f, 64f, 1f,
                0f, 0f, false, 1f, 0f, airplane && !ground,
                "00000000-0000-0000-0000-000000000007", simulatorSupported, false, List.of());
    }
}
