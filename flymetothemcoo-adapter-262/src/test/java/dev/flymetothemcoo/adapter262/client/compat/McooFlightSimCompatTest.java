package dev.flymetothemcoo.adapter262.client.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlightSimControlProvider;
import dev.flymetothemcoo.api.ProviderMetadata;
import dev.flymetothemcoo.api.VehicleInputSink;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class McooFlightSimCompatTest {
    @AfterEach
    void cleanup() {
        McooFlightSimCompat.clearProviders();
        McooFlightSimCompat.resetErrorThrottleForTest();
    }

    @Test
    void anyRegisteredProviderMakesTheFeatureAvailable() {
        assertEquals(McooFlightSimCompat.isInstalled(), McooFlightSimCompat.isAvailable(),
                "without providers availability must match the legacy mod probe");
        FlightSimControlProvider provider = (context, sink) -> false;
        assertTrue(McooFlightSimCompat.registerProvider(provider));
        assertTrue(McooFlightSimCompat.isAvailable(),
                "a provider from any mod id, not only elytra_flight_simulator, must activate "
                        + "the warehouse toggle and input takeover");
        assertTrue(McooFlightSimCompat.unregisterProvider(provider));
    }

    @Test
    void multipleProvidersFallBackInRegistrationOrder() {
        List<Integer> calls = new ArrayList<>();
        McooFlightSimCompat.registerProvider((context, out) -> {
            calls.add(1);
            return false;
        });
        McooFlightSimCompat.registerProvider((context, out) -> {
            calls.add(2);
            out.set(0.25f, -0.5f, 0.75f, true);
            return true;
        });
        McooFlightSimCompat.registerProvider((context, out) -> {
            calls.add(3);
            return true;
        });
        RecordingSink sink = new RecordingSink();
        assertTrue(McooFlightSimCompat.sampleIfActive(context(), sink));
        assertEquals(List.of(1, 2), calls, "the first claiming provider wins and later ones skip");
        assertEquals(0.25f, sink.throttle);
        assertEquals(-0.5f, sink.steer);
        assertEquals(0.75f, sink.pitch);
        assertTrue(sink.brake);
    }

    @Test
    void providerErrorsAreRateLimitLoggedWithMetadata() {
        McooFlightSimCompat.resetErrorThrottleForTest();
        assertTrue(FlyMeApi.registerFlightSimProvider((context, out) -> {
            throw new IllegalStateException("boom");
        }, ProviderMetadata.of("some_flight_mod", "Some Flight Mod", "2.0.0")));
        McooFlightSimCompat.registerProvider((context, out) -> {
            out.set(0.5f, 0.5f, 0.5f, false);
            return true;
        });

        RecordingSink first = new RecordingSink();
        assertTrue(McooFlightSimCompat.sampleIfActive(context(), first));
        assertEquals(0.5f, first.throttle);
        assertEquals(1, McooFlightSimCompat.providerErrorLogCountForTest(),
                "metadata-bearing provider error must emit one structured record");

        RecordingSink second = new RecordingSink();
        assertTrue(McooFlightSimCompat.sampleIfActive(context(), second));
        assertEquals(1, McooFlightSimCompat.providerErrorLogCountForTest(),
                "subsequent errors inside the 5 s window must not spam the log");
    }

    @Test
    void providerTakesOverAndAxesAreClamped() {
        RecordingSink sink = new RecordingSink();
        FlightSimControlProvider provider = (context, out) -> {
            out.set(5f, -5f, 2f, true);
            return true;
        };
        assertTrue(McooFlightSimCompat.registerProvider(provider));

        assertTrue(McooFlightSimCompat.sampleIfActive(context(), sink));
        assertEquals(1f, sink.throttle);
        assertEquals(-1f, sink.steer);
        assertEquals(1f, sink.pitch);
        assertTrue(sink.brake);

        assertTrue(McooFlightSimCompat.unregisterProvider(provider));
        assertTrue(McooFlightSimCompat.registerProvider((context, out) -> {
            out.set(Float.NaN, Float.POSITIVE_INFINITY, -2f, false);
            return true;
        }));
        RecordingSink nanSink = new RecordingSink();
        assertTrue(McooFlightSimCompat.sampleIfActive(context(), nanSink));
        assertEquals(0f, nanSink.throttle);
        assertEquals(0f, nanSink.steer, "non-finite axis is normalised to neutral");
        assertEquals(-1f, nanSink.pitch);
    }

    @Test
    void throwingProviderIsIsolatedAndNextProviderStillTakesOver() {
        McooFlightSimCompat.registerProvider((context, out) -> {
            throw new IllegalStateException("boom");
        });
        McooFlightSimCompat.registerProvider((context, out) -> {
            out.set(0.25f, -0.5f, 0.75f, false);
            return true;
        });

        RecordingSink sink = new RecordingSink();
        assertTrue(McooFlightSimCompat.sampleIfActive(context(), sink));
        assertEquals(0.25f, sink.throttle);
        assertEquals(-0.5f, sink.steer);
        assertEquals(0.75f, sink.pitch);
        assertFalse(sink.brake);
    }

    @Test
    void providerReturningFalseFallsBackToPlatformInput() {
        McooFlightSimCompat.registerProvider((context, out) -> false);
        RecordingSink sink = new RecordingSink();
        assertFalse(McooFlightSimCompat.sampleIfActive(context(), sink));
        assertEquals(0f, sink.throttle);
        assertEquals(0f, sink.steer);
        assertEquals(0f, sink.pitch);
        assertFalse(sink.brake);
    }

    @Test
    void unregisterStopsTakeover() {
        FlightSimControlProvider provider = (context, out) -> {
            out.set(1f, 1f, 1f, true);
            return true;
        };
        assertTrue(McooFlightSimCompat.registerProvider(provider));
        assertTrue(McooFlightSimCompat.unregisterProvider(provider));
        assertFalse(McooFlightSimCompat.sampleIfActive(context(), new RecordingSink()));
    }

    @Test
    void activationRequiresInstalledAirSupportedAndEnabledToggle() {
        assertTrue(McooFlightSimCompat.isActive(true, true, true, true));
        assertFalse(McooFlightSimCompat.isActive(false, true, true, true),
                "external mod not installed");
        assertFalse(McooFlightSimCompat.isActive(true, false, true, true),
                "GROUND must never activate flight simulation");
        assertFalse(McooFlightSimCompat.isActive(true, true, false, true),
                "definition must declare support");
        assertFalse(McooFlightSimCompat.isActive(true, true, true, false),
                "per-instance toggle must be enabled");
        assertEquals("elytra_flight_simulator", McooFlightSimCompat.MOD_ID);
    }

    private static FlightSimContext context() {
        return new FlightSimContext("pack:flyer", "instance-uuid", 0.0, 64.0, 0.0,
                0.1, 0.0, -0.1, 90f, 5f, -10f, 50f, 100f, 80f, 100f, true, 0.5f, true);
    }

    private static final class RecordingSink implements VehicleInputSink {
        private float throttle;
        private float steer;
        private float pitch;
        private boolean brake;

        @Override
        public void set(float throttle, float steer, float pitch, boolean brake) {
            this.throttle = throttle;
            this.steer = steer;
            this.pitch = pitch;
            this.brake = brake;
        }
    }
}