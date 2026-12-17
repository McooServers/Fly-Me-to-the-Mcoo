package dev.flymetothemcoo.api;

/**
 * An opt-in provider with its own activation switch. On each eligible client tick the platform
 * tries independent providers in registration order before ordinary providers.
 * A failed or declined sample allows the next provider to try.
 *
 * @since 1.1
 */
public interface IndependentFlightSimControlProvider extends FlightSimControlProvider {
    /**
     * Called on the client thread before sampling, with live pilot telemetry. Use
     * {@link FlyMeApi#currentControlCapabilities()} to check the resolved profile and channel.
     *
     * @param context this tick's read-only snapshot
     * @return whether to try this provider, independent of ordinary providers
     */
    boolean isActive(FlightSimContext context);

    /**
     * Release latched thrust after a server-confirmed wall impact.
     * @param forward true for forward thrust, false for reverse
     */
    default void onShipThrottleCut(boolean forward) {}

    /**
     * Called once on the client thread when a previously successful provider loses the controls,
     * including dismount, disconnection and vehicle changes. Discard any cached controller state.
     * Camera requests are released by the platform before this callback.
     */
    default void onControlLost() {
    }
}
