package dev.flymetothemcoo.adapter262.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import dev.flymetothemcoo.api.FlightControlCapabilities;
import org.junit.jupiter.api.Test;

class ControlCapabilitiesTest {
    @Test
    void channelAndRealProfileBothRequired() {
        for (String profile : new String[]{"AIRPLANE", "HELICOPTER", "ROTORCRAFT"}) {
            FlightControlCapabilities caps = capabilities(profile, true);
            assertTrue(caps.independentAxes());
            assertEquals(profile, caps.flightProfile());
            assertEquals("test", caps.instanceId());
            assertEquals(5, caps.yawRate());
            assertEquals(4, caps.pitchRate());
            assertEquals(4.5f, caps.rollRate());
            boolean airplane = profile.equals("AIRPLANE");
            assertEquals(airplane, caps.continuousRoll());
            assertEquals(airplane ? 75 : 48, caps.pitchLimit());
            assertEquals(airplane ? 180 : 48, caps.rollLimit());
            assertFalse(capabilities(profile, false).independentAxes());
        }
        for (String profile : new String[]{"AIRSHIP", "QUADCOPTER", "GROUND", "", "SPACECRAFT"}) {
            var caps = capabilities(profile, true);
            assertFalse(caps.independentAxes());
            assertFalse(caps.continuousRoll());
            assertEquals(0, caps.rollRate());
        }
    }

    private static FlightControlCapabilities capabilities(String profile, boolean negotiated) {
        return VehicleInputSender.capabilities("test",
                new ProxyFlightParamsPayload(1, profile, 1, 5, 4, 1, 1, 45, 1), negotiated);
    }
}
