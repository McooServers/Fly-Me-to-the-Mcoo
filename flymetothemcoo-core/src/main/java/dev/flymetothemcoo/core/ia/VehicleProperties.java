package dev.flymetothemcoo.core.ia;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java stat container ported from ImmersiveAircraft 26.2 {@code VehicleProperties} (GPL-3.0).
 */
public final class VehicleProperties {
    private final Map<VehicleStat, Float> baseValues;

    public VehicleProperties(Map<VehicleStat, Float> baseValues) {
        this.baseValues = baseValues == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(baseValues));
    }

    public float get(VehicleStat stat) {
        return baseValues.getOrDefault(stat, stat.defaultValue());
    }

    public float getAdditive(VehicleStat stat) {
        return baseValues.getOrDefault(stat, stat.defaultValue());
    }

    public Map<VehicleStat, Float> rawValues() {
        return baseValues;
    }

    public VehicleProperties withOverrides(Map<String, Float> overrides) {
        if (overrides == null || overrides.isEmpty()) {
            return this;
        }
        Map<VehicleStat, Float> merged = new LinkedHashMap<>(baseValues);
        for (Map.Entry<String, Float> entry : overrides.entrySet()) {
            VehicleStat stat = switch (entry.getKey()) {
                case null -> null;
                case "groundTaxiSpeed" -> VehicleStat.GROUND_TAXI_SPEED;
                case "takeoffRollDistance" -> VehicleStat.TAKEOFF_ROLL_DISTANCE;
                case "landingBrakeDistance" -> VehicleStat.LANDING_BRAKE_DISTANCE;
                case "stallSpeed" -> VehicleStat.STALL_SPEED;
                default -> VehicleStat.byName(entry.getKey());
            };
            if (stat != null && entry.getValue() != null && Float.isFinite(entry.getValue())) {
                merged.put(stat, entry.getValue());
            }
        }
        return new VehicleProperties(merged);
    }

    /**
     * Exact IA 26.2 {@code bamboo_hopper.json} defaults.
     */
    public static VehicleProperties bambooHopperDefaults() {
        Map<VehicleStat, Float> map = new LinkedHashMap<>();
        map.put(VehicleStat.FUEL, 1.5f);
        map.put(VehicleStat.YAW_SPEED, 3.5f);
        map.put(VehicleStat.PITCH_SPEED, 3.5f);
        map.put(VehicleStat.ENGINE_SPEED, 0.025f);
        map.put(VehicleStat.ACCELERATION, 0.8f);
        map.put(VehicleStat.FRICTION, 0.001f);
        map.put(VehicleStat.HORIZONTAL_DECAY, 0.99f);
        map.put(VehicleStat.VERTICAL_DECAY, 0.985f);
        map.put(VehicleStat.BRAKE_FACTOR, 0.96f);
        map.put(VehicleStat.PUSH_SPEED, 0.02f);
        map.put(VehicleStat.GLIDE_FACTOR, 0.075f);
        map.put(VehicleStat.LIFT, 0.18f);
        map.put(VehicleStat.ROLL_FACTOR, 30.0f);
        map.put(VehicleStat.GROUND_PITCH, 1.0f);
        map.put(VehicleStat.WIND, 0.04f);
        map.put(VehicleStat.MASS, 2.0f);
        map.put(VehicleStat.GROUND_FRICTION, 0.85f);
        map.put(VehicleStat.WATER_FRICTION, 0.95f);
        return new VehicleProperties(map);
    }

    /**
     * Exact IA 26.2 {@code biplane.json} defaults.
     */
    public static VehicleProperties biplaneDefaults() {
        Map<VehicleStat, Float> map = new LinkedHashMap<>();
        map.put(VehicleStat.FUEL, 1.25f);
        map.put(VehicleStat.YAW_SPEED, 5.0f);
        map.put(VehicleStat.PITCH_SPEED, 4.0f);
        map.put(VehicleStat.ENGINE_SPEED, 0.0275f);
        map.put(VehicleStat.FRICTION, 0.001f);
        map.put(VehicleStat.HORIZONTAL_DECAY, 0.995f);
        map.put(VehicleStat.VERTICAL_DECAY, 0.995f);
        map.put(VehicleStat.GROUND_FRICTION, 0.85f);
        map.put(VehicleStat.BRAKE_FACTOR, 0.98f);
        map.put(VehicleStat.PUSH_SPEED, 0.03f);
        map.put(VehicleStat.GLIDE_FACTOR, 0.05f);
        map.put(VehicleStat.LIFT, 0.15f);
        map.put(VehicleStat.ROLL_FACTOR, 45.0f);
        map.put(VehicleStat.GROUND_PITCH, 4.0f);
        map.put(VehicleStat.WIND, 0.025f);
        map.put(VehicleStat.MASS, 1.0f);
        return new VehicleProperties(map);
    }
}
