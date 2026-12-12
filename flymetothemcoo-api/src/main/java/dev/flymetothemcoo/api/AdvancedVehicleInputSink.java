package dev.flymetothemcoo.api;

/**
 * Optional three-axis channel. Only offered to {@link FlightSimControlProvider#sample} when
 * {@link FlightControlCapabilities#independentAxes()} is true. Never retain the sink.
 *
 * @since 1.1
 */
public interface AdvancedVehicleInputSink extends VehicleInputSink {
    /**
     * Stages one input for this tick. All axes are finite, normalized to [-1, 1]. A non-finite
     * value invalidates the sample. Angular inputs command independent rates in the air, zero
     * commands no rotation. Wind, ground protection and server limits still apply.
     *
     * @param throttle airplane power change (zero holds, negative brakes), or signed rotor
     *                 collective (positive climbs, zero adds no vertical thrust)
     * @param yaw positive turns right, increasing Minecraft yaw
     * @param pitch positive lowers the nose
     * @param roll positive banks right, independent of yaw
     * @param brake full airplane brake, ignored by rotor profiles
     */
    void setAxes(float throttle, float yaw, float pitch, float roll, boolean brake);

    /**
     * Stages helicopter body rates and independent heading-relative translation.
     * Lateral input ranges from full left (-1) to full right (+1). The platform
     * can apply this optional path when helicopter capabilities advertise continuous pitch.
     */
    default void setRotorAxes(float throttle, float yaw, float pitch, float roll, float lateral) {
        setAxes(throttle, yaw, pitch, roll, false);
    }
}
