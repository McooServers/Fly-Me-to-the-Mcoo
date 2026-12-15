package dev.flymetothemcoo.core.net;

import dev.flymetothemcoo.core.physics.GroundStateSnapshot;

/**
 * Client-side render smoother for the 10 Hz {@code proxy_ground_telemetry} feed (P6-2).
 *
 * <p>Ground wheels spin continuously but the server only sends two samples per second of client
 * ticks, so naively snapping {@code wheelSpinDeg} every packet makes the wheels visibly stutter.
 * This class keeps the last rendered wheel angle and extrapolates it with the angular velocity
 * measured between packets; a new packet only replaces the velocity, never the visual angle, so
 * playback stays continuous. Every other channel is exponentially approached at 20 Hz and sampled
 * with the partial tick, matching the existing pose/engine interpolation conventions.</p>
 *
 * <p>Pure Java: no Minecraft, Fabric or allocation on the per-tick path. A snapshot is copied into
 * primitive fields and the returned values are read directly by the animation/lamp writers.</p>
 */
public final class GroundTelemetrySmoother {
    /** Scalar approach factor per 20 Hz client tick; two ticks cover roughly two thirds. */
    public static final float SCALAR_ALPHA = 0.45f;
    /**
     * P6-14: suspension travel is authored as a soft spring. It gets its own slower approach so
     * the 10 Hz packet boundary can never turn a rebound into a visible step, while the speed /
     * steering channels keep their existing responsiveness.
     */
    public static final float SUSPENSION_ALPHA = 0.26f;
    /** A wheel angle jump this large is a teleport/reset, not continuous rolling. */
    public static final float WHEEL_SPIN_RESET_DEG = 7200f;

    private boolean initialized;
    private int ticksSinceUpdate;
    private float wheelSpinVelocityPerTick;

    private float wheelSpin;
    private float prevWheelSpin;
    private float wheelSteer;
    private float prevWheelSteer;
    private float steeringWheel;
    private float prevSteeringWheel;
    private float forwardSpeed;
    private float prevForwardSpeed;
    private float speed;
    private float prevSpeed;
    private float driftAngle;
    private float prevDriftAngle;
    private float bodyPitchDyn;
    private float prevBodyPitchDyn;
    private float bodyRollDyn;
    private float prevBodyRollDyn;
    private float suspensionFl;
    private float prevSuspensionFl;
    private float suspensionFr;
    private float prevSuspensionFr;
    private float suspensionRl;
    private float prevSuspensionRl;
    private float suspensionRr;
    private float prevSuspensionRr;
    private float launchCharge;
    private float prevLaunchCharge;

    private float targetWheelSteer;
    private float targetSteeringWheel;
    private float targetForwardSpeed;
    private float targetSpeed;
    private float targetDriftAngle;
    private float targetBodyPitchDyn;
    private float targetBodyRollDyn;
    private float targetSuspensionFl;
    private float targetSuspensionFr;
    private float targetSuspensionRl;
    private float targetSuspensionRr;
    private float targetLaunchCharge;

    /** Feeds one authoritative snapshot. Non-finite channels are ignored (kept at zero). */
    public void accept(GroundStateSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        float nextWheelSpin = finiteOrZero(snapshot.wheelSpinDeg());
        targetWheelSteer = finiteOrZero(snapshot.wheelSteerDeg());
        targetSteeringWheel = finiteOrZero(snapshot.steeringWheelNorm());
        targetForwardSpeed = finiteOrZero(snapshot.forwardSpeedMps());
        targetSpeed = finiteOrZero(snapshot.speedMps());
        targetDriftAngle = finiteOrZero(snapshot.driftAngleDeg());
        targetBodyPitchDyn = finiteOrZero(snapshot.bodyPitchDynDeg());
        targetBodyRollDyn = finiteOrZero(snapshot.bodyRollDynDeg());
        targetSuspensionFl = finiteOrZero(snapshot.suspensionFl());
        targetSuspensionFr = finiteOrZero(snapshot.suspensionFr());
        targetSuspensionRl = finiteOrZero(snapshot.suspensionRl());
        targetSuspensionRr = finiteOrZero(snapshot.suspensionRr());
        targetLaunchCharge = clampUnit(snapshot.launchCharge());

        if (!initialized) {
            initialized = true;
            wheelSpin = nextWheelSpin;
            prevWheelSpin = nextWheelSpin;
            wheelSteer = targetWheelSteer;
            prevWheelSteer = targetWheelSteer;
            steeringWheel = targetSteeringWheel;
            prevSteeringWheel = targetSteeringWheel;
            forwardSpeed = targetForwardSpeed;
            prevForwardSpeed = targetForwardSpeed;
            speed = targetSpeed;
            prevSpeed = targetSpeed;
            driftAngle = targetDriftAngle;
            prevDriftAngle = targetDriftAngle;
            bodyPitchDyn = targetBodyPitchDyn;
            prevBodyPitchDyn = targetBodyPitchDyn;
            bodyRollDyn = targetBodyRollDyn;
            prevBodyRollDyn = targetBodyRollDyn;
            suspensionFl = targetSuspensionFl;
            prevSuspensionFl = targetSuspensionFl;
            suspensionFr = targetSuspensionFr;
            prevSuspensionFr = targetSuspensionFr;
            suspensionRl = targetSuspensionRl;
            prevSuspensionRl = targetSuspensionRl;
            suspensionRr = targetSuspensionRr;
            prevSuspensionRr = targetSuspensionRr;
            launchCharge = targetLaunchCharge;
            prevLaunchCharge = targetLaunchCharge;
            wheelSpinVelocityPerTick = 0f;
            ticksSinceUpdate = 0;
            return;
        }

        int elapsed = Math.max(1, ticksSinceUpdate);
        float delta = nextWheelSpin - wheelSpin;
        if (Math.abs(delta) > WHEEL_SPIN_RESET_DEG || !Float.isFinite(delta)) {
            wheelSpin = nextWheelSpin;
            prevWheelSpin = nextWheelSpin;
            wheelSpinVelocityPerTick = 0f;
        } else {
            // Spread the packet delta over the client ticks that have elapsed since the last
            // packet: a 2-tick 10 Hz stride yields half the delta per tick, exactly matching the
            // authoritative angular velocity instead of a 2-tick jump followed by a freeze.
            wheelSpinVelocityPerTick = delta / elapsed;
        }
        ticksSinceUpdate = 0;
    }

    /** Advances every channel by one 20 Hz client tick. */
    public void tick() {
        if (!initialized) {
            return;
        }
        prevWheelSpin = wheelSpin;
        wheelSpin += wheelSpinVelocityPerTick;
        prevWheelSteer = wheelSteer;
        wheelSteer = approach(wheelSteer, targetWheelSteer);
        prevSteeringWheel = steeringWheel;
        steeringWheel = approach(steeringWheel, targetSteeringWheel);
        prevForwardSpeed = forwardSpeed;
        forwardSpeed = approach(forwardSpeed, targetForwardSpeed);
        prevSpeed = speed;
        speed = approach(speed, targetSpeed);
        prevDriftAngle = driftAngle;
        driftAngle = approach(driftAngle, targetDriftAngle);
        prevBodyPitchDyn = bodyPitchDyn;
        bodyPitchDyn = approach(bodyPitchDyn, targetBodyPitchDyn);
        prevBodyRollDyn = bodyRollDyn;
        bodyRollDyn = approach(bodyRollDyn, targetBodyRollDyn);
        prevSuspensionFl = suspensionFl;
        suspensionFl = approach(suspensionFl, targetSuspensionFl, SUSPENSION_ALPHA);
        prevSuspensionFr = suspensionFr;
        suspensionFr = approach(suspensionFr, targetSuspensionFr, SUSPENSION_ALPHA);
        prevSuspensionRl = suspensionRl;
        suspensionRl = approach(suspensionRl, targetSuspensionRl, SUSPENSION_ALPHA);
        prevSuspensionRr = suspensionRr;
        suspensionRr = approach(suspensionRr, targetSuspensionRr, SUSPENSION_ALPHA);
        prevLaunchCharge = launchCharge;
        launchCharge = approach(launchCharge, targetLaunchCharge);
        ticksSinceUpdate++;
    }

    public void clear() {
        initialized = false;
        ticksSinceUpdate = 0;
        wheelSpinVelocityPerTick = 0f;
        wheelSpin = 0f;
        prevWheelSpin = 0f;
        wheelSteer = 0f;
        prevWheelSteer = 0f;
        steeringWheel = 0f;
        prevSteeringWheel = 0f;
        forwardSpeed = 0f;
        prevForwardSpeed = 0f;
        speed = 0f;
        prevSpeed = 0f;
        driftAngle = 0f;
        prevDriftAngle = 0f;
        bodyPitchDyn = 0f;
        prevBodyPitchDyn = 0f;
        bodyRollDyn = 0f;
        prevBodyRollDyn = 0f;
        suspensionFl = 0f;
        prevSuspensionFl = 0f;
        suspensionFr = 0f;
        prevSuspensionFr = 0f;
        suspensionRl = 0f;
        prevSuspensionRl = 0f;
        suspensionRr = 0f;
        prevSuspensionRr = 0f;
        launchCharge = 0f;
        prevLaunchCharge = 0f;
        targetLaunchCharge = 0f;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public float wheelSpinDeg(float partialTick) {
        return lerp(prevWheelSpin, wheelSpin, partialTick);
    }

    public float wheelSteerDeg(float partialTick) {
        return lerp(prevWheelSteer, wheelSteer, partialTick);
    }

    public float steeringWheelNorm(float partialTick) {
        return lerp(prevSteeringWheel, steeringWheel, partialTick);
    }

    public float forwardSpeedMps(float partialTick) {
        return lerp(prevForwardSpeed, forwardSpeed, partialTick);
    }

    public float speedMps(float partialTick) {
        return lerp(prevSpeed, speed, partialTick);
    }

    public float driftAngleDeg(float partialTick) {
        return lerp(prevDriftAngle, driftAngle, partialTick);
    }

    public float bodyPitchDynDeg(float partialTick) {
        return lerp(prevBodyPitchDyn, bodyPitchDyn, partialTick);
    }

    public float bodyRollDynDeg(float partialTick) {
        return lerp(prevBodyRollDyn, bodyRollDyn, partialTick);
    }

    public float suspensionFl(float partialTick) {
        return lerp(prevSuspensionFl, suspensionFl, partialTick);
    }

    public float suspensionFr(float partialTick) {
        return lerp(prevSuspensionFr, suspensionFr, partialTick);
    }

    public float suspensionRl(float partialTick) {
        return lerp(prevSuspensionRl, suspensionRl, partialTick);
    }

    public float suspensionRr(float partialTick) {
        return lerp(prevSuspensionRr, suspensionRr, partialTick);
    }

    public float launchCharge(float partialTick) {
        return lerp(prevLaunchCharge, launchCharge, partialTick);
    }

    private static float approach(float current, float target) {
        return approach(current, target, SCALAR_ALPHA);
    }

    private static float approach(float current, float target, float alpha) {
        float delta = target - current;
        if (!Float.isFinite(delta)) {
            return current;
        }
        return current + delta * alpha;
    }

    private static float finiteOrZero(float value) {
        return Float.isFinite(value) ? value : 0f;
    }

    private static float clampUnit(float value) {
        return Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : 0f;
    }

    private static float lerp(float from, float to, float partialTick) {
        float amount = Float.isFinite(partialTick)
                ? Math.max(0f, Math.min(1f, partialTick)) : 0f;
        return from + (to - from) * amount;
    }
}
