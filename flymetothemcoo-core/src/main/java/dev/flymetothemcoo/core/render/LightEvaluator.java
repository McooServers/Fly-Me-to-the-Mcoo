package dev.flymetothemcoo.core.render;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java evaluator for pack light brightness variables and brightness animations.
 *
 * <p>All variables are safely total: unknown names and malformed cycle declarations evaluate to
 * {@code 0}, so a third-party lights JSON can never inject {@code NaN} into the renderer.</p>
 */
public final class LightEvaluator {
    private static final Map<String, CycleVariable> CYCLE_CACHE = new HashMap<>();
    private static final CycleVariable INVALID = new CycleVariable(0, 0, 0);
    private static final GroundLightState NO_GROUND_STATE = GroundLightState.NONE;

    private LightEvaluator() {
    }

    /**
     * Ground-only lamp context. Brake lights also light up while the handbrake is engaged, and
     * neither the master switch nor the near-ground hysteresis gates brake/reverse lamps: they
     * are safety signals and stay independent of the headlight switch.
     *
     * <p>P6-8 batch 14 adds the automatic turn signals and hazard lamps. Hazards win over a
     * single side: {@code turn_left}/{@code turn_right} are combined with {@code hazard} by the
     * evaluator, so both sides blink in the exact same phase when the durability is below 20%.
     * The legacy three-argument constructor stays available for old call sites and tests.</p>
     */
    public record GroundLightState(boolean braking, boolean handbraking, boolean reversing,
                                   boolean turnLeft, boolean turnRight, boolean hazard) {
        /** Self-contained sentinel: never references the enclosing class's static field. */
        public static final GroundLightState NONE =
                new GroundLightState(false, false, false, false, false, false);

        /** Legacy air/ground constructor: no turn signals, no hazard. */
        public GroundLightState(boolean braking, boolean handbraking, boolean reversing) {
            this(braking, handbraking, reversing, false, false, false);
        }

        public GroundLightState {
            // Records are value carriers; the renderer only feeds authoritative solver bits.
        }
    }

    /** Mutable per-light result, reused by the renderer to avoid per-frame allocations. */
    public static final class Brightness {
        public float brightness = 1f;

        public void reset() {
            brightness = 1f;
        }
    }

    /**
     * Evaluates one variable. {@code lightsOn} gates every lamp; taxi/landing lights additionally
     * require the near-ground hysteresis to be active.
     */
    public static float variable(String name, boolean lightsOn, boolean nearGround,
                                 float terrainDistance, float fuelRatio, boolean gearDeployed,
                                 boolean gearMoving, long tick) {
        return variable(name, lightsOn, nearGround, terrainDistance, fuelRatio,
                gearDeployed, gearMoving, tick, 0f, NO_GROUND_STATE);
    }

    /** Airborne overload kept byte-compatible with the pre-P6-2 call sites. */
    public static float variable(String name, boolean lightsOn, boolean nearGround,
                                 float terrainDistance, float fuelRatio, boolean gearDeployed,
                                 boolean gearMoving, long tick, float flightSpeedMps) {
        return variable(name, lightsOn, nearGround, terrainDistance, fuelRatio,
                gearDeployed, gearMoving, tick, flightSpeedMps, NO_GROUND_STATE);
    }

    /** Ground overload for callers that do not carry the airborne speed scalar. */
    public static float variable(String name, boolean lightsOn, boolean nearGround,
                                 float terrainDistance, float fuelRatio, boolean gearDeployed,
                                 boolean gearMoving, long tick, GroundLightState ground) {
        return variable(name, lightsOn, nearGround, terrainDistance, fuelRatio,
                gearDeployed, gearMoving, tick, 0f, ground == null ? NO_GROUND_STATE : ground);
    }

    /**
     * Evaluates one variable with both the airborne speed scalar and the ground lamp bits.
     *
     * <p>{@code headlight}/{@code headlights} follow only {@code lightsOn} and deliberately ignore
     * the AGL hysteresis (a ground vehicle turns its headlights on with {@code L} at any terrain
     * distance). {@code brake_light}/{@code brake_lights} light for pedal braking or handbraking;
     * {@code reverse_light}/{@code reverse_lights} light while reversing. The automatic turn
     * signals ({@code turn_left_light}/{@code turn_right_light}) also light for a hazard state,
     * so the {@code 8_8_0_cycle} modifier blinks both sides in the same phase.</p>
     */
    public static float variable(String name, boolean lightsOn, boolean nearGround,
                                 float terrainDistance, float fuelRatio, boolean gearDeployed,
                                 boolean gearMoving, long tick, float flightSpeedMps,
                                 GroundLightState ground) {
        if (name == null || name.isEmpty()) {
            return 0f;
        }
        GroundLightState groundState = ground == null ? NO_GROUND_STATE : ground;
        String variable = name.trim().toLowerCase(Locale.ROOT);
        return switch (variable) {
            case "navigation_light", "strobe_light", "beacon_light", "running_light",
                 "engines_on", "engines_running" -> lightsOn ? 1f : 0f;
            case "taxi_light", "landing_light" -> lightsOn && nearGround ? 1f : 0f;
            case "headlight", "headlights" -> lightsOn ? 1f : 0f;
            case "brake_light", "brake_lights" ->
                    groundState.braking() || groundState.handbraking() ? 1f : 0f;
            case "reverse_light", "reverse_lights" -> groundState.reversing() ? 1f : 0f;
            case "turn_left_light", "turn_signal_left", "left_turn_light" ->
                    groundState.hazard() || groundState.turnLeft() ? 1f : 0f;
            case "turn_right_light", "turn_signal_right", "right_turn_light" ->
                    groundState.hazard() || groundState.turnRight() ? 1f : 0f;
            case "hazard_light", "hazard_lights" -> groundState.hazard() ? 1f : 0f;
            case "terrain_distance" -> clampFinite(Math.max(0f, terrainDistance));
            case "flight_speed" -> clamp01(clampFinite(flightSpeedMps) / 8f);
            case "fuel" -> clamp01(fuelRatio);
            case "electric_power" -> lightsOn ? 14f : 12f;
            case "gear_setpoint" -> gearDeployed ? 0f : 1f;
            case "gear_moving" -> gearMoving ? 1f : 0f;
            default -> evaluatePrefixed(variable, lightsOn, tick);
        };
    }

    private static float evaluatePrefixed(String variable, boolean lightsOn, long tick) {
        if (variable.startsWith("engine_magneto")
                || variable.startsWith("engine_running")
                || variable.startsWith("engine_starter")) {
            return lightsOn ? 1f : 0f;
        }
        if (variable.endsWith("_cycle")) {
            CycleVariable cycle = cycle(variable);
            if (cycle == INVALID || cycle.off < 0 || cycle.on <= 0) {
                return 0f;
            }
            int period = cycle.on + cycle.off;
            if (period <= 0) {
                return 0f;
            }
            long phase = Math.floorMod(tick + cycle.offset, period);
            return phase < cycle.on ? 1f : 0f;
        }
        return 0f;
    }

    /**
     * Applies all brightness animations of one light to {@code result}.
     *
     * <p>{@code visibility}/{@code inhibitor} conditions with an authored point or positive-min
     * range (for example {@code [1,1]}, {@code [0,0]}, {@code [0.001,0.15]}) are boolean
     * membership gates; a range starting at zero with a positive max is a continuous dimmer, so
     * droplet's {@code flight_speed} ring still fades instead of snapping. {@code translation}
     * contributes the Civilian Aviation brightness scalar: the {@code y} axis accumulates, the
     * {@code x} axis multiplies and the {@code z} axis replaces, matching the authored packs
     * where {@code axis: [0, 0.9, 0]} means "lamp on at 0.9" instead of a model-space offset.
     * Without any translation condition the visibility-only result is kept.</p>
     */
    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick) {
        applyAnimations(animations, result, lightsOn, nearGround, terrainDistance,
                fuelRatio, gearDeployed, gearMoving, tick, 0f, NO_GROUND_STATE);
    }

    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick,
                                       float flightSpeedMps) {
        applyAnimations(animations, result, lightsOn, nearGround, terrainDistance,
                fuelRatio, gearDeployed, gearMoving, tick, flightSpeedMps, NO_GROUND_STATE);
    }

    /** Ground overload for callers that do not carry the airborne speed scalar. */
    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick,
                                       GroundLightState ground) {
        applyAnimations(animations, result, lightsOn, nearGround, terrainDistance,
                fuelRatio, gearDeployed, gearMoving, tick, 0f,
                ground == null ? NO_GROUND_STATE : ground);
    }

    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick,
                                       float flightSpeedMps, GroundLightState ground) {
        result.reset();
        if (animations == null || animations.isEmpty()) {
            return;
        }
        GroundLightState groundState = ground == null ? NO_GROUND_STATE : ground;
        float gate = 1f;
        float translated = 0f;
        boolean hasTranslation = false;
        for (LightDefinition.BrightnessAnimation animation : animations) {
            if (animation == null) {
                continue;
            }
            float raw = variable(animation.variable(), lightsOn, nearGround, terrainDistance,
                    fuelRatio, gearDeployed, gearMoving, tick, flightSpeedMps, groundState);
            if (animation.negated()) {
                raw = 1f - raw;
            }
            // MTS/IV range-gate conditions (for example [1,1], [0,0] or [0.001,0.15]) are
            // boolean membership tests; only [0, positive] conditions are continuous dimmers
            // used by lamps such as droplet's flight_speed ring.
            boolean rangeGate = animation.clampMin() > 0f || animation.clampMax() == 0f;
            float clamped = Math.max(0f, Math.min(animation.clampMax(), raw));
            switch (animation.animationType()) {
                case "inhibitor" -> gate *= rangeGate
                        ? (inRange(animation, raw) ? 0f : 1f)
                        : (1f - clamped);
                case "visibility" -> gate *= rangeGate
                        ? (inRange(animation, raw) ? 1f : 0f)
                        : clamped;
                case "translation" -> {
                    hasTranslation = true;
                    float[] axis = animation.axis();
                    float offset = animation.offset();
                    if (axis[1] != 0f) {
                        translated += clampToAnimation(animation, raw * axis[1] + offset);
                    }
                    if (axis[0] != 0f) {
                        translated *= clampToAnimation(animation, raw * axis[0] + offset);
                    }
                    if (axis[2] != 0f) {
                        translated = clampToAnimation(animation, raw * axis[2] + offset);
                    }
                }
                default -> gate *= clamped;
            }
        }
        float brightness = hasTranslation ? translated * gate : gate;
        result.brightness = clamp01(brightness);
    }

    private static float clampToAnimation(LightDefinition.BrightnessAnimation animation,
                                          float value) {
        return Math.max(animation.clampMin(), Math.min(animation.clampMax(), value));
    }

    private static boolean inRange(LightDefinition.BrightnessAnimation animation, float value) {
        return value >= animation.clampMin() && value <= animation.clampMax();
    }

    private static CycleVariable cycle(String variable) {
        CycleVariable cached = CYCLE_CACHE.get(variable);
        if (cached != null) {
            return cached;
        }
        String body = variable.substring(0, variable.length() - "_cycle".length());
        String[] parts = body.split("_");
        CycleVariable parsed = INVALID;
        if (parts.length >= 3) {
            try {
                int on = Integer.parseInt(parts[parts.length - 3]);
                int off = Integer.parseInt(parts[parts.length - 2]);
                int offset = Integer.parseInt(parts[parts.length - 1]);
                if (on > 0 && off >= 0) {
                    parsed = new CycleVariable(on, off, offset);
                }
            } catch (NumberFormatException ignored) {
                parsed = INVALID;
            }
        }
        CYCLE_CACHE.put(variable, parsed);
        return parsed;
    }

    private static float clamp01(float value) {
        return clampFinite(Math.max(0f, Math.min(1f, value)));
    }

    private static float clampFinite(float value) {
        return Float.isFinite(value) ? value : 0f;
    }

    private static final class CycleVariable {
        private final int on;
        private final int off;
        private final int offset;

        private CycleVariable(int on, int off, int offset) {
            this.on = on;
            this.off = off;
            this.offset = offset;
        }
    }
}
