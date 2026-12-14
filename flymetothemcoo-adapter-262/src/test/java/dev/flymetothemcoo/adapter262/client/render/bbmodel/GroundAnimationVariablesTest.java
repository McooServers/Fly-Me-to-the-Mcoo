package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.mariuszgromada.math.mxparser.Expression;

/** P6-2 ground animation variable registry and the prepare-tool expression contract. */
class GroundAnimationVariablesTest {
    @Test
    void registersEveryGroundVariableAndWritesValues() {
        List<String> expected = List.of("wheel_spin", "wheel_steer", "steering_wheel", "speed",
                "forward_speed", "brake", "handbrake", "drift_angle", "body_pitch_dyn",
                "body_roll_dyn", "suspension_fl", "suspension_fr", "suspension_rl",
                "suspension_rr", "on_ground", "headlights", "brake_lights", "reverse_lights",
                "hood", "trunk");
        assertEquals(expected, BBAnimationVariables.GROUND_VARIABLES);
        for (int i = 0; i < expected.size(); i++) {
            String name = expected.get(i);
            assertTrue(BBAnimationVariables.isRegistered(name), "missing ground variable " + name);
            BBAnimationVariables.set(name, i + 0.25f);
            assertEquals(i + 0.25f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }
    }

    @Test
    void resetGroundClearsOnlyGroundVariables() {
        for (String name : BBAnimationVariables.GROUND_VARIABLES) {
            BBAnimationVariables.set(name, 3.5f);
        }
        BBAnimationVariables.set("time", 42f);
        BBAnimationVariables.resetGround();
        for (String name : BBAnimationVariables.GROUND_VARIABLES) {
            assertEquals(0f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }
        assertEquals(42f, BBAnimationVariables.get("time"), 1.0E-6f,
                "airborne animation variables are deliberately untouched");
    }

    @Test
    void prepareToolExpressionsParseAndEvaluateWithTheRegistry() {
        BBAnimationVariables.set("wheel_steer", 1f);
        BBAnimationVariables.set("wheel_spin", 90f);
        BBAnimationVariables.set("steering_wheel", 0.5f);
        BBAnimationVariables.set("hood", 0f);
        BBAnimationVariables.set("trunk", 0f);

        Expression steering = new Expression("variable_wheel_steer * 28",
                BBAnimationVariables.arguments());
        assertTrue(steering.checkSyntax());
        assertEquals(28.0, steering.calculate(), 1.0E-6);

        Expression wheelSpin = new Expression("variable_wheel_spin",
                BBAnimationVariables.arguments());
        assertTrue(wheelSpin.checkSyntax());
        assertEquals(90.0, wheelSpin.calculate(), 1.0E-6);

        Expression steeringWheel = new Expression("variable_steering_wheel * 180",
                BBAnimationVariables.arguments());
        assertTrue(steeringWheel.checkSyntax());
        assertEquals(90.0, steeringWheel.calculate(), 1.0E-6);

        Expression hood = new Expression("45 * variable_hood",
                BBAnimationVariables.arguments());
        assertTrue(hood.checkSyntax());
        assertEquals(0.0, hood.calculate(), 1.0E-6);

        Expression trunk = new Expression("45 * variable_trunk",
                BBAnimationVariables.arguments());
        assertTrue(trunk.checkSyntax());
        assertEquals(0.0, trunk.calculate(), 1.0E-6);
    }
}
