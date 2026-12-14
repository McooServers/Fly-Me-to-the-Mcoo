package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;

/**
 * Shared JSON reader primitives and validation constants for {@link DefinitionLoader}. Keeping the
 * low-level readers here lets the section readers stay cohesive without duplicating the same number,
 * string and triplet parsing rules.
 */
final class DefinitionJsonSupport {
    static final Set<String> KNOWN_ANIMATION_VARIABLES = Set.of(
            "time", "engine_rotation", "pressing_interpolated_x", "pressing_interpolated_y",
            "pressing_interpolated_z", "yaw", "pitch", "roll", "velocity_x", "velocity_y",
            "velocity_z", "turret_yaw", "turret_pitch", "turret_cooldown", "balloon_pitch",
            "balloon_roll", "chest", "door_l", "door_r", "sidedoor_l", "sidedoor_r",
            "landing_gear", "gear_hatch", "gear_state", "lever_stick", "lever_stick_z",
            "stick", "stick_animation", "throttle",
            // P6-2 ground physics variables, exactly matching BBAnimationVariables.
            "wheel_spin", "wheel_steer", "steering_wheel", "speed", "forward_speed",
            "brake", "handbrake", "drift_angle", "body_pitch_dyn", "body_roll_dyn",
            "suspension_fl", "suspension_fr", "suspension_rl", "suspension_rr",
            "on_ground", "headlights", "brake_lights", "reverse_lights", "hood", "trunk");

    private DefinitionJsonSupport() {
    }

    static String requireString(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            throw new IllegalArgumentException("missing required field: " + key);
        }
        return obj.get(key).getAsString();
    }

    static JsonObject requireObject(JsonElement element, String what) {
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an object");
        }
        return element.getAsJsonObject();
    }

    static JsonArray requireArray(JsonElement element, String what) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be an array");
        }
        return element.getAsJsonArray();
    }

    static JsonObject requireObject(JsonObject obj, String key, String what) {
        JsonElement element = obj.get(key);
        return requireObject(element, what);
    }

    static Number number(JsonElement element, String what) {
        if (element == null || !element.isJsonPrimitive()
                || !((JsonPrimitive) element).isNumber()) {
            throw new IllegalArgumentException("JSON_TYPE_INVALID: " + what + " must be a number");
        }
        return element.getAsNumber();
    }

    static float numberAt(JsonArray array, int index, float fallback) {
        if (index >= array.size()) {
            return fallback;
        }
        JsonElement element = array.get(index);
        return element.isJsonPrimitive() && ((JsonPrimitive) element).isNumber()
                ? element.getAsFloat() : fallback;
    }

    static String optString(JsonObject obj, String key, String fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : fallback;
    }

    static int optInt(JsonObject obj, String key, int fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsInt() : fallback;
    }

    static float optFloat(JsonObject obj, String key, float fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsFloat() : fallback;
    }

    static boolean optBool(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsBoolean() : fallback;
    }

    static float[] readTriplet(JsonElement element, float fallbackX, float fallbackY,
                               float fallbackZ) {
        if (element == null || element.isJsonNull()) {
            return new float[] {fallbackX, fallbackY, fallbackZ};
        }
        JsonArray array = requireArray(element, "triplet");
        if (array.size() != 3) {
            throw new IllegalArgumentException("triplet must have 3 values");
        }
        float[] result = new float[3];
        for (int i = 0; i < 3; i++) {
            JsonElement entry = array.get(i);
            if (!entry.isJsonPrimitive() || !((JsonPrimitive) entry).isNumber()) {
                throw new IllegalArgumentException("triplet must contain numbers");
            }
            result[i] = entry.getAsFloat();
        }
        return result;
    }

    static List<String> readStringArray(JsonElement element, int limit, String field) {
        if (element == null || element.isJsonNull()) {
            return List.of();
        }
        JsonArray array = requireArray(element, field);
        if (array.size() > limit) {
            throw new IllegalArgumentException(field + " exceeds " + limit);
        }
        List<String> result = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            JsonElement entry = array.get(i);
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(field + " entries must be strings");
            }
            result.add(entry.getAsString());
        }
        return result;
    }

    static String firstString(JsonObject object, String key, String alias) {
        String value = optString(object, key, "");
        return value.isEmpty() ? optString(object, alias, "") : value;
    }

    static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element != null && !element.isJsonNull()) {
                return element;
            }
        }
        return null;
    }

    static float clampFloat(float value, float minimum, float maximum, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }

    /** Strict {@code >= 0} numeric pack value; rejects NaN, infinities and negatives. */
    static float readNonNegativeFloat(JsonElement element, String what) {
        if (element == null || !element.isJsonPrimitive()
                || !((JsonPrimitive) element).isNumber()) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + what + " must be a number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value) || value < 0f) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + what + " must be finite and >= 0");
        }
        return value;
    }

    /**
     * Reads an optional finite float. {@code nullIsAbsent} preserves the historical per-section
     * contract: sound fields treat an explicit JSON {@code null} as omitted, trail fields reject it.
     */
    static float finiteFloat(JsonObject object, String key, float fallback, boolean nullIsAbsent,
                             String errorPrefix) {
        JsonElement element = object.get(key);
        if (element == null || (nullIsAbsent && element.isJsonNull())) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !((JsonPrimitive) element).isNumber()) {
            throw new IllegalArgumentException(errorPrefix + ": " + key + " must be a finite number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(errorPrefix + ": " + key + " must be a finite number");
        }
        return value;
    }

    static float readSoundNumber(JsonObject object, String key, float fallback, float minimum,
                                 float maximum) {
        float value = finiteFloat(object, key, fallback, true, "SOUND_INVALID");
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException("SOUND_INVALID: " + key + " must be within ["
                    + minimum + ", " + maximum + "]");
        }
        return value;
    }

    static float readTrailNumber(JsonObject object, String key, float fallback) {
        return finiteFloat(object, key, fallback, false, "TRAILS_INVALID");
    }

    static int readTrailInt(JsonObject object, String key, int fallback) {
        return Math.round(finiteFloat(object, key, fallback, false, "TRAILS_INVALID"));
    }

    static void logDeprecated(String sourceLabel, String field, Logger logger) {
        logger.warn("event=vehicle.deprecated_field source={} field={}", sourceLabel, field);
    }

    static final class UnknownKeys {
        private final Set<String> keys = new LinkedHashSet<>();

        void add(String key) {
            keys.add(key);
        }

        void flush(String sourceLabel, Logger logger) {
            int reported = 0;
            for (String key : keys) {
                if (reported >= 16) {
                    logger.warn("event=vehicle.unknown_field source={} suppressed={}",
                            sourceLabel, keys.size() - 16);
                    return;
                }
                logger.warn("event=vehicle.unknown_field source={} field={}", sourceLabel, key);
                reported++;
            }
        }
    }
}