package dev.flymetothemcoo.adapter262.client.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.client.compat.GroundControlProviderBridge.GroundControlSample;
import dev.flymetothemcoo.api.CameraFollowOptions;
import dev.flymetothemcoo.api.CameraOverrideHandle;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.GroundControlContext;
import dev.flymetothemcoo.api.GroundControlProvider;
import dev.flymetothemcoo.api.GroundInputSink;
import dev.flymetothemcoo.api.ProviderMetadata;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.flymetothemcoo.api.VehicleFlightParams;
import dev.flymetothemcoo.api.internal.ClientQueryBackend;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Winning, clamping, fallback and control-loss rules for API 1.3 ground providers. */
class GroundControlProviderBridgeTest {
    private static final CameraFollowOptions FULL = CameraFollowOptions.FULL;
    private static final float EPSILON = 1.0E-6f;

    @Test
    void groundLookInterpolatesBothAxesAndReleases() {
        McooFlightSimCompat.beginGroundSample("car", false);
        var camera = McooFlightSimCompat.requestGroundCameraOverride("road", "car", FULL).orElseThrow();
        assertTrue(camera.setGroundLook(80, -20));
        McooFlightSimCompat.endGroundSample(true);
        for (int i = 0; i <= 4; i++) {
            assertEquals(i * 20, McooFlightSimCompat.groundYawOffset(i / 4f), EPSILON);
            assertEquals(-i * 5, McooFlightSimCompat.groundLookPitch(i / 4f), EPSILON);
        }
        McooFlightSimCompat.beginGroundSample("car", true);
        assertTrue(camera.setGroundLook(0, 0));
        McooFlightSimCompat.endGroundSample(true);
        assertEquals(40, McooFlightSimCompat.groundYawOffset(.5f), EPSILON);
        camera.close();
        assertEquals(0, McooFlightSimCompat.groundYawOffset(.5f), EPSILON);
    }

    @BeforeEach
    void bindCameraBackend() {
        FlyMeApi.bindClientQueryBackend(new CameraBackend());
    }

    @AfterEach
    void cleanup() {
        GroundControlProviderBridge.clearProviders();
        McooFlightSimCompat.clearProviders();
        GroundControlProviderBridge.resetErrorThrottleForTest();
        FlyMeApi.bindClientQueryBackend(null);
    }

    @Test
    void firstWinningProviderIsClampedAndOwnsHornAndRev() {
        List<String> calls = new ArrayList<>();
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            calls.add("first");
            sink.set(9f, -9f, true, true);
            sink.triggerHorn();
            sink.setRevving(true);
            return true;
        });
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            calls.add("second");
            sink.set(-1f, 1f, false, false);
            return true;
        });

        GroundControlSample sample = GroundControlProviderBridge.sample(context("a"));
        assertTrue(sample.claimed());
        assertEquals(1f, sample.throttle(), EPSILON);
        assertEquals(-1f, sample.steer(), EPSILON);
        assertTrue(sample.brake());
        assertTrue(sample.handbrake());
        assertTrue(sample.horn());
        assertTrue(sample.revving());
        assertEquals(List.of("first"), calls);
    }

    @Test
    void nonFiniteAxesBecomeZeroAndMissingSetFallsThrough() {
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(Float.NaN, Float.POSITIVE_INFINITY, false, false);
            return true;
        });
        GroundControlSample zeroed = GroundControlProviderBridge.sample(context("a"));
        assertTrue(zeroed.claimed());
        assertEquals(0f, zeroed.throttle());
        assertEquals(0f, zeroed.steer());

        GroundControlProviderBridge.clearProviders();
        FlyMeApi.registerGroundControlProvider((context, sink) -> true);
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(0.5f, 0.25f, false, false);
            return true;
        });
        GroundControlSample fallback = GroundControlProviderBridge.sample(context("a"));
        assertTrue(fallback.claimed());
        assertEquals(0.5f, fallback.throttle(), EPSILON);
        assertEquals(0.25f, fallback.steer(), EPSILON);
    }

    @Test
    void exceptionsAndDiscardedSamplesAreIsolated() {
        VehicleInputSinkRetention retained = new VehicleInputSinkRetention();
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            retained.sink = sink;
            sink.set(1f, 1f, true, false);
            return false;
        });
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(1f, 1f, true, false);
            throw new IllegalStateException("after set");
        });
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            retained.sink.set(1f, 1f, true, false);
            return true;
        });

        GroundControlSample none = GroundControlProviderBridge.sample(context("a"));
        assertFalse(none.claimed(), "a retained sink from a failed sample must not win later");
        assertEquals(List.of(), none.priorityKeyMappings());
        assertTrue(GroundControlProviderBridge.providerErrorLogCountForTest() >= 1);

        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(0.4f, 0f, false, false);
            return true;
        });
        GroundControlSample winner = GroundControlProviderBridge.sample(context("a"));
        assertTrue(winner.claimed());
        assertEquals(0.4f, winner.throttle(), EPSILON);
    }

    @Test
    void onControlLostFiresExactlyOnceOnSwitchesFallbackAndReset() {
        Counter first = new Counter(true);
        Counter second = new Counter(true);
        FlyMeApi.registerGroundControlProvider(first);
        FlyMeApi.registerGroundControlProvider(second);

        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(0, first.losses);

        first.active = false;
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(1, first.losses, "switching winners must notify the old provider once");

        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(1, first.losses);
        assertEquals(0, second.losses);

        second.active = false;
        assertFalse(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(1, second.losses);

        GroundControlProviderBridge.reset();
        GroundControlProviderBridge.reset();
        assertEquals(1, second.losses, "repeated resets must not duplicate onControlLost");
        assertEquals(1, first.losses);
    }

    @Test
    void unregisteringTheWinnerNotifiesItOnce() {
        Counter provider = new Counter(true);
        FlyMeApi.registerGroundControlProvider(provider);
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertTrue(FlyMeApi.unregisterGroundControlProvider(provider));
        assertFalse(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(1, provider.losses);
    }

    @Test
    void vehicleChangeAndNullContextReleaseTheWinnerOnce() {
        Counter provider = new Counter(true);
        FlyMeApi.registerGroundControlProvider(provider);
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertTrue(GroundControlProviderBridge.sample(context("b")).claimed());
        assertEquals(1, provider.losses, "a vehicle change must notify the old session once");
        assertFalse(GroundControlProviderBridge.sample(null).claimed());
        assertEquals(2, provider.losses);
        GroundControlProviderBridge.sample(null);
        assertEquals(2, provider.losses);
    }

    @Test
    void cameraOverrideIsScopedToTheWinningSample() {
        CameraOverrideHandle[] handle = new CameraOverrideHandle[1];
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            handle[0] = FlyMeApi.requestCameraOverride("demo", context.instanceId(),
                    CameraFollowOptions.FULL).orElse(null);
            sink.set(1f, 0f, false, false);
            return true;
        });
        assertFalse(FlyMeApi.requestCameraOverride("demo", "a", CameraFollowOptions.FULL).isPresent(),
                "requests outside sample must be rejected");
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertSame(FULL, McooFlightSimCompat.cameraOverride());
        assertTrue(handle[0] != null, "the winning provider must receive a lease handle");

        GroundControlProviderBridge.clearProviders();
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(1f, 0f, false, false);
            return false;
        });
        assertFalse(GroundControlProviderBridge.sample(context("a")).claimed());
        assertNull(McooFlightSimCompat.cameraOverride(),
                "losing the sample must release the previous camera lease");
    }

    @Test
    void rejectedCameraCandidateCannotLeakIntoTheNextProvider() {
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            FlyMeApi.requestCameraOverride("first", context.instanceId(), CameraFollowOptions.FULL);
            sink.set(1f, 0f, false, false);
            return false;
        });
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            sink.set(0.5f, 0f, false, false);
            return true;
        });
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertNull(McooFlightSimCompat.cameraOverride());
    }

    @Test
    void priorityKeyMappingsComeFromTheWinningProviderAndAreBounded() {
        FlyMeApi.registerGroundControlProvider(new Provider() {
            @Override
            public boolean sample(GroundControlContext context, GroundInputSink sink) {
                sink.set(1f, 0f, false, false);
                return true;
            }

            @Override
            public List<String> priorityKeyMappings() {
                return List.of("key.flymetothemcoo.throttle_up", " ", "key.flymetothemcoo.steer_left");
            }
        });
        assertTrue(GroundControlProviderBridge.sample(context("a")).claimed());
        assertEquals(List.of("key.flymetothemcoo.throttle_up", "key.flymetothemcoo.steer_left"),
                GroundControlProviderBridge.priorityKeyMappings());
        assertEquals(List.of("key.flymetothemcoo.throttle_up", "key.flymetothemcoo.steer_left"),
                GroundControlProviderBridge.sample(context("a")).priorityKeyMappings());
    }

    @Test
    void brakePressureStagedBeforeDriftRequestIsHonoured() {
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            // Pedal support is negotiated; a provider may stage pressure before requesting drift.
            assertTrue(sink.setBrakePressure(0.6f));
            assertTrue(sink.requestDrift());
            sink.set(0.5f, 0f, false, false);
            return true;
        });
        GroundControlSample sample = GroundControlProviderBridge.sample(context("a"), true, true);
        assertTrue(sample.claimed());
        assertTrue(GroundControlProviderBridge.driftRequested());
        assertEquals(0.6f, GroundControlProviderBridge.brakePressure(), EPSILON);
    }

    @Test
    void brakePressureWithoutDriftOrPedalSupportIsNotCommitted() {
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            assertTrue(sink.setBrakePressure(0.8f));
            sink.set(1f, 0f, false, false);
            return true;
        });
        assertTrue(GroundControlProviderBridge.sample(context("a"), true, true).claimed());
        assertFalse(GroundControlProviderBridge.driftRequested());
        assertEquals(0f, GroundControlProviderBridge.brakePressure(), EPSILON,
                "pressure without a drift request must not be sent");

        GroundControlProviderBridge.clearProviders();
        boolean[] accepted = new boolean[1];
        FlyMeApi.registerGroundControlProvider((context, sink) -> {
            accepted[0] = sink.setBrakePressure(0.5f);
            sink.set(1f, 0f, false, false);
            return true;
        });
        assertTrue(GroundControlProviderBridge.sample(context("a"), true, false).claimed());
        assertFalse(accepted[0], "pressure is rejected when the connection has no pedal frame");
        assertEquals(0f, GroundControlProviderBridge.brakePressure(), EPSILON);
    }

    @Test
    void providerMetadataIsKeptForDiagnostics() {
        Counter provider = new Counter(true);
        FlyMeApi.registerGroundControlProvider(provider,
                ProviderMetadata.of("testmod", "Test Ground", "1.3.0"));
        assertEquals("testmod",
                FlyMeApi.groundControlProviderSnapshot().get(0).metadata().modId());
    }

    private static GroundControlContext context(String instanceId) {
        return new GroundControlContext(instanceId, "pack:car", "STREET",
                0, 64, 0, 0, 0, 0, 0, 0, 0, 10f, 0f, 0f,
                true, false, false, false, false, false, false, false, 0f,
                40f, 60f, 90f, 100f, true, false);
    }

    private static class Counter implements GroundControlProvider {
        private boolean active;
        private int losses;

        private Counter(boolean active) {
            this.active = active;
        }

        @Override
        public boolean isActive(GroundControlContext context) {
            return active;
        }

        @Override
        public boolean sample(GroundControlContext context, GroundInputSink sink) {
            sink.set(1f, 0f, false, false);
            return true;
        }

        @Override
        public void onControlLost() {
            losses++;
        }
    }

    private static class Provider implements GroundControlProvider {
        @Override
        public boolean sample(GroundControlContext context, GroundInputSink sink) {
            return false;
        }
    }

    private static final class VehicleInputSinkRetention {
        private GroundInputSink sink;
    }

    /** Mirrors the production {@code ClientQueryBridge} camera routing for the test. */
    private static final class CameraBackend implements ClientQueryBackend {
        @Override
        public Optional<VehicleAttitude> currentVehicleAttitude() {
            return Optional.empty();
        }

        @Override
        public Optional<VehicleAttitude> vehicleAttitude(String instanceId) {
            return Optional.empty();
        }

        @Override
        public Optional<VehicleFlightParams> currentVehicleFlightParams() {
            return Optional.empty();
        }

        @Override
        public Optional<VehicleFlightParams> vehicleFlightParams(String instanceId) {
            return Optional.empty();
        }

        @Override
        public Optional<CameraOverrideHandle> requestCameraOverride(
                String ownerId, String instanceId, CameraFollowOptions options) {
            Optional<CameraOverrideHandle> flight =
                    McooFlightSimCompat.requestCameraOverride(ownerId, instanceId, options);
            return flight.isPresent() ? flight
                    : McooFlightSimCompat.requestGroundCameraOverride(ownerId, instanceId, options);
        }
    }
}
