package dev.flymetothemcoo.adapter262.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/**
 * Guards the two distinct vanilla note-block cues used for the edge alerts.
 *
 * <p>Asserting the vanilla sound ids keeps the test runnable without bootstrapping the game
 * registries; {@code VehicleHudState.playAlert} maps those ids to
 * {@code SoundEvents.NOTE_BLOCK_BELL} / {@code NOTE_BLOCK_PLING} at runtime.</p>
 */
class VehicleHudAlertSoundTest {
    private static final float EPSILON = 1.0E-6f;

    @Test
    void lowFuelUsesTheClearVanillaBell() {
        VehicleHudState.AlertSound alert = VehicleHudState.AlertSound.LOW_FUEL;
        assertEquals("block.note_block.bell", alert.eventId());
        assertEquals(0.7f, alert.volume(), EPSILON);
        assertEquals(1.0f, alert.pitch(), EPSILON);
    }

    @Test
    void lowHealthUsesTheLowerVanillaPling() {
        VehicleHudState.AlertSound alert = VehicleHudState.AlertSound.LOW_HEALTH;
        assertEquals("block.note_block.pling", alert.eventId());
        assertEquals(0.75f, alert.volume(), EPSILON);
        assertEquals(0.85f, alert.pitch(), EPSILON);
    }

    @Test
    void theTwoAlertsStayDistinct() {
        assertNotEquals(VehicleHudState.AlertSound.LOW_FUEL.eventId(),
                VehicleHudState.AlertSound.LOW_HEALTH.eventId());
        assertNotEquals(VehicleHudState.AlertSound.LOW_FUEL.pitch(),
                VehicleHudState.AlertSound.LOW_HEALTH.pitch());
    }
}