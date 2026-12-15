package dev.flymetothemcoo.api;

import java.util.Objects;

/**
 * Immutable ground-vehicle telemetry snapshot on the same client replay clock as
 * {@link VehicleAttitude} and {@link VehicleStatus}.
 *
 * <p>The snapshot is available for the local pilot and, through
 * {@link FlyMeApi#groundStatus(String)}, for any nearby tracked ground instance that has received
 * the optional ground telemetry channel. Values are interpolated with the current render partial
 * tick. Unknown or inapplicable numbers are {@link Float#NaN}; boolean switches default to
 * {@code false} when the vehicle or channel does not provide them.</p>
 *
 * <p>This class is a {@code final class} rather than a record so future minor versions can add
 * accessors without breaking binary compatibility.</p>
 *
 * @since 1.3
 */
public final class GroundVehicleStatus {
    private final String instanceId;
    private final String definitionId;
    private final int serverTick;
    private final float partialTick;
    private final float forwardSpeedMps;
    private final float wheelSpinDeg;
    private final float wheelSteerDeg;
    private final float steeringWheelNorm;
    private final float driftAngleDeg;
    private final float bodyPitchDynDeg;
    private final float bodyRollDynDeg;
    private final float suspensionFl;
    private final float suspensionFr;
    private final float suspensionRl;
    private final float suspensionRr;
    private final boolean braking;
    private final boolean reversing;
    private final boolean handbraking;
    private final boolean drifting;
    private final boolean onGround;
    private final boolean turnLeft;
    private final boolean turnRight;
    private final boolean hazard;
    private final float launchCharge;

    /**
     * Creates an immutable ground telemetry snapshot.
     *
     * @param instanceId      server-issued instance UUID string; {@code null} becomes {@code ""}
     * @param definitionId    vehicle pack definition id; {@code null} becomes {@code ""}
     * @param serverTick      authoritative tick of the sampled server frame
     * @param partialTick     client render fraction, clamped to {@code [0, 1]}; non-finite becomes
     *                        {@link Float#NaN}
     * @param forwardSpeedMps signed forward speed in metres per second (forward positive, reverse
     *                        negative); non-finite becomes {@link Float#NaN}
     * @param wheelSpinDeg    accumulated wheel spin in degrees; non-finite becomes
     *                        {@link Float#NaN}
     * @param wheelSteerDeg   physical front-wheel steering angle in degrees; non-finite becomes
     *                        {@link Float#NaN}
     * @param steeringWheelNorm steering-wheel position in {@code [-1, 1]} (left positive, right
     *                        negative); clamped, non-finite becomes {@link Float#NaN}
     * @param driftAngleDeg   chassis slip angle in degrees; non-finite becomes {@link Float#NaN}
     * @param bodyPitchDynDeg dynamic body pitch in degrees; non-finite becomes {@link Float#NaN}
     * @param bodyRollDynDeg  dynamic body roll in degrees; non-finite becomes {@link Float#NaN}
     * @param suspensionFl    front-left suspension travel in blocks; non-finite becomes
     *                        {@link Float#NaN}
     * @param suspensionFr    front-right suspension travel in blocks; non-finite becomes
     *                        {@link Float#NaN}
     * @param suspensionRl    rear-left suspension travel in blocks; non-finite becomes
     *                        {@link Float#NaN}
     * @param suspensionRr    rear-right suspension travel in blocks; non-finite becomes
     *                        {@link Float#NaN}
     * @param braking         foot brake pedal engaged
     * @param reversing       reverse gear engaged
     * @param handbraking     handbrake engaged
     * @param drifting        drift state active
     * @param onGround        authoritative solver ground contact
     * @param turnLeft        automatic left indicator or hazard state
     * @param turnRight       automatic right indicator or hazard state
     * @param hazard          automatic hazard state
     * @param launchCharge    launch-control charge in {@code [0, 1]}; clamped, non-finite becomes
     *                        {@link Float#NaN}
     */
    public GroundVehicleStatus(String instanceId, String definitionId, int serverTick,
                               float partialTick, float forwardSpeedMps, float wheelSpinDeg,
                               float wheelSteerDeg, float steeringWheelNorm, float driftAngleDeg,
                               float bodyPitchDynDeg, float bodyRollDynDeg, float suspensionFl,
                               float suspensionFr, float suspensionRl, float suspensionRr,
                               boolean braking, boolean reversing, boolean handbraking,
                               boolean drifting, boolean onGround, boolean turnLeft,
                               boolean turnRight, boolean hazard, float launchCharge) {
        this.instanceId = instanceId == null ? "" : instanceId;
        this.definitionId = definitionId == null ? "" : definitionId;
        this.serverTick = serverTick;
        this.partialTick = unitOrNaN(partialTick);
        this.forwardSpeedMps = finiteOrNaN(forwardSpeedMps);
        this.wheelSpinDeg = finiteOrNaN(wheelSpinDeg);
        this.wheelSteerDeg = finiteOrNaN(wheelSteerDeg);
        this.steeringWheelNorm = signedUnitOrNaN(steeringWheelNorm);
        this.driftAngleDeg = finiteOrNaN(driftAngleDeg);
        this.bodyPitchDynDeg = finiteOrNaN(bodyPitchDynDeg);
        this.bodyRollDynDeg = finiteOrNaN(bodyRollDynDeg);
        this.suspensionFl = finiteOrNaN(suspensionFl);
        this.suspensionFr = finiteOrNaN(suspensionFr);
        this.suspensionRl = finiteOrNaN(suspensionRl);
        this.suspensionRr = finiteOrNaN(suspensionRr);
        this.braking = braking;
        this.reversing = reversing;
        this.handbraking = handbraking;
        this.drifting = drifting;
        this.onGround = onGround;
        this.turnLeft = turnLeft;
        this.turnRight = turnRight;
        this.hazard = hazard;
        this.launchCharge = unitOrNaN(launchCharge);
    }

    private static float finiteOrNaN(float value) {
        return Float.isFinite(value) ? value : Float.NaN;
    }

    private static float unitOrNaN(float value) {
        return Float.isFinite(value) ? Math.clamp(value, 0f, 1f) : Float.NaN;
    }

    private static float signedUnitOrNaN(float value) {
        return Float.isFinite(value) ? Math.clamp(value, -1f, 1f) : Float.NaN;
    }

    /** {@return server-issued vehicle instance id, never {@code null}} */
    public String instanceId() {
        return instanceId;
    }

    /** {@return vehicle pack definition id, never {@code null}} */
    public String definitionId() {
        return definitionId;
    }

    /** {@return authoritative tick of the sampled server frame} */
    public int serverTick() {
        return serverTick;
    }

    /** {@return render partial tick, or {@link Float#NaN} when unavailable} */
    public float partialTick() {
        return partialTick;
    }

    /** {@return signed forward speed in m/s (forward positive, reverse negative), or NaN} */
    public float forwardSpeedMps() {
        return forwardSpeedMps;
    }

    /** {@return absolute speed in km/h derived from {@link #forwardSpeedMps()}, or NaN} */
    public float speedKmh() {
        return Float.isFinite(forwardSpeedMps) ? Math.abs(forwardSpeedMps) * 3.6f : Float.NaN;
    }

    /** {@return accumulated wheel spin in degrees, or NaN} */
    public float wheelSpinDeg() {
        return wheelSpinDeg;
    }

    /** {@return physical front-wheel steering angle in degrees, or NaN} */
    public float wheelSteerDeg() {
        return wheelSteerDeg;
    }

    /** {@return steering-wheel position in [-1, 1] (left positive), or NaN} */
    public float steeringWheelNorm() {
        return steeringWheelNorm;
    }

    /** {@return chassis slip angle in degrees, or NaN} */
    public float driftAngleDeg() {
        return driftAngleDeg;
    }

    /** {@return dynamic body pitch in degrees, or NaN} */
    public float bodyPitchDynDeg() {
        return bodyPitchDynDeg;
    }

    /** {@return dynamic body roll in degrees, or NaN} */
    public float bodyRollDynDeg() {
        return bodyRollDynDeg;
    }

    /** {@return front-left suspension travel in blocks, or NaN} */
    public float suspensionFl() {
        return suspensionFl;
    }

    /** {@return front-right suspension travel in blocks, or NaN} */
    public float suspensionFr() {
        return suspensionFr;
    }

    /** {@return rear-left suspension travel in blocks, or NaN} */
    public float suspensionRl() {
        return suspensionRl;
    }

    /** {@return rear-right suspension travel in blocks, or NaN} */
    public float suspensionRr() {
        return suspensionRr;
    }

    /** {@return whether the foot brake pedal is engaged} */
    public boolean braking() {
        return braking;
    }

    /** {@return whether reverse gear is engaged} */
    public boolean reversing() {
        return reversing;
    }

    /** {@return whether the handbrake is engaged} */
    public boolean handbraking() {
        return handbraking;
    }

    /** {@return whether the drift state is active} */
    public boolean drifting() {
        return drifting;
    }

    /** {@return authoritative solver ground contact} */
    public boolean onGround() {
        return onGround;
    }

    /** {@return automatic left indicator or hazard state} */
    public boolean turnLeft() {
        return turnLeft;
    }

    /** {@return automatic right indicator or hazard state} */
    public boolean turnRight() {
        return turnRight;
    }

    /** {@return automatic hazard state} */
    public boolean hazard() {
        return hazard;
    }

    /** {@return launch-control charge in [0, 1], or NaN} */
    public float launchCharge() {
        return launchCharge;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof GroundVehicleStatus that)) {
            return false;
        }
        return instanceId.equals(that.instanceId)
                && definitionId.equals(that.definitionId)
                && serverTick == that.serverTick
                && Float.compare(partialTick, that.partialTick) == 0
                && Float.compare(forwardSpeedMps, that.forwardSpeedMps) == 0
                && Float.compare(wheelSpinDeg, that.wheelSpinDeg) == 0
                && Float.compare(wheelSteerDeg, that.wheelSteerDeg) == 0
                && Float.compare(steeringWheelNorm, that.steeringWheelNorm) == 0
                && Float.compare(driftAngleDeg, that.driftAngleDeg) == 0
                && Float.compare(bodyPitchDynDeg, that.bodyPitchDynDeg) == 0
                && Float.compare(bodyRollDynDeg, that.bodyRollDynDeg) == 0
                && Float.compare(suspensionFl, that.suspensionFl) == 0
                && Float.compare(suspensionFr, that.suspensionFr) == 0
                && Float.compare(suspensionRl, that.suspensionRl) == 0
                && Float.compare(suspensionRr, that.suspensionRr) == 0
                && braking == that.braking
                && reversing == that.reversing
                && handbraking == that.handbraking
                && drifting == that.drifting
                && onGround == that.onGround
                && turnLeft == that.turnLeft
                && turnRight == that.turnRight
                && hazard == that.hazard
                && Float.compare(launchCharge, that.launchCharge) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(instanceId, definitionId, serverTick, partialTick, forwardSpeedMps,
                wheelSpinDeg, wheelSteerDeg, steeringWheelNorm, driftAngleDeg, bodyPitchDynDeg,
                bodyRollDynDeg, suspensionFl, suspensionFr, suspensionRl, suspensionRr, braking,
                reversing, handbraking, drifting, onGround, turnLeft, turnRight, hazard,
                launchCharge);
    }

    @Override
    public String toString() {
        return "GroundVehicleStatus{instanceId='" + instanceId + "', definitionId='"
                + definitionId + "', serverTick=" + serverTick + ", partialTick=" + partialTick
                + ", forwardSpeedMps=" + forwardSpeedMps + ", wheelSpinDeg=" + wheelSpinDeg
                + ", wheelSteerDeg=" + wheelSteerDeg + ", steeringWheelNorm=" + steeringWheelNorm
                + ", driftAngleDeg=" + driftAngleDeg + ", bodyPitchDynDeg=" + bodyPitchDynDeg
                + ", bodyRollDynDeg=" + bodyRollDynDeg + ", suspensionFl=" + suspensionFl
                + ", suspensionFr=" + suspensionFr + ", suspensionRl=" + suspensionRl
                + ", suspensionRr=" + suspensionRr + ", braking=" + braking
                + ", reversing=" + reversing + ", handbraking=" + handbraking
                + ", drifting=" + drifting + ", onGround=" + onGround + ", turnLeft="
                + turnLeft + ", turnRight=" + turnRight + ", hazard=" + hazard
                + ", launchCharge=" + launchCharge + "}";
    }
}
