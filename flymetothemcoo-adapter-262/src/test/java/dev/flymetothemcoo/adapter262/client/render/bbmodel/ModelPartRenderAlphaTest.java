package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.render.PropellerBlurConfig;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Wave-2 contract tests for per-bone alpha, translucent selection and the blur cross-fade. */
class ModelPartRenderAlphaTest {
    private static final float EPSILON = 1.0E-4f;

    private static ModelPartContext context() {
        return new ModelPartContext(1f, 0f, 0.55f, 0, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f, 0f, true);
    }

    @Test
    void propellerBlursCrossFadeFromPackConfiguration() {
        ModelPartRenderHandler handler = new ModelPartRenderHandler()
                .setPropellerBlurs(List.of(
                        new PropellerBlurConfig("propeller_blade", "propeller_blur", 0.35f, 0.75f)),
                        0.55f);
        assertEquals(0.5f, handler.alpha("propeller_blade", context(), 1f), EPSILON);
        assertEquals(0.5f, handler.alpha("PROPELLER_BLUR", context(), 1f), EPSILON);
        assertEquals(0.9f, handler.alpha("other", context(), 0.9f), EPSILON);
    }

    @Test
    void previewFallbackHidesBlurNamedPartsAtIdle() {
        ModelPartRenderHandler preview = ModelPartRenderHandler.previewDefault();
        assertEquals(0f, preview.alpha("propeller_blur", context(), 1f), EPSILON);
        assertEquals(1f, preview.alpha("propeller_blade", context(), 1f), EPSILON);
    }

    @Test
    void translucentPartsAreDeclaredByThePackOnly() {
        ModelPartRenderHandler handler = new ModelPartRenderHandler()
                .setTranslucentParts(List.of("window_glass", "cabin_glass"));
        assertTrue(handler.isTranslucent("window_glass"));
        assertTrue(handler.isTranslucent("CABIN_GLASS"));
        assertFalse(handler.isTranslucent("fuselage"));
        assertFalse(handler.isTranslucent(null));

        List<String> sameReference = List.of("canopy");
        handler.setTranslucentParts(sameReference);
        handler.setTranslucentParts(sameReference);
        assertTrue(handler.isTranslucent("canopy"));
        assertFalse(handler.isTranslucent("window_glass"));
    }

    @Test
    void explicitAlphaProvidersOverrideFallbackAndAreClamped() {
        ModelPartRenderHandler handler = new ModelPartRenderHandler()
                .addAlpha("door_panel", (context, fallback) -> 0.25f)
                .addAlphaRule(part -> part.startsWith("blur_"), (context, fallback) -> 0f);
        assertEquals(0.25f, handler.alpha("door_panel", context(), 1f), EPSILON);
        assertEquals(0f, handler.alpha("blur_wing", context(), 1f), EPSILON);
        assertEquals(0.7f, handler.alpha("plain", context(), 0.7f), EPSILON);
    }
}