package dev.flymetothemcoo.adapter262.client.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import org.junit.jupiter.api.Test;

/** Disk-free tests for the client preference parsing, clamping and corrupt-file fallback. */
class ClientSettingsTest {
    @Test
    void parsesClampsAndAppliesEveryField() {
        ClientSettings settings = ClientSettings.fromJsonForTest("""
                {"hudEnabled":false,"hudCorner":"BOTTOM_LEFT","alertSoundEnabled":false,
                 "firstPersonModelVisible":false,"mouseFlightDefault":true,
                 "previewAutoRotate":true,"mouseFlightSensitivity":99.0,
                 "thirdPersonDistanceScale":0.01,"lodDistanceScale":9.0,
                 "actionFeedbackVisible":false}
                """);
        assertFalse(settings.hudEnabled());
        assertEquals(VehicleHudState.Corner.BOTTOM_LEFT, settings.hudCorner());
        assertFalse(settings.alertSoundEnabled());
        assertFalse(settings.firstPersonModelVisible());
        assertTrue(settings.mouseFlightDefault());
        assertTrue(settings.previewAutoRotate());
        assertEquals(ClientSettings.SENSITIVITY_MAX, settings.mouseFlightSensitivity(), 0.0001f);
        assertEquals(ClientSettings.SCALE_MIN, settings.thirdPersonDistanceScale(), 0.0001f);
        assertEquals(ClientSettings.SCALE_MAX, settings.lodDistanceScale(), 0.0001f);
        assertFalse(settings.actionFeedbackVisible());
    }

    @Test
    void serialisedDefaultsRoundTrip() {
        String json = ClientSettings.blankForTest().toJsonForTest();
        ClientSettings decoded = ClientSettings.fromJsonForTest(json);
        assertTrue(decoded.hudEnabled());
        assertEquals(VehicleHudState.Corner.TOP_RIGHT, decoded.hudCorner());
        assertTrue(decoded.alertSoundEnabled());
        assertTrue(decoded.firstPersonModelVisible());
        assertFalse(decoded.mouseFlightDefault());
        assertFalse(decoded.previewAutoRotate());
        assertEquals(1.0f, decoded.mouseFlightSensitivity(), 0.0001f);
        assertEquals(1.0f, decoded.thirdPersonDistanceScale(), 0.0001f);
        assertEquals(1.0f, decoded.lodDistanceScale(), 0.0001f);
        assertTrue(decoded.actionFeedbackVisible());
    }

    @Test
    void cameraAttitudeSyncDefaultsTrueAndRoundTrips() {
        ClientSettings defaults = ClientSettings.fromJsonForTest("{}");
        assertTrue(defaults.cameraAttitudeSync(), "missing key must default to true");

        ClientSettings disabled = ClientSettings.fromJsonForTest(
                "{\"cameraAttitudeSync\":false}");
        assertFalse(disabled.cameraAttitudeSync());
        assertFalse(ClientSettings.fromJsonForTest(disabled.toJsonForTest())
                .cameraAttitudeSync(), "false must survive serialization");

        ClientSettings enabled = ClientSettings.fromJsonForTest(
                "{\"cameraAttitudeSync\":true}");
        assertTrue(enabled.cameraAttitudeSync());
        assertTrue(ClientSettings.fromJsonForTest(enabled.toJsonForTest())
                .cameraAttitudeSync());
        assertTrue(ClientSettings.blankForTest().cameraAttitudeSync(),
                "in-memory defaults must enable attitude sync");
    }

    @Test
    void corruptJsonAndUnknownCornerFallBackToDefaults() {
        ClientSettings corrupt = ClientSettings.fromJsonForTest("{not-json");
        assertTrue(corrupt.hudEnabled());
        assertEquals(VehicleHudState.Corner.TOP_RIGHT, corrupt.hudCorner());
        assertEquals(1.0f, corrupt.mouseFlightSensitivity(), 0.0001f);

        ClientSettings unknown = ClientSettings.fromJsonForTest(
                "{\"hudCorner\":\"NOPE\",\"mouseFlightSensitivity\":\"abc\"}");
        assertEquals(VehicleHudState.Corner.TOP_RIGHT, unknown.hudCorner());
        assertEquals(1.0f, unknown.mouseFlightSensitivity(), 0.0001f);
    }

    @Test
    void lastSelectedDefIdRoundTripsAndDefaultsEmpty() {
        ClientSettings decoded = ClientSettings.fromJsonForTest(
                "{\"lastSelectedDefId\":\"pack:bamboo_hopper\"}");
        assertEquals("pack:bamboo_hopper", decoded.lastSelectedDefId());
        assertEquals("pack:bamboo_hopper", ClientSettings.fromJsonForTest(
                decoded.toJsonForTest()).lastSelectedDefId());
        assertEquals("", ClientSettings.blankForTest().lastSelectedDefId());
    }

    @Test
    void clampHonoursBoundsAndNonFiniteInput() {
        assertEquals(0.2f, ClientSettings.clamp(0f, 0.2f, 2.5f), 0.0001f);
        assertEquals(2.5f, ClientSettings.clamp(100f, 0.2f, 2.5f), 0.0001f);
        assertEquals(1.0f, ClientSettings.clamp(Float.NaN, 0.2f, 2.5f), 0.0001f);
        assertEquals(1.5f, ClientSettings.clamp(1.5f, 0.5f, 2.0f), 0.0001f);
    }
}