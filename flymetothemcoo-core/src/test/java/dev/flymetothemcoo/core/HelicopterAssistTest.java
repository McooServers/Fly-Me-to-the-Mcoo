package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.physics.AirPhysicsSolver;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import dev.flymetothemcoo.core.physics.VehiclePhysicsState;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HelicopterAssistTest {
    private static final VehicleProperties PROPERTIES = new VehicleProperties(Map.of())
            .withOverrides(Map.of(
                    "engineSpeed", 0.1225f,
                    "yawSpeed", 2.15f,
                    "pitchSpeed", 1.5f,
                    "rollFactor", 25f,
                    "horizontalDecay", 0.9f,
                    "verticalDecay", 0.8f,
                    "verticalSpeed", 0.0325f,
                    "helicopterTiltResponse", 1.35f,
                    "helicopterForwardBoost", 1.2f,
                    "helicopterStrafeSpeed", 0.045f));

    @Test
    void bothLongitudinalReleaseDirectionsBrakeAndSettleWithoutReverseTravel() {
        for (float direction : new float[] {1f, -1f}) {
            var solver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(solver, 75, 0f, 0f, direction);
            double speed = direction * solver.state().velocityZ() * 20.0;
            assertTrue(speed > 10.0 && speed < 19.0, "retain the pack's forward speed range");
            boolean braked = false;
            float brakePeak = 0f;
            float rebound = -1000f;
            for (int tick = 0; tick < 65; tick++) {
                hold(solver, 1, 0f, 0f, 0f);
                double next = direction * solver.state().velocityZ() * 20.0;
                assertTrue(next >= -1.0E-7 && next <= speed + 1.0E-7,
                        "neutral stick must brake without reversing or adding more speed");
                speed = next;
                float pitch = direction * solver.pitch();
                if (tick == 3) {
                    assertTrue(pitch > 5f, "release must ease out of the previous tilt");
                }
                if (tick == 39) {
                    assertTrue(speed > 0.75, "retain a little forward momentum after two seconds");
                    assertTrue(speed < 3.5, "the flare must also keep the stop distance bounded");
                }
                if (pitch < -5f) {
                    braked = true;
                }
                if (braked) {
                    brakePeak = Math.min(brakePeak, pitch);
                    rebound = Math.max(rebound, pitch);
                }
            }
            assertTrue(braked, "release must build a visible counter-tilt from the residual speed");
            assertTrue(brakePeak < -5f, "the brake peak must stay visible, got " + brakePeak);
            assertTrue(rebound < 0.5f, "no repeated nodding after the brake peak, got " + rebound);
            assertTrue(speed < 0.1 && Math.abs(solver.pitch()) < 0.1f);
        }
    }

    @Test
    void lateralTapMovesBothWaysWithLittleYawAndBrakesOnRelease() {
        for (float direction : new float[] {1f, -1f}) {
            var solver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(solver, 10, 0f, direction, 0f);
            assertTrue(direction * solver.state().velocityX() * 20 > 3.0);
            assertTrue(direction * solver.roll() < -5f);
            assertTrue(Math.abs(solver.yaw()) < 5f);
            hold(solver, 7, 0f, 0f, 0f);
            assertTrue(direction * solver.roll() < -3f,
                    "release must still be unloading the bank instead of snapping level");
            hold(solver, 11, 0f, 0f, 0f);
            assertTrue(direction * solver.roll() > 1.0f,
                    "bank back into the remaining lateral drift");
            hold(solver, 40, 0f, 0f, 0f);
            assertTrue(Math.abs(solver.yaw()) < 7f, "yaw rate should run out on its own");
            assertTrue(solver.speedMetersPerSecond() < 0.2);
        }
        var atSpeed = airborne(PROPERTIES, 0f, 0f, 0f, 23.0, 1f);
        hold(atSpeed, 10, 0f, 1f, 1f);
        assertTrue(atSpeed.yaw() < -12f, "forward flight preserves stronger turning authority");
    }

    @Test
    void configuredClimbAndDescentReachDifferentSpeedsAndArrestVerticalMotion() {
        VehicleProperties tuned = PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 7f, "helicopterDescentSpeed", 3f));
        var solver = airborne(tuned, 0f, 0f, 0f, 0.0, 1f);
        hold(solver, 55, 1f, 0f, 0f);
        assertEquals(7.0, solver.state().velocityY() * 20, 0.35);
        hold(solver, 24, 0f, 0f, 0f);
        assertTrue(solver.state().velocityY() >= 0.0);
        assertEquals(0.0, solver.state().velocityY() * 20, 0.04);
        hold(solver, 55, -1f, 0f, 0f);
        assertEquals(-3.0, solver.state().velocityY() * 20, 0.2);
        hold(solver, 24, 0f, 0f, 0f);
        assertTrue(solver.state().velocityY() <= 0.0);
        assertEquals(0.0, solver.state().velocityY() * 20, 0.04);
    }

    @Test
    void verticalResponseAtCombinedTiltDoesNotDependOnHeading() {
        for (float power : new float[] {0.6f, 1f}) {
            var north = airborne(PROPERTIES, 0f, 27f, -22f, 0.0, power);
            var east = airborne(PROPERTIES, 90f, 27f, -22f, 0.0, power);
            var west = airborne(PROPERTIES, -90f, 27f, -22f, 0.0, power);
            hold(north, 1, 1f, 0f, 0f);
            hold(east, 1, 1f, 0f, 0f);
            hold(west, 1, 1f, 0f, 0f);
            assertEquals(north.state().velocityY(), east.state().velocityY(), 1.0E-8);
            assertEquals(north.state().velocityY(), west.state().velocityY(), 1.0E-8);
        }
    }

    @Test
    void nativeAssistTuningDoesNotAffectAdvancedControlOrUnpoweredFlight() {
        var normal = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        var tuned = airborne(PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 16f, "helicopterDescentSpeed", 16f,
                "helicopterBrakeAcceleration", 24f, "helicopterAttitudeDamping", 0.85f)),
                0f, 0f, 0f, 0.0, 1f);
        for (int i = 0; i < 30; i++) {
            VehicleInput axes = VehicleInput.axes(i, 1f, 0.25f, 0.15f, -0.25f, false);
            var frame = new VehiclePhysicsInput(axes, true, false, 0.0, false);
            normal.step(frame);
            tuned.step(frame);
            assertEquals(normal.state(), tuned.state());
        }
        tuned.setHealth(0f);
        double initialY = tuned.y();
        hold(tuned, 35, 1f, 0f, 0f);
        assertTrue(tuned.y() < initialY, "climb assist must not lift an unpowered rotorcraft");
    }

    @Test
    void releaseRateAndBrakeSwingStayBoundedAndMirrored() {
        float[] pitchSwing = new float[2];
        float[] pitchFirstDelta = new float[2];
        float[] rollSwing = new float[2];
        float[] rollFirstDelta = new float[2];
        for (int i = 0; i < 2; i++) {
            float direction = i == 0 ? 1f : -1f;
            var pitchSolver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(pitchSolver, 75, 0f, 0f, direction);
            float pitchBefore = direction * pitchSolver.pitch();
            float pitchPrevious = pitchBefore;
            float pitchPeak = pitchBefore;
            float pitchMaxDelta = 0f;
            float pitchFirst = 0f;
            for (int tick = 0; tick < 60; tick++) {
                hold(pitchSolver, 1, 0f, 0f, 0f);
                float pitch = direction * pitchSolver.pitch();
                if (tick == 0) {
                    pitchFirst = Math.abs(pitch - pitchPrevious);
                }
                pitchMaxDelta = Math.max(pitchMaxDelta, Math.abs(pitch - pitchPrevious));
                pitchPrevious = pitch;
                pitchPeak = Math.min(pitchPeak, pitch);
            }
            assertTrue(pitchFirst < 1.2f,
                    "release must start without a nose snap, first=" + pitchFirst);
            assertTrue(pitchMaxDelta < 3.8f,
                    "release pitch rate must stay bounded, max=" + pitchMaxDelta);
            pitchSwing[i] = pitchBefore - pitchPeak;
            pitchFirstDelta[i] = pitchFirst;
            assertTrue(pitchSwing[i] < 40f,
                    "counter-tilt swing must stay below the old 50 degree flip, got "
                            + pitchSwing[i]);

            var rollSolver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(rollSolver, 10, 0f, direction, 0f);
            float rollBefore = direction * rollSolver.roll();
            float rollPrevious = rollBefore;
            float rollPeak = rollBefore;
            float rollMaxDelta = 0f;
            float rollFirst = 0f;
            for (int tick = 0; tick < 50; tick++) {
                hold(rollSolver, 1, 0f, 0f, 0f);
                float roll = direction * rollSolver.roll();
                if (tick == 0) {
                    rollFirst = Math.abs(roll - rollPrevious);
                }
                rollMaxDelta = Math.max(rollMaxDelta, Math.abs(roll - rollPrevious));
                rollPrevious = roll;
                rollPeak = Math.min(rollPeak, roll);
            }
            assertTrue(rollFirst < 0.9f,
                    "lateral release must start without a bank snap, first=" + rollFirst);
            assertTrue(rollMaxDelta < 1.9f,
                    "lateral release rate must stay bounded, max=" + rollMaxDelta);
            rollSwing[i] = rollBefore - rollPeak;
            rollFirstDelta[i] = rollFirst;
            assertTrue(rollSwing[i] < 16f,
                    "counter-bank swing must stay gentle, got " + rollSwing[i]);
        }
        assertEquals(pitchSwing[0], pitchSwing[1], 0.2f, "W and S must mirror");
        assertEquals(pitchFirstDelta[0], pitchFirstDelta[1], 0.05f, "W and S onset must mirror");
        assertEquals(rollSwing[0], rollSwing[1], 0.2f, "A and D must mirror");
        assertEquals(rollFirstDelta[0], rollFirstDelta[1], 0.05f, "A and D onset must mirror");
    }

    @Test
    void shortTapAndImmediateReversalStayContinuous() {
        var tap = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        hold(tap, 6, 0f, 0f, 1f);
        double tapSpeed = tap.state().velocityZ() * 20.0;
        float previous = tap.pitch();
        float maxDelta = 0f;
        for (int tick = 0; tick < 65; tick++) {
            hold(tap, 1, 0f, 0f, 0f);
            maxDelta = Math.max(maxDelta, Math.abs(tap.pitch() - previous));
            previous = tap.pitch();
            assertTrue(tap.state().velocityZ() * 20.0 <= tapSpeed + 1.0E-7,
                    "a short tap must not gain speed after release");
        }
        assertTrue(maxDelta < 3.8f, "short-tap recovery must stay smooth, max=" + maxDelta);
        assertTrue(Math.abs(tap.pitch()) < 0.1f && tap.speedMetersPerSecond() < 0.1);

        var reversal = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        previous = reversal.pitch();
        maxDelta = 0f;
        for (int tick = 0; tick < 140; tick++) {
            float input = tick < 35 ? 1f : tick < 70 ? -1f : 0f;
            hold(reversal, 1, 0f, 0f, input);
            float delta = Math.abs(reversal.pitch() - previous);
            maxDelta = Math.max(maxDelta, delta);
            previous = reversal.pitch();
            assertTrue(Float.isFinite(reversal.pitch()) && Float.isFinite(reversal.roll()),
                    "immediate reversal must not produce a non-finite pose");
        }
        assertTrue(maxDelta < 3.5f, "held-side reversal must remain continuous, max=" + maxDelta);
        assertTrue(Math.abs(reversal.pitch()) < 0.1f);
    }

    @Test
    void lateralReversalInForwardFlightKeepsBankRateContinuous() {
        for (float direction : new float[] {1f, -1f}) {
            var solver = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
            hold(solver, 75, 0f, 0f, 1f);
            hold(solver, 19, 0f, direction, 1f);
            float bankBefore = solver.roll();
            hold(solver, 1, 0f, direction, 1f);
            float precedingRate = solver.roll() - bankBefore;
            assertTrue(direction * solver.roll() < -5f);

            for (int tick = 0; tick < 20; tick++) {
                bankBefore = solver.roll();
                hold(solver, 1, 0f, -direction, 1f);
                float bankRate = solver.roll() - bankBefore;
                assertTrue(Math.abs(bankRate) < 3.5f, "bank rate stays bounded during reversal");
                assertTrue(Math.abs(bankRate - precedingRate) < 0.91f,
                        "bank rate changes gradually when steering crosses neutral");
                precedingRate = bankRate;
            }
            assertTrue(direction * solver.roll() > 5f, "airframe reaches the commanded bank");
        }
    }

    @Test void collectiveHoverAndUnpoweredSpool() {
        var heli = airborne(PROPERTIES,0,0,0,0,1);
        var cold = airborne(PROPERTIES,0,0,0,0,0);
        for(int i=0;i<100;i++) {
            heli.step(new VehiclePhysicsInput(VehicleInput.collective(i,.75f,0,0,0),true,false,0,false));
            if(i<24) cold.step(new VehiclePhysicsInput(VehicleInput.collective(i,0,0,0,0),true,false,0,false));
        }
        assertEquals(.9,cold.rotorDrive().rpm(),.025);
        assertEquals(0,heli.vy(),.001);
        hold(heli,1,0,0,0);
        assertTrue(heli.rotorDrive()==null);
    }

    @Test
    void groundAbsoluteCollectiveAppliesYawInsteadOfDroppingIt() {
        var solver = grounded(PROPERTIES);
        float before = solver.yaw();
        float maxStep = 0f;
        float previous = before;
        for (int i = 0; i < 20; i++) {
            solver.step(new VehiclePhysicsInput(
                    VehicleInput.collective(i, 0.5f, 1f, 0f, 0f), true, false, 0.0, false));
            assertTrue(Float.isFinite(solver.yaw()), "ground yaw must stay finite");
            maxStep = Math.max(maxStep, Math.abs(solver.yaw() - previous));
            previous = solver.yaw();
        }
        assertEquals(0.0, solver.vy(), 0.01);
        assertTrue(solver.yaw() > before + 20f,
                "ground collective yaw must turn the airframe, got " + solver.yaw());
        assertTrue(maxStep < 3f, "ground yaw must stay at the governed pack rate");

        float settled = solver.yaw();
        for (int i = 20; i < 35; i++) {
            solver.step(new VehiclePhysicsInput(
                    VehicleInput.collective(i, 0.5f, 0f, 0f, 0f), true, false, 0.0, false));
        }
        assertEquals(settled, solver.yaw(), 0.001f, "centred yaw must not creep on the ground");
    }

    @Test
    void trueInvertedAttitudeDescendsUnderPositiveCollective() {
        // Build the flip through the negotiated body-axis path: restore() clamps plain Euler
        // pitch to +/-75 degrees, so a saved pitch=180 can never prove inverted flight.
        var inverted = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        var level = airborne(PROPERTIES, 0f, 0f, 0f, 0.0, 1f);
        for (int i = 0; i < 120; i++) {
            var frame = new VehiclePhysicsInput(
                    VehicleInput.collective(i, 0f, 0f, 1f, 0f), true, false, 0.0, false);
            inverted.step(frame);
            level.step(frame);
        }
        assertTrue(Math.abs(Math.abs(inverted.pitch()) - 180f) < 5f,
                "the quaternion flip must reach a real inverted attitude, pitch="
                        + inverted.pitch());
        assertTrue(Math.abs(inverted.roll()) < 5f);

        double invertedStartY = inverted.y();
        for (int i = 0; i < 20; i++) {
            inverted.step(new VehiclePhysicsInput(
                    VehicleInput.collective(i, 1f, 0f, 0f, 0f), true, false, 0.0, false));
            level.step(new VehiclePhysicsInput(
                    VehicleInput.collective(i, 0f, 0f, 0f, 0f), true, false, 0.0, false));
        }
        assertTrue(inverted.vy() < 0.0, "an inverted rotor must not climb at positive collective");
        assertTrue(inverted.y() < invertedStartY,
                "positive collective while inverted must lose altitude");
        assertTrue(inverted.y() < level.y(),
                "downward rotor thrust must descend faster than the unpowered inverted airframe");
        assertTrue(inverted.vy() < level.vy());
        assertTrue(Float.isFinite(inverted.pitch()) && Float.isFinite(inverted.roll()));
    }

    @Test
    void packClimbAndDescentSpeedsScaleTheGovernedRotorResponse() {
        var slow = airborne(PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 5f, "helicopterDescentSpeed", 2f)), 0f, 0f, 0f, 0.0, 1f);
        var fast = airborne(PROPERTIES.withOverrides(Map.of(
                "helicopterClimbSpeed", 9f, "helicopterDescentSpeed", 4f)), 0f, 0f, 0f, 0.0, 1f);
        holdCollective(slow, 240, 1f, 0f);
        holdCollective(fast, 240, 1f, 0f);
        assertEquals(5.0, slow.state().velocityY() * 20, 0.3);
        assertEquals(9.0, fast.state().velocityY() * 20, 0.3);
        assertTrue(fast.state().velocityY() > slow.state().velocityY());

        holdCollective(slow, 240, -1f, 0f);
        holdCollective(fast, 240, -1f, 0f);
        assertEquals(-2.0, slow.state().velocityY() * 20, 0.3);
        assertEquals(-4.0, fast.state().velocityY() * 20, 0.3);
        assertTrue(fast.state().velocityY() < slow.state().velocityY());
    }

    private static AirPhysicsSolver grounded(VehicleProperties props) {
        var solver = new AirPhysicsSolver(props, VehicleDefinition.FLIGHT_PROFILE_HELICOPTER,
                100f, 0f, false, 100f, 0f, 500.0, 0.0, 0.0, 0.0, 0f, 0f,
                100f, 100f, AfterburnerConfig.DISABLED, 0f, 20f);
        solver.restore(new VehiclePhysicsState(0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0f, 0f, 0f, 1f, 1f, 0f, 100f, 100f, 100f, 100f,
                true, true, false, 0f, 0f, 0f));
        return solver;
    }

    private static void holdCollective(AirPhysicsSolver solver, int ticks, float collective,
                                       float yaw) {
        for (int i = 0; i < ticks; i++) {
            solver.step(new VehiclePhysicsInput(
                    VehicleInput.collective(i, collective, yaw, 0f, 0f), true, false, 0.0, false));
        }
    }

    private static AirPhysicsSolver airborne(VehicleProperties props, float yaw, float pitch, float roll,
                                             double forwardMps, float power) {
        var solver = new AirPhysicsSolver(props, VehicleDefinition.FLIGHT_PROFILE_HELICOPTER,
                100f, 0f, false, 100f, 0f, 500.0, 0.0, 150.0, 0.0, yaw, pitch,
                100f, 100f, AfterburnerConfig.DISABLED, 0f, 20f);
        solver.restore(new VehiclePhysicsState(0.0, 150.0, 0.0, 0.0, 0.0, forwardMps / 20.0,
                yaw, pitch, roll, power, power, 0f, 100f, 100f, 100f, 100f,
                false, true, false, 0f, power < 0.8f ? 1f : 0f, 0f));
        return solver;
    }

    private static void hold(AirPhysicsSolver solver, int ticks, float throttle, float steer, float pitch) {
        for (int i = 0; i < ticks; i++) {
            solver.step(new VehiclePhysicsInput(new VehicleInput(i, throttle, steer, pitch, false),
                    true, false, 0.0, false));
        }
    }
}
