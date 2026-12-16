package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleInput;

/**
 * Immutable per-tick physics input ({@code VEHICLE_PACK_SPEC.md} §9.1).
 *
 * <p>All angles are degrees and all velocities use MC native blocks/tick. The control axes are
 * clamped by the solver before use, so callers may pass raw values. {@code pilotHeadYaw} is only
 * consumed by the {@code QUADCOPTER} profile (IA reads the pilot's head yaw directly); other
 * profiles ignore it. {@code groundSample} is optional and defaults to a flat sample at
 * {@code groundY}, so every airborne solver keeps its previous behaviour unchanged.</p>
 */
public record VehiclePhysicsInput(
        VehicleInput control,
        boolean hasControl,
        boolean inWater,
        boolean inLava,
        double groundY,
        boolean afterburnerActive,
        float pilotHeadYaw,
        GroundTerrainSample groundSample,
        boolean wheelSteering, boolean drift, float brakePressure) {

    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater, boolean inLava,
                               double groundY, boolean afterburnerActive, float pilotHeadYaw,
                               GroundTerrainSample groundSample, boolean wheelSteering, boolean drift) {
        this(control, hasControl, inWater, inLava, groundY, afterburnerActive, pilotHeadYaw,
                groundSample, wheelSteering, drift, 0);
    }

    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater, boolean inLava,
                               double groundY, boolean afterburnerActive, float pilotHeadYaw,
                               GroundTerrainSample groundSample, boolean wheelSteering) {
        this(control, hasControl, inWater, inLava, groundY, afterburnerActive, pilotHeadYaw,
                groundSample, wheelSteering, false);
    }

    public VehiclePhysicsInput {
        if (control == null) {
            control = VehicleInput.idle(0);
        }
        if (groundSample == null) {
            groundSample = GroundTerrainSample.flat(groundY);
        }
    }

    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater,
                               boolean inLava, double groundY, boolean afterburnerActive,
                               float pilotHeadYaw, GroundTerrainSample groundSample) {
        this(control, hasControl, inWater, inLava, groundY, afterburnerActive, pilotHeadYaw,
                groundSample, false);
    }

    /** Source-compatible constructor for the pre-terrain-sample 7-component input. */
    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater,
                               boolean inLava, double groundY, boolean afterburnerActive,
                               float pilotHeadYaw) {
        this(control, hasControl, inWater, inLava, groundY, afterburnerActive, pilotHeadYaw, null);
    }

    public static VehiclePhysicsInput idle(double groundY) {
        return new VehiclePhysicsInput(VehicleInput.idle(0), false, false, false, groundY, false, 0f,
                null);
    }

    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater,
                               double groundY, boolean afterburnerActive) {
        this(control, hasControl, inWater, false, groundY, afterburnerActive, 0f, null);
    }
}
