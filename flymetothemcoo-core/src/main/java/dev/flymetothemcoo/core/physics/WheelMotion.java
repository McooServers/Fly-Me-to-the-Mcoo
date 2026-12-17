package dev.flymetothemcoo.core.physics;

/** One reusable horizontal arc per solver. Positive yaw turns towards world -X at heading zero. */
final class WheelMotion {
    static final float FULL_LOCK = 40f;
    double dx, dz, vx, vz;
    float yaw;

    /** Integrate the rolling axle, then transform back to the vehicle origin. */
    double roll(float heading, double travel, double steer, double base, double axleX,
                double axleZ, double maxRate) {
        double fullLockTan = Math.tan(Math.toRadians(FULL_LOCK));
        double physicalFull = Math.toDegrees(Math.abs(travel) * fullLockTan / base) * 20;
        // At low speed physicalFull <= maxRate so fullLockTan cancels to exact Ackermann geometry.
        // At highway speed scaling by tan(steer)/tan(FULL_LOCK) avoids a bang-bang snap across zero.
        double rate = Math.copySign(Math.min(physicalFull, maxRate), travel)
                * (Math.tan(Math.toRadians(steer)) / fullLockTan);
        rate = Math.clamp(rate, -maxRate, maxRate);
        advance(heading, travel, axleX, axleZ, rate);
        return rate;
    }

    /** Zero axle travel pins the front axle during a burnout. No tangential launch impulse. */
    void advance(float heading, double travel, double axleX, double axleZ, double rate) {
        double degrees = heading + rate / 20;
        yaw = (float) (degrees - 360 * Math.floor((degrees + 180) / 360));
        double half = Math.toRadians(Math.IEEEremainder((double) yaw - heading, 360)) * .5;
        double mid = Math.toRadians(heading) + half;
        double chord = 2 * Math.sin(half);
        double forward = travel * (half == 0 ? 1 : chord / (2 * half)) - axleX * chord;
        double side = axleZ * chord;
        dx = -Math.sin(mid) * forward + Math.cos(mid) * side;
        dz = Math.cos(mid) * forward + Math.sin(mid) * side;
        vx = -Math.sin(Math.toRadians(yaw)) * travel;
        vz = Math.cos(Math.toRadians(yaw)) * travel;
    }
}
