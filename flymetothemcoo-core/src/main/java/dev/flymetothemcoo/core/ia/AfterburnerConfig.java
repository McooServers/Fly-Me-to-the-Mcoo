package dev.flymetothemcoo.core.ia;

/**
 * Optional per-definition afterburner profile ({@code VEHICLE_PACK_SPEC.md} §4.5.2 / FR-02).
 */
public record AfterburnerConfig(
        boolean enabled,
        float speedMultiplier,
        float fuelMultiplier,
        float maxHeat) {

    public static final AfterburnerConfig DISABLED = new AfterburnerConfig(false, 1.5f, 2.0f, 0.0f);

    public AfterburnerConfig {
        if (!Float.isFinite(speedMultiplier)) {
            speedMultiplier = 1.5f;
        }
        if (!Float.isFinite(fuelMultiplier)) {
            fuelMultiplier = 2.0f;
        }
        if (!Float.isFinite(maxHeat)) {
            maxHeat = 0.0f;
        }
        speedMultiplier = Math.max(1.0f, Math.min(5.0f, speedMultiplier));
        fuelMultiplier = Math.max(1.0f, Math.min(10.0f, fuelMultiplier));
        maxHeat = Math.max(0.0f, Math.min(100.0f, maxHeat));
    }
}