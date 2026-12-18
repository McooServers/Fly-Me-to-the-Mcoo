package dev.flymetothemcoo.core.physics;

/**
 * Server-side governed rotor state, normalized to rated RPM and full blade pitch.
 *
 * <p>All mutable fields are private. The public accessors are read-only snapshots for the
 * adapter's telemetry bridge; only {@link AirPhysicsSolver} advances the model through
 * {@link #tick(boolean, float, double, double, double, boolean)}. Accessors never expose setters,
 * so a consumer can only render or query the current values.</p>
 */
public final class RotorDrive {
    private float rpm, collective, load, torque, reaction, translation, ground, vortex;
    private boolean governor, autorotation;
    private float trim;

    RotorDrive(float initial) { rpm = Math.clamp(initial,0f,1f); }
    private static float unit(double v) { return (float)Math.clamp(v,0,1); }

    void tick(boolean powered,float input,double speed,double vy,double agl,boolean parked) {
        collective = unit(input);
        governor = powered;
        translation = unit((speed-8)/4);
        ground = Double.isFinite(agl) ? unit(1-agl/3) : 0;
        load = collective / (1 + .15f*translation + .08f*ground);
        float windmill = powered || parked ? 0 : unit(-vy/8)*(1-collective)*.93f;
        autorotation = windmill > .05f;
        float target = powered ? 1-.045f*unit((load-.8f)*5) : windmill;
        rpm += (target-rpm)*(powered ? .095f : .04f);
        torque = powered ? load*rpm*rpm : 0;
        trim += (torque-trim)*.12f;
        reaction = parked ? 0 : (trim-torque)*.25f;
        float loss = powered ? unit((-vy-6)/2)*unit(1-speed/3)*unit((collective-.5)*4) : 0;
        vortex += (loss-vortex)*.16f;
    }
    private float efficiency() { return rpm*rpm*(1+.15f*translation+.08f*ground)*(1-.3f*vortex); }
    float liftRatio() { return collective*efficiency()/.75f; }

    /** {@return the rotor speed normalized to rated RPM} */
    public float rpm() { return rpm; }

    /** {@return the normalized collective input of the latest tick} */
    public float collective() { return collective; }

    /** {@return the normalized governor load estimate} */
    public float load() { return load; }

    /** {@return the normalized rotor torque} */
    public float torque() { return torque; }

    /** {@return the normalized residual yaw reaction from torque trim} */
    public float reaction() { return reaction; }

    /** {@return the normalized translational-lift gain} */
    public float translation() { return translation; }

    /** {@return the normalized in-ground-effect gain} */
    public float ground() { return ground; }

    /** {@return the normalized vortex-ring loss} */
    public float vortex() { return vortex; }

    /** {@return whether the powered governor is holding rotor speed} */
    public boolean governor() { return governor; }

    /** {@return whether the rotor is windmilling while unpowered} */
    public boolean autorotation() { return autorotation; }

    /** {@return the collective that would hover at the current disc efficiency} */
    public float hover() { return unit(.75/Math.max(.001,efficiency())); }
}
