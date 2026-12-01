package dev.flymetothemcoo.core;

/**
 * Pure-Java flight profile. G4 ships one generic air profile; G5 replaces it with values loaded
 * from {@code config/flymetothemcoo/vehicles/<id>/vehicle.json}.
 */
public record VehicleProfile(
        float maxSpeed,
        float engineAcceleration,
        float lift,
        float gravity,
        float drag,
        float brakeDrag,
        float glideDrag,
        float yawRateDegrees,
        float pitchRateDegrees,
        float rollFactor,
        float fuelCapacity,
        float fuelPerSecond,
        float maxHealth) {

    public static VehicleProfile defaultAir() {
        return new VehicleProfile(24f, 9f, 6.2f, 6.0f, 0.55f, 4.2f, 0.85f,
                95f, 60f, 22f, 100f, 1.5f, 100f);
    }

    public VehicleProfile {
        if (maxSpeed <= 0f || engineAcceleration <= 0f || fuelCapacity <= 0f
                || fuelPerSecond < 0f || maxHealth <= 0f) {
            throw new IllegalArgumentException("invalid vehicle profile");
        }
    }
}