package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.VehicleInput;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * N-09 regression suite for the runtime routing layer (VehicleRuntimeRegistry) and the pure
 * orchestration contracts extracted from VehicleRuntime (alerts, HUD throttle, clear frames).
 */
class VehicleRuntimeRoutingTest {
    private static final float EPSILON = 1.0E-4f;

    @AfterEach
    void clearState() {
        VehicleRuntimeRegistry.clearServerState();
    }

    @Test
    void wheelSteeringPreferenceIsPerPlayerAndClearedOnServerStop() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        VehicleRuntimeRegistry.setWheelSteering(first, true);
        VehicleRuntimeRegistry.setWheelSteering(second, false);
        assertTrue(VehicleRuntimeRegistry.wheelSteering(first));
        assertFalse(VehicleRuntimeRegistry.wheelSteering(second));

        VehicleRuntimeRegistry.setWheelSteering(first, false);
        VehicleRuntimeRegistry.setWheelSteering(second, true);
        assertFalse(VehicleRuntimeRegistry.wheelSteering(first));
        assertTrue(VehicleRuntimeRegistry.wheelSteering(second));

        VehicleRuntimeRegistry.clearServerState();
        assertFalse(VehicleRuntimeRegistry.wheelSteering(first));
        assertFalse(VehicleRuntimeRegistry.wheelSteering(second));
    }

    @Test
    void pressureGateRejectsOutOfRangeAndReverseThrottleWithPositivePressure() {
        VehicleInput neutral = new VehicleInput(1, 0f, 0f, 0f, false);
        VehicleInput reverse = new VehicleInput(2, -0.5f, 0f, 0f, false);
        assertTrue(VehicleRuntimeRegistry.isValidPressure(0f, neutral));
        assertTrue(VehicleRuntimeRegistry.isValidPressure(1f, neutral));
        assertFalse(VehicleRuntimeRegistry.isValidPressure(-0.01f, neutral));
        assertFalse(VehicleRuntimeRegistry.isValidPressure(1.01f, neutral));
        assertFalse(VehicleRuntimeRegistry.isValidPressure(Float.NaN, neutral));
        assertTrue(VehicleRuntimeRegistry.isValidPressure(0f, reverse));
        assertFalse(VehicleRuntimeRegistry.isValidPressure(0.1f, reverse));
    }

    @Test
    void providerProgramOwnershipNeedsBothSpaceshipAndBodyAxes() {
        assertTrue(VehicleRuntimeRegistry.ownsProviderProgram(true, true));
        assertFalse(VehicleRuntimeRegistry.ownsProviderProgram(true, false));
        assertFalse(VehicleRuntimeRegistry.ownsProviderProgram(false, true));
        assertFalse(VehicleRuntimeRegistry.ownsProviderProgram(false, false));
    }

    @Test
    void lowFuelAlertHonoursToggleFuelCapabilityCapacityAndTwentyPercentBoundary() {
        assertTrue(VehicleRuntime.lowFuelAlert(true, true, 20f, 100f));
        assertFalse(VehicleRuntime.lowFuelAlert(true, true, 20.1f, 100f));
        assertFalse(VehicleRuntime.lowFuelAlert(false, true, 1f, 100f));
        assertFalse(VehicleRuntime.lowFuelAlert(true, false, 1f, 100f));
        assertFalse(VehicleRuntime.lowFuelAlert(true, true, 0f, 0f));
        assertFalse(VehicleRuntime.lowFuelAlert(true, true, Float.NaN, 100f));
        assertTrue(VehicleRuntime.lowFuelAlert(true, true, 0f, 100f));
    }

    @Test
    void lowHealthAlertHonoursToggleCapacityAndTwentyPercentBoundary() {
        assertTrue(VehicleRuntime.lowHealthAlert(true, 20f, 100f));
        assertFalse(VehicleRuntime.lowHealthAlert(true, 20.1f, 100f));
        assertFalse(VehicleRuntime.lowHealthAlert(false, 1f, 100f));
        assertFalse(VehicleRuntime.lowHealthAlert(true, 1f, 0f));
    }

    @Test
    void spaceshipHudThrottleHidesGroundedAndUnpoweredCommands() {
        assertEquals(0f, VehicleRuntime.hudThrottle("SPACESHIP", true, true, 1f, 0.8f), EPSILON);
        assertEquals(0f, VehicleRuntime.hudThrottle("SPACESHIP", false, false, 1f, 0.8f), EPSILON);
        assertEquals(0f, VehicleRuntime.hudThrottle("SPACESHIP", false, true, 0f, 0.8f), EPSILON);
        assertEquals(0.8f, VehicleRuntime.hudThrottle("SPACESHIP", false, true, 1f, -0.8f),
                EPSILON);
        assertEquals(0.42f, VehicleRuntime.hudThrottle("AIRPLANE", true, true, 0.42f, 0.8f),
                EPSILON);
    }

    @Test
    void trackingClearFramesFireExactlyOnceAfterTheFinalSnapshot() {
        assertTrue(VehicleRuntime.shouldSendRotorClear(false, true));
        assertFalse(VehicleRuntime.shouldSendRotorClear(true, true));
        assertFalse(VehicleRuntime.shouldSendRotorClear(false, false));

        assertTrue(VehicleRuntime.shouldSendProgramClear(false, true));
        assertFalse(VehicleRuntime.shouldSendProgramClear(true, true));
        assertFalse(VehicleRuntime.shouldSendProgramClear(false, false));
    }

    @Test
    void hornFrontGateRequiresGroundDefinitionAndCooldownElapsed() {
        assertTrue(VehicleRuntime.canTriggerHorn(true, 0));
        assertFalse(VehicleRuntime.canTriggerHorn(true, 1));
        assertFalse(VehicleRuntime.canTriggerHorn(false, 0));
    }
}
