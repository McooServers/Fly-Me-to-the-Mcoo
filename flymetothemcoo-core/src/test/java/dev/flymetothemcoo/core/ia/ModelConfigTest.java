package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Defensive defaults for the model-orientation/animation fields added by P6-0. */
class ModelConfigTest {
    @Test
    void legacyConstructorKeepsZeroOffsetsAndFirstAnimation() {
        ModelConfig config = new ModelConfig("car.bbmodel", java.util.List.of(),
                1.0f, 48.0f, 1.0f, ModelConfig.PreviewOffset.ZERO);

        assertEquals(0.0f, config.yawOffset(), 1.0E-6f);
        assertEquals(0.0f, config.originOffset().x(), 1.0E-6f);
        assertEquals("", config.animationName());
        assertEquals(1.0f, config.animationSpeed(), 1.0E-6f);
    }

    @Test
    void directConstructionClampsUnsafeValuesInsteadOfPropagatingNaN() {
        ModelConfig config = new ModelConfig("car.bbmodel", java.util.List.of(),
                1.0f, 48.0f, 1.0f, ModelConfig.PreviewOffset.ZERO,
                900.0f, new ModelConfig.OriginOffset(99.0f, Float.NaN, -99.0f),
                "  pose  ", 100.0f);

        assertEquals(ModelConfig.MAX_YAW_OFFSET, config.yawOffset(), 1.0E-6f);
        assertEquals(ModelConfig.MAX_ORIGIN_OFFSET, config.originOffset().x(), 1.0E-6f);
        assertEquals(0.0f, config.originOffset().y(), 1.0E-6f);
        assertEquals(-ModelConfig.MAX_ORIGIN_OFFSET, config.originOffset().z(), 1.0E-6f);
        assertEquals("pose", config.animationName());
        assertEquals(ModelConfig.MAX_ANIMATION_SPEED, config.animationSpeed(), 1.0E-6f);
    }
}
