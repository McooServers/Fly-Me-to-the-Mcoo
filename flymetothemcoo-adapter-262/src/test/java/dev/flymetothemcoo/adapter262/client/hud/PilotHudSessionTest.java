package dev.flymetothemcoo.adapter262.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PilotTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.net.VehiclePoseBuffer;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PilotHudSessionTest {
    private final PilotHudSession session = new PilotHudSession();
    private final UUID id = UUID.randomUUID();

    private PilotTelemetryPayload frame(int tick) {
        int flags = ActuatorFlags.GEAR_BIT | ActuatorFlags.LIGHTS_BIT;
        var hud = new HudPayload(12, 5, 100, 2, 100, true, true, true, false, false, 0.7f, 80);
        var pose = new ProxyTelemetryPayload(2, tick, 1, 80, 3, 90, -5, 12, 0.25f, 0.7f,
                0, 0, 0, 0, 0, 0, false, true, true, false, false, flags);
        return new PilotTelemetryPayload(id, pose, hud);
    }

    @Test
    void seatAndInstanceGateProtectStatusAndReleaseOnlyTheNumericPanel() {
        session.setPanelVisible(false);
        assertTrue(session.panelVisible());
        session.bind(2, id);
        assertTrue(session.accept(frame(100)));
        session.setPanelVisible(false);
        assertFalse(session.panelVisible());
        session.bind(2, id);
        assertFalse(session.panelVisible());
        assertTrue(session.sample(100).hud().lowFuelAlert());
        session.setPanelVisible(true);
        assertTrue(session.panelVisible());
        session.setPanelVisible(false);
        session.bind(3, id);
        assertFalse(session.accept(frame(102)));
        assertTrue(session.panelVisible());
        session.bind(2, UUID.randomUUID());
        assertFalse(session.accept(frame(104)));
        assertNull(session.sample(105));
        session.setPanelVisible(false);
        session.clear();
        assertTrue(session.panelVisible());
        assertNull(session.sample(120));
    }

    @Test
    void replayHandlesPartialTicksDuplicatePacketsAndRingRollover() {
        var pose = new VehiclePoseBuffer();
        session.bind(2, id);
        for (int tick = 10; tick <= 60; tick += 2) {
            pose.push(tick, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            session.accept(frame(tick));
            if (tick == 10) {
                assertEquals(10, session.sample(pose.playbackTick(0)).telemetry().serverTick());
            }
            pose.stepClientTick();
            pose.stepClientTick();
        }
        assertEquals(pose.playbackTick(), pose.playbackTick(1f));
        assertTrue(pose.playbackTick(0f) < pose.playbackTick(0.5f));
        var latest = frame(60);
        assertTrue(session.accept(latest));
        assertFalse(session.accept(frame(58)));
        assertSame(latest, session.sample(60.1));
        assertEquals(58, session.sample(59.99).telemetry().serverTick());
        assertEquals(60 - 2 * (VehiclePoseBuffer.CAPACITY - 1),
                session.sample(0).telemetry().serverTick());
    }

    @Test
    void statusUsesServerFilteredBitsEvenAtVeryLowHealth() {
        var s = PilotHudSession.status(frame(50), "demo:pilot", 0.6f, true);
        assertEquals(50, s.serverTick());
        assertEquals(0.6f, s.partialTick());
        assertEquals(0.7f, s.throttle());
        assertEquals(0.25f, s.enginePower());
        assertEquals(0.02f, s.healthRatio());
        assertFalse(s.lowHealthAlert());
        assertTrue(s.lowFuelAlert());
        assertTrue(s.lightsOn());
        assertTrue(s.gearDeployed());
        assertTrue(s.autodrive());
        assertTrue(s.afterburner());
        assertTrue(s.powered());
    }
}
