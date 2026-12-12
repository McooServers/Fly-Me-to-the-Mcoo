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

    private LightEvaluator() {
    }

    /** Mutable per-light result, reused by the renderer to avoid per-frame allocations. */
    public static final class Brightness {
        public float brightness = 1f;
        public float translationX;
        public float translationY;
        public float translationZ;

        public void reset() {
            brightness = 1f;
            translationX = 0f;
            translationY = 0f;
            translationZ = 0f;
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
                gearDeployed, gearMoving, tick, 0f);
    }

    private static float variable(String name, boolean lightsOn, boolean nearGround,
                                  float terrainDistance, float fuelRatio, boolean gearDeployed,
                                  boolean gearMoving, long tick, float flightSpeedMps) {
        if (name == null || name.isEmpty()) {
            return 0f;
        }
        String variable = name.trim().toLowerCase(Locale.ROOT);
        return switch (variable) {
            case "navigation_light", "strobe_light", "beacon_light", "running_light",
                 "engines_on", "engines_running" -> lightsOn ? 1f : 0f;
            case "taxi_light", "landing_light" -> lightsOn && nearGround ? 1f : 0f;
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
     * Applies all brightness animations of one light to {@code result}. Visibility multiplies the
     * clamped value; inhibitor multiplies by one minus the clamped value; translation offsets the
     * glow anchor along the animation axis.
     */
    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick) {
        applyAnimations(animations, result, lightsOn, nearGround, terrainDistance,
                fuelRatio, gearDeployed, gearMoving, tick, 0f);
    }

    public static void applyAnimations(List<LightDefinition.BrightnessAnimation> animations,
                                       Brightness result, boolean lightsOn, boolean nearGround,
                                       float terrainDistance, float fuelRatio,
                                       boolean gearDeployed, boolean gearMoving, long tick,
                                       float flightSpeedMps) {
        result.reset();
        if (animations == null || animations.isEmpty()) {
            return;
        }
        for (LightDefinition.BrightnessAnimation animation : animations) {
            if (animation == null) {
                continue;
            }
            float raw = variable(animation.variable(), lightsOn, nearGround, terrainDistance,
                    fuelRatio, gearDeployed, gearMoving, tick, flightSpeedMps);
            if (animation.negated()) {
                raw = 1f - raw;
            }
            float clamped = Math.max(animation.clampMin(),
                    Math.min(animation.clampMax(), raw));
            switch (animation.animationType()) {
                case "inhibitor" -> result.brightness *= 1f - clamped;
                case "translation" -> {
                    float[] axis = animation.axis();
                    result.translationX += axis[0] * clamped * animation.offset();
                    result.translationY += axis[1] * clamped * animation.offset();
                    result.translationZ += axis[2] * clamped * animation.offset();
                }
                default -> result.brightness *= clamped;
            }
        }
        if (!Float.isFinite(result.brightness)) {
            result.brightness = 0f;
        }
        result.brightness = Math.max(0f, result.brightness);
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
