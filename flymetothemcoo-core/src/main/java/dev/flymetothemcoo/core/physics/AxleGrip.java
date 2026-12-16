package dev.flymetothemcoo.core.physics;

/** Per-vehicle friction circles in force per unit vehicle mass (m/s²). */
public final class AxleGrip {
    private static final double G = 9.81;
    private double frontLimit, rearLimit, frontLoad;
    private double rearCapacity;

    /** Solve a = mu * (0.5g - 0.18a) after accounting for simultaneous foot braking. */
    public static double handbrakeLimit(double rearMu, double footBrake, double requested) {
        double remaining = rearMu * (.5 * G - .18 * footBrake) - .4 * footBrake;
        return Math.clamp(remaining / (1 + .18 * rearMu), 0, requested);
    }

    public static float wetGrip(float dry, float rain) {
        return dry * (1 - .25f * Math.clamp(rain, 0f, 1f));
    }

    private static double available(double capacity, double longitudinal) {
        return Math.sqrt(Math.max(0, capacity * capacity - longitudinal * longitudinal));
    }

    public void resolve(double frontMu, double rearMu, double drive, double brake, double handbrake) {
        frontLoad = Math.clamp(.5 - .18 * (drive - brake - handbrake) / G, .30, .70);
        frontLimit = available(G * frontLoad * frontMu, brake * .6);
        rearCapacity = G * (1 - frontLoad) * rearMu;
        rearLimit = available(rearCapacity, drive - brake * .4 - handbrake);
    }

    /** Fraction of requested cornering acceleration available at the front axle. */
    public double frontResponse(double demand) {
        return demand <= 0 ? 1 : Math.min(1, frontLimit / (frontLoad * demand));
    }

    /** Continuous rear breakaway instead of a binary drift input. */
    public double rearSlip(double demand) {
        double requested = demand * (1 - frontLoad);
        // Normalizing by demand alone jumps straight to full slip when rearLimit is zero.
        double excess = (requested - rearLimit) / Math.max(.01, .9 * rearCapacity);
        double t = Math.clamp(excess, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
