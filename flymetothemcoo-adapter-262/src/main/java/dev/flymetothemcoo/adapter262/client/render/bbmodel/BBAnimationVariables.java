package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.mariuszgromada.math.mxparser.Argument;
import org.mariuszgromada.math.mxparser.License;
import org.mariuszgromada.math.mxparser.mXparser;

/**
 * Animation argument registry ported from ImmersiveAircraft 26.2 (GPL-3.0). All 17 IA variables
 * are registered up front because parsed mXparser {@code Expression}s keep references to the
 * {@link Argument} instances; values are then updated in place each frame without recompilation.
 *
 * <p>Eleven variables are driven by proxy telemetry. The six reserved variables
 * ({@code turret_*}, {@code balloon_*}, {@code chest}) stay at {@code 0.0} so third-party
 * {@code .bbmodel} expressions that reference them always evaluate to a finite number instead of
 * failing or producing {@code NaN}. This class lives in the main source set (it has no Minecraft
 * client dependency) so the registry contract is directly unit-testable.</p>
 */
public final class BBAnimationVariables {
    /** Variables fed every render frame from {@code ProxyTelemetryPayload}/client interpolation. */
    public static final List<String> ACTIVE_VARIABLES = List.of(
            "time",
            "engine_rotation",
            "pressing_interpolated_x",
            "pressing_interpolated_y",
            "pressing_interpolated_z",
            "yaw",
            "pitch",
            "roll",
            "velocity_x",
            "velocity_y",
            "velocity_z");

    /** IA variables kept for compatibility with weapons/balloons/chests, permanently at zero. */
    public static final List<String> RESERVED_VARIABLES = List.of(
            "turret_yaw",
            "turret_pitch",
            "turret_cooldown",
            "balloon_pitch",
            "balloon_roll",
            "chest");

    private static final Map<String, Argument> REGISTRY = new LinkedHashMap<>();

    static {
        // GPL-compatible project; keep mXparser configuration identical to IA 26.2.
        License.iConfirmNonCommercialUse("FlyMeToTheMcoo");
        // Animation values are floats and do not need mXparser's costly decimal correction passes.
        mXparser.disableUlpRounding();
        mXparser.disableCanonicalRounding();
        mXparser.disableAlmostIntRounding();

        ACTIVE_VARIABLES.forEach(BBAnimationVariables::register);
        RESERVED_VARIABLES.forEach(BBAnimationVariables::register);
    }

    private BBAnimationVariables() {
    }

    static Argument[] arguments() {
        return REGISTRY.values().toArray(new Argument[0]);
    }

    public static boolean isRegistered(String name) {
        return REGISTRY.containsKey(name);
    }

    public static void set(String name, float value) {
        Argument argument = REGISTRY.get(name);
        if (argument != null) {
            argument.setArgumentValue(Float.isFinite(value) ? value : 0f);
        }
    }

    /** Current value; used by unit tests and diagnostics. */
    public static float get(String name) {
        Argument argument = REGISTRY.get(name);
        return argument == null ? Float.NaN : (float) argument.getArgumentValue();
    }

    /**
     * Holds the six reserved IA variables at {@code 0.0}. Called by the world renderer before
     * evaluating expressions so a previous frame or a third-party expression can never leave a
     * stale weapon/balloon value behind.
     */
    public static void resetReserved() {
        for (String name : RESERVED_VARIABLES) {
            set(name, 0f);
        }
    }

    private static void register(String name) {
        REGISTRY.computeIfAbsent(name, key -> new Argument("variable_" + key, 0));
    }
}