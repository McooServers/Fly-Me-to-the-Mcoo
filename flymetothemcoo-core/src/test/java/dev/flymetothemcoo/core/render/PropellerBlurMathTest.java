package dev.flymetothemcoo.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PropellerBlurMathTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void bladesFadeOutAcrossTheConfiguredWindow() {
        assertEquals(1f, PropellerBlurMath.bladeAlpha(0f, 0.35f, 0.75f), EPSILON);
        assertEquals(1f, PropellerBlurMath.bladeAlpha(0.35f, 0.35f, 0.75f), EPSILON);
        assertEquals(0.5f, PropellerBlurMath.bladeAlpha(0.55f, 0.35f, 0.75f), EPSILON);
        assertEquals(0f, PropellerBlurMath.bladeAlpha(0.75f, 0.35f, 0.75f), EPSILON);
        assertEquals(0f, PropellerBlurMath.bladeAlpha(1f, 0.35f, 0.75f), EPSILON);
    }

    @Test
    void blurDiscIsTheExactComplement() {
        for (float power = 0f; power <= 1f; power += 0.1f) {
            assertEquals(1f, PropellerBlurMath.bladeAlpha(power, 0.2f, 0.6f)
                    + PropellerBlurMath.blurAlpha(power, 0.2f, 0.6f), EPSILON);
        }
    }

    @Test
    void degenerateWindowsFailSafe() {
        assertEquals(1f, PropellerBlurMath.bladeAlpha(0.5f, 1f, 1f), EPSILON);
        assertEquals(0f, PropellerBlurMath.bladeAlpha(1f, 1f, 1f), EPSILON);
        assertEquals(1f, PropellerBlurMath.bladeAlpha(Float.NaN, 0.3f, 0.7f), EPSILON);
    }
}