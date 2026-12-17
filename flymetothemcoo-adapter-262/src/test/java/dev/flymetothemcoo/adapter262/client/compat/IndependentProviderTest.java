package dev.flymetothemcoo.adapter262.client.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.api.AdvancedVehicleInputSink;
import dev.flymetothemcoo.api.CameraFollowOptions;
import dev.flymetothemcoo.api.CameraOverrideHandle;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlightSimControlProvider;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.IndependentFlightSimControlProvider;
import dev.flymetothemcoo.api.VehicleInputSink;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class IndependentProviderTest {
    private static final CameraFollowOptions FULL = CameraFollowOptions.FULL;
    private final List<String> commits = new ArrayList<>();
    private final AdvancedVehicleInputSink output = new AdvancedVehicleInputSink() {
        @Override
        public void set(float throttle, float steer, float pitch, boolean brake) {
            commits.add("simple " + steer);
        }

        @Override
        public void setAxes(float throttle, float yaw, float pitch, float roll, boolean brake) {
            commits.add("axes " + throttle + " " + yaw + " " + pitch + " " + roll + " " + brake);
        }

        @Override
        public void setSpaceshipAxes(float vertical, float yaw, float pitch, float roll, float longitudinal,
                                     float strafe) {
            commits.add("spaceship " + longitudinal + " " + strafe);
        }
    };

    @AfterEach
    void cleanup() {
        McooFlightSimCompat.clearProviders();
        McooFlightSimCompat.resetGroundCamera();
    }

    @Test
    void independentWinsAndReleasesToOrdinaryProviderRegardlessOfToggle() {
        FlyMeApi.registerFlightSimProvider((context, out) -> {
            out.set(0, -1, 0, false);
            return true;
        });
        Pilot pilot = new Pilot();
        FlyMeApi.registerFlightSimProvider(pilot);
        assertTrue(tick("a", false, true));
        assertTrue(tick("a", true, true));
        assertEquals(List.of("axes 1.0 0.0 -1.0 1.0 true", "axes 1.0 0.0 -1.0 1.0 true"), commits);
        assertSame(FULL, McooFlightSimCompat.cameraOverride());
        pilot.active = false;
        assertTrue(tick("a", true, true));
        assertEquals("simple -1.0", commits.getLast());
        assertNull(McooFlightSimCompat.cameraOverride());
        assertTrue(tick("a", false, true));
        assertEquals("simple -1.0", commits.getLast());
        assertEquals(1, pilot.losses);
    }

    @Test
    void discardedWritesInvalidAxesAndAbandonedLeasesCannotWinOrLeak() {
        VehicleInputSink[] retained = new VehicleInputSink[1];
        FlyMeApi.registerFlightSimProvider((ctx, out) -> {
            retained[0] = out;
            out.set(1, 1, 1, true);
            request(ctx);
            return false;
        });
        FlyMeApi.registerFlightSimProvider((ctx, out) -> {
            out.set(1, 1, 1, true);
            throw new IllegalStateException("after set");
        });
        FlyMeApi.registerFlightSimProvider((ctx, out) -> {
            retained[0].set(1, 1, 1, true);
            return true;
        });
        FlyMeApi.registerFlightSimProvider((ctx, out) -> {
            ((AdvancedVehicleInputSink) out).setAxes(1, 0, 0, Float.NaN, true);
            return true;
        });
        assertFalse(tick("a", true, true));
        assertTrue(commits.isEmpty());
        assertNull(McooFlightSimCompat.cameraOverride());
        FlyMeApi.registerFlightSimProvider((ctx, out) -> {
            out.set(0, 0.5f, 0, false);
            return true;
        });
        assertTrue(tick("a", true, true));
        assertEquals(List.of("simple 0.5"), commits);
        assertNull(McooFlightSimCompat.cameraOverride());
    }

    @Test
    void failedActivationAndFailedSamplesFallThroughWithoutStealingTheCamera() {
        Pilot first = new Pilot();
        Pilot second = new Pilot();
        FlyMeApi.registerFlightSimProvider(first);
        FlyMeApi.registerFlightSimProvider(second);
        assertFalse(McooFlightSimCompat.usesInstanceToggle());
        assertTrue(tick("a", false, true));
        assertNull(second.handle);
        CameraOverrideHandle stale = first.handle;
        first.failedSample = true;
        assertTrue(tick("a", false, true));
        assertEquals(1, first.losses);
        CameraOverrideHandle current = second.handle;
        stale.close();
        assertSame(FULL, McooFlightSimCompat.cameraOverride());
        first.failedActivation = true;
        assertTrue(tick("a", false, true));
        assertSame(current, second.handle);
        current.close();
        current.close();
        assertNull(McooFlightSimCompat.cameraOverride());
        assertEquals(3, commits.size());
    }

    @Test
    void staleTelemetryRemountUnregisterAndDisconnectInvalidateSession() {
        Pilot pilot = new Pilot();
        FlyMeApi.registerFlightSimProvider(pilot);
        assertTrue(McooFlightSimCompat.requestCameraOverride("demo", "a", FULL).isEmpty());
        assertTrue(tick("a", false, true));
        assertFalse(tick("a", false, false));
        assertNull(McooFlightSimCompat.cameraOverride());
        assertTrue(tick("a", false, true));
        CameraOverrideHandle old = pilot.handle;
        assertTrue(tick("b", false, true));
        old.close();
        assertSame(FULL, McooFlightSimCompat.cameraOverride());
        FlyMeApi.unregisterFlightSimProvider(pilot);
        assertFalse(tick("b", false, true));
        assertNull(McooFlightSimCompat.cameraOverride());
        FlyMeApi.registerFlightSimProvider(pilot);
        assertTrue(tick("a", false, true));
        McooFlightSimCompat.reset();
        McooFlightSimCompat.reset();
        assertNull(McooFlightSimCompat.cameraOverride());
        assertEquals(4, pilot.losses);
    }

    @Test
    void reRegistrationReleasesOldStateBeforeResamplingSameObject() {
        Pilot pilot = new Pilot();
        FlyMeApi.registerFlightSimProvider(pilot);
        assertTrue(tick("a", false, true));
        FlyMeApi.unregisterFlightSimProvider(pilot);
        FlyMeApi.registerFlightSimProvider(pilot);
        assertTrue(tick("a", false, true));
        assertEquals(1, pilot.losses);
        assertSame(FULL, McooFlightSimCompat.cameraOverride());
    }

    @Test
    void oldServerOnlyOffersSimpleSinkAndRejectsAdvancedClaim() {
        Pilot pilot = new Pilot();
        FlyMeApi.registerFlightSimProvider(pilot);
        VehicleInputSink basic = output::set;
        assertFalse(McooFlightSimCompat.sampleIfActive(context("a"), basic, false, true));
        assertNull(McooFlightSimCompat.cameraOverride());
        assertTrue(commits.isEmpty());
    }

    @Test
    void incompatibleAxesReleaseCameraAndLetSpaceshipProviderWin() {
        Pilot legacy = new Pilot();
        FlyMeApi.registerFlightSimProvider(legacy);
        assertTrue(tick("a", false, true));
        assertSame(FULL, McooFlightSimCompat.cameraOverride());

        FlightSimControlProvider spaceship = new FlightSimControlProvider() {
            @Override
            public boolean sample(FlightSimContext context, VehicleInputSink sink) {
                ((AdvancedVehicleInputSink) sink).setSpaceshipAxes(0, 0, 0, 0, .5f, .25f);
                return true;
            }

            @Override
            public List<String> priorityKeyMappings() {
                return List.of("key.demo.strafe");
            }
        };
        FlyMeApi.registerFlightSimProvider(spaceship);
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, true));
        assertEquals("spaceship 0.5 0.25", commits.getLast());
        assertEquals(List.of("key.demo.strafe"), McooFlightSimCompat.priorityKeyMappings());
        assertEquals(1, legacy.losses);
        assertNull(McooFlightSimCompat.cameraOverride());

        FlyMeApi.unregisterFlightSimProvider(spaceship);
        assertFalse(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, true));
        assertTrue(McooFlightSimCompat.priorityKeyMappings().isEmpty());
        assertNull(McooFlightSimCompat.cameraOverride());
        assertEquals(2, commits.size());
    }

    @Test
    void shipCameraRetainsDynamicTravelAboveMaxBaseDistance() {
        float[] distance = {16f};
        FlyMeApi.registerFlightSimProvider(new FlightSimControlProvider() {
            @Override public boolean sample(FlightSimContext ctx, VehicleInputSink sink) {
                var camera = McooFlightSimCompat.requestCameraOverride("demo",ctx.instanceId(),FULL).orElseThrow();
                camera.setThirdPersonOffset(0,2,16);
                camera.setThirdPersonOffset(0,2,distance[0]);
                ((AdvancedVehicleInputSink)sink).setSpaceshipAxes(0,0,0,0,1,0);
                return true;
            }
        });
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"),output,true,true));
        distance[0] = 20.5f;
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"),output,true,true));
        assertEquals(18.25f,McooFlightSimCompat.cameraDistance(.5f));
        assertEquals(20.5f,McooFlightSimCompat.cameraDistance(1));
        distance[0] = 25;
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"),output,true,true));
        assertEquals(21f,McooFlightSimCompat.cameraDistance(1));
    }

    @Test
    void shipLookRequiresSpaceshipSamplingAndInterpolates() {
        boolean[] accepted = {true};
        boolean[] spaceship = {false};
        float[] look = {40f, -20f};
        FlyMeApi.registerFlightSimProvider(new FlightSimControlProvider() {
            @Override
            public boolean sample(FlightSimContext context, VehicleInputSink sink) {
                var camera = McooFlightSimCompat.requestCameraOverride("demo",
                        context.instanceId(), FULL).orElseThrow();
                accepted[0] = camera.setShipLook(look[0], look[1]);
                if (spaceship[0]) {
                    ((AdvancedVehicleInputSink) sink).setSpaceshipAxes(0, 0, 0, 0, 0, 0);
                } else {
                    ((AdvancedVehicleInputSink) sink).setAxes(0, 0, 0, 0, false);
                }
                return true;
            }
        });

        // A non-spaceship provider sample may keep its lease but cannot rotate the ship look.
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, false));
        assertFalse(accepted[0]);
        assertEquals(0f, McooFlightSimCompat.shipYaw(1f));
        assertEquals(0f, McooFlightSimCompat.shipPitch(1f));

        // The same provider on a spaceship channel is accepted and interpolates across ticks.
        spaceship[0] = true;
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, true));
        assertTrue(accepted[0]);
        assertEquals(20f, McooFlightSimCompat.shipYaw(0.5f), 0.001f);
        assertEquals(-10f, McooFlightSimCompat.shipPitch(0.5f), 0.001f);
        look[0] = 80f;
        look[1] = 10f;
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, true));
        assertEquals(60f, McooFlightSimCompat.shipYaw(0.5f), 0.001f);
        assertEquals(-5f, McooFlightSimCompat.shipPitch(0.5f), 0.001f);
        assertEquals(40f, McooFlightSimCompat.shipYaw(0f), 0.001f);
        assertEquals(80f, McooFlightSimCompat.shipYaw(1f), 0.001f);

        // Non-finite look angles are ignored even on an active spaceship sample.
        look[0] = Float.NaN;
        look[1] = 0f;
        assertTrue(McooFlightSimCompat.sampleForControlChannel(context("a"), output, true, true));
        assertFalse(accepted[0]);

        // Ground camera leases never pass the flight-look gate either.
        McooFlightSimCompat.beginGroundSample("a", false);
        CameraOverrideHandle ground = McooFlightSimCompat.requestGroundCameraOverride("demo",
                "a", FULL).orElseThrow();
        assertFalse(ground.setShipLook(10f, 10f));
        McooFlightSimCompat.endGroundSample(false);
    }

    private boolean tick(String instance, boolean toggle, boolean live) {
        return McooFlightSimCompat.sampleIfActive(context(instance), output, toggle, live);
    }

    private static FlightSimContext context(String instance) {
        return new FlightSimContext("test:plane", instance, 0, 100, 0, 0, 0, 0,
                0, 0, 0, 1, 1, 1, 1, false, 0, true);
    }

    private static CameraOverrideHandle request(FlightSimContext context) {
        return McooFlightSimCompat.requestCameraOverride("demo", context.instanceId(), FULL)
                .orElseThrow();
    }

    private static final class Pilot implements IndependentFlightSimControlProvider {
        private CameraOverrideHandle handle;
        private boolean active = true;
        private boolean failedActivation;
        private boolean failedSample;
        private int losses;

        @Override
        public boolean isActive(FlightSimContext context) {
            if (failedActivation) {
                throw new IllegalStateException("activation");
            }
            return active;
        }

        @Override
        public boolean sample(FlightSimContext context, VehicleInputSink sink) {
            assertTrue(McooFlightSimCompat.requestCameraOverride("demo", "wrong", FULL).isEmpty());
            handle = request(context);
            assertTrue(McooFlightSimCompat.requestCameraOverride("other", context.instanceId(), FULL).isEmpty());
            if (!(sink instanceof AdvancedVehicleInputSink axes)) {
                return false;
            }
            axes.setAxes(2f, 0f, -2f, 3f, true);
            if (failedSample) {
                throw new IllegalStateException("failed sample");
            }
            return true;
        }

        @Override
        public void onControlLost() {
            losses++;
            handle.close();
        }
    }
}
