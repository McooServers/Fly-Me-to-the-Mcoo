package dev.flymetothemcoo.adapter262.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import org.junit.jupiter.api.Test;

/** Ground HUD status tags derived from the authoritative ground flags (P6-2). */
class VehicleHudGroundStatusTest {
    @Test
    void statusTagsFollowTheGroundTelemetryFlags() {
        ClientProxyState state = new ClientProxyState();
        assertEquals("—", VehicleHud.groundStatus(state));

        state.groundReversing = true;
        assertEquals("REV", VehicleHud.groundStatus(state));

        state.groundBraking = true;
        assertTrue(VehicleHud.groundStatus(state).contains("REV"));
        assertTrue(VehicleHud.groundStatus(state).contains("BRAKE"));

        state.groundDrifting = true;
        state.groundHandbraking = true;
        state.actuatorFlags = ActuatorFlags.LIGHTS_BIT;
        String all = VehicleHud.groundStatus(state);
        assertTrue(all.contains("DRIFT"), all);
        assertTrue(all.contains("HANDBRAKE"), all);
        assertTrue(all.contains("LIGHTS"), all);
    }

    @Test
    void nullStateFallsBackToTheIdlePlaceholder() {
        assertEquals("—", VehicleHud.groundStatus(null));
    }

    @Test
    void groundPanelSharesTheAirHideSwitchAndKeepsAlertsIndependent() {
        assertTrue(VehicleHud.showCornerPanel(true, true,
                VehicleHudState.Corner.BOTTOM_RIGHT));
        assertFalse(VehicleHud.showCornerPanel(true, false,
                VehicleHudState.Corner.BOTTOM_RIGHT),
                "setVehicleHudPanelVisible(false) must hide the ground corner rows too");
        assertFalse(VehicleHud.showCornerPanel(true, true, VehicleHudState.Corner.OFF));
        assertFalse(VehicleHud.showCornerPanel(false, true,
                VehicleHudState.Corner.BOTTOM_RIGHT));
    }
}
