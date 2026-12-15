package dev.flymetothemcoo.core.physics;

/**
 * Client-side, purely visual heave absorber for {@code GROUND} vehicles (P6-14 follow-up).
 *
 * <p>The server-authoritative step resolver snaps the feet onto a 1.0 step in a single tick
 * ({@code GroundMoveResolver} + {@code snapToStepTop}). That is required for collision, but a
 * 50 ms, one-block vertical jump of the model and camera still reads as a hard bump on a long
 * travel off-road chassis. This helper keeps a visual offset relative to the authoritative feet
 * and feeds the model/camera with that offset: when the replayed height jumps up by
 * {@code deltaY}, the offset absorbs {@code -deltaY} (capped by the profile travel) and a small
 * second-order spring returns it to exactly {@code 0.0}. Flat ground therefore always renders at
 * the authoritative position and the wheels can never sink into the floor.</p>
 *
 * <p>Personality comes from the {@link GroundProfile} only — never a vehicle id:</p>
 * <ul>
 *   <li>{@code OFFROAD}: long travel ({@code 0.65} down / {@code 0.35} up), soft slow spring
 *       ({@code omega 0.36}, {@code zeta 0.80}); a 1.0 step becomes a 0.35 visual hop followed by
 *       a smooth 0.3–0.4 s heave;</li>
 *   <li>{@code STREET}: {@code 0.28/0.16}, {@code 0.58/0.88};</li>
 *   <li>{@code RACE}: {@code 0.08/0.06}, {@code 0.85/0.95}, barely moves.</li>
 * </ul>
 *
 * <p>All math uses primitives and four semi-implicit substeps; the per-tick path allocates
 * nothing. Pure Java, no Minecraft dependency and fully unit-testable.</p>
 */
public final class GroundVisualSuspension {

    /** A height jump larger than this is a teleport/rejoin, not a step: snap the offset to zero. */
    public static final double TELEPORT_RESET_DELTA = 2.5;

    /** Below this height a jump is ordinary replay noise and must not kick the absorber. */
    private static final double HEAVE_DEADBAND = 1.0E-4;

    /** Freeze tiny residual motion so flat ground renders exactly on the authoritative feet. */
    private static final double REST_EPSILON = 1.0E-4;

    private static final int SUBSTEPS = 4;

    private GroundProfile profile = GroundProfile.STREET;
    private double maxDrop = 0.28;
    private double maxRise = 0.16;
    private double omega = 0.58;
    private double zeta = 0.88;

    private boolean initialized;
    private double lastSampleY;
    private double previousOffset;
    private double offset;
    private double velocity;

    /** Clears the absorber; the next {@link #update} seeds it at the new height with zero offset. */
    public void reset() {
        initialized = false;
        lastSampleY = 0.0;
        previousOffset = 0.0;
        offset = 0.0;
        velocity = 0.0;
    }

    public boolean isInitialized() {
        return initialized;
    }

    /**
     * Feeds one client-tick replayed height.
     *
     * <p>The authoritative pose is never modified: the returned offset is only applied to the
     * rendered model and camera anchor. A first sample seeds the timeline, a jump above
     * {@link #TELEPORT_RESET_DELTA} resets to zero, and any real step injects its delta into the
     * spring at the profile's travel limit.</p>
     *
     * @param sampleY     authoritative/replayed feet height for this client tick
     * @param nextProfile profile personality; {@code null} falls back to {@code STREET}
     */
    public void update(double sampleY, GroundProfile nextProfile) {
        if (!Double.isFinite(sampleY)) {
            return;
        }
        applyProfile(nextProfile);
        if (!initialized) {
            initialized = true;
            lastSampleY = sampleY;
            previousOffset = 0.0;
            offset = 0.0;
            velocity = 0.0;
            return;
        }
        double delta = sampleY - lastSampleY;
        lastSampleY = sampleY;
        previousOffset = offset;
        if (Math.abs(delta) > TELEPORT_RESET_DELTA) {
            offset = 0.0;
            previousOffset = 0.0;
            velocity = 0.0;
            return;
        }
        if (Math.abs(delta) > HEAVE_DEADBAND) {
            // A rise compresses the visual heave (model stays below the new authoritative feet);
            // a drop extends it (model stays above while the chassis settles). The travel caps
            // keep the rendered hull from separating from the wheels by an extreme amount.
            offset = clamp(offset - delta, -maxDrop, maxRise);
        }
        integrateSpring();
        if (Math.abs(offset) < REST_EPSILON && Math.abs(velocity) < REST_EPSILON) {
            offset = 0.0;
            velocity = 0.0;
        }
    }

    /** Interpolated visual offset for render/camera partial ticks. */
    public float offset(float partialTick) {
        if (!initialized) {
            return 0f;
        }
        float amount = Float.isFinite(partialTick)
                ? Math.max(0f, Math.min(1f, partialTick)) : 0f;
        return (float) (previousOffset + (offset - previousOffset) * amount);
    }

    /** Current offset target for tests; the render path should use {@link #offset(float)}. */
    public double currentOffset() {
        return offset;
    }

    /** Current profile personality in use (after the last {@link #update}). */
    public GroundProfile profile() {
        return profile;
    }

    private void applyProfile(GroundProfile nextProfile) {
        GroundProfile effective = nextProfile == null ? GroundProfile.STREET : nextProfile;
        if (effective == profile) {
            return;
        }
        profile = effective;
        switch (effective) {
            case OFFROAD -> {
                maxDrop = 0.65;
                maxRise = 0.35;
                omega = 0.36;
                zeta = 0.80;
            }
            case RACE -> {
                maxDrop = 0.08;
                maxRise = 0.06;
                omega = 0.85;
                zeta = 0.95;
            }
            case STREET -> {
                maxDrop = 0.28;
                maxRise = 0.16;
                omega = 0.58;
                zeta = 0.88;
            }
        }
    }

    private void integrateSpring() {
        double dt = 1.0 / SUBSTEPS;
        for (int step = 0; step < SUBSTEPS; step++) {
            double acceleration = -omega * omega * offset - 2.0 * zeta * omega * velocity;
            velocity += acceleration * dt;
            offset += velocity * dt;
        }
        offset = clamp(offset, -maxDrop, maxRise);
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}