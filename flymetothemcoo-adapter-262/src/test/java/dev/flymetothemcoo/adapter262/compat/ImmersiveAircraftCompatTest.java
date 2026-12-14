package dev.flymetothemcoo.adapter262.compat;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** FR-13 warning text must identify the detected mod and the practical coexistence caveats. */
class ImmersiveAircraftCompatTest {
    @Test
    void warningNamesTheDetectedVersionAndAllThreeCaveats() {
        String message = ImmersiveAircraftCompat.warningMessage("26.2-1.2.3");
        assertTrue(message.contains("event=compat.immersive_aircraft_detected"));
        assertTrue(message.contains("version=26.2-1.2.3"));
        assertTrue(message.contains("key bindings"));
        assertTrue(message.contains("physics"));
        assertTrue(message.contains("rendering"));
        assertTrue(message.contains("action=continue"));
    }

    @Test
    void missingVersionStillProducesSafeMessage() {
        String message = ImmersiveAircraftCompat.warningMessage(null);
        assertTrue(message.contains("version=unknown"));
    }
}
