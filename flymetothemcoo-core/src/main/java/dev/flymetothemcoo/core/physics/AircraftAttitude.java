package dev.flymetothemcoo.core.physics;

/** Unit rotation from aircraft-local axes into the world. Euler values are for wire/render compatibility. */
public record AircraftAttitude(double x, double y, double z, double w) {
    private static final double HALF_DEGREES = Math.PI / 360;

    public record Angles(float yaw, float pitch, float roll) {}

    public static AircraftAttitude from(float yaw, float pitch, float roll) {
        double a = -yaw * HALF_DEGREES, b = pitch * HALF_DEGREES, c = roll * HALF_DEGREES;
        return new AircraftAttitude(0, Math.sin(a), 0, Math.cos(a))
                .multiply(new AircraftAttitude(Math.sin(b), 0, 0, Math.cos(b)))
                .multiply(new AircraftAttitude(0, 0, Math.sin(c), Math.cos(c)));
    }

    /** Apply simultaneous local nose-down pitch, right yaw and right roll rates. */
    public AircraftAttitude step(double yaw, double pitch, double roll) {
        double magnitude = Math.sqrt(pitch * pitch + yaw * yaw + roll * roll);
        if (magnitude == 0) return this;
        double half = magnitude * HALF_DEGREES;
        double s = Math.sin(half) / magnitude;
        return multiply(new AircraftAttitude(pitch * s, -yaw * s, roll * s, Math.cos(half))).normalized();
    }

    private AircraftAttitude multiply(AircraftAttitude b) {
        return new AircraftAttitude(w*b.x + x*b.w + y*b.z - z*b.y,
                w*b.y - x*b.z + y*b.w + z*b.x, w*b.z + x*b.y - y*b.x + z*b.w,
                w*b.w - x*b.x - y*b.y - z*b.z);
    }

    private AircraftAttitude normalized() {
        double inverse = 1 / Math.sqrt(x*x + y*y + z*z + w*w);
        return new AircraftAttitude(x*inverse, y*inverse, z*inverse, w*inverse);
    }

    public AircraftAttitude interpolate(AircraftAttitude other, double amount) {
        double dot = x*other.x + y*other.y + z*other.z + w*other.w;
        double sign = dot < 0 ? -1 : 1;
        double theta = Math.acos(Math.clamp(Math.abs(dot), 0, 1));
        double a = 1 - amount, b = amount;
        if (theta > 1e-6) {
            double sine = Math.sin(theta);
            a = Math.sin(a*theta) / sine;
            b = Math.sin(b*theta) / sine;
        }
        b *= sign;
        return new AircraftAttitude(a*x+b*other.x, a*y+b*other.y, a*z+b*other.z, a*w+b*other.w).normalized();
    }

    /** Linear Euler interpolation is ill-conditioned when yaw or roll swings near vertical. */
    public static boolean nearEulerPole(float yawA, float pitchA, float rollA,
                                        float yawB, float pitchB, float rollB) {
        return (Math.abs(Math.abs(pitchA) - 90) < 20 || Math.abs(Math.abs(pitchB) - 90) < 20)
                && (Math.abs(wrap(yawB - yawA)) > 25 || Math.abs(wrap(rollB - rollA)) > 25);
    }

    public static Angles blend(float yawA, float pitchA, float rollA,
                               float yawB, float pitchB, float rollB, double amount) {
        return from(yawA, pitchA, rollA).interpolate(from(yawB, pitchB, rollB), amount)
                .angles(yawA, pitchA, rollA);
    }

    public Angles angles(float referenceYaw, float referencePitch, float referenceRoll) {
        double fx = 2*(x*z + w*y), fy = 2*(y*z - w*x), fz = 1 - 2*(x*x + y*y);
        double horizontal = Math.hypot(fx, fz);
        float pitch = degrees(Math.atan2(-fy, horizontal));
        float yaw, roll;
        if (horizontal > 1e-7) {
            yaw = degrees(Math.atan2(-fx, fz));
            roll = degrees(Math.atan2(2*(x*y + w*z), 1 - 2*(x*x + z*z)));
        } else {
            yaw = referenceYaw;
            float combined = degrees(Math.atan2(2*(x*z - w*y), 1 - 2*(y*y + z*z)));
            roll = wrap((combined - yaw) * Math.signum(pitch));
        }
        Angles primary = new Angles(yaw, pitch, roll);
        Angles alternate = new Angles(wrap(yaw + 180), wrap(180 - pitch), wrap(roll + 180));
        return difference(primary, referenceYaw, referencePitch, referenceRoll)
                <= difference(alternate, referenceYaw, referencePitch, referenceRoll) ? primary : alternate;
    }

    private static double difference(Angles angles, float yaw, float pitch, float roll) {
        double a = wrap(angles.yaw - yaw), b = wrap(angles.pitch - pitch), c = wrap(angles.roll - roll);
        return a*a + b*b + c*c;
    }

    public static float wrap(float degrees) {
        return (float) (degrees - 360.0 * Math.floor((degrees + 180.0) / 360.0));
    }

    private static float degrees(double radians) {
        return (float) Math.toDegrees(radians);
    }
}
