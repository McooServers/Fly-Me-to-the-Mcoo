package dev.flymetothemcoo.api;

/**
 * Immutable server telemetry sample for the absolute-collective helicopter channel.
 *
 * <p>Every numeric component is normalized to {@code [0, 1]}. The canonical constructor clamps
 * finite out-of-range values and maps {@code NaN} or either infinity to {@code 0}, so an adapter
 * may render the snapshot without extra defensive checks. The two boolean components are reported
 * as-is. Snapshots are value objects; query methods return a fresh record and never a live handle
 * into server state.</p>
 *
 * @param rotorRpm           rotor speed normalized to rated RPM
 * @param collective         commanded collective, where {@code 0} adds no vertical thrust
 * @param engineLoad         governor load estimate normalized to full load
 * @param torque             current rotor torque normalized to full torque
 * @param hoverCollective    collective that would hover at the current disc efficiency
 * @param translationalLift  lift bonus from horizontal translation speed
 * @param groundEffect       in-ground-effect lift bonus near the surface
 * @param vortexRing         vortex-ring lift loss
 * @param governorActive     whether the powered governor is holding rotor speed
 * @param autorotation       whether the rotor is windmilling while unpowered
 * @since 1.7
 */
public record RotorStatus(float rotorRpm, float collective, float engineLoad, float torque,
                          float hoverCollective, float translationalLift, float groundEffect,
                          float vortexRing, boolean governorActive, boolean autorotation) {
    /**
     * Normalizes every numeric component to a finite value in {@code [0, 1]}.
     */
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
