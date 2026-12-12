package dev.flymetothemcoo.api;

/**
 * Service-provider hook implemented by external client-side flight-simulation mods.
 *
 * <p>Registration is optional and must never be a hard dependency of either mod. A provider is
 * sampled on the client thread at most once per eligible tick (nominally 20 Hz), after
 * independent providers. Since API 1.2 a supported AIR vehicle needs no instance switch.
 * Return false whenever your controller is disengaged. Returning {@code false}, throwing or not writing any input
 * discards this sample and lets the next provider try. The final fallback is native input in the same tick.</p>
 */
public interface FlightSimControlProvider {
    /**
     * Generates input for the current client tick.
     *
     * @param context read-only pilot state
     * @param sink valid only during this call. Check for {@link AdvancedVehicleInputSink}
     *             before attempting independent control
     * @return true to commit the last valid input written during this call
     */
    boolean sample(FlightSimContext context, VehicleInputSink sink);
}
