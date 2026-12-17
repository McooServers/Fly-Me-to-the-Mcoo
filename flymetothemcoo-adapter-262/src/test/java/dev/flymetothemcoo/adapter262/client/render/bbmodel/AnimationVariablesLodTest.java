package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.joml.Vector3f;
import org.mariuszgromada.math.mxparser.Expression;

/**
 * Animation registry, mXparser safety, and data-driven LOD selection.
 */
class AnimationVariablesLodTest {
    @Test
    void registersAllAnimationVariables() {
        assertEquals(55, BBAnimationVariables.ACTIVE_VARIABLES.size()
                + BBAnimationVariables.RESERVED_VARIABLES.size()
                + BBAnimationVariables.DYNAMIC_VARIABLES.size()
                + BBAnimationVariables.GROUND_VARIABLES.size());
        assertEquals(11, BBAnimationVariables.ACTIVE_VARIABLES.size());
        assertEquals(6, BBAnimationVariables.RESERVED_VARIABLES.size());
        assertEquals(18, BBAnimationVariables.DYNAMIC_VARIABLES.size());
        assertEquals(20, BBAnimationVariables.GROUND_VARIABLES.size());

        Set<String> all = new HashSet<>(BBAnimationVariables.ACTIVE_VARIABLES);
        all.addAll(BBAnimationVariables.RESERVED_VARIABLES);
        all.addAll(BBAnimationVariables.DYNAMIC_VARIABLES);
        all.addAll(BBAnimationVariables.GROUND_VARIABLES);
        assertEquals(55, all.size(), "variable names must be unique");
        for (String name : all) {
            assertTrue(BBAnimationVariables.isRegistered(name), "missing variable " + name);
        }
        assertEquals(List.of("door_l", "door_r", "sidedoor_l", "sidedoor_r", "landing_gear",
                "gear_hatch", "gear_state", "lever_stick", "lever_stick_z", "stick",
                "stick_animation", "fly_reheat", "throttle", "flight_phase", "is_taking_off", "is_landing",
                "takeoff_progress", "landing_progress"), BBAnimationVariables.DYNAMIC_VARIABLES);
        assertEquals(List.of("turret_yaw", "turret_pitch", "turret_cooldown",
                "balloon_pitch", "balloon_roll", "chest"),
                BBAnimationVariables.RESERVED_VARIABLES);
    }

    @Test
    void activeVariablesAcceptTelemetryAndReservedVariablesStayAtZero() {
        for (int i = 0; i < BBAnimationVariables.ACTIVE_VARIABLES.size(); i++) {
            String name = BBAnimationVariables.ACTIVE_VARIABLES.get(i);
            BBAnimationVariables.set(name, i + 0.5f);
            assertEquals(i + 0.5f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }

        // A stale/third-party write must be neutralised by resetReserved before every frame.
        for (String name : BBAnimationVariables.RESERVED_VARIABLES) {
            BBAnimationVariables.set(name, 9.5f);
            assertEquals(9.5f, BBAnimationVariables.get(name), 1.0E-6f);
        }
        BBAnimationVariables.resetReserved();
        for (String name : BBAnimationVariables.RESERVED_VARIABLES) {
            assertEquals(0f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }
    }

    @Test
    void dynamicActuatorVariablesAreClearedEveryFrame() {
        for (String name : BBAnimationVariables.DYNAMIC_VARIABLES) {
            BBAnimationVariables.set(name, 3.25f);
            assertEquals(3.25f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }
        BBAnimationVariables.resetAllDynamic();
        for (String name : BBAnimationVariables.DYNAMIC_VARIABLES) {
            assertEquals(0f, BBAnimationVariables.get(name), 1.0E-6f, name);
        }
        // Telemetry variables are deliberately untouched.
        BBAnimationVariables.set("time", 42f);
        BBAnimationVariables.resetAllDynamic();
        assertEquals(42f, BBAnimationVariables.get("time"), 1.0E-6f);
    }

    @Test
    void mxparserExpressionsUsingReservedVariablesRemainFinite() {
        BBAnimationVariables.set("time", 12.5f);
        BBAnimationVariables.set("engine_rotation", 321.25f);
        BBAnimationVariables.set("pressing_interpolated_x", -0.4f);
        BBAnimationVariables.set("velocity_y", 0.75f);
        BBAnimationVariables.resetReserved();

        Expression active = new Expression(
                "variable_engine_rotation + 100 * variable_pressing_interpolated_x"
                        + " + sin(variable_time) + variable_velocity_y",
                BBAnimationVariables.arguments());
        assertTrue(active.checkSyntax());
        assertFinite(active.calculate(), "active expression");

        Expression reserved = new Expression(
                "variable_turret_yaw + variable_turret_pitch + variable_turret_cooldown"
                        + " + variable_balloon_pitch + variable_balloon_roll + variable_chest",
                BBAnimationVariables.arguments());
        assertTrue(reserved.checkSyntax());
        double value = reserved.calculate();
        assertFinite(value, "reserved expression");
        assertEquals(0.0, value, 1.0E-9);

        // IA bbmodel expressions use variable.<name>; BBKeyframe rewrites that to the registry form.
        Expression dotForm = new Expression("variable.time + variable.chest",
                BBAnimationVariables.arguments());
        assertFalse(dotForm.checkSyntax(), "raw dot form is expected to be rewritten before parsing");
    }

    @Test
    void unknownOrNonFiniteKeyframeExpressionsFallBackToZero() {
        BBKeyframe unknown = new BBKeyframe(keyframe("variable.unknown_widget + 5"));
        assertVectorFinite(unknown.evaluate());
        assertEquals(0f, unknown.evaluate().x, 1.0E-6f);

        BBKeyframe division = new BBKeyframe(keyframe("1 / 0"));
        assertVectorFinite(division.evaluate());

        BBKeyframe squareRoot = new BBKeyframe(keyframe("sqrt(-1)"));
        assertVectorFinite(squareRoot.evaluate());

        BBKeyframe valid = new BBKeyframe(keyframe("variable.time + 2"));
        BBAnimationVariables.set("time", 3f);
        assertEquals(5f, valid.evaluate().x, 1.0E-4f);
    }

    @Test
    void lodSwitchesAtTheSyncedThresholdAndFallsBackWithoutLod1() {
        LodSelection near = LodSelection.select(19.5f * 19.5f, 20.0f, true);
        assertTrue(near.renderLod0());
        assertFalse(near.renderLod1());

        // Exactly at the configured distance counts as far (>= threshold).
        LodSelection far = LodSelection.select(20.0f * 20.0f, 20.0f, true);
        assertFalse(far.renderLod0());
        assertTrue(far.renderLod1());
        assertTrue(far.lod1Available());

        LodSelection beyondNoLod1 = LodSelection.select(64.0f * 64.0f, 20.0f, false);
        assertTrue(beyondNoLod1.renderLod0(), "no lod1 bone must gracefully keep lod0");
        assertFalse(beyondNoLod1.renderLod1());

        assertTrue(LodSelection.select(100.0f * 100.0f, 0f, true).renderLod0(),
                "lod_distance=0 disables LOD");
        assertTrue(LodSelection.select(100.0f * 100.0f, Float.NaN, true).renderLod0());
        assertTrue(LodSelection.select(Float.NaN, 20f, true).renderLod0());
        assertTrue(LodSelection.select(-4f, 20f, true).renderLod0());

        assertTrue(LodSelection.of(true, true).renderLod0());
        assertTrue(LodSelection.of(false, false).renderLod0());
    }

    private static JsonObject keyframe(String xExpression) {
        return JsonParser.parseString("""
                {"channel":"rotation","time":0,
                 "data_points":[{"x":"%s","y":"0","z":"0"}]}
                """.formatted(xExpression)).getAsJsonObject();
    }

    private static void assertVectorFinite(Vector3f vector) {
        assertTrue(Float.isFinite(vector.x), "x must be finite");
        assertTrue(Float.isFinite(vector.y), "y must be finite");
        assertTrue(Float.isFinite(vector.z), "z must be finite");
    }

    private static void assertFinite(double value, String label) {
        assertFalse(Double.isNaN(value), label + " produced NaN");
        assertFalse(Double.isInfinite(value), label + " produced Infinity");
    }
}
