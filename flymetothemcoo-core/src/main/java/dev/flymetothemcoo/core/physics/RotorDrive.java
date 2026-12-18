package dev.flymetothemcoo.core.physics;

/** Server-side rotor state, normalized to rated RPM and full blade pitch. */
public final class RotorDrive {
    public float rpm, collective, load, torque, reaction, translation, ground, vortex;
    public boolean governor, autorotation;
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
    public float hover() { return unit(.75/Math.max(.001,efficiency())); }
}
