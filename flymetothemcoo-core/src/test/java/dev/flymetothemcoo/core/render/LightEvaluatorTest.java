package dev.flymetothemcoo.core.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LightEvaluatorTest {
    private static final float EPSILON = 1.0E-4f;

    private static float evaluate(String name) {
        return LightEvaluator.variable(name, true, true, 8f, 0.4f, true, false, 17L);
    }

    @Test
    void independentPropulsionLightUsesAirborneSpeed() {
        var lamp = LightDefinition.parse("""
                {"objectName":"tail_ring","emissive":true,"independent":true,
                 "brightnessAnimations":[{"variable":"flight_speed","clampMax":0.46}]}
                """).lights().getFirst();
        assertTrue(lamp.independent());
        assertFalse(LightDefinition.parse("{\"objectName\":\"lamp\"}").lights().getFirst().independent());
        var result = new LightEvaluator.Brightness();
        LightEvaluator.applyAnimations(lamp.brightnessAnimations(), result, false, false,
                0f, 1f, true, false, 0, 0f);
        assertEquals(0f, result.brightness, EPSILON);
        LightEvaluator.applyAnimations(lamp.brightnessAnimations(), result, false, false,
                0f, 1f, true, false, 0, 2f);
        assertEquals(.25f, result.brightness, EPSILON);
        LightEvaluator.applyAnimations(lamp.brightnessAnimations(), result, false, false,
                0f, 1f, true, false, 0, 45f);
        assertEquals(.46f, result.brightness, EPSILON);
    }

    @Test
    void lampVariablesFollowMasterSwitchAndNearGround() {
        assertEquals(1f, evaluate("navigation_light"), EPSILON);
        assertEquals(1f, evaluate("engine_magneto_left"), EPSILON);
        assertEquals(1f, evaluate("engine_running_2"), EPSILON);
        assertEquals(1f, evaluate("engine_starter"), EPSILON);
        assertEquals(0f, LightEvaluator.variable("navigation_light", false, true, 8f, 0.4f,
                true, false, 0L), EPSILON);

        assertEquals(1f, evaluate("taxi_light"), EPSILON);
        assertEquals(0f, LightEvaluator.variable("taxi_light", true, false, 30f, 0.4f,
                true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("landing_light", true, false, 30f, 0.4f,
                true, false, 0L), EPSILON);
    }

    @Test
    void scalarVariablesMatchThePackContract() {
        assertEquals(8f, evaluate("terrain_distance"), EPSILON);
        assertEquals(0.4f, evaluate("fuel"), EPSILON);
        assertEquals(14f, evaluate("electric_power"), EPSILON);
        assertEquals(12f, LightEvaluator.variable("electric_power", false, false, 0f, 0f,
                false, false, 0L), EPSILON);
        assertEquals(0f, evaluate("gear_setpoint"), EPSILON);
        assertEquals(1f, LightEvaluator.variable("gear_setpoint", true, false, 0f, 0f,
                false, false, 0L), EPSILON);
        assertEquals(0f, evaluate("gear_moving"), EPSILON);
        assertEquals(1f, LightEvaluator.variable("gear_moving", true, false, 0f, 0f,
                true, true, 0L), EPSILON);
    }

    @Test
    void cycleVariablesUseOnOffOffsetAndWrap() {
        assertEquals(1f, LightEvaluator.variable("strobe_10_5_0_cycle", true, false, 0f,
                0f, true, false, 0L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("strobe_10_5_0_cycle", true, false, 0f,
                0f, true, false, 9L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("strobe_10_5_0_cycle", true, false, 0f,
                0f, true, false, 10L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("strobe_10_5_0_cycle", true, false, 0f,
                0f, true, false, 15L), EPSILON);

        assertEquals(1f, LightEvaluator.variable("beacon_10_5_3_cycle", true, false, 0f,
                0f, true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("beacon_10_5_3_cycle", true, false, 0f,
                0f, true, false, 7L), EPSILON);
    }

    @Test
    void malformedAndUnknownVariablesStayAtZero() {
        assertEquals(0f, LightEvaluator.variable("unknown_light", true, true, 8f, 0.5f,
                true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("strobe_0_5_0_cycle", true, true, 8f,
                0.5f, true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("strobe_x_5_0_cycle", true, true, 8f,
                0.5f, true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("", true, true, 8f, 0.5f,
                true, false, 0L), EPSILON);
    }

    @Test
    void brightnessAnimationsSupportVisibilityInhibitorNegationAndTranslation() {
        List<LightDefinition.BrightnessAnimation> animations = List.of(
                new LightDefinition.BrightnessAnimation("navigation_light", false,
                        "visibility", 0f, 1f, new float[] {0f, 1f, 0f}, 0f),
                new LightDefinition.BrightnessAnimation("gear_moving", false,
                        "inhibitor", 0f, 1f, new float[] {0f, 1f, 0f}, 0f),
                new LightDefinition.BrightnessAnimation("gear_setpoint", true,
                        "translation", 0f, 1f, new float[] {0f, 1f, 0f}, 2f));
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();
        LightEvaluator.applyAnimations(animations, brightness, true, true, 8f, 0.5f,
                true, false, 0L);
        assertEquals(1f, brightness.brightness, EPSILON);
        assertEquals(0f, brightness.translationX, EPSILON);
        assertEquals(2f, brightness.translationY, EPSILON,
                "!gear_setpoint is 1 when deployed and translates by axis*offset");

        LightEvaluator.applyAnimations(animations, brightness, true, true, 8f, 0.5f,
                false, true, 0L);
        assertEquals(0f, brightness.brightness, EPSILON,
                "inhibitor zeroes the light while the gear is moving");
        assertEquals(0f, brightness.translationY, EPSILON);
    }

    @Test
    void nearGroundHysteresisNeedsTenTicksAboveExit() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertFalse(hysteresis.nearGround());
        assertTrue(hysteresis.update(12f));
        assertTrue(hysteresis.update(23f), "inside the band keeps the state");
        for (int i = 0; i < 9; i++) {
            assertTrue(hysteresis.update(26f), "exit needs ten continuous ticks");
        }
        assertFalse(hysteresis.update(26f));
        assertTrue(hysteresis.update(19.9f), "re-entering is immediate");
    }
}
