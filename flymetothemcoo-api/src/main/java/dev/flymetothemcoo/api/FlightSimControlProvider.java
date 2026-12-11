package dev.flymetothemcoo.api;

/**
 * Service-provider hook implemented by external client-side flight-simulation mods.
 *
 * <p>Registration is optional and must never be a hard dependency of either mod. A provider is
 * sampled on the client thread; throwing or returning {@code false} falls back to the platform's
 * normal {@code MouseFlight}/keyboard input for that tick.</p>
 */
public interface FlightSimControlProvider {
    /** @return true when the provider generated this tick's control input. */
    boolean sample(FlightSimContext context, VehicleInputSink sink);
}