package dev.flymetothemcoo.core.physics;

import dev.flymetothemcoo.core.VehicleInput;

/**
 * Immutable per-tick physics input ({@code VEHICLE_PACK_SPEC.md} §9.1).
 *
 * <p>All angles are degrees and all velocities use MC native blocks/tick. The control axes are
 * clamped by the solver before use, so callers may pass raw values. {@code pilotHeadYaw} is only
 * consumed by the {@code QUADCOPTER} profile (IA reads the pilot's head yaw directly); other
 * profiles ignore it.</p>
 */
public record VehiclePhysicsInput(
        VehicleInput control,
        boolean hasControl,
        boolean inWater,
        boolean inLava,
        double groundY,
        boolean afterburnerActive,
        float pilotHeadYaw) {

    public VehiclePhysicsInput {
        if (control == null) {
            control = VehicleInput.idle(0);
        }
    }

    public static VehiclePhysicsInput idle(double groundY) {
        return new VehiclePhysicsInput(VehicleInput.idle(0), false, false, false, groundY, false, 0f);
    }

    public VehiclePhysicsInput(VehicleInput control, boolean hasControl, boolean inWater, double groundY,
                               boolean afterburnerActive) {
        this(control, hasControl, inWater, false, groundY, afterburnerActive, 0f);
    }
}