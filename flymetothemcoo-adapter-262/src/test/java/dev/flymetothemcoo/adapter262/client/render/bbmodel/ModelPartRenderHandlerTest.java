package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Contract tests for the decoupled movable-part handler: animation callbacks, visibility hooks,
 * engine frame alternation, wind sway, and the v1 banner/weapon suppression rule.
 */
class ModelPartRenderHandlerTest {
    private static ModelPartContext context(float power, int tick, boolean onGround) {
        return new ModelPartContext(3.5f, 120f, power, tick, 10f, -2f, 4f,
                0.2f, 0.7f, -0.1f, 0.5f, 0.1f, -0.3f, onGround);
    }

    @Test
    void engineVisibilityAlternatesOnlyWhilePowered() {
        ModelPartRenderHandler handler = ModelPartRenderHandler.platformDefault();

        assertTrue(handler.hasVisibility("engine_0"));
        assertTrue(handler.hasVisibility("engine_1"));
        assertTrue(handler.isVisible("engine_0", context(0.8f, 1, false), true));
        assertTrue(handler.isVisible("engine_1", context(0.8f, 1, false), true));
        assertFalse(handler.isVisible("engine_1", context(0.8f, 2, false), true));

        assertFalse(handler.isVisible("engine_1", context(0f, 1, false), true),
                "idle shows engine_0 only");
        assertTrue(handler.isVisible("engine_0", context(0f, 1, false), true));
    }

    @Test
    void engineVibrationScalesWithPowerAndIsZeroWhenIdle() {
        ModelPartRenderHandler handler = ModelPartRenderHandler.platformDefault();
        Recorder recorder = new Recorder();

        handler.animate("engine", context(0f, 0, false), recorder);
        assertFalse(recorder.moved(), "idle engine must not shake");

        handler.animate("engine", context(0.8f, 0, false), recorder);
        assertTrue(recorder.moved(), "powered engine must vibrate");
        assertTrue(recorder.translateSq() < 0.01f, "vibration stays subtle");
    }

    @Test
    void wingSwayOnlyAppliesWhileAirborne() {
        ModelPartRenderHandler handler = ModelPartRenderHandler.platformDefault();
        Recorder recorder = new Recorder();

        handler.animate("wings", context(0.5f, 0, true), recorder);
        assertEquals(0f, recorder.rotateSq(), 1.0E-6f);

        handler.animate("wings", context(0.5f, 0, false), recorder);
        assertTrue(recorder.rotateSq() > 0f);
    }

    @Test
    void customAnimationAndVisibilityHooksAreInvokedWithContext() {
        AtomicBoolean animated = new AtomicBoolean();
        ModelPartRenderHandler handler = new ModelPartRenderHandler()
                .addAnimation("custom_bone", (ctx, transform) -> {
                    animated.set(true);
                    transform.translate(ctx.pressingX(), 0f, 0f);
                })
                .addVisibility("custom_bone", (ctx, fallback) -> ctx.enginePower() > 0.5f);

        Recorder recorder = new Recorder();
        handler.animate("custom_bone", context(0.8f, 0, false), recorder);
        assertTrue(animated.get());
        assertEquals(0.2f, recorder.lastTranslateX, 1.0E-6f);
        assertTrue(handler.isVisible("custom_bone", context(0.8f, 0, false), false));
        assertFalse(handler.isVisible("custom_bone", context(0.2f, 0, false), true));

        // Unknown parts preserve the model's own visibility flag.
        assertTrue(handler.isVisible("other", context(0.8f, 0, false), true));
        assertFalse(handler.isVisible("other", context(0.8f, 0, false), false));
    }

    @Test
    void bannerAndWeaponPartsAreSuppressedInV1() {
        assertTrue(ModelPartRenderHandler.isSuppressed("banner_wing"));
        assertTrue(ModelPartRenderHandler.isSuppressed("weapon_mount"));
        assertFalse(ModelPartRenderHandler.isSuppressed("engine"));
        assertFalse(ModelPartRenderHandler.isSuppressed("wings"));
    }

    private static final class Recorder implements PartTransform {
        private float lastTranslateX;
        private float translateSq;
        private float rotateSq;

        @Override
        public void translate(float x, float y, float z) {
            lastTranslateX = x;
            translateSq += x * x + y * y + z * z;
        }

        @Override
        public void rotateDegrees(float x, float y, float z) {
            rotateSq += x * x + y * y + z * z;
        }

        @Override
        public void scale(float x, float y, float z) {
        }

        private boolean moved() {
            return translateSq > 0f;
        }

        private float translateSq() {
            return translateSq;
        }

        private float rotateSq() {
            return rotateSq;
        }
    }
}