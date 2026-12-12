package dev.flymetothemcoo.api;

/**
 * Control sink for an external flight-simulation provider ({@code VEHICLE_PACK_SPEC.md} §9.2).
 *
 * <p>Axes are clamped to {@code [-1, 1]} by the platform before they are put on the wire. Providers
 * return {@code true} from {@code FlightSimControlProvider.sample} only when they actually produced
 * this tick's input.</p>
 */
public interface VehicleInputSink {
    /**
     * Stages the original simple input with automatic banking. Non-finite axes become neutral.
     * All axes are signed inputs in [-1, 1]. On powered airplanes the server adds
     * {@code 0.1 * throttle} per tick to the target in [0, 1]. Zero holds the target.
     * Negative throttle also slows the aircraft. Other profiles use vertical input
     * and manage their own engine target. A gyrodyne spools up using positive pitch.
     *
     * @param throttle positive increases power or climbs (Space), negative reduces power
     *                 or descends (Left Shift)
     * @param steer positive turns left (A), negative right (D). Quadcopters strafe
     * @param pitch positive lowers the nose or drives forward (W), negative raises it
     *              or reverses (S)
     * @param brake full airplane braking on the ground and in the air, independent of
     *              engine target. Ignored by other profiles
     */
    void set(float throttle, float steer, float pitch, boolean brake);
}
