package dev.flymetothemcoo.api;

/**
 * Current pilot's negotiated capabilities, derived from server parameters and channel support.
 * Rates and limits are zero when the independent channel is unavailable. On the ground pitch
 * and roll are governed by ground contact.
 *
 * @param instanceId current server-issued vehicle UUID string
 * @param flightProfile resolved pack profile
 * @param independentAxes whether the platform offers {@link AdvancedVehicleInputSink}
 * @param yawRate full right yaw in degrees per server tick
 * @param pitchRate full nose-down rate in degrees per server tick
 * @param rollRate full right bank rate in degrees per server tick
 * @param pitchLimit absolute pitch limit, or 180 for a fixed wing with negotiated body axes
 * @param rollLimit absolute bank limit, or 180 for continuous roll reported in [-180, 180)
 * @param continuousRoll whether roll can pass through inverted flight
 * @since 1.1
 */
public record FlightControlCapabilities(
        String instanceId, String flightProfile, boolean independentAxes,
        float yawRate, float pitchRate, float rollRate,
        float pitchLimit, float rollLimit, boolean continuousRoll) {
}
