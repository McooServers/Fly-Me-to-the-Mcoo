package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Space rev-edge contract (P6-5 batch 11, issue 6). */
class GroundRevTriggerTest {
    @Test
    void configuredGroundCarFiresOnceOnTheRisingEdge() {
        assertTrue(GroundRevTrigger.shouldFire(true, true, true, true, true, false, 0));
        assertFalse(GroundRevTrigger.shouldFire(true, true, true, true, true, true, 0),
                "holding Space must not retrigger every tick");
    }

    @Test
    void jeepWithoutRevStaysSilent() {
        assertFalse(GroundRevTrigger.shouldFire(true, true, false, true, true, false, 0),
                "a pack without sound.loop_profile.rev must not blip");
    }

    @Test
    void cooldownAndMissingAssetBlockTheBlip() {
        assertFalse(GroundRevTrigger.shouldFire(true, true, true, true, true, false, 12));
        assertFalse(GroundRevTrigger.shouldFire(true, true, true, false, true, false, 0),
                "the OGG hash must be downloaded before playing");
    }

    @Test
    void airVehiclesAndPassengersNeverTrigger() {
        assertFalse(GroundRevTrigger.shouldFire(false, true, true, true, true, false, 0));
        assertFalse(GroundRevTrigger.shouldFire(true, false, true, true, true, false, 0));
    }
}