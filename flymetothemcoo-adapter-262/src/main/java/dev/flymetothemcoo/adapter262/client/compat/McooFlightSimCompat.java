package dev.flymetothemcoo.adapter262.client.compat;

import dev.flymetothemcoo.api.AdvancedVehicleInputSink;
import dev.flymetothemcoo.api.CameraFollowOptions;
import dev.flymetothemcoo.api.CameraOverrideHandle;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlightSimControlProvider;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.IndependentFlightSimControlProvider;
import dev.flymetothemcoo.api.ProviderMetadata;
import dev.flymetothemcoo.api.VehicleInputSink;
import dev.flymetothemcoo.api.internal.ProviderEntry;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.List;
import java.util.Optional;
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
    // Client-thread state. A candidate lease is not visible to the camera until input commits.
    private static ProviderEntry winner;
    private static String instance;
    private static CameraLease camera;
    private static CameraLease candidate;
    private static Thread samplingThread;
    private static boolean sampling;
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
     * a provider through {@link FlyMeApi}. Used for the hello capability flag.
     */
    public static boolean isAvailable() {
        return isInstalled() || FlyMeApi.hasRegisteredFlightSimProvider();
    }

    /** An independent provider alone must not add a redundant switch to the warehouse. */
    public static boolean usesInstanceToggle() {
        if (isInstalled()) {
            return true;
        }
        for (ProviderEntry entry : FlyMeApi.flightSimProviderSnapshot()) {
            if (!(entry.provider() instanceof IndependentFlightSimControlProvider)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Original activation predicate for simple providers: provider available + AIR +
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

    /** Original bridge for callers that already checked the instance toggle. */
    public static boolean sampleIfActive(FlightSimContext context, VehicleInputSink sink) {
        return sampleIfActive(context, sink, true, false);
    }

    /** The caller has checked handshake, pilot, AIR and pack support. */
    public static boolean sampleIfActive(FlightSimContext context, VehicleInputSink sink,
                                         boolean instanceToggle, boolean liveProfile) {
        if (sampling) {
            return false;
        }
        if (context == null || sink == null) {
            reset();
            return false;
        }
        sampling = true;
        try {
            if (!context.instanceId().equals(instance)) {
                reset();
                instance = context.instanceId();
            }
            List<ProviderEntry> providers = FlyMeApi.flightSimProviderSnapshot();
            if (winner != null && !providers.contains(winner)) {
                // A provider may have re-registered the same object since the previous tick.
                releaseWinner();
            }
            if ((liveProfile && tryGroup(providers, context, sink, true, true))
                    || (instanceToggle && tryGroup(providers, context, sink, false, liveProfile))) {
                return true;
            }
            reset();
            return false;
        } finally {
            sampling = false;
        }
    }

    private static boolean tryGroup(List<ProviderEntry> providers, FlightSimContext context,
                                    VehicleInputSink sink, boolean independent, boolean liveProfile) {
        for (int i = 0; i < providers.size(); i++) {
            ProviderEntry entry = providers.get(i);
            FlightSimControlProvider provider = entry.provider();
            if (independent != (provider instanceof IndependentFlightSimControlProvider)) {
                continue;
            }
            StagedInput input;
            try {
                if (provider instanceof IndependentFlightSimControlProvider own && !own.isActive(context)) {
                    continue;
                }
                // A retained reference cannot write into a later provider's sample.
                input = liveProfile && sink instanceof AdvancedVehicleInputSink
                        ? new AxesInput() : new StagedInput();
                candidate = winner == entry && liveProfile ? camera : null;
                samplingThread = liveProfile ? Thread.currentThread() : null;
                if (!provider.sample(context, input) || !input.valid
                        || !FlyMeApi.flightSimProviderSnapshot().contains(entry)) {
                    continue;
                }
            } catch (RuntimeException | LinkageError exception) {
                logProviderError(entry, exception);
                continue;
            } finally {
                samplingThread = null;
            }
            input.commit(sink);
            if (winner != entry) {
                releaseWinner();
            }
            winner = entry;
            camera = candidate;
            candidate = null;
            return true;
        }
        return false;
    }

    /** Only a provider's sample callback on this thread may reserve a lease. */
    public static Optional<CameraOverrideHandle> requestCameraOverride(
            String ownerId, String instanceId, CameraFollowOptions options) {
        if (Thread.currentThread() != samplingThread || !instanceId.equals(instance)) {
            return Optional.empty();
        }
        if (candidate == null) {
            candidate = new CameraLease(ownerId, options);
        } else if (!candidate.ownerId.equals(ownerId) || !candidate.options.equals(options)) {
            return Optional.empty();
        }
        return Optional.of(candidate);
    }

    public static CameraFollowOptions cameraOverride() {
        return camera == null ? null : camera.options;
    }

    public static void reset() {
        instance = null;
        candidate = null;
        releaseWinner();
    }

    private static void releaseWinner() {
        ProviderEntry previous = winner;
        winner = null;
        camera = null;
        if (previous != null && previous.provider() instanceof IndependentFlightSimControlProvider own) {
            try {
                own.onControlLost();
            } catch (RuntimeException | LinkageError exception) {
                logProviderError(previous, exception);
            }
        }
    }

    private record CameraLease(String ownerId, CameraFollowOptions options) implements CameraOverrideHandle {
        @Override
        public void close() {
            if (camera == this) {
                camera = null;
            }
            if (candidate == this) {
                candidate = null;
            }
        }
    }

    static void clearProviders() {
        reset();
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
                                                      Throwable exception) {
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

    private static class StagedInput implements VehicleInputSink {
        private final Thread owner = Thread.currentThread();
        private boolean valid;
        private boolean advanced;
        private float throttle;
        private float horizontal;
        private float pitch;
        private float roll;
        private boolean brake;

        @Override
        public void set(float throttle, float steer, float pitch, boolean brake) {
            stage(throttle, steer, pitch, 0f, brake, false);
        }

        final void stage(float power, float turn, float tilt, float bank, boolean braking, boolean axes) {
            if (owner != Thread.currentThread()) {
                return;
            }
            valid = !axes || (Float.isFinite(power) && Float.isFinite(turn)
                    && Float.isFinite(tilt) && Float.isFinite(bank));
            advanced = axes;
            throttle = clamp(power);
            horizontal = clamp(turn);
            pitch = clamp(tilt);
            roll = clamp(bank);
            brake = braking;
        }

        void commit(VehicleInputSink target) {
            if (advanced) {
                ((AdvancedVehicleInputSink) target).setAxes(throttle, horizontal, pitch, roll, brake);
            } else {
                target.set(throttle, horizontal, pitch, brake);
            }
        }

        private static float clamp(float value) {
            if (!Float.isFinite(value)) {
                return 0f;
            }
            return Math.max(-1f, Math.min(1f, value));
        }
    }

    private static final class AxesInput extends StagedInput implements AdvancedVehicleInputSink {
        @Override
        public void setAxes(float throttle, float yaw, float pitch, float roll, boolean brake) {
            stage(throttle, yaw, pitch, roll, brake, true);
        }
    }
}
