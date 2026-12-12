package dev.flymetothemcoo.api;

/**
 * An opt-in provider with its own activation switch. On each eligible client tick the platform
 * tries independent providers in registration order before any enabled per-instance providers.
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
     * @return whether to try this provider, regardless of the instance toggle
     */
    boolean isActive(FlightSimContext context);

    /**
     * Called once on the client thread when a previously successful provider loses the controls,
     * including dismount, disconnection and vehicle changes. Discard any cached controller state.
     * Camera requests are released by the platform before this callback.
     */
    default void onControlLost() {
    }
}
