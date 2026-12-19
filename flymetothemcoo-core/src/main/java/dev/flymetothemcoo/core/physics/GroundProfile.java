package dev.flymetothemcoo.core.physics;

import java.util.Locale;

/**
 * Built-in ground handling profiles ({@code VEHICLE_PACK_SPEC.md} §9.3).
 *
 * <p>Profiles are only default parameter templates: every field of {@link GroundPhysicsConfig} may
 * be overridden by the vehicle pack. The solver never branches on a profile; it reads the resolved
 * numeric configuration.</p>
 */
public enum GroundProfile {
    /** Street car: balanced daily setup, clears 0.5-block obstacles. */
    STREET,
    /** Race car: high grip and speed on flat ground, handbrake drift, no step climbing. */
    RACE,
    /** Off-road: slower and stable, soft suspension, clears full 1.0-block steps. */
    OFFROAD,
    /** Formula car: extreme mechanical grip and aerodynamic downforce, no drift tuning. */
    FORMULA,
    /** Drift car: tail-happy rear axle and wide yaw authority, no extreme grip tuning. */
    DRIFT;

    /**
     * Parses a pack-provided profile name.
     *
     * @throws IllegalArgumentException when the name is blank or unknown
     */
    public static GroundProfile parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("GROUND_INVALID: ground.profile must not be blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (GroundProfile profile : values()) {
            if (profile.name().equals(normalized)) {
                return profile;
            }
        }
        throw new IllegalArgumentException("GROUND_INVALID: unknown ground profile: " + raw
                + " (expected STREET, RACE, OFFROAD, FORMULA or DRIFT)");
    }
}
