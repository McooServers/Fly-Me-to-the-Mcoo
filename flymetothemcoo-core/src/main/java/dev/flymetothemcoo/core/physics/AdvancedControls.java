package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleDefinition;

/**
 * Shared profile limits for the API capability query, packet gate and authoritative AIR solver.
 * Accept only explicitly supported pack profiles, without the legacy airplane fallback.
 */
public final class AdvancedControls {
    static final float ROTOR_LIMIT = 48f;

    private AdvancedControls() {
    }

    public static boolean supported(String profile, float yawSpeed, float pitchSpeed, float rollFactor) {
        return pitchLimit(profile) > 0f
                && Float.isFinite(yawSpeed) && yawSpeed > 0f
                && Float.isFinite(pitchSpeed) && pitchSpeed > 0f
                && Float.isFinite(rollFactor) && rollRate(rollFactor) > 0f;
    }

    public static float pitchLimit(String profile) {
        if (VehicleDefinition.FLIGHT_PROFILE_SPACESHIP.equals(profile)) return 180f;
        return VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(profile)
                ? AirPhysicsSolver.MAX_PITCH_DEGREES : rotorLimit(profile);
    }

    /** The airplane wraps at 180 degrees. Rotor profiles stop at the specified limit. */
    public static float rollLimit(String profile) {
        return VehicleDefinition.FLIGHT_PROFILE_AIRPLANE.equals(profile)
                || VehicleDefinition.FLIGHT_PROFILE_SPACESHIP.equals(profile) ? 180f : rotorLimit(profile);
    }

    private static float rotorLimit(String profile) {
        return VehicleDefinition.FLIGHT_PROFILE_HELICOPTER.equals(profile)
                || VehicleDefinition.FLIGHT_PROFILE_ROTORCRAFT.equals(profile) ? ROTOR_LIMIT : 0f;
    }

    /** Degrees per tick at full roll input. */
    public static float rollRate(float rollFactor) {
        return rollFactor / 10f;
    }
}
