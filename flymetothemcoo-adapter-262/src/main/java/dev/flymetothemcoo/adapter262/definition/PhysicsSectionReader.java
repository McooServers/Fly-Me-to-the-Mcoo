package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.UnknownKeys;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.FlightSimulatorConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.ia.VehicleStat;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;

import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.logDeprecated;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.number;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optBool;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optFloat;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optInt;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optString;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.requireObject;

/**
 * Reads {@code flight_profile}, IA {@code properties}/{@code physics}, runway distances, altitude,
 * afterburner, flight simulator, engine reaction and dimension limits.
 */
final class PhysicsSectionReader {
    private static final String TAKEOFF_ROLL_DISTANCE = "takeoff_roll_distance";
    private static final String LANDING_BRAKE_DISTANCE = "landing_brake_distance";
    /**
     * Fields that are legal inside the modern {@code physics} block. A {@code physics} object that
     * only carries these keys is the v4 shape, not the legacy v1/v2 physics-properties block, so
     * it must not emit a migration warning.
     */
    private static final Set<String> MODERN_PHYSICS_KEYS = Set.of("engine_reaction_speed",
            "ground_taxi_speed", TAKEOFF_ROLL_DISTANCE, LANDING_BRAKE_DISTANCE);

    private PhysicsSectionReader() {
    }

    static String readFlightProfile(JsonObject root, VehicleType type, boolean v3,
                                    boolean strictPack, String sourceLabel, Logger logger) {
        String raw = optString(root, "flight_profile", "");
        if (raw.isEmpty()) {
            return type == VehicleType.AIR
                    ? VehicleDefinition.FLIGHT_PROFILE_AIRPLANE
                    : VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC;
        }
        String normalized = raw.toUpperCase(Locale.ROOT);
        if ("GYRODYNE".equals(normalized)) {
            normalized = VehicleDefinition.FLIGHT_PROFILE_ROTORCRAFT;
        } else if ("QUADROCOPTER".equals(normalized)) {
            normalized = VehicleDefinition.FLIGHT_PROFILE_QUADCOPTER;
        }
        boolean valid;
        if (type == VehicleType.AIR) {
            valid = VehicleDefinition.AIR_FLIGHT_PROFILES.contains(normalized);
        } else {
            valid = VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC.equals(normalized);
        }
        if (!valid) {
            if (v3 || strictPack) {
                throw new IllegalArgumentException("FLIGHT_PROFILE_INVALID: " + raw);
            }
            logger.warn("event=vehicle.compat_field_invalid source={} field=flight_profile value={}",
                    sourceLabel, raw);
            return type == VehicleType.AIR
                    ? VehicleDefinition.FLIGHT_PROFILE_AIRPLANE
                    : VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC;
        }
        return normalized;
    }

    static VehicleProperties readProperties(JsonObject root, int schema, String sourceLabel,
                                            UnknownKeys unknownKeys, Logger logger) {
        JsonObject props = null;
        boolean physicsHasLegacyFields = hasLegacyPhysicsFields(root);
        if (root.has("properties") && root.get("properties").isJsonObject()) {
            props = root.getAsJsonObject("properties");
            if (physicsHasLegacyFields) {
                logDeprecated(sourceLabel, "physics", logger);
            }
        } else if (root.has("physics") && root.get("physics").isJsonObject()) {
            props = root.getAsJsonObject("physics");
            if (physicsHasLegacyFields) {
                logDeprecated(sourceLabel, "physics", logger);
            }
        }
        if (props == null) {
            return new VehicleProperties(Map.of());
        }
        Map<String, Float> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : props.entrySet()) {
            JsonElement value = entry.getValue();
            if ("engine_reaction_speed".equals(entry.getKey()) || (props != root.get("properties")
                    && (TAKEOFF_ROLL_DISTANCE.equals(entry.getKey())
                    || LANDING_BRAKE_DISTANCE.equals(entry.getKey())))) {
                continue;
            }
            if ("ground_taxi_speed".equals(entry.getKey())) {
                Number taxiNumber = number(value, "physics.ground_taxi_speed");
                float taxiSpeed = taxiNumber.floatValue();
                if (!Float.isFinite(taxiSpeed) || taxiSpeed < 0f || taxiSpeed > 20f) {
                    throw new IllegalArgumentException(
                            "PHYSICS_INVALID: ground_taxi_speed must be within [0, 20] m/s");
                }
                overrides.put("groundTaxiSpeed", taxiSpeed);
                continue;
            }
            if (!value.isJsonPrimitive() || !((JsonPrimitive) value).isNumber()) {
                unknownKeys.add("properties." + entry.getKey());
                continue;
            }
            VehicleStat stat = VehicleStat.byName(entry.getKey());
            if (stat == null) {
                unknownKeys.add("properties." + entry.getKey());
                continue;
            }
            float number = value.getAsFloat();
            if (Float.isFinite(number)) {
                overrides.put(entry.getKey(), number);
            } else {
                unknownKeys.add("properties." + entry.getKey());
            }
        }
        // A modern pack may keep a legacy IA `properties` block and still declare the platform's
        // ground_taxi_speed in a separate `physics` block. Read it regardless of which object
        // supplied the IA stats.
        if (props != null && root.has("physics") && root.get("physics").isJsonObject()) {
            JsonObject physics = root.getAsJsonObject("physics");
            if (physics != props && physics.has("ground_taxi_speed")) {
                Number taxiNumber = number(physics.get("ground_taxi_speed"),
                        "physics.ground_taxi_speed");
                float taxiSpeed = taxiNumber.floatValue();
                if (!Float.isFinite(taxiSpeed) || taxiSpeed < 0f || taxiSpeed > 20f) {
                    throw new IllegalArgumentException(
                            "PHYSICS_INVALID: ground_taxi_speed must be within [0, 20] m/s");
                }
                overrides.put("groundTaxiSpeed", taxiSpeed);
            }
        }
        if (schema < 3 && root.has("properties") && physicsHasLegacyFields) {
            logger.warn("event=vehicle.deprecated_field source={} field=physics (properties wins)", sourceLabel);
        }
        return new VehicleProperties(Map.of()).withOverrides(overrides);
    }

    static VehicleProperties readRunwayProperties(JsonObject root, VehicleType type,
                                                  String flightProfile, VehicleProperties properties) {
        if (!(root.get("physics") instanceof JsonObject physics)
                || (!physics.has(TAKEOFF_ROLL_DISTANCE) && !physics.has(LANDING_BRAKE_DISTANCE))) {
            return properties;
        }
        if (type != VehicleType.AIR || !VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(flightProfile)) {
            throw new IllegalArgumentException("PHYSICS_INVALID: runway distances require AIRPLANE");
        }
        Map<String, Float> distances = new LinkedHashMap<>();
        readRunwayDistance(physics, TAKEOFF_ROLL_DISTANCE, VehicleStat.TAKEOFF_ROLL_DISTANCE, distances);
        readRunwayDistance(physics, LANDING_BRAKE_DISTANCE, VehicleStat.LANDING_BRAKE_DISTANCE, distances);
        return properties.withOverrides(distances);
    }

    private static void readRunwayDistance(JsonObject physics, String key, VehicleStat stat,
                                           Map<String, Float> distances) {
        if (!physics.has(key)) {
            return;
        }
        String field = "physics." + key;
        double value = number(physics.get(key), field).doubleValue();
        if (!Double.isFinite(value) || value < 1 || value > 1024) {
            throw new IllegalArgumentException("PHYSICS_INVALID: " + field + " must be within [1, 1024] blocks");
        }
        distances.put(stat.name(), (float) value);
    }

    /**
     * True only when {@code physics} still carries legacy physics-property keys (for example
     * {@code engineSpeed}/{@code rollFactor}) that were migrated to {@code properties}. A modern
     * {@code physics} block with only modern platform fields is not deprecated.
     */
    static boolean hasLegacyPhysicsFields(JsonObject root) {
        if (!root.has("physics") || !root.get("physics").isJsonObject()) {
            return false;
        }
        for (String key : root.getAsJsonObject("physics").keySet()) {
            if (!MODERN_PHYSICS_KEYS.contains(key)) {
                return true;
            }
        }
        return false;
    }

    static double readAltitude(JsonObject root, String sourceLabel, Logger logger) {
        double altitude = 256.0;
        boolean hasAltitude = false;
        if (root.has("altitude")) {
            JsonObject object = requireObject(root, "altitude", "altitude");
            if (object.has("max_y")) {
                altitude = number(object.get("max_y"), "altitude.max_y").doubleValue();
                hasAltitude = true;
            }
        }
        if (root.has("limits") && root.get("limits").isJsonObject()) {
            JsonObject limits = root.getAsJsonObject("limits");
            if (limits.has("max_altitude_y")) {
                double legacy = number(limits.get("max_altitude_y"), "limits.max_altitude_y").doubleValue();
                logger.warn("event=vehicle.deprecated_field source={} field=limits.max_altitude_y", sourceLabel);
                if (!hasAltitude) {
                    altitude = legacy;
                }
            }
        }
        if (!Double.isFinite(altitude) || altitude < -64.0 || altitude > 2048.0) {
            throw new IllegalArgumentException("ALTITUDE_OUT_OF_RANGE: " + altitude);
        }
        return altitude;
    }

    static AfterburnerConfig readAfterburner(JsonObject root) {
        if (!root.has("afterburner") || !root.get("afterburner").isJsonObject()) {
            return AfterburnerConfig.DISABLED;
        }
        JsonObject object = root.getAsJsonObject("afterburner");
        return new AfterburnerConfig(
                optBool(object, "enabled", false),
                optFloat(object, "speed_multiplier", 1.5f),
                optFloat(object, "fuel_multiplier", 2.0f),
                optFloat(object, "max_heat", 0.0f));
    }

    static FlightSimulatorConfig readFlightSimulator(JsonObject root, VehicleType type) {
        if (type == VehicleType.GROUND) {
            return FlightSimulatorConfig.DISABLED;
        }
        if (!root.has("flight_simulator") || !root.get("flight_simulator").isJsonObject()) {
            return FlightSimulatorConfig.AIR_DEFAULT;
        }
        JsonObject object = root.getAsJsonObject("flight_simulator");
        return new FlightSimulatorConfig(optBool(object, "supported", true));
    }

    /**
     * Reads the optional pack-controlled engine spool response. {@code <= 0} keeps the historical
     * {@code acceleration}-derived formula in {@code AirPhysicsSolver}.
     */
    static float readEngineReactionSpeed(JsonObject root) {
        JsonElement element = null;
        if (root.has("physics") && root.get("physics").isJsonObject()) {
            element = root.getAsJsonObject("physics").get("engine_reaction_speed");
        }
        if ((element == null || element.isJsonNull())
                && root.has("properties") && root.get("properties").isJsonObject()) {
            element = root.getAsJsonObject("properties").get("engine_reaction_speed");
        }
        if (element == null || element.isJsonNull()) {
            return 0f;
        }
        Number number = number(element, "engine_reaction_speed");
        float value = number.floatValue();
        if (!Float.isFinite(value) || value < 0f || value > 1000f) {
            throw new IllegalArgumentException(
                    "PHYSICS_INVALID: engine_reaction_speed must be within [0, 1000]");
        }
        return value;
    }

    /**
     * Reads {@code limits.allowed_dimensions}: a single namespaced dimension string or a non-empty
     * array of strings. Malformed declarations reject the whole pack before any snapshot swap.
     */
    static List<String> readAllowedDimensions(JsonElement element) {
        if (element != null && element.isJsonPrimitive()
                && element.getAsJsonPrimitive().isString()) {
            return List.of(normalizeDimension(element.getAsString()));
        }
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException(
                    "LIMITS_INVALID: allowed_dimensions must be a string or array of strings");
        }
        JsonArray array = element.getAsJsonArray();
        if (array.isEmpty()) {
            throw new IllegalArgumentException(
                    "LIMITS_INVALID: allowed_dimensions must not be an empty array");
        }
        List<String> dimensions = new ArrayList<>(array.size());
        for (JsonElement entry : array) {
            if (entry == null || !entry.isJsonPrimitive()
                    || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(
                        "LIMITS_INVALID: allowed_dimensions entries must be strings");
            }
            dimensions.add(normalizeDimension(entry.getAsString()));
        }
        return List.copyOf(dimensions);
    }

    private static String normalizeDimension(String raw) {
        try {
            return VehicleDefinition.normalizeDimensionId(raw);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("LIMITS_INVALID: " + exception.getMessage(), exception);
        }
    }

    /** Reads {@code limits.stall_speed}; only AIRPLANE definitions may declare it. */
    static float readStallSpeed(JsonObject limits, VehicleType type, String flightProfile) {
        float stall = number(limits.get("stall_speed"), "limits.stall_speed").floatValue();
        if (type != VehicleType.AIR || !VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(flightProfile)
                || !Float.isFinite(stall) || stall <= 0f || stall > AirPhysicsSolver.MAX_AIR_SPEED_MPS) {
            throw new IllegalArgumentException("LIMITS_INVALID: limits.stall_speed requires "
                    + "AIRPLANE and a positive speed up to " + AirPhysicsSolver.MAX_AIR_SPEED_MPS + " m/s");
        }
        return stall;
    }

    /** Reads the {@code limits} block's clamped health/ownership/destroy values. */
    record LimitsReadResult(float maxHealth, float minDurability, int maxOwned,
                            int destroyConfirmSeconds, List<String> allowedDimensions) {
    }

    static LimitsReadResult readLimits(JsonObject limits, float defaultMaxHealth,
                                       float defaultMinDurability,
                                       int defaultMaxOwned, int defaultDestroyConfirmSeconds,
                                       String sourceLabel, Logger logger) {
        float maxHealth = defaultMaxHealth;
        float minDurability = defaultMinDurability;
        int maxOwned = defaultMaxOwned;
        int destroyConfirmSeconds = defaultDestroyConfirmSeconds;
        List<String> allowedDimensions = null;
        maxHealth = DefinitionJsonSupport.clampFloat(
                optFloat(limits, "max_health", maxHealth), 1f, 100000f, maxHealth);
        minDurability = DefinitionJsonSupport.clampFloat(
                optFloat(limits, "min_durability", minDurability), 0f, maxHealth, minDurability);
        maxOwned = Math.max(1, Math.min(100, optInt(limits, "max_owned", maxOwned)));
        if (limits.has("destroy_confirm_seconds")) {
            destroyConfirmSeconds = Math.max(1, optInt(limits, "destroy_confirm_seconds", 10));
            logDeprecated(sourceLabel, "destroy_confirm_seconds", logger);
        }
        if (limits.has("allowed_dimensions") && !limits.get("allowed_dimensions").isJsonNull()) {
            allowedDimensions = readAllowedDimensions(limits.get("allowed_dimensions"));
        }
        return new LimitsReadResult(maxHealth, minDurability, maxOwned, destroyConfirmSeconds,
                allowedDimensions);
    }
}