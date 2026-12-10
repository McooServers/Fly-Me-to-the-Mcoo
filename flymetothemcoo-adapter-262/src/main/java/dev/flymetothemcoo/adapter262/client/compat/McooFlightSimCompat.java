package dev.flymetothemcoo.adapter262.client.compat;

import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlightSimControlProvider;
import dev.flymetothemcoo.api.VehicleInputSink;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Soft-compat bridge for the external Mcoo-Flight-Simulator mod ({@code VEHICLE_PACK_SPEC.md} §9.2).
 *
 * <p>This class lives in the common source set on purpose: it only touches the Fabric loader and
 * platform API types, never {@code net.minecraft.client}. The client input sender is the only
 * caller, so a dedicated server never activates provider sampling. No provider class is ever
 * loaded when the external mod is absent.</p>
 */
public final class McooFlightSimCompat {
    /** Published mod id verified in the spec; do not duplicate this string elsewhere. */
    public static final String MOD_ID = "elytra_flight_simulator";

    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/flightsim");
    private static final long ERROR_LOG_INTERVAL_NANOS = 5_000_000_000L;
    private static final CopyOnWriteArrayList<FlightSimControlProvider> PROVIDERS =
            new CopyOnWriteArrayList<>();
    private static final ClampingSink CLAMPING_SINK = new ClampingSink();
    private static volatile long lastErrorNanos;

    private McooFlightSimCompat() {
    }

    /** Safe even in the plain JUnit environment (returns false when Fabric is not initialised). */
    public static boolean isInstalled() {
        try {
            return FabricLoader.getInstance().isModLoaded(MOD_ID);
        } catch (RuntimeException | LinkageError exception) {
            return false;
        }
    }

    /**
     * Pure activation predicate used by the client input sender: installed + AIR + supported +
     * per-instance flight-simulator toggle.
     */
    public static boolean isActive(boolean installed, boolean air, boolean supported, boolean toggle) {
        return installed && air && supported && toggle;
    }

    /** @return true when the provider was newly registered. */
    public static boolean registerProvider(FlightSimControlProvider provider) {
        return provider != null && PROVIDERS.addIfAbsent(provider);
    }

    /** @return true when the provider was registered and removed. */
    public static boolean unregisterProvider(FlightSimControlProvider provider) {
        return provider != null && PROVIDERS.remove(provider);
    }

    /**
     * Samples registered providers in registration order. Callers must already have checked
     * {@link #isActive}. Any provider exception is isolated, rate-limit logged, and falls back to
     * the next provider / normal platform input.
     */
    public static boolean sampleIfActive(FlightSimContext context, VehicleInputSink sink) {
        if (context == null || sink == null || PROVIDERS.isEmpty()) {
            return false;
        }
        synchronized (PROVIDERS) {
            CLAMPING_SINK.bind(sink);
            try {
                for (FlightSimControlProvider provider : PROVIDERS) {
                    try {
                        if (provider.sample(context, CLAMPING_SINK)) {
                            return true;
                        }
                    } catch (RuntimeException exception) {
                        logProviderError(provider, exception);
                    }
                }
                return false;
            } finally {
                CLAMPING_SINK.unbind();
            }
        }
    }

    static void clearProviders() {
        PROVIDERS.clear();
    }

    private static void logProviderError(FlightSimControlProvider provider, RuntimeException exception) {
        long now = System.nanoTime();
        if (lastErrorNanos == 0L || now - lastErrorNanos >= ERROR_LOG_INTERVAL_NANOS) {
            lastErrorNanos = now;
            LOGGER.warn("event=flight_sim.provider_error provider={} error={} (fallback to platform input)",
                    provider.getClass().getName(), exception.toString());
        }
    }

    private static final class ClampingSink implements VehicleInputSink {
        private VehicleInputSink delegate;

        void bind(VehicleInputSink next) {
            delegate = next;
        }

        void unbind() {
            delegate = null;
        }

        @Override
        public void set(float throttle, float steer, float pitch, boolean brake) {
            VehicleInputSink target = delegate;
            if (target != null) {
                target.set(clamp(throttle), clamp(steer), clamp(pitch), brake);
            }
        }

        private static float clamp(float value) {
            if (!Float.isFinite(value)) {
                return 0f;
            }
            return Math.max(-1f, Math.min(1f, value));
        }
    }
}