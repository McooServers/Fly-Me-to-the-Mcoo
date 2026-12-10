package dev.flymetothemcoo.api;

/**
 * Control sink for an external flight-simulation provider ({@code VEHICLE_PACK_SPEC.md} §9.2).
 *
 * <p>Axes are clamped to {@code [-1, 1]} by the platform before they are put on the wire. Providers
 * return {@code true} from {@code FlightSimControlProvider.sample} only when they actually produced
 * this tick's input.</p>
 */
public interface VehicleInputSink {
    void set(float throttle, float steer, float pitch, boolean brake);
}