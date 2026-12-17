package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.mariuszgromada.math.mxparser.Argument;
import org.mariuszgromada.math.mxparser.License;
import org.mariuszgromada.math.mxparser.mXparser;

/**
 * Animation argument registry ported from ImmersiveAircraft 26.2 (GPL-3.0). All variables are
 * registered up front because parsed mXparser {@code Expression}s keep references to the
 * {@link Argument} instances; values are then updated in place each frame without recompilation.
 *
 * <p>Eleven variables are driven by proxy telemetry, six reserved IA variables
 * ({@code turret_*}, {@code balloon_*}, {@code chest}) stay at zero, and thirteen Wave-2 actuator
 * variables are reset every frame before pack data writes them. Expressions that reference an
 * unknown variable are neutralised by {@link BBKeyframe} (finite zero, never {@code NaN}).</p>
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

    /** Pack-declared actuator/throttle inputs; always cleared before each model render. */
    public static final List<String> DYNAMIC_VARIABLES = List.of(
            "door_l",
            "door_r",
            "sidedoor_l",
            "sidedoor_r",
            "landing_gear",
            "gear_hatch",
            "gear_state",
            "lever_stick",
            "lever_stick_z",
            "stick",
            "stick_animation",
            "fly_reheat", "throttle", "flight_phase", "is_taking_off", "is_landing", "takeoff_progress", "landing_progress");

    /**
     * Ground physics variables (P6-2). Written from the smoothed ground telemetry before every
     * world render and reset to zero for airborne vehicles so a ground pack's last frame never
     * leaks into a plane animation.
     */
    public static final List<String> GROUND_VARIABLES = List.of(
            "wheel_spin",
            "wheel_steer",
            "steering_wheel",
            "speed",
            "forward_speed",
            "brake",
            "handbrake",
            "drift_angle",
            "body_pitch_dyn",
            "body_roll_dyn",
            "suspension_fl",
            "suspension_fr",
            "suspension_rl",
            "suspension_rr",
            "on_ground",
            "headlights",
            "brake_lights",
            "reverse_lights",
            "hood",
            "trunk");

    /**
     * Automatic turn/hazard indicator bits (P6-8 batch 14). Kept separate from the stable
     * {@link #GROUND_VARIABLES} list so existing pack-facing variable counts stay unchanged;
     * they are still reset with the rest of the ground channels.
     */
    public static final List<String> SIGNAL_VARIABLES = List.of(
            "turn_left",
            "turn_right",
            "hazard");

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
        DYNAMIC_VARIABLES.forEach(BBAnimationVariables::register);
        GROUND_VARIABLES.forEach(BBAnimationVariables::register);
        SIGNAL_VARIABLES.forEach(BBAnimationVariables::register);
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

    /**
     * Clears every pack-driven actuator variable before each model render. Without this, a vehicle
     * with doors would leak its latest blade/throttle values into the next vehicle submitted in
     * the same frame.
     */
    public static void resetAllDynamic() {
        for (String name : DYNAMIC_VARIABLES) {
            set(name, 0f);
        }
    }

    /** Clears every ground variable; used by previews and by every airborne world render. */
    public static void resetGround() {
        for (String name : GROUND_VARIABLES) {
            set(name, 0f);
        }
        for (String name : SIGNAL_VARIABLES) {
            set(name, 0f);
        }
    }

    private static void register(String name) {
        REGISTRY.computeIfAbsent(name, key -> new Argument("variable_" + key, 0));
    }
}
