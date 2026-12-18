package dev.flymetothemcoo.api;

/** Normalized server telemetry for the absolute-collective helicopter channel. */
public record RotorStatus(float rotorRpm, float collective, float engineLoad, float torque,
                          float hoverCollective, float translationalLift, float groundEffect,
                          float vortexRing, boolean governorActive, boolean autorotation) {
    public RotorStatus {
        rotorRpm = unit(rotorRpm);
        collective = unit(collective);
        engineLoad = unit(engineLoad);
        torque = unit(torque);
        hoverCollective = unit(hoverCollective);
        translationalLift = unit(translationalLift);
        groundEffect = unit(groundEffect);
        vortexRing = unit(vortexRing);
    }
    private static float unit(float x) { return Float.isFinite(x) ? Math.clamp(x,0f,1f) : 0; }
}
