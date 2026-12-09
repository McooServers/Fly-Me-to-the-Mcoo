package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import java.util.LinkedHashMap;
import java.util.Map;
import org.mariuszgromada.math.mxparser.Argument;
import org.mariuszgromada.math.mxparser.License;
import org.mariuszgromada.math.mxparser.mXparser;

/**
 * Animation argument registry ported from ImmersiveAircraft 26.2 (GPL-3.0). Expressions keep
 * references to the arguments, so values are updated in place each frame instead of recompiling.
 */
public final class BBAnimationVariables {
    private static final Map<String, Argument> REGISTRY = new LinkedHashMap<>();

    static {
        License.iConfirmNonCommercialUse("FlyMeToTheMcoo");
        mXparser.disableUlpRounding();
        mXparser.disableCanonicalRounding();
        mXparser.disableAlmostIntRounding();

        register("time");
        register("engine_rotation");
        register("pressing_interpolated_x");
        register("pressing_interpolated_y");
        register("pressing_interpolated_z");
        register("yaw");
        register("pitch");
        register("roll");
        register("velocity_x");
        register("velocity_y");
        register("velocity_z");
        register("turret_yaw");
        register("turret_pitch");
        register("turret_cooldown");
        register("balloon_pitch");
        register("balloon_roll");
        register("chest");
    }

    private BBAnimationVariables() {
    }

    static Argument[] arguments() {
        return REGISTRY.values().toArray(new Argument[0]);
    }

    public static void set(String name, float value) {
        Argument argument = REGISTRY.get(name);
        if (argument != null) {
            argument.setArgumentValue(value);
        }
    }

    private static void register(String name) {
        REGISTRY.computeIfAbsent(name, key -> new Argument("variable_" + key, 0));
    }
}