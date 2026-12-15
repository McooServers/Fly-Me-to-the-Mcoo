package dev.flymetothemcoo.api;

import java.util.List;

/**
 * Service-provider hook implemented by external client-side ground-control mods such as racing
 * dashboards, assist systems and peripheral adapters.
 *
 * <p>Registration is optional and must never be a hard dependency of either mod. A provider is
 * sampled on the client thread at most once per eligible tick (nominally 20 Hz) while the local
 * player drives a managed {@code GROUND} vehicle with live telemetry. Providers are tried in
 * registration order. Returning {@code false}, throwing, or not writing any input through
 * {@link GroundInputSink#set} discards this tick's sample and lets the next provider try. The
 * final fallback is the platform's native keyboard input in the same tick.</p>
 *
 * @since 1.3
 */
public interface GroundControlProvider {
    /**
     * Called before sampling with this tick's read-only context.
     *
     * @param context this tick's ground-vehicle snapshot
     * @return whether to try this provider for the current tick
     */
    default boolean isActive(GroundControlContext context) {
        return true;
    }

    /**
     * Generates ground input for the current client tick.
     *
     * @param context read-only ground-vehicle state
     * @param sink    write-only input sink valid only during this call
     * @return true to commit the input written during this call; false to let the next provider
     *         try
     */
    boolean sample(GroundControlContext context, GroundInputSink sink);

    /**
     * Called once on the client thread when a previously successful provider loses the controls,
     * including dismount, disconnection, vehicle changes and unregistration. Camera requests are
     * released by the platform before this callback.
     */
    default void onControlLost() {
    }

    /**
     * Registered Minecraft key mapping IDs to prioritize while this provider owns the controls.
     *
     * @return key mapping IDs, empty when the provider has no preference
     */
    default List<String> priorityKeyMappings() {
        return List.of();
    }
}
