package dev.flymetothemcoo.adapter262.client.compat;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlightSimControlProvider;
import dev.flymetothemcoo.api.ProviderMetadata;
import dev.flymetothemcoo.api.VehicleInputSink;
import dev.flymetothemcoo.api.internal.ProviderEntry;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compatibility bridge between the platform and flight-simulation providers.
 *
 * <p>Historically this class only recognized the external Mcoo Flight Simulator Fabric mod id.
 * Registration now delegates to the open {@link FlyMeApi} facade, so any companion mod that
 * registers a {@link FlightSimControlProvider} participates regardless of its mod id. The legacy
 * {@code MOD_ID} constant and {@code registerProvider}/{@code unregisterProvider} signatures stay
 * source and binary compatible.</p>
 *
 * <p>This class lives in the common source set on purpose: it only touches the Fabric loader and
 * platform API types, never {@code net.minecraft.client}. The client input sender is the only
 * caller, so a dedicated server never activates provider sampling. No provider class is ever
 * loaded when the external mod is absent.</p>
 */
public final class McooFlightSimCompat {
    /** Published mod id verified in the spec; kept for legacy capability checks. */
    public static final String MOD_ID = "elytra_flight_simulator";

    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/flightsim");
    private static final long ERROR_LOG_INTERVAL_NANOS = 5_000_000_000L;
    private static final ClampingSink CLAMPING_SINK = new ClampingSink();
    private static volatile long lastErrorNanos;
    private static int providerErrorLogs;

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
     * Generic availability predicate: the legacy simulator is installed, or any mod has registered
     * a provider through {@link FlyMeApi}. Warehouse toggles and handshakes use this instead of the
     * single historical mod id.
     */
    public static boolean isAvailable() {
        return isInstalled() || FlyMeApi.hasRegisteredFlightSimProvider();
    }

    /**
     * Pure activation predicate used by the client input sender: provider available + AIR +
     * supported + per-instance flight-simulator toggle.
     */
    public static boolean isActive(boolean available, boolean air, boolean supported,
                                   boolean toggle) {
        return available && air && supported && toggle;
    }

    /** @return true when the provider was newly registered. */
    public static boolean registerProvider(FlightSimControlProvider provider) {
        return FlyMeApi.registerFlightSimProvider(provider);
    }

    /** @return true when the provider was registered and removed. */
    public static boolean unregisterProvider(FlightSimControlProvider provider) {
        return FlyMeApi.unregisterFlightSimProvider(provider);
    }

    /**
     * Samples registered providers in registration order. Callers must already have checked
     * {@link #isActive}. Any provider exception is isolated, rate-limit logged with its
     * {@link ProviderMetadata}, and falls back to the next provider / normal platform input.
     */
    public static boolean sampleIfActive(FlightSimContext context, VehicleInputSink sink) {
        if (context == null || sink == null) {
            return false;
        }
        List<ProviderEntry> providers = FlyMeApi.flightSimProviderSnapshot();
        if (providers.isEmpty()) {
            return false;
        }
        synchronized (CLAMPING_SINK) {
            CLAMPING_SINK.bind(sink);
            try {
                for (ProviderEntry entry : providers) {
                    try {
                        if (entry.provider().sample(context, CLAMPING_SINK)) {
                            return true;
                        }
                    } catch (RuntimeException exception) {
                        logProviderError(entry, exception);
                    }
                }
                return false;
            } finally {
                CLAMPING_SINK.unbind();
            }
        }
    }

    static void clearProviders() {
        FlyMeApi.clearFlightSimProviders();
    }

    /** Test seam: re-arms the shared 5 s error-log throttle. */
    static synchronized void resetErrorThrottleForTest() {
        lastErrorNanos = 0L;
        providerErrorLogs = 0;
    }

    /** Test seam: number of structured provider-error records emitted since the last reset. */
    static synchronized int providerErrorLogCountForTest() {
        return providerErrorLogs;
    }

    private static synchronized void logProviderError(ProviderEntry entry,
                                                      RuntimeException exception) {
        long now = System.nanoTime();
        if (lastErrorNanos == 0L || now - lastErrorNanos >= ERROR_LOG_INTERVAL_NANOS) {
            lastErrorNanos = now;
            providerErrorLogs++;
            ProviderMetadata metadata = entry.metadata();
            LOGGER.warn("event=flight_sim.provider_error provider={} modId={} name={} version={} "
                            + "error={} (fallback to platform input)",
                    entry.provider().getClass().getName(), metadata.modId(), metadata.name(),
                    metadata.version(), exception.toString());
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