package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Loop-profile contract: per-listener gains and per-band pitch/weight are what make the pack audio
 * match the source mod. A silent regression to "pitch 1.0 for every band" must fail here.
 */
class LoopSoundProfileTest {
    @Test
    void keepsPerListenerGainsAndDefaultsToOne() {
        LoopSoundProfile profile = new LoopSoundProfile("start", "stop", "", "crank", "",
                List.of(new RpmBand("out", "in", "far", "more", 0.0f, 0.95f, 0.1f, 2.5f, 1.0f)),
                24f, 64f, 140f, 0.2f, 1.0f);
        assertEquals(0.2f, profile.interiorMix(), 1.0E-6f);
        assertEquals(1.0f, profile.exteriorMix(), 1.0E-6f);
        assertEquals(2.5f, profile.bands().get(0).pitchMax(), 1.0E-6f);

        LoopSoundProfile legacy = new LoopSoundProfile("start", "stop", "", "crank", "",
                List.of(), 24f, 64f, 140f);
        assertEquals(1.0f, legacy.interiorMix(), 1.0E-6f);
        assertEquals(1.0f, legacy.exteriorMix(), 1.0E-6f);
    }

    @Test
    void rejectsImpossibleListenerGains() {
        assertThrows(IllegalArgumentException.class, () -> new LoopSoundProfile(
                "start", "stop", "", "crank", "", List.of(), 24f, 64f, 140f, -0.1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> new LoopSoundProfile(
                "start", "stop", "", "crank", "", List.of(), 24f, 64f, 140f, 2.1f, 1f));
    }
}