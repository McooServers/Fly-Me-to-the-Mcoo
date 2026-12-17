package dev.flymetothemcoo.api;

/** Visual flight procedure reported by the pilot. Never grants control.
 * @param phase current stage
 * @param progress normalized progress of the whole active procedure
 */
public record ShipProgram(Phase phase, float progress) {
    /** Stable model and wire identifiers. */
    public enum Phase {
        IDLE, TAKEOFF_CONFIRM, LIFT_OFF, LANDING_CONFIRM, LEVELING, HOLDING, DESCENDING, CRUISE;
        private static final Phase[] ALL = values();
    }
    public static final ShipProgram IDLE = new ShipProgram(Phase.IDLE,0);
    public static final ShipProgram CRUISE = new ShipProgram(Phase.CRUISE,0);
    public ShipProgram {
        if (phase == null || phase == Phase.IDLE || !Float.isFinite(progress)) {
            phase = Phase.IDLE;
            progress = 0;
        } else progress = phase == Phase.CRUISE ? 0 : Math.clamp(progress,0f,1f);
    }
    public static ShipProgram decode(int phase, int percent) {
        if (phase <= 0 || phase >= Phase.ALL.length || percent < 0 || percent > 100) return IDLE;
        return new ShipProgram(Phase.ALL[phase],percent/100f);
    }
    public boolean isTakingOff() { return phase == Phase.TAKEOFF_CONFIRM || phase == Phase.LIFT_OFF; }
    public boolean isLanding() { return phase != Phase.IDLE && phase != Phase.CRUISE && !isTakingOff(); }
    public ShipProgram resolved(boolean onGround) {
        if (isTakingOff() || isLanding()) return this;
        return onGround ? IDLE : CRUISE;
    }
    public float takeoffProgress() { return isTakingOff() ? progress : 0; }
    public float landingProgress() { return isLanding() ? progress : 0; }
}
