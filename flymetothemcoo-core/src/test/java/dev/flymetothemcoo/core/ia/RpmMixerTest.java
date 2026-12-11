package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RpmMixerTest {
    private static final float EPSILON = 1.0E-4f;

    private static RpmBand band(float center, float width, float pitchMin, float pitchMax,
                                float volume) {
        return new RpmBand("engine_low", "", "", "", center, width, pitchMin, pitchMax, volume);
    }

    @Test
    void triangularWeightsPeakAtTheBandCentre() {
        assertEquals(1f, RpmMixer.weight(0.5f, 0.5f, 0.5f), EPSILON);
        assertEquals(0.5f, RpmMixer.weight(0.25f, 0.5f, 0.5f), EPSILON);
        assertEquals(0f, RpmMixer.weight(0f, 0.5f, 0.5f), EPSILON);
        assertEquals(0f, RpmMixer.weight(1f, 0.5f, 0.5f), EPSILON);
        assertEquals(0.8f, RpmMixer.weight(0.6f, 0.5f, 0.5f), EPSILON);
    }

    @Test
    void adjacentBandsOverlapWithoutGoingNegative() {
        float low = RpmMixer.weight(0.35f, 0.25f, 0.25f);
        float high = RpmMixer.weight(0.35f, 0.65f, 0.45f);
        assertEquals(0.6f, low, EPSILON);
        assertEquals(0.333333f, high, EPSILON);
    }

    @Test
    void pitchAndVolumeFollowTheBandDeclaration() {
        RpmBand band = band(0.5f, 0.5f, 0.8f, 1.6f, 0.7f);
        assertEquals(1.2f, RpmMixer.pitch(band, 0.5f), EPSILON);
        assertEquals(0.315f, RpmMixer.volume(band, 0.45f), EPSILON);
        assertEquals(1f, RpmMixer.pitch(null, 0.9f), EPSILON);
    }
}