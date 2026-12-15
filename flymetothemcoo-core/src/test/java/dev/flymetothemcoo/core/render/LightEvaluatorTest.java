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
        assertEquals(1f, brightness.brightness, EPSILON,
                "translation contributes brightness and is clamped to the condition range");

        LightEvaluator.applyAnimations(animations, brightness, true, true, 8f, 0.5f,
                false, true, 0L);
        assertEquals(0f, brightness.brightness, EPSILON,
                "inhibitor zeroes the light while the gear is moving");
    }

    @Test
    void landingAndTaxiLightsTurnOffAboveTheNearGroundBand() {
        var landing = LightDefinition.parse("""
                {"objectName":"&LandingLight","emissive":true,"brightnessAnimations":[
                  {"animationType":"translation","variable":"landing_light","axis":[0.0,0.9,0.0]}]}
                """).lights().getFirst();
        var taxi = LightDefinition.parse("""
                {"objectName":"&TaxiLight","emissive":true,"brightnessAnimations":[
                  {"animationType":"translation","variable":"taxi_light","axis":[0.0,0.9,0.0]}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, true, true,
                3f, 0.8f, true, false, 0L, 22f);
        assertEquals(0.9f, brightness.brightness, EPSILON,
                "the authored 0.9 axis value is the lamp brightness, not a model offset");

        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, true, false,
                30f, 0.8f, true, false, 0L, 22f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "landing light must be fully dark away from the ground");

        LightEvaluator.applyAnimations(taxi.brightnessAnimations(), brightness, true, false,
                30f, 0.8f, true, false, 0L, 22f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "taxi light must be fully dark away from the ground");

        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, false, true,
                3f, 0.8f, true, false, 0L, 22f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "the master light switch also gates taxi/landing lamps");
        LightEvaluator.applyAnimations(taxi.brightnessAnimations(), brightness, false, true,
                3f, 0.8f, true, false, 0L, 22f);
        assertEquals(0f, brightness.brightness, EPSILON);
    }

    @Test
    void dualMagnetoTranslatedIndicatorAccumulatesAndClamps() {
        var magneto = LightDefinition.parse("""
                {"objectName":"&light_mag","emissive":true,"brightnessAnimations":[
                  {"animationType":"translation","variable":"engine_magneto_1",
                   "axis":[0.0,1.0,0.0],"clampMin":0,"clampMax":1},
                  {"animationType":"translation","variable":"unknown_magneto_2",
                   "axis":[0.0,1.0,0.0],"clampMin":0,"clampMax":1}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(magneto.brightnessAnimations(), brightness, true, false,
                30f, 0.5f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON,
                "one live magneto already saturates the shared indicator");

        LightEvaluator.applyAnimations(magneto.brightnessAnimations(), brightness, false, false,
                30f, 0.5f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "both magnetos off leave the indicator at zero");
    }

    @Test
    void visibilityRangeGateTurnsLandingAndTaxiOffAwayFromGround() {
        var landing = LightDefinition.parse("""
                {"objectName":"&LandingLight","emissive":true,"brightnessAnimations":[
                  {"animationType":"visibility","variable":"landing_light",
                   "clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        var taxi = LightDefinition.parse("""
                {"objectName":"&light_taxi","emissive":true,"brightnessAnimations":[
                  {"animationType":"visibility","variable":"taxi_light",
                   "clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, true, true,
                3f, 0.8f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON, "landing range gate passes near ground");
        LightEvaluator.applyAnimations(taxi.brightnessAnimations(), brightness, true, true,
                3f, 0.8f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON, "taxi range gate passes near ground");

        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, true, false,
                30f, 0.8f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "visibility [1,1] must fail when landing_light is zero at altitude");
        LightEvaluator.applyAnimations(taxi.brightnessAnimations(), brightness, true, false,
                30f, 0.8f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "visibility [1,1] must fail when taxi_light is zero at altitude");
        LightEvaluator.applyAnimations(landing.brightnessAnimations(), brightness, false, true,
                3f, 0.8f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON, "master switch still gates visibility");
    }

    @Test
    void fuelVisibilityRangeGateMatchesWarningLamp() {
        var warning = LightDefinition.parse("""
                {"objectName":"&fuellowwarn","emissive":true,"brightnessAnimations":[
                  {"animationType":"visibility","variable":"fuel",
                   "clampMin":0.001,"clampMax":0.15}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(warning.brightnessAnimations(), brightness, true, false,
                30f, 1.0f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON, "full fuel is outside the warning band");
        LightEvaluator.applyAnimations(warning.brightnessAnimations(), brightness, true, false,
                30f, 0.10f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON, "low fuel is inside the warning band");
        LightEvaluator.applyAnimations(warning.brightnessAnimations(), brightness, true, false,
                30f, 0.0f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON, "empty fuel is outside the warning band");
    }

    @Test
    void inhibitorRangeGateOnlySuppressesInsideTheBand() {
        var gearLight = LightDefinition.parse("""
                {"objectName":"&light_gearin","emissive":true,"brightnessAnimations":[
                  {"animationType":"inhibitor","variable":"gear_moving",
                   "clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(gearLight.brightnessAnimations(), brightness, true, false,
                30f, 0.5f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON,
                "a zero inhibitor value is outside [1,1] and does not suppress");
        LightEvaluator.applyAnimations(gearLight.brightnessAnimations(), brightness, true, false,
                30f, 0.5f, true, true, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON,
                "an inhibitor value of one inside [1,1] suppresses the lamp");
    }

    @Test
    void navigationVisibilityRangeGateRespectsTheMasterSwitch() {
        var navigation = LightDefinition.parse("""
                {"objectName":"&NavigationLight_rear","emissive":true,"brightnessAnimations":[
                  {"animationType":"visibility","variable":"navigation_light",
                   "clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();
        LightEvaluator.applyAnimations(navigation.brightnessAnimations(), brightness, true, false,
                40f, 0.5f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON);
        LightEvaluator.applyAnimations(navigation.brightnessAnimations(), brightness, false, false,
                40f, 0.5f, true, false, 0L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON, "the range gate fails when lights are off");
    }

    @Test
    void cycleVisibilityConditionsBlinkStrobeLamps() {
        var strobe = LightDefinition.parse("""
                {"objectName":"&StrobeLight_top","emissive":true,"brightnessAnimations":[
                  {"animationType":"visibility","variable":"strobe_light","clampMin":1,"clampMax":1},
                  {"animationType":"visibility","variable":"10_10_0_cycle","clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();
        LightEvaluator.applyAnimations(strobe.brightnessAnimations(), brightness, true, false,
                40f, 0.5f, true, false, 0L, 0f);
        assertEquals(1f, brightness.brightness, EPSILON, "the on phase is visible");
        LightEvaluator.applyAnimations(strobe.brightnessAnimations(), brightness, true, false,
                40f, 0.5f, true, false, 10L, 0f);
        assertEquals(0f, brightness.brightness, EPSILON, "the off phase must blink the strobe");
    }

    @Test
    void navigationAndStrobeOnlyFollowTheMasterSwitch() {
        assertEquals(1f, LightEvaluator.variable("navigation_light", true, false, 40f, 0.4f,
                true, false, 0L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("strobe_light", true, false, 40f, 0.4f,
                true, false, 0L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("beacon_light", true, true, 0f, 0.4f,
                true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("navigation_light", false, false, 40f, 0.4f,
                true, false, 0L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("strobe_light", false, false, 40f, 0.4f,
                true, false, 0L), EPSILON);
    }

    @Test
    void groundHeadlightsFollowOnlyTheMasterSwitchAndIgnoreAgl() {
        assertEquals(1f, LightEvaluator.variable("headlight", true, false, 128f, 0.4f,
                true, false, 0L, 0f, LightEvaluator.GroundLightState.NONE), EPSILON,
                "a ground headlight must not depend on the near-ground band");
        assertEquals(1f, LightEvaluator.variable("headlights", true, true, 0f, 0.4f,
                true, false, 0L, LightEvaluator.GroundLightState.NONE), EPSILON);
        assertEquals(0f, LightEvaluator.variable("headlight", false, true, 0f, 0.4f,
                true, false, 0L, LightEvaluator.GroundLightState.NONE), EPSILON);
        assertEquals(0f, LightEvaluator.variable("headlight", false, false, 128f, 0.4f,
                true, false, 0L, 0f, LightEvaluator.GroundLightState.NONE), EPSILON);
    }

    @Test
    void brakeLightsLightForPedalBrakingAndHandbrakingEvenWithLightsOff() {
        var brake = LightDefinition.parse("""
                {"objectName":"&BrakeLight","emissive":true,"independent":true,
                 "brightnessAnimations":[{"variable":"brake_light","clampMin":1,"clampMax":1}]}
                """).lights().getFirst();
        assertTrue(brake.independent());
        LightEvaluator.Brightness brightness = new LightEvaluator.Brightness();

        LightEvaluator.applyAnimations(brake.brightnessAnimations(), brightness, false, false,
                40f, 0.5f, true, false, 0L, 0f,
                new LightEvaluator.GroundLightState(true, false, false));
        assertEquals(1f, brightness.brightness, EPSILON,
                "independent brake lamps light while braking with the master switch off");

        LightEvaluator.applyAnimations(brake.brightnessAnimations(), brightness, false, false,
                40f, 0.5f, true, false, 0L, 0f,
                new LightEvaluator.GroundLightState(false, true, false));
        assertEquals(1f, brightness.brightness, EPSILON, "handbraking also lights brake lamps");

        LightEvaluator.applyAnimations(brake.brightnessAnimations(), brightness, true, true,
                0f, 0.5f, true, false, 0L, 0f, LightEvaluator.GroundLightState.NONE);
        assertEquals(0f, brightness.brightness, EPSILON, "no brake input keeps the lamp off");
    }

    @Test
    void reverseLightsFollowTheReversingBit() {
        assertEquals(1f, LightEvaluator.variable("reverse_light", true, false, 30f, 0.5f,
                true, false, 0L, 0f, new LightEvaluator.GroundLightState(false, false, true)),
                EPSILON);
        assertEquals(1f, LightEvaluator.variable("reverse_lights", false, false, 30f, 0.5f,
                true, false, 0L, new LightEvaluator.GroundLightState(false, false, true)),
                EPSILON, "reverse lamps are safety signals and ignore the headlight switch");
        assertEquals(0f, LightEvaluator.variable("reverse_light", true, true, 0f, 0.5f,
                true, false, 0L, 0f, LightEvaluator.GroundLightState.NONE), EPSILON);
    }

    @Test
    void automaticTurnSignalsBlinkWithTheCycleAndHazardOverridesBothSides() {
        LightEvaluator.GroundLightState left =
                new LightEvaluator.GroundLightState(false, false, false, true, false, false);
        LightEvaluator.GroundLightState right =
                new LightEvaluator.GroundLightState(false, false, false, false, true, false);
        LightEvaluator.GroundLightState hazard =
                new LightEvaluator.GroundLightState(false, false, false, false, false, true);

        assertEquals(1f, LightEvaluator.variable("turn_left_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, left), EPSILON, "left indicator ignores the headlight switch");
        assertEquals(0f, LightEvaluator.variable("turn_left_light", true, false, 0f, 0.5f,
                true, false, 0L, 0f, right), EPSILON);
        assertEquals(1f, LightEvaluator.variable("turn_signal_left", false, false, 0f, 0.5f,
                true, false, 0L, 0f, left), EPSILON);
        assertEquals(1f, LightEvaluator.variable("left_turn_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, left), EPSILON);
        assertEquals(1f, LightEvaluator.variable("turn_right_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, right), EPSILON);
        assertEquals(0f, LightEvaluator.variable("turn_right_light", true, false, 0f, 0.5f,
                true, false, 0L, 0f, left), EPSILON);

        assertEquals(1f, LightEvaluator.variable("turn_left_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, hazard), EPSILON, "hazard lights the left side too");
        assertEquals(1f, LightEvaluator.variable("turn_right_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, hazard), EPSILON, "hazard lights the right side too");
        assertEquals(0f, LightEvaluator.variable("hazard_light", true, false, 0f, 0.5f,
                true, false, 0L, 0f, left), EPSILON);
        assertEquals(1f, LightEvaluator.variable("hazard_light", false, false, 0f, 0.5f,
                true, false, 0L, 0f, hazard), EPSILON);

        assertEquals(1f, LightEvaluator.variable("8_8_0_cycle", false, false, 0f, 0.5f,
                true, false, 0L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("8_8_0_cycle", false, false, 0f, 0.5f,
                true, false, 7L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("8_8_0_cycle", false, false, 0f, 0.5f,
                true, false, 8L), EPSILON);
        assertEquals(0f, LightEvaluator.variable("8_8_0_cycle", false, false, 0f, 0.5f,
                true, false, 15L), EPSILON);
        assertEquals(1f, LightEvaluator.variable("8_8_0_cycle", false, false, 0f, 0.5f,
                true, false, 16L), EPSILON);
    }

    @Test
    void hazardTurnsBothIndicatorsOnAndOffInTheSameCyclePhase() {
        var leftLamp = LightDefinition.parse("""
                {"objectName":"&LeftTurn","emissive":true,"independent":true,
                 "brightnessAnimations":[{"variable":"turn_left_light"},
                                         {"variable":"8_8_0_cycle"}]}
                """).lights().getFirst();
        var rightLamp = LightDefinition.parse("""
                {"objectName":"&RightTurn","emissive":true,"independent":true,
                 "brightnessAnimations":[{"variable":"turn_right_light"},
                                         {"variable":"8_8_0_cycle"}]}
                """).lights().getFirst();
        LightEvaluator.Brightness left = new LightEvaluator.Brightness();
        LightEvaluator.Brightness right = new LightEvaluator.Brightness();
        LightEvaluator.GroundLightState hazard =
                new LightEvaluator.GroundLightState(false, false, false, false, false, true);

        LightEvaluator.applyAnimations(leftLamp.brightnessAnimations(), left, false, false,
                30f, 0.5f, true, false, 0L, 0f, hazard);
        LightEvaluator.applyAnimations(rightLamp.brightnessAnimations(), right, false, false,
                30f, 0.5f, true, false, 0L, 0f, hazard);
        assertEquals(1f, left.brightness, EPSILON);
        assertEquals(1f, right.brightness, EPSILON, "both sides blink in the same on phase");

        LightEvaluator.applyAnimations(leftLamp.brightnessAnimations(), left, false, false,
                30f, 0.5f, true, false, 8L, 0f, hazard);
        LightEvaluator.applyAnimations(rightLamp.brightnessAnimations(), right, false, false,
                30f, 0.5f, true, false, 8L, 0f, hazard);
        assertEquals(0f, left.brightness, EPSILON);
        assertEquals(0f, right.brightness, EPSILON, "both sides blink in the same off phase");
    }

    @Test
    void nearGroundHysteresisNeedsTenTicksAboveExit() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertFalse(hysteresis.nearGround());
        assertTrue(hysteresis.update(14.9f), "below 15 blocks the lamp turns on immediately");
        assertTrue(hysteresis.update(17f), "inside the 15..20 band keeps the state");
        for (int i = 0; i < 9; i++) {
            assertTrue(hysteresis.update(20.1f), "exit needs ten continuous ticks above 20");
        }
        assertFalse(hysteresis.update(20.1f));
        assertTrue(hysteresis.update(14.9f), "re-entering is immediate");
    }

    @Test
    void defaultHysteresisUsesFifteenAndTwentyBlocks() {
        NearGroundHysteresis hysteresis = new NearGroundHysteresis();
        assertFalse(hysteresis.update(15.0f), "entering requires a distance strictly below 15");
        assertTrue(hysteresis.update(14.99f));
        assertTrue(hysteresis.update(20.0f), "the exit boundary itself stays in the band");
        for (int i = 0; i < 10; i++) {
            hysteresis.update(20.01f);
        }
        assertFalse(hysteresis.nearGround());
        assertEquals(15f, NearGroundHysteresis.DEFAULT_ENTER_DISTANCE, EPSILON);
        assertEquals(20f, NearGroundHysteresis.DEFAULT_EXIT_DISTANCE, EPSILON);
        assertEquals(10, NearGroundHysteresis.DEFAULT_HOLD_TICKS);
    }
}
